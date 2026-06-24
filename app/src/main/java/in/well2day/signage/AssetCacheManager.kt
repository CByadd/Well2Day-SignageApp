package `in`.well2day.signage

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

class AssetCacheManager(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; prettyPrint = true }
    private val http = OkHttpClient()
    private val rootDir = File(context.filesDir, "signage-cache").apply { mkdirs() }
    private val assetsDir = File(rootDir, "assets").apply { mkdirs() }
    private val snapshotFile = File(rootDir, "snapshot.json")

    fun loadSnapshot(): CacheSnapshot? = if (snapshotFile.exists()) {
        runCatching { json.decodeFromString<CacheSnapshot>(snapshotFile.readText()) }.getOrNull()
    } else {
        null
    }

    fun saveSnapshot(snapshot: CacheSnapshot) {
        snapshotFile.writeText(json.encodeToString(snapshot))
    }

    fun cacheAsset(url: String): String {
        val ext = url.substringAfterLast('.', "").substringBefore('?').ifBlank { "bin" }
        val fileName = "${sha1(url)}.$ext"
        val file = File(assetsDir, fileName)
        if (file.exists() && file.length() > 0) return file.absolutePath

        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Failed to download asset ${response.code}")
            val body = response.body ?: error("Missing asset body")
            file.outputStream().use { output -> body.byteStream().copyTo(output) }
        }
        return file.absolutePath
    }

    private fun sha1(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Delete cached asset files older than [retentionDays] days.
     * Returns (deletedCount, errorCount).
     * Mirrors PlayerApp Repository.cleanupOldAssets().
     */
    fun cleanupOldAssets(retentionDays: Int = 30): Pair<Int, Int> {
        var deleted = 0
        var errors = 0
        val now = System.currentTimeMillis()
        val cutoff = now - retentionDays * 24L * 60L * 60L * 1000L
        assetsDir.listFiles()?.forEach { file ->
            runCatching {
                if (file.lastModified() < cutoff) {
                    if (file.delete()) deleted++ else errors++
                }
            }.onFailure { errors++ }
        }
        println("DEBUG: AssetCacheManager.cleanupOldAssets: deleted=$deleted errors=$errors")
        return deleted to errors
    }
}

