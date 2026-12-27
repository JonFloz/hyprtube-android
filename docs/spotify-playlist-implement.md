# Blueprint de Ejecución: Importación de Playlists (Spotify / CSV) → Online (Streaming) + Offline (Descargas) + Conversión Bidireccional

> **Objetivo:** Especificación técnica exacta y completa para que una IA/desarrollador implemente en **HyprTube Android (`android/`)** la importación de **playlists y álbumes de Spotify** (solo metadatos, sin tocar audio ni DRM) o CSV/TXT con **dos destinos elegibles** al importar:
> 1. **Online (con internet / streaming):** Crea la playlist al instante **sin descargar archivos** ni saturar la red, dentro de una nueva sección **`Playlists` en el apartado de Internet (`Biblioteca → Playlists`**, con acceso rápido desde `Explorar`).
> 2. **Offline (descarga local):** Crea la playlist en **`Offline → Música → Playlists`**, ejecuta deduplicación multicapa en O(1), descarga progresiva en segundo plano (1 sola cola secuencial con progreso/prioridad/control por pista), sección **"Playlists en progreso"** en **`Descargas`**, e **inserción en vivo en la cola de reproducción**.
> 3. **Conversión bidireccional Online ↔ Offline:** Desde cualquier playlist **Online** se puede pulsar **"Pasar a Offline (Descargar)"** para iniciar su descarga progresiva; y desde cualquier playlist **Offline** se puede pulsar **"Pasar a Online (Streaming)"** para moverla/copiarla al apartado de Internet cancelando descargas pendientes si las hubiera (conservando intactos los archivos `.mp3`/`.m4a` ya descargados en el teléfono).
>
> **Auditoría verificada contra el código real del repo (`android/`):**
> - `android/gradle/libs.versions.toml` (`kotlin = 2.2.21`, `agp = 8.13.2`, `room = 2.8.5`, `work = 2.11.2`, `media3 = 1.8.0`, `composeBom = 2025.12.01`, `okhttp = 4.12.0`, `serializationJson = 1.9.0`, `minSdk = 23`, `targetSdk = 36`)
> - `android/app/build.gradle.kts` (`BuildConfig.ENABLE_DOWNLOADS`)
> - `android/app/src/main/AndroidManifest.xml` (`ACTION_SEND text/plain` ya registrado; `SystemForegroundService` con `dataSync`; `allowBackup="false"`)
> - `android/core-model`: `MediaModels.kt` (`VideoItem`, `LocalPlaylist`, `QueueKind`, `BackupPayload` v2), `YouTubeUrlParser.kt`
> - `android/core-storage`: `HyprTubeDatabase.kt` (`version = 3`, WAL, `cache_size = -2000` ≈ 2 MB, `fallbackToDestructiveMigration(dropAllTables = true)`), `Entities.kt`, `Daos.kt`, `LibraryRepository.kt`
> - `android/core-extractor`: `SharedHttpClient.kt`, `InnerTubeClient.kt` (`search`, `getPlaylistItems`, `getRelatedAndChapters`), `StreamResolver.kt`, `RateLimitException.kt`
> - `android/core-download`: `DownloadCoordinator.kt`, `MediaDownloadWorker.kt` (`downloadSemaphore = Semaphore(1)` en línea 874, `withPermit` en línea 92), `MediaStoreSaver.kt`, `ChunkedDownloader.kt`
> - `android/app`:
>   - `AppContainer.kt` (limpieza de `dl_tmp_` >2h, DI manual)
>   - `local/LocalMediaRepository.kt` (cuello de botella en líneas 97–110: `downloadsFlow` dispara `scanNow` completo)
>   - `local/LocalMediaScanner.kt` (`local_audio_${mediaId}`)
>   - `player/PlayerController.kt` (`MAX_QUEUE_SIZE = 500`, `offlineMusicSourceTitle` línea 163, `openLocalPlaylist` línea 609, `playPlaylist` línea 743, `enqueue` línea 777, `playNext` línea 829, `loadAndStartPlayback` línea 1023)
>   - `ui/HyprTubeRoot.kt` (`NAV_EXPLORE=0`, `NAV_OFFLINE=1`, `NAV_LIBRARY=2`, `NAV_DOWNLOADS=3`, `NAV_SETTINGS=4`)
>   - `ui/search/ExploreScreen.kt` (buscador, `SearchMode.PLAYLIST`, recomendados)
>   - `ui/library/LibraryScreen.kt` (actualmente 3 tabs: `Favoritos`, `Historial (25)`, `Relacionados` → se agrega 4º tab `Playlists`)
>   - `ui/offline/OfflineScreen.kt` (`PlaylistCard` línea 1900, `PlaylistDetailPane` línea 2087, toolbar de Playlists línea 512)
>   - `ui/offline/OfflineSheets.kt` (`SaveToPlaylistSheet`, `RenamePlaylistSheet`, `AddTracksToPlaylistSheet`)
>   - `ui/player/PlayerQueueScreen.kt` (`onSaveQueueAsPlaylist`, `onAddToPlaylist`)
>   - `ui/downloads/DownloadsScreen.kt` (filtros `Todo`, `MP4`, `MP3`)
> - `android/docs/ANDROID_COMPLIANCE_AND_RATE_LIMIT_TODO.md` (reglas de `429`, licencias, `BuildConfig.ENABLE_DOWNLOADS` y strings limpios)

---

## 0. Resumen Ejecutivo de Decisiones Clave

1. **Dos modos de importación explícitos: `Online (Streaming)` vs `Offline (Descargar)`.**
   - En `ImportPlaylistSheet`, el usuario elige el destino antes de crear la lista:
     - **`Online` (con internet):** Guarda solo metadatos en `online_playlists` / `online_playlist_items`. **0 descargas y 0 búsquedas en YouTube al importar** (creación instantánea incluso para 500 temas; el matching de audio se resuelve *bajo demanda* al reproducir cada pista y se cachea en DB).
     - **`Offline` (descargar al teléfono):** Flujo completo en `local_playlists` + `playlist_import_jobs` + `playlist_import_tracks` con deduplicación instantánea, descarga progresiva, controles por pista y cola viva.
2. **Dónde vive la nueva sección de Playlists Online ("apartado de internet").**
   - La app tiene 5 destinos en navegación (`HyprTubeRoot.kt`): `Explorar`, `Offline`, `Biblioteca`, `Descargas`, `Ajustes`.
   - **`Biblioteca` (`LibraryScreen.kt`)** es el hogar persistente del contenido de internet del usuario (junto a `Favoritos`, `Historial` y `Relacionados`). Se agrega un **4º tab `"Playlists"`** (ej. `"Playlists (3)"`) para listar, reproducir, importar, gestionar y convertir playlists Online.
   - En **`Explorar` (`ExploreScreen.kt`)**:
     - Pegar una URL de **playlist o álbum** de Spotify en la barra de búsqueda abre `ImportPlaylistSheet` pre-cargado (con modo `Online` preseleccionado).
     - Cuando el filtro está en `SearchMode.PLAYLIST`, mostrar un acceso rápido `"Importar Spotify / CSV"`.
3. **Conversión bidireccional Online ↔ Offline.**
   - **Online → Offline (`Pasar a Offline`):** Crea la playlist local + `playlist_import_jobs` + `playlist_import_tracks` reutilizando los `resolvedVideoId` ya descubiertos en Online (ahorra búsquedas YT), ejecuta deduplicación D1–D6 contra archivos existentes en el teléfono y arranca `PlaylistImportWorker`. Por defecto **mueve** la lista a Offline (toggle opcional `"Mantener también en Online"`).
   - **Offline → Online (`Pasar a Online`):** Si tiene un import job activo/pausado lo cancela y limpia sus filas transitorias; crea la playlist Online conservando el orden, `spotifyTrackId`, `resolvedVideoId` (si se conoce vía `playlist_import_tracks` o `track_fingerprints`), `searchQuery`, título, artista y duración. **Nunca borra archivos físicos `.mp3`/`.m4a` del teléfono** (se avisa claramente en el diálogo). Por defecto **mueve** la lista a Online (toggle opcional `"Mantener también en Offline"`).
4. **Almacenamiento en runtime → Room (SQLite + WAL), NO JSON ni CSV.**
   - Se agregan tablas separadas `online_playlists` y `online_playlist_items` (para no romper `local_playlists`, `LocalMediaScanner` ni backups v2).
   - CSV solo como formato de **entrada** opcional (playlists privadas o >100 canciones).
5. **NO encolar 200–500 `OneTimeWorkRequest` separados en `WorkManager`.**
   - `WorkManager` / `JobScheduler` en Android tiene un límite práctico de ~100 jobs por app.
   - **Solución:** Un **único `PlaylistImportWorker` en bucle** (`ExistingWorkPolicy.KEEP`) que procesa 1 canción por iteración desde SQLite (`ORDER BY priority DESC, position ASC`), compartiendo `DownloadGate.semaphore` (`Semaphore(1)`) con `MediaDownloadWorker`.
   - *Cada canción conserva su propia fila con estado, porcentaje, velocidad, prioridad ("Descargar ahora"), reintento y elección manual de versión.*
6. **Deduplicación multicapa en O(1) antes y después de buscar en YouTube.**
   - Detecta repetidos dentro de la misma playlist, en otras playlists previas, en descargas completadas **y en cualquier carpeta de audio ya escaneada en el teléfono (`MediaStore`)**, preservando calificadores (`remix`, `live`, `acoustic`, `slowed`, `instrumental`, etc.) para evitar falsos positivos.
7. **Vista híbrida en Offline (descargadas + pendientes) pero cola estrictamente offline; cola `MEDIA_QUEUE` para Online.**
   - **Offline:** En `OfflineScreen` se ven todas las pistas (listas + pendientes atenuadas). `PlayerController` solo mete en `"Playlist actual"` (`QueueKind.OFFLINE_MUSIC`) las canciones ya descargadas/vinculadas, y añade en vivo cada pista conforme termina.
   - **Online:** `PlayerController` abre la playlist en `"Cola de reproducción"` (`QueueKind.MEDIA_QUEUE`), resolviendo *lazy* las pistas aún sin `videoId` de 11 caracteres y prefetcheando la siguiente pista.
8. **Sección "Playlists en progreso" separada en `DownloadsScreen`.**
   - No mezclar 200 pistas de playlist dentro de `downloadsDao.observeAll(100)`.
   - Tarjetas colapsables por playlist con progreso global, canción actual, controles grupales y lista expandible de **cada canción individual** (aplanada en el mismo `LazyColumn` para mantener 60 fps).
9. **Circuit breaker anti-HTTP 429.**
   - `delay(2_000L..3_000L)` entre pistas descargadas. Si ocurren **2 errores `429`/anti-bot consecutivos**, la importación **se pausa automáticamente** en lugar de fallar las 98 canciones restantes.
10. **Respeto estricto a `BuildConfig.ENABLE_DOWNLOADS` (gran mejora vs versión anterior).**
    - Si `-Phyprtube.enableDownloads=false` (build *Solo Reproductor*):
      - **La importación en modo `Online` y la sección `Biblioteca → Playlists` SÍ siguen funcionando** (no descargan nada, solo reproducen streaming).
      - Se ocultan/desactivan: la opción **`Offline`** en `ImportPlaylistSheet`, el botón **`Pasar a Offline`**, el botón **`Importar`** en `OfflineScreen`, el `PlaylistImportWorker` y la sección **`Playlists en progreso`** en `DownloadsScreen`.

---

## 1. DB vs JSON vs CSV — Qué Usar y Por Qué (Eficiencia y Rendimiento)

| Mecanismo | Uso en esta función | Ventajas reales | Por qué NO usarlo para lo otro |
|---|---|---|---|
| **Room (SQLite + WAL, caché 2 MB ya configurada)** | Playlists online (`online_playlists`, `online_playlist_items`), estado vivo de descargas de playlist (`playlist_import_jobs`, `playlist_import_tracks`), índice de deduplicación (`track_fingerprints`), playlists offline (`local_playlists`, `local_playlist_items`). | Consultas O(log N) por índice (`fingerprint`, `videoId`, `spotifyTrackId`, `playlistId`), actualizaciones parciales atómicas (1 fila sin reescribir todo), `Flow` reactivo, transacciones `withTransaction` (~15 ms para insertar 500 pistas), supervivencia a cierre/kill de Android. | — |
| **JSON (`kotlinx.serialization`)** | Parseo en memoria de `__NEXT_DATA__` de Spotify / respuesta REST; `BackupPayload` (`schemaVersion = 3` con `onlinePlaylists` opcional con default vacío para compatibilidad con backups v2). | Ligero, ya incluido en `:core-model` y `:core-extractor`, cero dependencias nuevas. | Reescribir un JSON entero en cada tick de progreso para 300 canciones causa I/O excesivo, picos de GC y riesgo de corrupción si Android mata el proceso. |
| **CSV (streaming línea a línea)** | **Solo importación alternativa** de playlists grandes (>100 temas) o privadas (Exportify, TuneMyMusic, Soundiiz, o texto plano `Artista - Título`). | Cero límites de API, cero credenciales, parseo offline instantáneo para 2,000+ pistas. | Sin índices, sin transacciones, sin concurrencia segura. |

### Por qué separar `online_playlists` de `local_playlists`
1. **`local_playlist_items` tiene `PRIMARY KEY (playlistId, videoId)`** y se alimenta de IDs canónicos de `MediaStore` (`local_audio_<mediaId>`). Una playlist Online importada de Spotify tiene pistas que **aún no tienen `videoId` de YouTube** (y no son archivos locales).
2. **`online_playlist_items` tiene `PRIMARY KEY (id)`** propio + `resolvedVideoId` opcional: permite insertar 500 pistas al instante con **0 llamadas a YouTube**, soporta duplicados si el usuario lo desea y cachea cada `resolvedVideoId` a medida que se reproduce.
3. **Cero regresiones** en `OfflineScreen`, `LocalMediaScanner` y backups JSON v2 existentes.

### Optimizaciones de rendimiento obligatorias
1. **Inserción en bloque con `db.withTransaction`:** Al crear una playlist importada (Online u Offline) o convertir Online ↔ Offline, insertar todas las filas dentro de **una sola transacción Room**.
2. **Throttling de progreso en SQLite/UI:** Actualizar `progress`/`speed`/`eta` en `playlist_import_tracks` como máximo cada **`500 ms` o cuando el porcentaje cambie `>= 2%`** (nunca en cada chunk de red).
3. **Aislamiento de recomposición en `HyprTubeRoot.kt`:**
   - NO observar todas las filas de `playlist_import_tracks` ni de `online_playlist_items` en el shell raíz.
   - En `HyprTubeRoot`, observar **solo** `playlist_import_jobs` (pocas filas) y el resumen/lista de `onlinePlaylistsFlow` únicamente al entrar a `Biblioteca` (o un contador ligero `onlinePlaylistCountFlow` si se muestra badge).
   - Observar `observeImportTracks(playlistId)` **únicamente** cuando el usuario expande esa playlist en `DownloadsScreen` o abre su detalle en `OfflineScreen`.
   - Usar `distinctUntilChanged()` y clases `@Immutable` para filas de lista.
4. **Arreglar el cuello de botella actual en `LocalMediaRepository.kt` (líneas 97–110):**
   - Hoy, cada vez que una descarga termina y `downloadsFlow` incrementa `completed`, `LocalMediaRepository` ejecuta `scanNow(triggerSystemRescan = false)` — un escaneo completo de `MediaStore` + prewarm de miniaturas.
   - Si una playlist descarga 100 canciones, eso dispararía **100 escaneos completos**.
   - **Solución:** Al terminar cada canción en `PlaylistImportWorker`, NO tocar `downloadsFlow` ni disparar `scanNow()`. Llamar a `localMediaRepo.registerImportedTrack(videoItem)` que agrega el track incrementalmente en RAM (`audioTracks`), inserta su fila en `track_fingerprints` y solo hace un rescan completo **debounced** (opcional) cuando el job entero finaliza.
5. **Sin `LazyColumn` anidados en `DownloadsScreen`:**
   - Aplanar los items expandidos en el único `LazyColumn` de `DownloadsScreen` con `key` único (`"job_${job.playlistId}"`, `"pl_track_${track.id}"`) y `contentType` (`"pl_job_card"`, `"pl_track_row"`).
6. **Pre-chequeo de espacio libre (`StatFs`) antes de cada pista Offline:**
   - Verificar `>= 50 MB` disponibles antes de iniciar descarga; si no alcanza, **pausar el job** con `"Espacio insuficiente (< 50 MB libres). Libera espacio y reanuda."`.
7. **Reutilizar limpieza de temporales de `AppContainer.init`:**
   - Usar prefijo `dl_tmp_` para el scratch dir de cada pista en `PlaylistImportWorker` (`File(cacheDir, "dl_tmp_pl_${track.id}")`), así `AppContainer` ya limpia carpetas huérfanas >2h automáticamente.

---

## 2. Cómo Extraer una Playlist o un Álbum de Spotify desde una URL (Qué se Necesita)

### Formatos de URL aceptados (`SpotifyPlaylistFetcher.parseSpotifyUrl`)
Spotify usa rutas y URIs distintos para **playlists** y **álbumes**. En lugar de devolver solo un `String?`, el parser debe devolver un objeto tipado:

```kotlin
enum class SpotifyResourceType(val pathSegment: String, val label: String, val sourceKey: String) {
    PLAYLIST("playlist", "Playlist", "spotify_playlist"),
    ALBUM("album", "Álbum", "spotify_album"),
}

data class SpotifyResourceRef(
    val type: SpotifyResourceType,
    val id: String,
) {
    val embedUrl: String
        get() = "https://open.spotify.com/embed/${type.pathSegment}/$id"
}
```

- **Playlists:**
  - `https://open.spotify.com/playlist/{id}`
  - `https://open.spotify.com/intl-es/playlist/{id}?si=...` (cualquier prefijo `/intl-xx/`)
  - `spotify:playlist:{id}`
- **Álbumes:**
  - `https://open.spotify.com/album/{id}`
  - `https://open.spotify.com/intl-es/album/{id}?si=...` (cualquier prefijo `/intl-xx/`)
  - `spotify:album:{id}`
- Validación: `{id}` alfanumérico de 15–30 caracteres (`[A-Za-z0-9]{15,30}`).
- Rechazar `/track/...`, `/artist/...`, `/episode/...`, `/show/...` devolviendo `null` con mensaje claro: *"Pega un enlace de playlist o álbum de Spotify (open.spotify.com/playlist/… o open.spotify.com/album/…)"*.

### Estrategia de extracción en 3 niveles (de menor fricción a mayor cobertura)

| Nivel | Fuente | Qué se necesita | Límite / Realidad | Recomendación |
|---|---|---|---|---|
| **Tier 1 (Default)** | **Embed público:** `GET ref.embedUrl` (`.../embed/playlist/{id}` o `.../embed/album/{id}`) | **Nada.** Cero API keys, cero login, cero WebView. Usa `SharedHttpClient.client` existente. | Solo playlists/álbumes **públicos**. Devuelve ~**100 canciones máx.** en `<script id="__NEXT_DATA__" type="application/json">` (los álbumes casi siempre caben completos). | **Implementar en MVP.** Cubre la mayoría de casos en 1 sola petición HTTP (~50–150 KB). |
| **Tier 2 (Opcional / Configuración avanzada)** | **Spotify Web API oficial (Client Credentials):** `POST https://accounts.spotify.com/api/token` + playlist: `GET /v1/playlists/{id}/tracks?limit=100&offset=0`, álbum: `GET /v1/albums/{id}/tracks?limit=50&offset=0` | El usuario ingresa **su propio** `Client ID` + `Client Secret` de developer.spotify.com en Ajustes (**NO** incrustar secretos en el APK). | Pagina **>100 pistas** en playlists públicas y álbumes recopilatorios grandes (ojo: el endpoint de álbumes tiene `limit=50` máx.). Algunas playlists editoriales (`37i9dQZF1...`) pueden devolver 403/404. | **Fase 2 opcional.** |
| **Tier 3 (Fallback infalible)** | **Importación CSV / texto plano** (via Android SAF `ActivityResultContracts.OpenDocument`) | Archivo `.csv` exportado (Exportify, TuneMyMusic, Soundiiz) o `.txt` con líneas `Artista - Título`. | **Ilimitado** (1,000+ canciones), funciona para **playlists privadas**, editoriales y sin depender de HTML de Spotify. | **Implementar junto al Tier 1.** ~60 líneas Kotlin puro. |

### Detalle exacto de parseo Tier 1 (`__NEXT_DATA__` para Playlist y Álbum)
1. `GET ref.embedUrl` (`https://open.spotify.com/embed/playlist/{id}` o `https://open.spotify.com/embed/album/{id}`) con `User-Agent = SharedHttpClient.DESKTOP_USER_AGENT` y `Accept-Language: es-ES,es;q=0.9,en;q=0.8`.
2. Detectar errores HTTP:
   - `404`: si es playlist → `"Playlist no encontrada o es privada."`; si es álbum → `"Álbum no encontrado o no disponible."`
   - `429`: lanzar `RateLimitException` leyendo `Retry-After`.
   - `>= 500`: `"Spotify no responde en este momento."`
3. Extraer contenido JSON entre `<script id="__NEXT_DATA__" type="application/json">` y `</script>`.
4. Navegar con `kotlinx.serialization.json` (tolerante a campos faltantes):
   - Entidad: `props.pageProps.state.data.entity`
   - `name`: `entity["name"]` (fallback: `entity["title"]`, luego `meta og:title` / `<title>`).
   - `entitySubtitle`: `entity["subtitle"]` (en álbumes suele ser el **artista del álbum**; en playlists suele ser el creador/curador).
   - `coverUrl`: `entity["coverArt"]["sources"][0]["url"]` (fallback: primera imagen válida de `entity["visualIdentity"]["image"]`, opcional).
   - `releaseYear`: opcional desde `entity["releaseDate"]["isoString"]` (primeros 4 chars, útil solo en álbumes).
   - `trackList`: `entity["trackList"]`:
     - `title`: `item["title"]`
     - `artists`: `item["subtitle"]` (normalizar NBSP `\u00A0` y espacios). **Diferencia clave en álbumes:** si `item["subtitle"]` viene vacío/blank y `ref.type == ALBUM`, usar `entitySubtitle` como fallback.
     - `album`: si `ref.type == ALBUM`, rellenar con `name` (el nombre real del álbum) cuando el item no traiga álbum propio.
     - `durationSec`: `(item["duration"]?.longOrNull ?: 0L) / 1000L`
     - `spotifyTrackId`: extraer ID desde `item["uri"]` (`"spotify:track:<id>"` → `<id>`).
     - Filtrar `entityType != "track"` (ej. episodios de podcast en playlists) y contar en `skippedCount`.
   - `source`: guardar `ref.type.sourceKey` (`"spotify_playlist"` o `"spotify_album"`) en `online_playlists.source` y `playlist_import_jobs.source` para mostrar el badge correcto en UI (`"Playlist Spotify"` / `"Álbum Spotify"` / `"CSV"`).
   - **Detección de truncado:** comparar `trackList.size` con `totalCount`/`trackCount` si existe, o marcar `isTruncated = trackList.size >= 100` con aviso para usar CSV (poco frecuente en álbumes, útil para ediciones deluxe/box sets grandes).
5. **Fallback defensivo:** Si Spotify cambia la estructura interna, lanzar `SpotifyParseException` con mensaje claro invitando a usar CSV en lugar de crashear.

### Detalle exacto de parseo Tier 3 (CSV / TXT)
- Cabecera case-insensitive:
  - Título: `Track Name`, `Title`, `Song`, `Nombre de la canción`
  - Artista(s): `Artist Name(s)`, `Artist`, `Artists`, `Artista`
  - Álbum: `Album Name`, `Album` (opcional)
  - Duración: `Duration (ms)` (`/1000`), `Duration (s)`, o `mm:ss` (`YouTubeUrlParser.parseDurationText`)
  - Spotify ID: `Track URI` (`spotify:track:<id>`) o `Track ID` (opcional)
- Manejar comillas RFC 4180, `\r\n`, BOM UTF-8 `\uFEFF`.
- Sin cabeceras CSV: modo texto plano `Artista - Título` o título libre por línea.

### Puntos de entrada de enlaces Spotify
1. **`ACTION_SEND` (`AndroidManifest.xml` línea 48 ya registrado):** En `HyprTubeRoot.kt`, dentro de `handleDirectUrlOrSearch` (antes de `YouTubeUrlParser`), detectar `SpotifyPlaylistFetcher.parseSpotifyUrl(text)` (acepta tanto `/playlist/` como `/album/` y URIs `spotify:playlist:` / `spotify:album:`) → abrir `ImportPlaylistSheet` pre-cargado y disparar vista previa.
2. **Barra de búsqueda de `Explorar` (`ExploreScreen.kt`):** Al pegar y enviar una URL de playlist o álbum de Spotify, el mismo `handleDirectUrlOrSearch` abre `ImportPlaylistSheet` con destino **`Online`** preseleccionado (el usuario puede cambiarlo a `Offline` si `BuildConfig.ENABLE_DOWNLOADS == true`).
3. **Botón `"Importar"` en `Biblioteca → Playlists`** (preselecciona `Online`) y **botón `"Importar"` en `Offline → Música → Playlists`** (preselecciona `Offline`, oculto si `BuildConfig.ENABLE_DOWNLOADS == false`).

---

## 3. Sistema Rápido y Eficiente de Deduplicación (Evitar Repetidos)

Aplica:
- En **importación Offline** (desde Spotify/CSV),
- En **conversión Online → Offline**, y
- Como opción **"Omitir duplicados internos"** (toggle ON por defecto) en ambos modos (`Online` y `Offline`).

### Escenarios que DEBE cubrir
| # | Escenario | Acción esperada | Peticiones de red |
|---|---|---|---|
| **D1** | La misma canción aparece **2 veces dentro de la misma playlist** importada | Guardar 1 sola vez (toggle ON por defecto). | **0** |
| **D2** | La canción ya se descargó antes en **otra playlist importada** (Offline) | Reutilizar archivo existente (`LINKED_EXISTING`), agregar a `local_playlist_items`. | **0** |
| **D3** | La canción ya existe **en cualquier carpeta del teléfono** (`MediaStore` / descargas individuales) | Reutilizar archivo existente (`LINKED_EXISTING`), agregar a `local_playlist_items`. | **0** |
| **D4** | Dos pistas distintas resuelven al **mismo `videoId` de YouTube** (Offline) | Antes de descargar el stream, consultar `track_fingerprints` por `videoId`. Si existe y el archivo es legible, reutilizarlo. | Solo la búsqueda YT |
| **D5** | El archivo estaba registrado en DB, pero **el usuario lo borró manualmente** | Verificar legibilidad con `contentResolver.openAssetFileDescriptor(uri, "r")`. Si falla, limpiar fila obsoleta de `track_fingerprints` y descargar normalmente. | Solo si fue borrado |
| **D6** | **Falsos positivos peligrosos** (`"Song"` vs `"Song (Live)"` / `"(Remix)"` / `"(Slowed)"` / `"(Acoustic)"` / `"(Cover)"` / `"Pt. 2"`) | **NO** deben colisionar. El normalizador conserva `editionTags` y exige tolerancia de duración `<= 8s` cuando ambos lados la tienen. | Descarga correcta |

### Algoritmo de huella (`TrackFingerprint.kt` en `:core-model`)
Puro Kotlin (0 dependencias Android, fácil de testear con JUnit):
1. **Normalización (`normalizeText`):** lowercase + NFD sin diacríticos (`\p{M}`) + extraer artista principal (antes de `&`, `/`, `,`, `;`, `feat.`, `ft.`, `featuring`, `with`, `x`).
2. **Remover solo ruido cosmético:** `official video`, `official audio`, `official music video`, `lyric video`, `lyrics`, `video oficial`, `audio oficial`, `visualizer`, `hq`, `hd`, `4k`, `mv`, `audio`, `remastered \d{4}`, `remaster(ed)?`, `explicit`, `clean`, `radio edit`.
3. **Conservar calificadores obligatorios (`editionTags`):** `live`, `en vivo`, `remix`, `acoustic`, `acustico`, `unplugged`, `instrumental`, `karaoke`, `cover`, `slowed`, `reverb`, `sped up`, `nightcore`, `8d`, `demo`, `extended`, `vip`, `edit` (excepto `radio edit`), `pt\.?\s*\d+`, `part\s*\d+`, `vol\.?\s*\d+`. Ordenar y unir con `+`.
4. **Clave:** `"$primaryArtistNorm|$titleNorm|$editionTagsKey"`. Si `artist` es genérico (`"Artista desconocido"`, `"Desconocido"`, `"<unknown>"`), parsear `title.split(" - ", limit = 2)`.
5. **Tolerancia de duración:** Si ambos `durationSec > 0`, exigir `abs(a - b) <= 8`.
6. **Rendimiento:** `HashMap` en memoria desde `SELECT * FROM track_fingerprints` (~150 KB / < 5 ms para 3,000 canciones). Indexar pistas de `localMediaRepo.state.value.audioTracks` (desde `cachedRawAudio`, **0 queries extra a `MediaStore`**) solo cuando falten.

### Nota sobre `videoId` canónico en `local_playlist_items`
- `MediaStore` usa `videoId = "local_audio_${entry.mediaId}"` (`LocalMediaScanner.kt`).
- Al descargar desde YouTube en Offline: guardar `"local_audio_$mediaId"` en `local_playlist_items.videoId` (para no duplicarse si el usuario agrega la misma canción desde `Offline → Canciones`), y guardar el **ID de 11 chars de YouTube** en `track_fingerprints.videoId` y `playlist_import_tracks.resolvedVideoId` (para reusarlo en dedup D4 y al convertir **Offline → Online**).

---

## 4. Esquema de Base de Datos — Migración Exacta `Room v3 → v4`

### Archivos a modificar en `:core-storage`
1. `android/core-storage/src/main/kotlin/dev/jon/hyprtube/storage/HyprTubeDatabase.kt`:
   - `version = 3` → **`version = 4`**
   - Registrar **5 nuevas entidades**:
     - `OnlinePlaylistEntity` (`online_playlists`)
     - `OnlinePlaylistItemEntity` (`online_playlist_items`)
     - `PlaylistImportJobEntity` (`playlist_import_jobs`)
     - `PlaylistImportTrackEntity` (`playlist_import_tracks`)
     - `TrackFingerprintEntity` (`track_fingerprints`)
   - Añadir DAOs: `onlinePlaylistDao()`, `playlistImportDao()`, `trackFingerprintDao()`.
   - Registrar `MIGRATION_3_4` en `.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)`.
   - **CRÍTICO:** `fallbackToDestructiveMigration(dropAllTables = true)` está activo; el DDL debe coincidir columna por columna, tipo y `DEFAULT` con cada `@Entity`.

### DDL Exacto (`MIGRATION_3_4`)
```sql
-- 1. Playlists Online (reproducción con internet, sin descarga obligatoria)
CREATE TABLE IF NOT EXISTS `online_playlists` (
    `id` TEXT NOT NULL,
    `name` TEXT NOT NULL,
    `source` TEXT NOT NULL,
    `sourceId` TEXT NOT NULL,
    `coverUrl` TEXT NOT NULL,
    `isTruncated` INTEGER NOT NULL,
    `createdAtMs` INTEGER NOT NULL,
    `updatedAtMs` INTEGER NOT NULL,
    PRIMARY KEY(`id`)
);
CREATE INDEX IF NOT EXISTS `index_online_playlists_updatedAtMs`
    ON `online_playlists` (`updatedAtMs`);

CREATE TABLE IF NOT EXISTS `online_playlist_items` (
    `id` TEXT NOT NULL,
    `playlistId` TEXT NOT NULL,
    `position` INTEGER NOT NULL,
    `spotifyTrackId` TEXT NOT NULL,
    `title` TEXT NOT NULL,
    `artists` TEXT NOT NULL,
    `album` TEXT NOT NULL,
    `durationSec` INTEGER NOT NULL,
    `fingerprint` TEXT NOT NULL,
    `searchQuery` TEXT NOT NULL,
    `resolvedVideoId` TEXT NOT NULL,
    `resolvedUrl` TEXT NOT NULL,
    `thumbnailUrl` TEXT NOT NULL,
    `matchFailed` INTEGER NOT NULL,
    `matchError` TEXT NOT NULL,
    `addedAtMs` INTEGER NOT NULL,
    PRIMARY KEY(`id`)
);
CREATE INDEX IF NOT EXISTS `index_online_playlist_items_playlistId_position`
    ON `online_playlist_items` (`playlistId`, `position`);
CREATE INDEX IF NOT EXISTS `index_online_playlist_items_resolvedVideoId`
    ON `online_playlist_items` (`resolvedVideoId`);
CREATE INDEX IF NOT EXISTS `index_online_playlist_items_fingerprint`
    ON `online_playlist_items` (`fingerprint`);

-- 2. Jobs y pistas de importación/descarga Offline (progresiva)
CREATE TABLE IF NOT EXISTS `playlist_import_jobs` (
    `playlistId` TEXT NOT NULL,
    `name` TEXT NOT NULL,
    `source` TEXT NOT NULL,
    `sourceId` TEXT NOT NULL,
    `mode` TEXT NOT NULL,
    `quality` TEXT NOT NULL,
    `status` TEXT NOT NULL,
    `totalCount` INTEGER NOT NULL,
    `completedCount` INTEGER NOT NULL,
    `linkedExistingCount` INTEGER NOT NULL,
    `failedCount` INTEGER NOT NULL,
    `cancelledCount` INTEGER NOT NULL,
    `isTruncated` INTEGER NOT NULL,
    `pauseReason` TEXT NOT NULL,
    `consecutiveRateLimits` INTEGER NOT NULL,
    `createdAtMs` INTEGER NOT NULL,
    `updatedAtMs` INTEGER NOT NULL,
    PRIMARY KEY(`playlistId`)
);
CREATE INDEX IF NOT EXISTS `index_playlist_import_jobs_status_updatedAtMs`
    ON `playlist_import_jobs` (`status`, `updatedAtMs`);

CREATE TABLE IF NOT EXISTS `playlist_import_tracks` (
    `id` TEXT NOT NULL,
    `playlistId` TEXT NOT NULL,
    `position` INTEGER NOT NULL,
    `spotifyTrackId` TEXT NOT NULL,
    `title` TEXT NOT NULL,
    `artists` TEXT NOT NULL,
    `album` TEXT NOT NULL,
    `durationSec` INTEGER NOT NULL,
    `fingerprint` TEXT NOT NULL,
    `searchQuery` TEXT NOT NULL,
    `status` TEXT NOT NULL,
    `progress` REAL NOT NULL,
    `speed` TEXT NOT NULL,
    `eta` TEXT NOT NULL,
    `priority` INTEGER NOT NULL,
    `attemptCount` INTEGER NOT NULL,
    `resolvedVideoId` TEXT NOT NULL,
    `resolvedUrl` TEXT NOT NULL,
    `thumbnailUrl` TEXT NOT NULL,
    `localItemVideoId` TEXT NOT NULL,
    `localUri` TEXT NOT NULL,
    `localPath` TEXT NOT NULL,
    `errorMessage` TEXT NOT NULL,
    `updatedAtMs` INTEGER NOT NULL,
    PRIMARY KEY(`id`)
);
CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_playlistId_position`
    ON `playlist_import_tracks` (`playlistId`, `position`);
CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_status_priority_position`
    ON `playlist_import_tracks` (`status`, `priority`, `position`);
CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_resolvedVideoId`
    ON `playlist_import_tracks` (`resolvedVideoId`);
CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_fingerprint`
    ON `playlist_import_tracks` (`fingerprint`);

-- 3. Índice de huellas de audio local para deduplicación O(1)
CREATE TABLE IF NOT EXISTS `track_fingerprints` (
    `id` TEXT NOT NULL,
    `fingerprint` TEXT NOT NULL,
    `artistNorm` TEXT NOT NULL,
    `titleNorm` TEXT NOT NULL,
    `editionKey` TEXT NOT NULL,
    `videoId` TEXT NOT NULL,
    `spotifyTrackId` TEXT NOT NULL,
    `mediaStoreId` INTEGER NOT NULL,
    `localItemVideoId` TEXT NOT NULL,
    `contentUri` TEXT NOT NULL,
    `localPath` TEXT NOT NULL,
    `durationSec` INTEGER NOT NULL,
    `title` TEXT NOT NULL,
    `artist` TEXT NOT NULL,
    `album` TEXT NOT NULL,
    `updatedAtMs` INTEGER NOT NULL,
    PRIMARY KEY(`id`)
);
CREATE INDEX IF NOT EXISTS `index_track_fingerprints_fingerprint`
    ON `track_fingerprints` (`fingerprint`);
CREATE INDEX IF NOT EXISTS `index_track_fingerprints_videoId`
    ON `track_fingerprints` (`videoId`);
CREATE INDEX IF NOT EXISTS `index_track_fingerprints_spotifyTrackId`
    ON `track_fingerprints` (`spotifyTrackId`);
CREATE INDEX IF NOT EXISTS `index_track_fingerprints_mediaStoreId`
    ON `track_fingerprints` (`mediaStoreId`);
```

> **Compatibilidad:** NO se modifican `downloads`, `local_playlists` ni `local_playlist_items`. En `BackupPayload` (`MediaModels.kt`), subir `schemaVersion = 3` y añadir `val onlinePlaylists: List<OnlinePlaylist> = emptyList()` (los JSON v2 existentes se importan sin errores gracias al default). Las tareas transitorias `playlist_import_*` NO se exportan en el JSON de backup.

### Nuevos modelos y enums (`:core-model`)
```kotlin
@Serializable
enum class PlaylistDestination(val key: String, val label: String) {
    ONLINE("online", "Online (con internet)"),
    OFFLINE("offline", "Offline (descargar)");
}

@Serializable
enum class ImportJobStatus(val key: String) {
    QUEUED("queued"),
    RUNNING("running"),
    PAUSED("paused"),
    COMPLETED("completed"),
    COMPLETED_WITH_ERRORS("completed_with_errors"),
    CANCELLED("cancelled");

    val isActive: Boolean get() = this == QUEUED || this == RUNNING
}

@Serializable
enum class ImportTrackStatus(val key: String) {
    PENDING("pending"),
    MATCHING("matching"),
    DOWNLOADING("downloading"),
    PROCESSING("processing"),
    COMPLETED("completed"),
    LINKED_EXISTING("linked_existing"),
    FAILED("failed"),
    CANCELLED("cancelled");

    val isReadyOffline: Boolean get() = this == COMPLETED || this == LINKED_EXISTING
    val isInProgress: Boolean get() = this == MATCHING || this == DOWNLOADING || this == PROCESSING
    val isTerminal: Boolean get() = this == COMPLETED || this == LINKED_EXISTING || this == FAILED || this == CANCELLED
}
```
Además en `VideoItem` (`MediaModels.kt`), añadir dos campos opcionales con default para soportar matching *lazy* en la cola Online sin romper serialización:
```kotlin
val matchQuery: String = "",
val onlineTrackId: String = "",
```
*(Un `VideoItem` de playlist Online aún no resuelto conserva `videoId = "sp_${track.id}"`, `matchQuery = track.searchQuery` y `onlineTrackId = track.id`. En `PlayerController`, `isPlayable` puede mantenerse estricto para todo lo demás o admitir `matchQuery.isNotBlank()` cuando `!isPlaylist`.)*

### Queries críticas en `OnlinePlaylistDao` y `PlaylistImportDao` (`Daos.kt`)
- `OnlinePlaylistDao`:
  - `observePlaylists(): Flow<List<OnlinePlaylistEntity>>` (`ORDER BY updatedAtMs DESC`)
  - `observeAllItems(): Flow<List<OnlinePlaylistItemEntity>>` (`ORDER BY playlistId ASC, position ASC`) — o `observeItemsForPlaylist(playlistId)` para no cargar todas las filas si el usuario tiene muchas playlists grandes.
  - `updateResolvedMatch(trackId, resolvedVideoId, resolvedUrl, thumbnailUrl)` — cachea el resultado de `YouTubeTrackMatcher` al reproducir.
  - `markMatchFailed(trackId, error)` / `clearMatchError(trackId)`
  - `reorderItems(playlistId, orderedTrackIds, updatedAtMs)` — `@Transaction`
  - `deletePlaylist(playlistId)` — `@Transaction` (borra items + playlist)
- `PlaylistImportDao`:
  - `observeJobs(): Flow<List<PlaylistImportJobEntity>>` — activos primero, luego `updatedAtMs DESC`.
  - `observeActiveJobsCount(): Flow<Int>` — para badge de `Descargas`.
  - `observeTracksForPlaylist(playlistId): Flow<List<PlaylistImportTrackEntity>>` — `ORDER BY position ASC`.
  - `getTracksForPlaylist(playlistId): List<PlaylistImportTrackEntity>` — útil al convertir **Offline → Online**.
  - `getNextPendingTrack(): PlaylistImportTrackEntity?`:
    ```sql
    SELECT t.* FROM playlist_import_tracks t
    INNER JOIN playlist_import_jobs j ON j.playlistId = t.playlistId
    WHERE t.status = 'pending' AND j.status IN ('queued', 'running')
    ORDER BY t.priority DESC, j.createdAtMs ASC, t.position ASC
    LIMIT 1
    ```
  - `recalculateJobCounters(playlistId)` — `@Transaction` usando `GROUP BY status`.
  - `prioritizeTrack(trackId, nowMs)` — sube `priority = :nowMs` y reabre `failed`/`cancelled` a `pending`.
  - `resetStuckInProgressTracks()` — al arrancar el worker, devuelve filas en `matching`/`downloading`/`processing` a `pending`.

---

## 5. Flujo Offline: Descarga Progresiva (`PlaylistImportWorker` + `DownloadGate`)

### 5.1 Semáforo compartido (`core-download/.../DownloadGate.kt`)
```kotlin
package dev.jon.hyprtube.download

import kotlinx.coroutines.sync.Semaphore

/**
 * Shared process-wide concurrency gate (permits = 1) ensuring standalone downloads
 * (MediaDownloadWorker) and playlist import tracks (PlaylistImportWorker) NEVER
 * hammer googlevideo.com / InnerTube simultaneously from the same IP.
 */
object DownloadGate {
    val semaphore = Semaphore(permits = 1)
}
```
- En `MediaDownloadWorker.kt` (línea 874), reemplazar `private val downloadSemaphore = Semaphore(permits = 1)` local por `DownloadGate.semaphore`.

### 5.2 Refactor mínimo para reutilizar lógica de `MediaDownloadWorker`
- Extraer en `AudioDownloadExecutor.kt` (`:core-download`) la lógica ya probada de `MediaDownloadWorker`:
  - `executeMp3Download(...)` (MediaCodec + `libmp3lame` + ID3v2.3 UTF-16 + carátula cuadrada 600×600 JPEG)
  - `executeDirectM4aDownload(...)`
  - `parseCleanMetadata(...)` (manteniendo `uniqueAlbum` por pista para que `MediaStore` no mezcle carátulas; en álbumes `source == "spotify_album"` igual se evita que `MediaStore` pise carátulas si el usuario tiene archivos distintos con el mismo título de álbum)
  - `fetchSquareCoverJpeg(...)`
  - `isNonRetryableError(...)` / `formatFriendlyError(...)`

### 5.3 Lógica exacta de `PlaylistImportWorker.kt`
**Nombre único en WorkManager:** `"hyprtube_playlist_import_runner"` con `ExistingWorkPolicy.KEEP`.

```text
doWork():
  1. Si no hay jobs activos (QUEUED/RUNNING), return Result.success().
  2. repo.resetStuckInProgressTracks()  // recuperación tras kill del SO
  3. Promover a ForegroundService (dataSync) con 1 sola notificación de progreso persistente
     (canal `hyprtube_downloads_progress`, ID fijo p. ej. 1_900; fallback notify() si Android 12–16 bloquea FGS).
  4. Loop while (!isStopped):
       a. track = repo.getNextPendingTrack() ?: break
       b. Verificar job sigue en RUNNING/QUEUED (no PAUSED/CANCELLED/borrado).
       c. Verificar `wifiOnlyDownloads`: si true y red medida → pausar job ("Esperando Wi-Fi")
          y re-encolar con NetworkType.UNMETERED → break.
       d. Verificar espacio libre (`StatFs`) >= 50 MB; si no, pausar job con pauseReason → break.
       e. DownloadGate.semaphore.withPermit {
            // Re-verificar que track/job no fue cancelado o pausado mientras esperaba el permit
            1. Deduplicación rápida pre-red (D2/D3):
               hit = dedupIndex.findExisting(track.spotifyTrackId, track.fingerprint, track.durationSec)
               if (hit != null && isUriReadable(hit.contentUri)):
                  linkExistingTrack(track, hit)  // local_playlist_items + live queue + LINKED_EXISTING
                  recalculateJobCounters(track.playlistId)
                  continue  // 0 peticiones HTTP y sin delay
            2. Si `track.resolvedUrl` está vacío (NOTA: al convertir Online->Offline ya puede venir resuelto!):
               - Si `track.resolvedVideoId.length == 11`:
                   resolvedUrl = "https://www.youtube.com/watch?v=${track.resolvedVideoId}"
               - Si no:
                   - status = MATCHING ("Buscando audio…")
                   - match = YouTubeTrackMatcher.findBestMatch(innerTube, track.searchQuery, track.durationSec)
                   - Si match == null → FAILED ("No se encontró coincidencia"), continuar siguiente pista.
                   - Guardar `resolvedVideoId`, `resolvedUrl`, `thumbnailUrl`.
            3. Deduplicación post-match por `resolvedVideoId` (D4):
               hitByVid = dedupIndex.findByVideoId(resolvedVideoId)
               if (hitByVid != null && isUriReadable(hitByVid.contentUri)):
                  linkExistingTrack(track, hitByVid)
                  recalculateJobCounters(track.playlistId)
                  continue
            4. Descarga real (reutilizando `AudioDownloadExecutor`, hasta 3 reintentos salvo no-reintentables):
               - status = DOWNLOADING (throttled >= 500ms o >= 2% delta)
               - status = PROCESSING (MP3 LAME / ID3v2.3)
               - MediaStoreSaver.saveToPublicMedia(...)
               - Limpiar `cacheDir/dl_tmp_pl_${track.id}`
            5. Commit atómico tras éxito:
               - `canonicalVideoId` = "local_audio_<mediaId>" si aplica, sino "dl_pl_<track.id>"
               - `upsertLocalPlaylistItemAtPosition(playlistId, offlineItem, track.position)` (respeta orden original!)
               - Insertar en `track_fingerprints` (incluyendo `videoId` YT de 11 chars!)
               - Marcar `playlist_import_tracks` -> COMPLETED
               - Notificar `PlaylistImportBridge.onTrackReady(playlistId, offlineItem)`
                 -> `localMediaRepo.registerImportedTrack(offlineItem)` (sin full rescan!)
                 -> `playerController.appendToOfflinePlaylistQueueIfActive(playlistId, offlineItem)`
               - `recalculateJobCounters(track.playlistId)`
               - Reset `consecutiveRateLimits = 0`
            6. Manejo de error:
               - `RateLimitException` / HTTP 429 / ReCaptcha:
                 - Incrementar `consecutiveRateLimits`.
                 - Si `>= 2` → **Circuit Breaker**: pausar job ("Pausada por límite temporal (HTTP 429). Espera unos minutos y reanuda.") y salir.
                 - Si `== 1`: marcar track FAILED (o mantener PENDING para reintento posterior).
               - `ENOSPC` / `SecurityException`: pausar job con motivo claro y salir.
               - 403/404/410/timeout: marcar track FAILED con mensaje amigable y **seguir con la siguiente pista**.
            7. Cooldown anti-429: `delay(2_000L..2_500L)` antes de soltar el semáforo.
          }
  5. Si algún job terminó, enviar notificación resumen única.
  6. Si quedan tracks PENDING sin pausa/cancelación, continuar loop (o `Result.retry()` ante error transitorio).
```

### 5.4 Orden de canciones en `local_playlist_items`
- Guardar `position = track.position` (índice original) usando `LibraryRepository.upsertLocalPlaylistItemAtPosition(...)` para que las canciones `LINKED_EXISTING` (rápidas) y las descargadas (más lentas) siempre mantengan su orden exacto.

---

## 6. Flujo Online (Streaming) + Cola de Reproducción (`PlayerController.kt`)

### 6.1 Cómo funciona una Playlist Online (0 riesgo HTTP 429 al importar)
- Al importar desde Spotify/CSV con destino **`Online`**, NO se busca nada en YouTube en lote ni se inicia `PlaylistImportWorker`.
- Todas las pistas quedan guardadas en `online_playlist_items` con `title`, `artists`, `album`, `durationSec`, `fingerprint`, `searchQuery`, `spotifyTrackId` y `resolvedVideoId = ""` (a menos que ya se conozca al venir de **Offline → Online**).
- **Resolución *lazy* bajo demanda:** Cuando el usuario reproduce una pista sin `resolvedVideoId`:
  1. `PlayerController.loadAndStartPlayback(item)` detecta `!item.isLocal && item.videoId.length != 11 && item.matchQuery.isNotBlank()`.
  2. Ejecuta `YouTubeTrackMatcher.findBestMatch(innerTube, item.matchQuery, item.effectiveDurationSec)`.
  3. Si encuentra coincidencia:
     - Actualiza `online_playlist_items` vía `libraryRepo.updateOnlineTrackMatch(item.onlineTrackId, match.videoId, match.url, match.thumbnailUrl)` (así la próxima reproducción —o una futura conversión a Offline— es instantánea con **0 búsquedas**!).
     - Reemplaza el slot actual en `mediaQueue` con el `VideoItem` enriquecido (11-char `videoId`) y continúa el flujo normal hacia `streamResolver.resolve(match.videoId)`.
     - Recién **ahora** (con el `videoId` real de 11 chars) llama `libraryRepo.recordHistory(...)` — nunca guardar IDs sintéticos `"sp_..."` en `history` o `favorites`.
  4. Si NO encuentra coincidencia:
     - Marca `matchFailed = true` en `online_playlist_items` con error claro y muestra aviso en `PlayerController` (el usuario puede pulsar `"Elegir versión manualmente"` desde la playlist Online).
- **Prefetch de la siguiente pista:** Mientras suena la pista `i`, en background se resuelve `mediaQueue[i + 1]` si tiene `matchQuery` y no tiene `videoId` de 11 chars (1 sola petición, con cuidado de respetar `RateLimitException`), para que avanzar de canción sea inmediato.

### 6.2 Cambios exactos en `PlayerController.kt` y `LibraryRepository.kt`
1. **Para Offline (cola viva):**
   - Añadir `private var offlineMusicSourcePlaylistId: String = ""` en `PlayerController`.
   - Persistir en `app_state` con clave `"queue_playlist_id_${QueueKind.OFFLINE_MUSIC.key}"`.
   - En `openLocalPlaylist(...)` (línea 609), agregar parámetro opcional `playlistId: String = ""`.
   - Sigue filtrando estrictamente `val playable = items.filter { it.isPlayable && it.isOfflineAudio }`.
   - Si 0 pistas listas offline al pulsar `"Reproducir"`, mostrar aviso breve sin interrumpir lo que suena.
   - Añadir `appendToOfflinePlaylistQueueIfActive(playlistId: String, item: VideoItem)`:
     - Solo inyecta si `offlineMusicCustomMode && offlineMusicSourcePlaylistId == playlistId`, `offlineMusicQueue.size < MAX_QUEUE_SIZE` (500) y el `videoId` no está ya presente.
   - Desacoplamiento (`:core-download` no depende de `:app`): usar `PlaylistImportBridge.onTrackReady` (mismo patrón que `PlaybackBridge`) cableado en `AppContainer.kt` → `localMediaRepo.registerImportedTrack(item)` + `playerController.appendToOfflinePlaylistQueueIfActive(plId, item)`.
2. **Para Online (playlist en streaming):**
   - Añadir `openOnlinePlaylist(playlistId: String, playlistName: String, items: List<OnlinePlaylistTrack>, startIndex: Int = 0, shuffle: Boolean = false)`:
     - Convierte cada `OnlinePlaylistTrack` a `VideoItem` (usando `resolvedVideoId` si tiene 11 chars, o `videoId = "sp_${t.id}"` + `matchQuery = t.searchQuery` + `onlineTrackId = t.id`).
     - Respeta `MAX_QUEUE_SIZE = 500` con `sliceAroundStart(...)`.
     - Carga en **`QueueKind.MEDIA_QUEUE`** (`"Cola de reproducción"`) — **nunca** mezcla con `"Playlist actual"` (Offline).
   - Añadir hook opcional `onOnlineTrackMatched: ((trackId: String, videoId: String, url: String, thumb: String) -> Unit)?` (o inyectar `libraryRepo.updateOnlineTrackMatch(...)` directamente desde `PlayerController`, que ya tiene `libraryRepo`!) y `libraryRepo.markOnlineTrackMatchFailed(...)`.
   - En `loadAndStartPlayback(item)` (línea 1023), agregar la rama de resolución *lazy* antes de `streamResolver.resolve(item.videoId)`.
   - Evitar que `favorites` o `history` guarden un `videoId` sintético `"sp_..."`: si se pulsa favorito antes de resolver, resolver primero o esperar a tener el `videoId` de 11 chars.

---

## 7. Conversión Bidireccional Online ↔ Offline

Ambas operaciones son transaccionales, rápidas y nunca pierden los archivos físicos del usuario.

### 7.1 Online → Offline (`convertOnlineToOffline`)
**Trigger:** Botón/menú **`"Pasar a Offline (Descargar)"`** en `OnlinePlaylistCard` o `OnlinePlaylistDetailPane` (`Biblioteca → Playlists`).
**Guard:** Solo visible/activo si `BuildConfig.ENABLE_DOWNLOADS == true`.

1. Mostrar panel de confirmación compacto (`ConvertToOfflineSheet` reutilizando `HyprAdaptiveOptionPanel`):
   - Selector de formato: `MP3 192k` (recomendado), `MP3 320k`, `MP3 128k`, `M4A (Directo)`.
   - Resumen instantáneo calculado con `TrackFingerprint` en memoria:
     - `"45 canciones · 7 ya están en tu teléfono · 38 por descargar (~140 MB est.)"`
   - Toggle **`"Mantener también copia en Online"`** (default **OFF** = mover limpiamente a Offline; ON = conservar también en `Biblioteca → Playlists`).
2. Al confirmar (en `db.withTransaction`):
   - Crear `LocalPlaylistEntity` con el mismo nombre (y conservar `source`/`sourceId`).
   - Para cada `OnlinePlaylistItemEntity` en orden `position ASC`:
     - Si `TrackDedupIndex` encuentra un archivo local legible (D2/D3) → insertar en `local_playlist_items` (en su `position`) + `PlaylistImportTrackEntity(status = LINKED_EXISTING, progress = 100f)`.
     - Si NO existe → crear `PlaylistImportTrackEntity(status = PENDING)` **copiando `resolvedVideoId`, `resolvedUrl`, `thumbnailUrl`** si ya existían (evita volver a buscar en YouTube).
   - Crear `PlaylistImportJobEntity` (`status = QUEUED`, contadores iniciales exactos).
   - Si `keepOnlineCopy == false`, eliminar la playlist de `online_playlists` / `online_playlist_items`.
3. Arrancar `PlaylistImportWorker` (`ensureImportRunnerScheduled()`).
4. Mostrar Snackbar/Toast (`"Descargando 'Gym' (38 por bajar, 7 ya en tu teléfono)"`) con botón `"Ver en Descargas"` / navegar al detalle Offline.

### 7.2 Offline → Online (`convertOfflineToOnline`)
**Trigger:** Botón/menú **`"Pasar a Online (Streaming)"`** en `PlaylistCard` o `PlaylistDetailPane` (`Offline → Música → Playlists`).
**Nota:** Visible **siempre**, incluso cuando `BuildConfig.ENABLE_DOWNLOADS == false`!

1. Mostrar diálogo/panel de confirmación claro:
   - Explicación explícita: *"La playlist se reproducirá con internet desde Biblioteca → Playlists. **Los archivos de audio ya descargados en tu teléfono NO se borrarán.**"*
   - Si existe un `playlist_import_jobs` activo o pausado para esa playlist, advertir: *"Se cancelarán las X descargas pendientes."*
   - Toggle **`"Mantener también copia en Offline"`** (default **OFF** = mover a Online; ON = conservar copia local).
2. Al confirmar:
   - Si `keepOfflineCopy == false`: cancelar el job de importación activo (si existe) vía `downloadCoordinator.cancelAndDeletePlaylistImport(playlistId)`.
   - Construir la lista de `OnlinePlaylistItemEntity` manteniendo el orden exacto:
     - **Fuente primaria (si existe `playlist_import_tracks` para esa playlist):** usar sus filas (`position ASC`) — así se preservan **también** las canciones que aún estaban `PENDING` o `FAILED` al momento de convertir! Se copian `spotifyTrackId`, `title`, `artists`, `album`, `durationSec`, `fingerprint`, `searchQuery`, `resolvedVideoId`, `resolvedUrl`, `thumbnailUrl`.
     - **Fuente alternativa (playlist creada manualmente en Offline):** usar los `local_playlist_items` (`position ASC`), consultar `track_fingerprints` por `localItemVideoId` / `fingerprint` para rescatar `resolvedVideoId` si existe, y construir `searchQuery = "$channel $title".trim()` (omitir artistas genéricos como `"Artista desconocido"`).
   - En `db.withTransaction`:
     - Insertar `OnlinePlaylistEntity` + todas las `OnlinePlaylistItemEntity`.
     - Si `keepOfflineCopy == false`, eliminar `local_playlists` / `local_playlist_items` y el `playlist_import_jobs`/`playlist_import_tracks` (los archivos físicos en `Music/HyprTube` **quedan intactos**).
3. Mostrar Snackbar/Toast (`"Playlist 'Gym' movida a Biblioteca → Playlists"`) con opción `"Abrir"`.

> **Integración con `PlayerQueueScreen.kt` (cola Online):** Actualmente pulsar `"Guardar como playlist"` / `"Añadir a playlist"` en `PlayerQueueScreen` abre `SaveToPlaylistSheet`, que solo guarda en `local_playlists` (Offline). Como mejora coherente en `HyprTubeRoot.kt`, al abrir `SaveToPlaylistSheet` con pistas **no locales** (online), ofrecer guardarlas en **`OnlinePlaylists`** (en `Biblioteca → Playlists`) para no mezclar URLs de streaming dentro de `Offline`.

---

## 8. Qué Mostrar en la UI

### 8.1 `ImportPlaylistSheet` (nuevo en `ImportPlaylistSheets.kt`)
Usa `HyprAdaptiveOptionPanel` (consistente con `OfflineSheets.kt`).
- **Campo de URL** (`HyprInlineTextField`) con botón **"Pegar"** del portapapeles.
- **Botón secundario `"Importar archivo CSV / TXT"`** (SAF `OpenDocument`: `text/csv`, `text/comma-separated-values`, `text/plain`).
- **Selector de destino (pill segmentado):**
  - **`Online (con internet)`** — disponible **siempre**.
  - **`Offline (descargar)`** — visible solo si `BuildConfig.ENABLE_DOWNLOADS == true`.
- **Opciones dinámicas según destino:**
  - Si `Offline`: selector de formato (`MP3 192k`, `MP3 320k`, `MP3 128k`, `M4A (Directo)`).
  - Para ambos: toggle **`"Omitir canciones duplicadas en la lista"`** (ON por defecto).
- **Paso 1 (`"Analizar lista"`) → vista previa:**
  - Badge detectado automáticamente: **`Playlist Spotify`** / **`Álbum Spotify`** / **`CSV / TXT`**.
  - Nombre editable de la playlist (prefill desde el nombre de la playlist/álbum o nombre del archivo CSV; para álbumes puede pre-formatearse opcionalmente como `"Artista - Álbum"` o `"Álbum"`).
  - Resumen:
    - En **`Online`**: `"45 canciones listas para reproducir con internet (sin descargas)"` + aviso de truncado si `isTruncated` (sugiriendo CSV).
    - En **`Offline`**: `"45 canciones · 7 ya están en tu teléfono · 38 por descargar (~140 MB est.)"` + botón opcional para ver cuáles se reutilizarán + aviso de truncado si `isTruncated`.
- **Paso 2 (acción principal):**
  - En `Online`: **`"Crear playlist online"`** → inserta en `online_playlists` al instante y navega a `Biblioteca → Playlists`.
  - En `Offline`: **`"Crear y descargar"`** → transacción Room + vincula `LINKED_EXISTING` + inicia `PlaylistImportWorker` + navega al detalle Offline (o Snackbar `"Ver en Descargas"`).

### 8.2 Nueva sección Online en `LibraryScreen.kt` (`Biblioteca → Playlists`)
- Actualizar tabs de `LibraryScreen.kt` (actualmente 3 → **4**; subir `selectedTab.coerceIn(0, 3)`):
  - `0: Favoritos`
  - `1: Historial (${cappedHistory.size})`
  - `2: Relacionados`
  - **`3: Playlists (${onlinePlaylists.size})`** *(nueva sección para playlists con internet)*
- En la sub-pestaña **`Playlists`**:
  - Barra superior compacta con chip **`"Importar Spotify / CSV"`** (y opcional `"Nueva playlist"` vacía).
  - Lista de `OnlinePlaylistCard` (mosaic/coverUrl, nombre, badge de origen `Playlist Spotify` / `Álbum Spotify` / `CSV` / `Manual`, cantidad de pistas + duración total, botón play rápido, menú `⋮`):
    - `Reproducir todo`
    - `Aleatorio`
    - **`Pasar a Offline (Descargar)`** *(si `BuildConfig.ENABLE_DOWNLOADS`)*
    - `Renombrar`
    - `Eliminar playlist`
  - Al tocar una tarjeta → abre **`OnlinePlaylistDetailPane`** (con botón volver, o split 2-paneles en tablet/horizontal si aplica):
    - Chips: `Reproducir`, `Aleatorio`, **`Pasar a Offline`** *(si `ENABLE_DOWNLOADS`)*, `Reordenar`, `Renombrar`, `Eliminar`.
    - Cada fila muestra título, artista, duración y estado sutil:
      - Si `resolvedVideoId` ya existe: normal.
      - Si aún no se resolvió: icono discreto de nube/búsqueda (al tocarla, se resuelve y reproduce al instante).
      - Si `matchFailed == true`: etiqueta corta en rojo + opción en menú `"Elegir versión manualmente"` (`ManualMatchPickerSheet`).

### 8.3 `ExploreScreen.kt` (apartado de Internet)
- Pegar una URL de playlist de Spotify en la barra de búsqueda dispara `ImportPlaylistSheet` con destino **`Online`** preseleccionado.
- En estado idle con `searchMode == SearchMode.PLAYLIST`, mostrar un banner/chip compacto **`"Importar playlist (Spotify / CSV)"`** junto al header de `"Playlists recomendadas"`.

### 8.4 `OfflineScreen.kt` + `PendingTrackSheet`
1. **Botón `"Importar"`** en `Offline → Música → Playlists` (junto a `"Nueva playlist"`, línea 512 de `OfflineScreen.kt`), protegido por `if (BuildConfig.ENABLE_DOWNLOADS)`.
2. **Acción `"Pasar a Online"`** en el menú `⋮` de `PlaylistCard` (línea 1900) y en los chips de `PlaylistDetailPane` (línea 2087).
3. **Banner superior compacto en `PlaylistDetailPane`** (si existe `job` activo/pausado/con errores):
   - `"Descargando: 12 / 45 · 5 ya en tu teléfono"` + `HyprProgressBar`, `pauseReason`, acciones `Pausar`/`Reanudar`, `Reintentar fallidas`, `Ver en Descargas`.
4. **Lista combinada (descargadas + pendientes)** manteniendo el orden original de Spotify:
   - Listas (`COMPLETED`/`LINKED_EXISTING`/manuales): apariencia normal, reproducibles.
   - Pendientes/en progreso/fallidas: `alpha = 0.6f`, subtítulo de estado, icono de estado; al tocar → **`PendingTrackSheet`**:
     - `"Descargar ahora (siguiente en cola)"` → `prioritizeTrack(track.id)`.
     - `"Elegir versión manualmente"` → `ManualMatchPickerSheet` (top 6 resultados de `InnerTubeClient`).
     - `"Escuchar ahora en streaming"` → resuelve y reproduce en `MEDIA_QUEUE` (nota: *no se añade a la cola offline*).
     - `"Quitar de la playlist"`.
5. **Al renombrar o borrar una playlist Offline en `HyprTubeRoot.kt`:**
   - Renombrar: sincronizar también `playlist_import_jobs.name`.
   - Borrar: llamar `downloadCoordinator.cancelAndDeletePlaylistImport(playlistId)`. Informar que **los archivos de audio ya descargados NO se borran del teléfono**.

### 8.5 `DownloadsScreen.kt` — Nueva sección "Playlists en progreso"
- Chips: `Todo`, **`Playlists`**, `MP4`, `MP3` (`Limpiar` cuando haya terminadas).
- **Sección 1 (arriba): `"Playlists en progreso"`** (visible si `importJobs.isNotEmpty() && BuildConfig.ENABLE_DOWNLOADS`):
  - **Tarjeta colapsable `PlaylistImportJobCard`:** origen (`Playlist Spotify` / `Álbum Spotify` / `CSV`), `MP3 192k`, `HyprProgressBar`, contadores (`descargadas · reutilizadas · pendientes · errores`), línea en vivo (`"Descargando: Artista - Canción · 48% · 1.2 MB/s"` o `pauseReason`), controles **Pausar/Reanudar**, **Reintentar fallidas**, **Cancelar**, **Expandir/Contraer**, menú (`Abrir playlist en Offline`, `Pasar a Online`, `Ocultar de Descargas` si ya terminó).
  - **Lista individual aplanada en el mismo `LazyColumn`** (con filtro rápido `Todas`/`Pendientes`/`Listas`/`Errores` si >50 pistas):
    - `COMPLETED`: `"Descargada"` (tap → reproducir offline).
    - `LINKED_EXISTING`: `"Ya estaba en tu teléfono"` (tap → reproducir offline).
    - `MATCHING`: spinner + `"Buscando audio…"`.
    - `DOWNLOADING`/`PROCESSING`: `HyprProgressBar` fina + `"48% · 1.2 MB/s"` / `"Convirtiendo a MP3…"`.
    - `PENDING`: `"En cola"` + botón `"Priorizar"`.
    - `FAILED`: error corto en rojo + `"Reintentar"` / `"Elegir versión"`.
    - `CANCELLED`: `"Cancelada"` + `"Reintentar"`.
- **Sección 2 (abajo): `"Descargas individuales"`** — tareas actuales de `downloads` sin cambios funcionales.
- **Cumplimiento legal/strings:** Usar textos genéricos (`"Buscando audio…"`, `"Reproducir con internet"`) alineado con `ANDROID_COMPLIANCE_AND_RATE_LIMIT_TODO.md`.

---

## 9. Matriz Completa de Casos Borde

| Caso borde | Comportamiento exacto |
|---|---|
| URL de playlist privada o álbum inexistente | Error claro en `ImportPlaylistSheet` según tipo; **no** se crea ninguna playlist ni job. |
| URL inválida o de un track/artista/podcast (`/track/...`, `/artist/...`, `/episode/...`) | `parseSpotifyUrl` devuelve `null`; mensaje `"Pega un enlace de playlist o álbum de Spotify (open.spotify.com/playlist/… o open.spotify.com/album/…)"`. |
| Álbum de Spotify donde los items de `trackList` no repiten el artista | Fallback automático a `entity["subtitle"]` (artista del álbum) y `album = entity["name"]`. |
| Playlist/álbum >100 canciones (embed público trunca) | `isTruncated = true`, aviso visible en preview, Online y Offline, con sugerencia de CSV. |
| Episodios de podcast mezclados | Filtrados (`entityType != "track"`) y reportados (`"Se omitieron X episodios"`). |
| Importación en modo `Online` sin descargas | 0 archivos escritos, 0 búsquedas YT al importar; matching *lazy* al reproducir. |
| Pista Online aún sin `resolvedVideoId` se intenta reproducir sin internet | Error amigable `"Sin conexión para reproducir esta pista online"` + opción `"Pasar a Offline"` (si `ENABLE_DOWNLOADS`). |
| Usuario da Like / añade a Historial una pista Online aún no resuelta | Esperar a resolver el `videoId` de 11 chars antes de insertar en `history`/`favorites` (nunca guardar IDs `"sp_..."`). |
| Conversión **Online → Offline** con pistas ya reproducidas antes | Reutiliza sus `resolvedVideoId` guardados (ahorra búsquedas YT) y deduplica contra el teléfono (D2/D3). |
| Conversión **Offline → Online** mientras la descarga está en progreso | Cancela `PlaylistImportWorker` para ese job, conserva **también** pistas aún `PENDING`/`FAILED`, y deja intactos los `.mp3`/`.m4a` ya guardados. |
| Conversión **Offline → Online** de una playlist creada manualmente (sin Spotify) | Construye `searchQuery` desde artista + título y rescata `resolvedVideoId` de `track_fingerprints` si existe. |
| Canciones repetidas dentro de la misma playlist | Deduplicadas antes de crear tareas (toggle configurable ON por defecto). |
| Canción ya existe en otra playlist / `Music/` / otra carpeta | `LINKED_EXISTING` instantáneo: **0 red, 0 re-descarga**. |
| Mismo `videoId` YT para dos entradas distintas de Spotify (Offline) | Detectado tras `YouTubeTrackMatcher`, antes de bajar stream → reutiliza archivo existente. |
| Usuario borró manualmente un archivo registrado en `track_fingerprints` | `openAssetFileDescriptor` falla → limpia fila obsoleta → descarga normalmente. |
| Remix / Live / Acoustic / Slowed / Instrumental / Pt. 2 | `editionKey` distinto en `TrackFingerprint` → **NO** colisiona con la versión original. |
| Error `HTTP 429` / anti-bot / ReCaptcha | `isNonRetryableError()` corta reintentos rápidos; **2 seguidos** en Offline pausan el job (circuit breaker). En Online muestra aviso claro sin bucle. |
| Sin espacio en disco (`StatFs < 50 MB` o `ENOSPC`) | Pausa el job Offline con `"Espacio insuficiente"`; ya descargadas quedan intactas. |
| `"Solo Wi-Fi"` activo y se pierde Wi-Fi | Worker pausa con `"Esperando Wi-Fi"` y re-encola con `NetworkType.UNMETERED`. |
| App cerrada o kill del SO a mitad de descarga | `resetStuckInProgressTracks()` devuelve filas colgadas a `PENDING` y retoma donde quedó. |
| Reproducir playlist Offline parcialmente descargada | Solo pistas listas entran a `"Playlist actual"`; las nuevas se agregan en vivo al final sin cortar reproducción. |
| Descarga manual MP4/MP3 + playlist corren a la vez | `DownloadGate.semaphore` (`Semaphore(1)`) serializa estrictamente ambas. |
| `BuildConfig.ENABLE_DOWNLOADS == false` | **Online playlists + importación Online + `Offline → Online` siguen activos.** Se ocultan opción `Offline`, `Pasar a Offline`, worker y `DownloadsScreen`. |
| URL de playlist o álbum de Spotify compartida por `ACTION_SEND` o pegada en `Explorar` | `HyprTubeRoot` detecta `SpotifyPlaylistFetcher.parseSpotifyUrl` y abre `ImportPlaylistSheet` prellenado. |
| Playlist de >500 canciones | `sliceAroundStart` y `appendToOfflinePlaylistQueueIfActive` respetan `MAX_QUEUE_SIZE = 500`. |
| Migración desde APK v4 (`HyprTubeDatabase` v3 → v4) | `MIGRATION_3_4` solo hace `CREATE TABLE` + `CREATE INDEX`; datos previos intactos. |
| Exportar/importar backup JSON (`BackupPayload` v2/v3) | `onlinePlaylists` se agrega con default vacío (`schemaVersion = 3`); backups v2 siguen importando limpio. |

---

## 10. Mapa Exacto de Archivos a Crear / Modificar (Orden de Ejecución)

### Nuevos archivos
1. `android/core-model/src/main/kotlin/dev/jon/hyprtube/model/TrackFingerprint.kt` — normalizador, `editionTags`, `buildFingerprint`, comparador con tolerancia de duración.
2. `android/core-model/src/test/kotlin/dev/jon/hyprtube/model/TrackFingerprintTest.kt` — tests de acentos, `feat.`, ruido cosmético vs `remix`/`live`/`slowed`/`pt. 2`, artista desconocido `"Artista - Título"`.
3. `android/core-extractor/src/main/kotlin/dev/jon/hyprtube/extractor/SpotifyPlaylistFetcher.kt` — `SpotifyResourceType`/`SpotifyResourceRef`, `parseSpotifyUrl` (playlist + álbum + `/intl-xx/` + `spotify:`), Tier 1 (`embed/playlist` y `embed/album` `__NEXT_DATA__`), Tier 3 (CSV/TXT RFC 4180), interfaz lista para Tier 2 opcional.
4. `android/core-extractor/src/main/kotlin/dev/jon/hyprtube/extractor/YouTubeTrackMatcher.kt` — matching por `SearchMode.MUSIC` (fallback `ALL`), scoring por duración/título/artista, penalización de `karaoke`/`cover`/`live`/`slowed` no pedidos.
5. `android/core-extractor/src/test/kotlin/dev/jon/hyprtube/extractor/SpotifyPlaylistFetcherTest.kt` — fixtures `__NEXT_DATA__` de **playlist y álbum** (incluyendo fallback de `entity.subtitle` en álbumes y `album = entity.name`), URLs `/intl-es/album/` y `spotify:album:`, rechazo de `/track/` y `/artist/`, truncado >100, podcasts filtrados, CSV con comas y BOM.
6. `android/core-extractor/src/test/kotlin/dev/jon/hyprtube/extractor/YouTubeTrackMatcherTest.kt` — scoring de estudio vs live/karaoke/duración incorrecta.
7. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/DownloadGate.kt` — `Semaphore(1)` compartido.
8. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/AudioDownloadExecutor.kt` — lógica compartida extraída de `MediaDownloadWorker`.
9. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/PlaylistImportBridge.kt` — callback ligero (`onTrackReady`) estilo `PlaybackBridge`.
10. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/TrackDedupIndex.kt` — caché en memoria + consultas batch Room + verificación lazy de `contentUri` legible.
11. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/PlaylistImportWorker.kt` — worker único en bucle (dedup, matching, descarga, `StatFs`, circuit breaker 429, live queue callback, notificación única).
12. `android/app/src/main/java/dev/jon/hyprtube/ui/offline/ImportPlaylistSheets.kt` — `ImportPlaylistSheet` (selector **Online / Offline** + preview), `ConvertPlaylistSheet` (Online ↔ Offline), `PendingTrackSheet`, `ManualMatchPickerSheet`.
13. `android/app/src/main/java/dev/jon/hyprtube/ui/library/OnlinePlaylistsSection.kt` — `OnlinePlaylistCard`, `OnlinePlaylistDetailPane` (reutilizable dentro de `LibraryScreen.kt` sin inflar ese archivo).

### Archivos existentes a modificar
1. `android/core-model/src/main/kotlin/dev/jon/hyprtube/model/MediaModels.kt` — `PlaylistDestination`, `SpotifyResourceType`, `SpotifyResourceRef`, `ExternalPlaylistTrack`, `ExternalPlaylist`, `OnlinePlaylist`, `OnlinePlaylistTrack`, `ImportJobStatus`, `ImportTrackStatus`, `PlaylistImportJob`, `PlaylistImportTrack`, `TrackFingerprintRecord`, campos opcionales `matchQuery`/`onlineTrackId` en `VideoItem`, `onlinePlaylists` en `BackupPayload` (`schemaVersion = 3`).
2. `android/core-storage/src/main/kotlin/dev/jon/hyprtube/storage/entity/Entities.kt` — `OnlinePlaylistEntity`, `OnlinePlaylistItemEntity`, `PlaylistImportJobEntity`, `PlaylistImportTrackEntity`, `TrackFingerprintEntity` + mappers.
3. `android/core-storage/src/main/kotlin/dev/jon/hyprtube/storage/dao/Daos.kt` — `OnlinePlaylistDao`, `PlaylistImportDao`, `TrackFingerprintDao`.
4. `android/core-storage/src/main/kotlin/dev/jon/hyprtube/storage/HyprTubeDatabase.kt` — `version = 4`, 5 entidades nuevas, 3 DAOs nuevos, `MIGRATION_3_4`.
5. `android/core-storage/src/main/kotlin/dev/jon/hyprtube/storage/LibraryRepository.kt` — CRUD de `online_playlists`/`online_playlist_items`, métodos de job/tracks/fingerprints, `createPlaylistImportTransaction(...)`, `upsertLocalPlaylistItemAtPosition(...)`, `convertOnlineToOfflineTransaction(...)`, `convertOfflineToOnlineTransaction(...)`, sync de `renameLocalPlaylist` con `playlist_import_jobs.name`, backup v3 compatible con v2.
6. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/MediaDownloadWorker.kt` — usar `DownloadGate.semaphore` y delegar a `AudioDownloadExecutor`.
7. `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/DownloadCoordinator.kt` — `previewPlaylistImport(...)`, `startOfflinePlaylistImport(...)`, `convertOnlineToOffline(...)`, `pausePlaylistImport`, `resumePlaylistImport`, `cancelAndDeletePlaylistImport`, `retryFailedForPlaylist`, `prioritizeImportTrack`, `retryImportTrack`, `setManualMatchForTrack`, `removeImportTrack`, `ensureImportRunnerScheduled()`.
8. `android/app/src/main/java/dev/jon/hyprtube/AppContainer.kt` — exponer `spotifyFetcher`, conectar `PlaylistImportBridge.onTrackReady` → `localMediaRepo.registerImportedTrack` + `playerController.appendToOfflinePlaylistQueueIfActive`.
9. `android/app/src/main/java/dev/jon/hyprtube/local/LocalMediaRepository.kt` — añadir `registerImportedTrack(item: VideoItem)` incremental (evita 100 full-rescans en lotes) y sincronizar `cachedRawAudio` → `track_fingerprints`.
10. `android/app/src/main/java/dev/jon/hyprtube/player/PlayerController.kt` —
    - Offline: `offlineMusicSourcePlaylistId`, persistencia en `app_state`, parámetro `playlistId` en `openLocalPlaylist`, `appendToOfflinePlaylistQueueIfActive`.
    - Online: `openOnlinePlaylist(...)` en `QueueKind.MEDIA_QUEUE`, resolución *lazy* vía `YouTubeTrackMatcher` en `loadAndStartPlayback` (+ persistencia de `resolvedVideoId`), prefetch de la siguiente pista, y guard para no registrar IDs sintéticos `"sp_..."` en `history`.
11. `android/app/src/main/java/dev/jon/hyprtube/ui/library/LibraryScreen.kt` — agregar **4º tab `"Playlists (${onlinePlaylists.size})"`** (`selectedTab.coerceIn(0, 3)`) renderizando `OnlinePlaylistsSection` + botón `"Importar Spotify / CSV"`.
12. `android/app/src/main/java/dev/jon/hyprtube/ui/search/ExploreScreen.kt` — acceso rápido `"Importar playlist (Spotify / CSV)"` cuando `searchMode == SearchMode.PLAYLIST`.
13. `android/app/src/main/java/dev/jon/hyprtube/ui/offline/OfflineScreen.kt` — botón `"Importar"` (guard `ENABLE_DOWNLOADS`), acción `"Pasar a Online"` en `PlaylistCard` y `PlaylistDetailPane`, banner de progreso, renderizado híbrido (listas + pendientes atenuadas) y click en pendiente → `PendingTrackSheet`.
14. `android/app/src/main/java/dev/jon/hyprtube/ui/downloads/DownloadsScreen.kt` — sección `"Playlists en progreso"` con tarjetas expandibles y filas individuales aplanadas en el `LazyColumn`, chip `"Playlists"`.
15. `android/app/src/main/java/dev/jon/hyprtube/ui/HyprTubeRoot.kt` — cablear `onlinePlaylists`, `importJobs`, callbacks de `DownloadCoordinator` y conversiones Online ↔ Offline, `ImportPlaylistSheet`, `PendingTrackSheet`, `ACTION_SEND` y búsqueda de `Explorar` para URLs Spotify, opción de guardar cola online en `OnlinePlaylists`, rename/delete sync y guards `BuildConfig.ENABLE_DOWNLOADS`.

---

## 11. Checklist de Verificación Final (Antes de Dar por Terminada la Implementación)

- [ ] `./gradlew :core-model:test :core-extractor:test :core-download:test` pasa al 100% (`TrackFingerprintTest`, `SpotifyPlaylistFetcherTest`, `YouTubeTrackMatcherTest`).
- [ ] `./gradlew :app:assembleDebug` compila limpio.
- [ ] `./gradlew :app:assembleDebug -Phyprtube.enableDownloads=false` compila limpio, **mantiene importación y reproducción de playlists Online**, y oculta opciones Offline/Descargas.
- [ ] Migración Room `3 → 4` probada sobre una instalación previa: historial, favoritos, descargas y playlists locales existentes intactos.
- [ ] **Importar Spotify → Online** crea la playlist al instante en **`Biblioteca → Playlists`** con **0 descargas y 0 búsquedas YT en lote**; al pulsar reproducir resuelve la pista *lazy* y guarda `resolvedVideoId`.
- [ ] **Importar tanto `/playlist/{id}` como `/album/{id}`** (y URIs `spotify:playlist:` / `spotify:album:` o `/intl-xx/`) funciona correctamente; los álbumes rellenan el artista desde `entity.subtitle` si la pista no lo incluye y guardan `source = "spotify_album"`.
- [ ] Pegar URL de playlist o álbum de Spotify en la barra de búsqueda de **`Explorar`** o compartir vía `ACTION_SEND` abre `ImportPlaylistSheet` pre-cargado; `/track/` o `/artist/` muestran error claro sin crashear.
- [ ] **Conversión Online → Offline** reutiliza `resolvedVideoId` ya conocidos, marca repetidos locales como `LINKED_EXISTING` (0 red) y arranca `PlaylistImportWorker`.
- [ ] **Conversión Offline → Online** cancela cualquier descarga pendiente, conserva también pistas aún pendientes/fallidas, las muestra en **`Biblioteca → Playlists`**, y **no borra** los archivos `.mp3`/`.m4a` ya descargados en `Music/HyprTube`.
- [ ] Conversión **Offline → Online** sobre una playlist creada manualmente en Offline también funciona (matching *lazy* al reproducir).
- [ ] Importar URL pública de Spotify en modo **Offline** (3–5 temas) muestra preview con conteo exacto de duplicados locales y descarga progresivamente.
- [ ] Importar una **segunda** playlist Offline con 2 canciones repetidas de la primera las marca como **`LINKED_EXISTING` al instante (0 red, 0 archivos duplicados)**.
- [ ] Una variante `(Remix)` o `(Live)` NO se confunde con la versión original.
- [ ] Al reproducir una playlist Offline parcialmente descargada, **solo las descargadas** entran a `"Playlist actual"`, y cada descarga nueva aparece al final en vivo sin cortar la reproducción.
- [ ] Tocar una canción no descargada en Offline abre `PendingTrackSheet` (`"Descargar ahora"` prioriza esa pista).
- [ ] En **Descargas → Playlists en progreso** se puede expandir la playlist, ver cada canción individual con su estado, pausar/reanudar, reintentar fallidas y cancelar.
- [ ] Un solo `PlaylistImportWorker` corre en `WorkManager` incluso con un CSV de 300+ canciones.
- [ ] Descarga manual MP4/MP3 + playlist se serializan vía `DownloadGate.semaphore` (nunca 2 simultáneas).
- [ ] Simular 2 errores `429` seguidos en Offline pausa automáticamente el job (circuit breaker).
- [ ] Backups JSON v2 previos se importan sin error en `schemaVersion = 3` (y los nuevos exportan `onlinePlaylists`).
