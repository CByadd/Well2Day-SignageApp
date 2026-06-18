# Well2Day Signage Android App

This folder now contains a fresh Android app scaffold for the Well2Day signage and BMI hardware flow.

What it is wired around:

- `POST /api/adscape/register` for device registration
- `GET /api/adscape/player/:screenId` for server-driven player configuration
- Socket room join with `player-join` into `screen:{screenId}`
- `POST /api/bmi` for BMI session creation
- Mode-aware rendering for `F1`, `F2`, and pure `Player` deployments

Current implementation highlights:

- Kotlin + Jetpack Compose single-app shell
- Persistent device setup using DataStore
- Retrofit API client for registration and BMI creation
- Socket.IO bridge for flow/config events
- Asset sync from `GET /api/assets/:screen_id`
- Local cache for playback assets plus last-known player config
- Offline playback fallback for logo, flow drawer, playlist assets, and toggles
- High-contrast signage dashboard for kiosk-style landscape devices

Notes:****

- The physical BMI hardware integration is represented by the `Create BMI Session` action for now. This is the handoff point where serial/BLE/USB sensor input can be connected next.
- Admin-authenticated endpoints like config mutation, logo upload, and playlist assignment are intentionally treated as server-owned inputs. The Android app consumes those outputs through `getPlayer()` and socket events.
- The app now treats the player config API and asset API as cache-first sources. If the network is unavailable, it will reuse the last successful snapshot stored under the app's local files directory.
