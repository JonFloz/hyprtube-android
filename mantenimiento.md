# Guía de Mantenimiento — HyprTube Android

> **INSTRUCCIÓN PARA AGENTES DE IA (USO EXCLUSIVO BAJO DEMANDA):**
> **No leas ni ejecutes este documento automáticamente** durante tareas normales de UI, diseño o bugs no relacionados.
> **Pásalo por alto por completo** salvo que el usuario invoque explícitamente `mantenimiento.md`, pida revisar mantenimiento/actualizaciones o reporte fallos de extracción.
> Cuando lo leas, **compara la fecha actual con la última entrada del Changelog** al final del archivo para saber si ya toca una revisión semanal o mensual aunque el usuario no haya detallado qué revisar, y registra una nueva entrada al terminar cualquier verificación o cambio.

---

## 1. Qué suele romperse de semana en semana (Extracción y Reproducción)

Cuando YouTube cambia parámetros de descifrado, throttling o respuestas de su API interna, los síntomas aparecen primero aquí:

1. **Motor principal (`NewPipeExtractor`)**
   - **Archivo:** `android/gradle/libs.versions.toml` (`newpipeExtractor = "v0.27.1"`).
   - **Síntomas típicos:** errores `403 Forbidden` al reproducir/descargar, descargas muy lentas (throttling por parámetro `n`), fallos de `signatureCipher` o `ParsingException` al resolver streams.
   - **Acción:** verificar el último release en `TeamNewPipe/NewPipeExtractor`, actualizar la versión en `libs.versions.toml` y revisar `NewPipeStreamExtractor.kt` por si cambió alguna firma de método.

2. **Búsqueda, relacionados y metadata (`InnerTubeClient.kt`)**
   - **Archivo:** `android/core-extractor/src/main/kotlin/dev/jon/hyprtube/extractor/InnerTubeClient.kt`.
   - **Síntomas típicos:** búsquedas vacías, listas de relacionados incompletas, canales o duraciones sin parsear.
   - **Acción:** revisar los campos JSON que devuelve `/youtubei/v1/search` y `/youtubei/v1/next` y ajustar el parser sin tocar la UI.

3. **Bloqueos temporales de IP / Anti-bot (`HTTP 429` y `LOGIN_REQUIRED`)**
   - **Archivos:** `RateLimitException.kt`, `StreamResolver.kt`, `DirectInnerTubeStreamExtractor.kt`, `NewPipeStreamExtractor.kt`, `ChunkedDownloader.kt`, `MediaDownloadWorker.kt`, `PlaylistImportWorker.kt`, `DownloadGate.kt`.
   - **Qué revisar:** confirmar que ante `429` o `LOGIN_REQUIRED` se siga cortando en seco (sin bucles rápidos de reintentos), que `DownloadGate.semaphore` (`Semaphore(permits = 1)`) serialice descargas individuales y descargas de playlists, y que el circuit breaker de `PlaylistImportWorker` pause automáticamente el job tras `2` errores `429` seguidos.

4. **Importador de Spotify (Playlists y Álbumes) + Matching (`SpotifyPlaylistFetcher.kt`, `YouTubeTrackMatcher.kt`)**
   - **Archivos:**
     - `android/core-extractor/src/main/kotlin/dev/jon/hyprtube/extractor/SpotifyPlaylistFetcher.kt`
     - `android/core-extractor/src/main/kotlin/dev/jon/hyprtube/extractor/YouTubeTrackMatcher.kt`
     - `android/core-model/src/main/kotlin/dev/jon/hyprtube/model/TrackFingerprint.kt`
   - **Síntomas típicos:** `SpotifyParseException`, playlists/álbumes públicos de Spotify devolviendo 0 canciones, fallo al leer `<script id="__NEXT_DATA__">`, cambios en la ruta JSON `props.pageProps.state.data.entity`, cambios en `trackList[]` (`title`, `subtitle`, `duration`, `uri`, `entityType`) o cambios en portada (`coverArt.sources` / `visualIdentity.image`), o errores `429` en `open.spotify.com/embed/...`.
   - **Acción:**
     - Probar con `curl` contra `https://open.spotify.com/embed/playlist/{id}` y `https://open.spotify.com/embed/album/{id}` y verificar la estructura actual de `__NEXT_DATA__` (incluyendo fallback de `entity.subtitle` para artista en álbumes).
     - Verificar que `parseSpotifyUrl` siga reconociendo `/playlist/`, `/album/`, `/intl-xx/` y URIs `spotify:playlist:` / `spotify:album:`.
     - Confirmar que el fallback **Tier 3 (CSV/TXT RFC 4180)** siga funcionando como respaldo sin red ni scraping.
     - Revisar en `YouTubeTrackMatcher.kt` que los títulos con formato `"Artista - Canción"` y calificadores (`live`, `remix`, `karaoke`, `slowed`) sigan rankeando correctamente.

---

## 2. Qué revisar de mes en mes (Clientes móviles, Fallbacks y Descargas)

1. **Perfiles móviles en `DirectInnerTubeStreamExtractor.kt`**
   - **Archivo:** `android/core-extractor/src/main/kotlin/dev/jon/hyprtube/extractor/DirectInnerTubeStreamExtractor.kt` y `SharedHttpClient.kt`.
   - **Qué revisar:** YouTube retira periódicamente versiones viejas de clientes (`VISIONOS 1.04`, `ANDROID_VR 1.60.19`, `IOS 20.10.4`). Si el Tier 1 empieza a devolver error de cliente obsoleto o exige *PO Token* en alguno de esos perfiles, actualizar `version`, `userAgent` y `extraFields` a versiones vigentes. Recordar que un `LOGIN_REQUIRED` en un perfil concreto NO equivale a un `HTTP 429` de IP y debe permitir fallback a los demás perfiles y a `NewPipeExtractor`.

2. **Fallback externo (`PipedFallbackExtractor.kt`) y `SponsorBlockClient.kt`**
   - **Archivos:** `PipedFallbackExtractor.kt`, `SponsorBlockClient.kt`.
   - **Qué revisar:** validar compatibilidad del JSON de instancias públicas Piped / Invidious y confirmar que `SponsorBlockClient` siga tolerando timeouts sin afectar ni bloquear la reproducción.

3. **Emparejamiento de streams, codecs, descargas y Worker de Playlists**
   - **Archivos:** `android/core-model/src/main/kotlin/dev/jon/hyprtube/model/MediaModels.kt`, `ChunkedDownloader.kt`, `Mp4Muxer.kt`, `AudioDownloadExecutor.kt`, `MediaDownloadWorker.kt`, `PlaylistImportWorker.kt`, `TrackDedupIndex.kt`, `DownloadCoordinator.kt`.
   - **Qué revisar:**
     - Que `H.264` siga emparejándose con `AAC/M4A` (`.mp4`) y `VP9` con `Opus/WebM` (`.webm`), sin degradar calidades `1440p`/`2160p` a `720p`.
     - Que `PlaylistImportWorker` mantenga un único trabajo en bucle (`hyprtube_playlist_import_runner`) con `DownloadGate.semaphore`, pre-chequeo de espacio libre (`StatFs >= 50 MB`) y `delay` anti-429 entre pistas.
     - Que la deduplicación (`TrackFingerprint` + `TrackDedupIndex` + `track_fingerprints`) detecte correctamente archivos eliminados externamente (`openAssetFileDescriptor`) sin falsos positivos en `remix`/`live`/`slowed`.
     - Que los tests unitarios de modelo, extractor y descarga sigan pasando.

4. **Base de datos Room (`HyprTubeDatabase.kt` v4) y Backup JSON (`schemaVersion = 3`)**
   - **Archivos:** `HyprTubeDatabase.kt`, `Entities.kt`, `Daos.kt`, `LibraryRepository.kt`.
   - **Qué revisar:** antes de agregar columnas o tablas nuevas, crear `MIGRATION_4_5` exacta (recordar que `fallbackToDestructiveMigration(dropAllTables = true)` está activo) y mantener compatibilidad hacia atrás en `BackupPayload` (`onlinePlaylists` opcional con default vacío).

5. **Dependencias clave y mantenimiento trimestral / anual (`android/gradle/libs.versions.toml`)**
   - **Dependencias sensibles para YouTube + Spotify + Descargas:**
     - `newpipeExtractor` (extracción de streams YouTube — revisión semanal/quincenal).
     - `okhttp` (`4.12.0` — cliente HTTP compartido para InnerTube, Spotify embed y `ChunkedDownloader`).
     - `serializationJson` (`1.9.0` — parseo de `__NEXT_DATA__` de Spotify, InnerTube y `BackupPayload`).
     - `work` (`2.11.2` — `MediaDownloadWorker` + `PlaylistImportWorker` con Foreground Service `dataSync` en Android 14–16).
     - `room` (`2.8.5` — DB v4 con WAL + tablas `online_playlists`, `playlist_import_*`, `track_fingerprints`).
     - `media3` (`1.8.0`), `coil`, `agp` y `compileSdk`/`targetSdk` cuando Android o Gradle lo requieran.
   - **No tocar** la UI (Hypr Ambient), Room ni el reproductor salvo que una actualización de librería cambie una API.

---

## 3. Checklist de verificación tras cualquier cambio de mantenimiento

Ejecutar desde `android/` usando JDK 21 (`JAVA_HOME=/home/jon/.local/share/jdk-21`):

1. **Tests unitarios obligatorios (incluye `TrackFingerprint`, `SpotifyPlaylistFetcher` y `YouTubeTrackMatcher`):**
   ```bash
   JAVA_HOME=/home/jon/.local/share/jdk-21 ./gradlew :core-model:test :core-extractor:test :core-download:testDebugUnitTest
   ```
2. **Verificar variante sin descargas (`ENABLE_DOWNLOADS = false` — debe mantener Playlists Online activas):**
   ```bash
   JAVA_HOME=/home/jon/.local/share/jdk-21 ./gradlew :app:compileDebugKotlin -Phyprtube.enableDownloads=false
   ```
3. **Compilar APKs `release` (`arm64-v8a`, `armeabi-v7a`, `universal`):**
   ```bash
   JAVA_HOME=/home/jon/.local/share/jdk-21 ./gradlew :app:assembleRelease
   ```
4. **Prueba rápida en dispositivo:** reproducir un video en modo Video y modo Música, probar búsqueda, importar una URL pública de playlist o álbum de Spotify (modo **Online** y conversión **Online ↔ Offline** con deduplicación) y encolar 2 descargas seguidas para confirmar extracción limpia, carátulas embebidas, cola secuencial y ausencia de errores `403`/`429`.

---

## 4. Changelog de Mantenimiento

> **Regla de registro:** Cada vez que se revise o actualice algo de este documento, agregar una fila arriba con la fecha (`YYYY-MM-DD`), componentes revisados, cambios aplicados y estado actual. Si han pasado **≥ 7 días** desde la última revisión ante un fallo de extracción o **≥ 30 días** sin revisión general, sugerir/aplicar el checklist correspondiente.

| Fecha | Estado | Versión / Componentes | Notas de verificación |
| :--- | :--- | :--- | :--- |
| **2026-12-21** | ✅ Funcionando | `DirectInnerTubeStreamExtractor` (`VISIONOS 1.04` + `visitorData` cacheado), `StreamResolver`, `SharedHttpClient` | Corregido falso positivo `HTTP 429` en importaciones Offline de Spotify y descargas sin caché previa: `ANDROID_VR 1.60.19` empezó a devolver `LOGIN_REQUIRED` en pistas `- Topic` de YouTube Music y el extractor lo propagaba como `RateLimitException(429)` bloqueando el fallback a `NewPipeExtractor` y disparando el circuit breaker. Se promovió `VISIONOS 1.04` con `visitorData` (TTL 30m, reinicio en `forceRefresh`) a perfil primario de Tier 1 y se restringió `RateLimitException` exclusivamente a respuestas HTTP `429` reales. |
| **2026-12-20** | ✅ Funcionando | `Room v4 (MIGRATION_3_4)`, `SpotifyPlaylistFetcher` (Tier 1 `__NEXT_DATA__` + Tier 3 CSV/TXT), `YouTubeTrackMatcher`, `TrackFingerprint`, `PlaylistImportWorker`, `DownloadGate`, `WorkManager 2.11.2`, `OkHttp 4.12.0`, `kotlinx-serialization 1.9.0` | Implementada importación de playlists y álbumes de Spotify/CSV con destino **Online** (`Biblioteca → Playlists` con resolución progresiva de carátulas) y **Offline** (descarga secuencial, deduplicación O(1), `Descargas → Playlists en progreso`, cola viva) + conversión bidireccional **Online ↔ Offline**. Verificado en dispositivo real (`Infinix_X6525`) con playlist pública de Spotify, tests unitarios (`:core-model:test`, `:core-extractor:test`, `:core-download:testDebugUnitTest`) y variante `ENABLE_DOWNLOADS=false`. |
| **2026-12-17** | ✅ Funcionando | `NewPipeExtractor v0.27.1`, `ANDROID_VR 1.60.19`, `IOS 20.10.4`, `Media3 1.8.0`, `Room 2.8.5` | Rediseño Hypr Ambient completo, cola de descargas secuencial (`Semaphore(1)`), manejo de `HTTP 429` / `RateLimitException`, emparejamiento `H.264+AAC` / `VP9+Opus`, `ENABLE_DOWNLOADS` flag, `LICENSE`/`NOTICE`. Tests unitarios (`:core-model:test`, `:core-download:testDebugUnitTest`) y build `release` (`arm64-v8a`, `armeabi-v7a`, `universal`) pasando correctamente. |
