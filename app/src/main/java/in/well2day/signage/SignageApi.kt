package `in`.well2day.signage

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType

interface SignageApi {
    @POST("/api/adscape/register")
    suspend fun register(@Body body: RegisterPlayerRequest): PlayerEnvelope

    @GET("/api/adscape/player/{screenId}")
    suspend fun getPlayer(@Path("screenId") screenId: String): PlayerEnvelope

    @GET("/api/assets/{screenId}")
    suspend fun getAssets(@Path("screenId") screenId: String): List<PlaybackAssetDto>

    @POST("/api/bmi")
    suspend fun createBmi(@Body body: BmiCreateRequest): BmiCreateResponse
}

object ApiFactory {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun create(baseUrl: String): SignageApi {
        val logger = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        val client = OkHttpClient.Builder()
            .addInterceptor(logger)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl.ensureTrailingSlash())
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SignageApi::class.java)
    }
}

private fun String.ensureTrailingSlash(): String = if (endsWith("/")) this else "$this/"
