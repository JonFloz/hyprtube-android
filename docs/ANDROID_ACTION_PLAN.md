# HyprTube Android (`ObsidianTube`) — Plan de Acción y Arquitectura Nativa

Plan técnico para construir la versión **Android nativa en Kotlin** de **HyprTube (`yt-mini-launcher`)**, manteniendo **100% paridad funcional** con el cliente de escritorio, una **UI/UX minimalista estilo Obsidian**, consumo ultra-bajo de recursos y despliegue/pruebas directas por ADB en tu dispositivo.

> **Estado:** Solo documento de arquitectura y plan de acción. No se modifica el proyecto Python/GTK4 de escritorio (`src/hyprtube/`). La app móvil vivirá en su propio directorio (`android/`) dentro del repositorio.

---

## 1. Dispositivo Objetivo y Entorno Real (Verificado por ADB)

### Dispositivo de pruebas conectado
- **Modelo:** Infinix SMART 8 (`Infinix_X6525`)
- **Sistema:** Android 13 (API `33`)
- **Arquitectura / SoC:** `arm64-v8a` — Unisoc T606 (`ums9230`, Mali-G57 GPU)
- **Pantalla:** `720 × 1612` px (`320 dpi`, relación `20:9`)
- **Memoria RAM:** `3771 MB` (~3.7 GB útiles; presión alta de LMK en segundo plano)
- **Almacenamiento libre:** `57 GB`

### Entorno de compilación local (Arch Linux)
- **ADB:** Ya disponible en `/opt/android-sdk/platform-tools/adb` (`android-sdk-platform-tools`).
- **JDK detectado:** Actualmente solo está `java-27-openjdk`. Android Gradle Plugin (AGP 8.x) requiere **JDK 17 o JDK 21**.
- **Android SDK:** `/opt/android-sdk` solo contiene `platform-tools`. Faltan `cmdline-tools`, `platforms;android-35`, `build-tools;35.0.0` y (solo si se compila `libmp3lame`) `ndk` mínimo.
- **No se requiere Android Studio:** Todo se compila e instala desde terminal con **Gradle Wrapper (`./gradlew`) + ADB**.

---

## 2. Cómo se Resuelve el Cuello de Botella de `yt-dlp`

En escritorio (`hyprtube`), `yt-dlp` depende de **Python + `deno` (runtime JS para retos EJS) + `ffmpeg`**. Portar esa cadena a Android genera APKs de 80–120 MB, picos de 180–250 MB de RAM y latencias de 2–5 s por video.

### Solución Nativa en 3 Pilares (Cero Python, Cero `deno`, Cero `ffmpeg` gigante)

#### Pilar 1 — Descubrimiento (Búsqueda, Relacionados, Playlists, YT Music)
- **InnerTube HTTP API nativo en Kotlin (`OkHttp 4` + `kotlinx.serialization`)**:
  - Porta 1:1 la lógica ya probada en `src/hyprtube/services/innertube.py` (`youtubei/v1/search`, `next`, `browse`, filtros `WEB` y `WEB_REMIX` para YouTube Music, videos y playlists).
  - **Sin API Keys**, respuestas en ~150–300 ms y caché TTL acotada en SQLite (Room).

#### Pilar 2 — Resolución de Streams y Reproducción DASH (`StreamResolver` multi-capa)
Se reemplaza `yt-dlp` por un módulo aislado `:core-extractor` con una **cadena de extracción en memoria (JVM/Kotlin)** y tolerancia a fallos ante cambios de YouTube:

1. **Capa 1 (Primaria — Ultra rápida, ~200–500 ms):**
   - **Clientes InnerTube móviles directos** (`ANDROID_VR` / `IOS` / `TVHTML5_SIMPLY_EMBEDDED_PLAYER`) que entregan URLs DASH/HLS directas en la mayoría de videos sin requerir ejecución JS pesada.
2. **Capa 2 (Descifrado de firmas / `n`-param — `NewPipeExtractor`):**
   - Cuando YouTube exige descifrar firmas o parámetro `n` (evitando HTTP `403` y throttling de 50 KB/s), entra **`NewPipeExtractor`** (librería JVM/Kotlin mantenida activamente con motor JS embebido ligero Rhino/QuickJS solo bajo demanda).
3. **Capa 3 (Fallback resiliente opcional):**
   - Reintento automático ante `HTTP 403` rotando streams alternativos (equivalente a `StreamBundle.select_fallback_streams`).
   - Soporte opcional en Ajustes para una instancia **Piped / Invidious** configurable por el usuario como respaldo de emergencia si YouTube rompe extractores temporalmente.
4. **Caché + Prefetch:**
   - Caché de `StreamBundle` con TTL de 15 min y **prefetch automático del siguiente elemento en cola** cuando el video actual supera el 75% o al cargar la cola.
5. **Reproducción Dual-Stream DASH nativa sin `ffmpeg`:**
   - **`AndroidX Media3 (ExoPlayer)`** combina video y audio separados en tiempo real mediante `MergingMediaSource(videoSource, audioSource)` usando decodificación por hardware **`MediaCodec`** (priorizando `H.264/avc1` y `VP9` sobre `AV1` para no saturar la CPU del Unisoc T606).

#### Pilar 3 — Descargas MP4 y MP3 Reales sin `yt-dlp` ni `ffmpeg-kit`
- **Descarga de datos (`OkHttp` por rangos/chunks):**
  - Descarga directa con `Range` requests (evita limitación de velocidad de YouTube), soporte de progreso real (`%`, velocidad en MB/s, ETA) y **cancelación inmediata** borrando archivos temporales `.part`.
  - Ejecutado en **`WorkManager` + `ForegroundService`** (no muere al apagar la pantalla ni al cambiar de app).
- **MP4 Multicalidad (`2160p`, `1440p`, `1080p`, `720p`, `480p`, `360p`):**
  - Descarga stream de video + stream de audio por separado y realiza **muxing sin recodificar** usando **`Android MediaMuxer` / `Media3 Transformer`** nativo del sistema operativo.
  - Resultado: unión en 1–3 segundos, **0% pérdida de calidad**, < 15 MB de RAM y **0 bytes extra en el APK**.
  - Guardado limpio en `Movies/HyprTube` usando `MediaStore` (compatible con Android 13 sin permisos invasivos).
- **MP3 (`V0 VBR`, `320k`, `192k`, `128k`) + Metadatos ID3 + Carátula embebida:**
  - Descarga únicamente la pista de audio de mayor calidad (`m4a`/`opus`, ~3–8 MB).
  - Pipeline en streaming por bloques (< 10 MB RAM): **`MediaCodec` (decodifica AAC/Opus a PCM por hardware) → `libmp3lame` (JNI mínimo compilado solo para `arm64-v8a`, ~250 KB)** → escritura de tags ID3v2 (`título`, `artista`, `álbum`, `año` + carátula `APIC`) en Kotlin puro.
  - **Bonus de eficiencia:** También se ofrece opción `M4A / Opus (Directo)` sin recodificación (instantáneo y cero CPU), manteniendo **MP3 real** como opción principal igual que en desktop.
  - Guardado limpio en `Music/HyprTube` vía `MediaStore`.

> **Comparativa de impacto:**
> - `yt-dlp` + Python + `ffmpeg-kit`: ~85–120 MB APK | ~200 MB RAM pico | 2–5 s arranque de video.
> - **Esta arquitectura nativa:** **~10–15 MB APK (`arm64-v8a`)** | **~65–115 MB RAM** | **0.3–0.8 s arranque de video**.

---

## 3. Stack Tecnológico Definitivo

| Capa | Tecnología | Justificación |
| :--- | :--- | :--- |
| **Lenguaje** | **Kotlin 2.0+** + **Coroutines / Flow** | Concurrencia estructurada, cero bloqueos en hilo UI (Main). |
| **UI** | **Jetpack Compose + Material 3** (tema custom Obsidian) | UI declarativa fluida a 60 fps, recomposiciones mínimas, animaciones nativas. |
| **Reproductor** | **AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `Transformer`)** | DASH dual-stream, `MediaCodec` HW, segundo plano real, pantalla de bloqueo, controles Bluetooth y PiP. |
| **Red / InnerTube** | **OkHttp 4** + **kotlinx.serialization** | Pool de conexiones HTTP/2 reutilizable (como `PooledHttpClient`), JSON rápido sin reflexión pesada. |
| **Extracción Streams** | **InnerTube directo + `NewPipeExtractor`** (`:core-extractor`) | Elimina `yt-dlp`, Python y `deno` manteniendo soporte completo de streams y formatos. |
| **Audio MP3** | **`MediaCodec` + `libmp3lame` (NDK `arm64-v8a`)** | Codificación MP3 real (`V0/320k/192k/128k`) en ~250 KB sin empaquetar `ffmpeg`. |
| **Persistencia** | **Room (SQLite WAL)** + **Preferences DataStore** | Mismas tablas y límites estrictos que `storage.py` (`cache_size=-2000`, ~2 MB). |
| **Imágenes / Storyboard** | **Coil 3** (`RGB_565` en tarjetas, caché disco LRU 32 MB) + decodificador `BitmapRegionDecoder` para Storyboards | Miniaturas nítidas ~360px sin inflar la RAM; recorte lazy de storyboards sin cargar la imagen entera en memoria. |
| **Descargas en 2.º plano** | **WorkManager (`CoroutineWorker`)** + **MediaStore API** | Progreso persistente en notificación, cancelación limpia y salida directa en `Movies/HyprTube` y `Music/HyprTube`. |
| **Inyección de dependencias** | Manual ligera (`AppContainer` singleton) | Cero overhead de reflexión/code-gen pesado; compilación rápida y menor tamaño de APK. |

---

## 4. Diseño UI/UX — Estilo Obsidian (Minimalista y Limpio)

Inspirado en la filosofía visual de **Obsidian**: superficies oscuras planas, separación por bordes finos (`1.dp`) en lugar de sombras pesadas, jerarquía tipográfica nítida, cero ruido visual y control inmediato con una sola mano.

### Paleta de Colores (Obsidian Dark)
- **Canvas / Fondo base:** `#0E0E11`
- **Superficie primaria (paneles/filas activas):** `#16161B`
- **Superficie elevada (Mini-Player / BottomSheets / menús):** `#1E1E25`
- **Bordes hairline (`1.dp`):** `#2A2A35`
- **Acento Obsidian Violet:** `#8B7CF6` (activo, seekbar, selección, cursor) / `#A78BFA` (highlight)
- **Texto:** Primario `#ECECEF` | Secundario `#9898A6` | Metadata `#646473`
- **Semánticos suaves:** Éxito `#4ADE80` | Aviso `#FBBF24` | Error `#F87171`

### Tipografía y Geometría
- **Sans limpia** para títulos y controles (`14–16sp` Medium/SemiBold, máximo 2 líneas con elipsis).
- **Números tabulares / Monoespaciados** para timestamps (`03:42 / 11:20`), vistas, calidades (`1080p60`), velocidad (`1.25x`), bitrate (`320k`) y ETA de descargas.
- Radios discretos (`8.dp` en miniaturas y chips, `12.dp` en sheets y carátula musical). Sin gradientes chillones ni cards recargadas.

### Arquitectura de Pantallas (1 mano, 0 fricción)
1. **Barra superior tipo *Command Palette*:**
   - Campo de búsqueda rápido (acepta texto o pegado directo de URLs de YouTube / YT Music / Playlists) + chips minimalistas de modo: **`Todo`**, **`Música`**, **`Videos`**, **`Playlists`**.
   - Estado vacío limpio con pills de **búsquedas recientes** (tocables y eliminables) y accesos rápidos.
2. **Navegación inferior minimalista (3 secciones):**
   - **Explorar:** Resultados de búsqueda en lista plana estilo Obsidian (miniatura 16:9 `112×63.dp` con badge de duración monoespaciado, título, canal/vistas y botón de menú contextual rápido: *Reproducir, Encolar, Favorito, Descargar*).
   - **Biblioteca / Cola:** Subtabs segmentados finos (`Cola`, `Relacionados`, `Favoritos`, `Historial`) con contador de cola, botón `Shuffle`, `Limpiar` y reordenamiento/eliminación deslizable.
   - **Descargas:** Cola de descargas activas e historial con barras de progreso finas (`2.dp`), velocidad/ETA, botón cancelar, abrir archivo y limpiar finalizadas.
3. **Mini-Player Flotante Persistente (sobre la navegación inferior):**
   - Altura compacta (`58.dp`), borde hairline `#2A2A35`, barra de progreso superior de `2.dp` en `#8B7CF6`, miniatura, título/canal, botón `Play/Pause` y `Siguiente`.
   - Deslizar hacia arriba expande el reproductor completo; deslizar lateralmente cambia de pista o cierra.
4. **Reproductor Expandido (Sheet Completo + Fullscreen + PiP):**
   - **Modo Video:** Reproductor 16:9 arriba con OSD minimalista que se oculta automáticamente, doble toque `±10s`, seekbar con **preview de Storyboard** y **marcadores/nombre de capítulos**, botón de pantalla completa y botón **PiP**.
   - **Modo Solo Música (`Audio-Only`):** Un toque apaga la pista de video al instante (ahorra datos/batería) y transforma el visor en una vista Obsidian limpia con carátula HD centrada (`12.dp`), título, artista/álbum/año y controles limpios.
   - **Barra de acciones rápidas (1 fila sobria):** `Solo Música`, `Calidad`, `Velocidad`, `Loop (Off/One/Queue)`, `Favorito`, `Descargar` (abre BottomSheet selector MP4/MP3 + calidades).
   - **Panel integrado debajo:** Subtabs directos de `Cola actual` y `Relacionados` sin abandonar la reproducción.

---

## 5. Matriz de Paridad Funcional (100% Desktop → Android)

| Función en `hyprtube` (Desktop) | Equivalente Nativo en Android | Estado en Plan |
| :--- | :--- | :---: |
| Búsqueda InnerTube (`Todo`, `Música`, `Videos`, `Playlists`) sin API Key | `InnerTubeClient` en Kotlin (`OkHttp` + `kotlinx.serialization`) | Incluido |
| Pegar URL directa (video, Shorts, Live, YT Music, Playlist) y argumentos CLI | Detección en buscador + Android `Intent` (`Compartir desde YouTube` / abrir enlaces) | Incluido |
| Reproducción dual-stream DASH hasta 4K (`Auto`, `2160p`..`360p`) | `Media3 ExoPlayer` + `MergingMediaSource` + selector de calidad + fallback anti-403 | Incluido |
| Modo Solo Música (desactivar video + carátula HD + artista/álbum/año) | `TrackSelectionParameters` desactivando pista de video + vista Music Obsidian | Incluido |
| Mini-Modo `400×400` / PiP Hyprland | **Mini-Player flotante interno** + **Picture-in-Picture (PiP) nativo de Android** | Incluido |
| Controles MPRIS2 / `playerctl` | `MediaSessionService` (notificación persistente, pantalla de bloqueo, auriculares BT) | Incluido |
| Velocidad (`0.5x`..`2.0x`), Loop (`off`/`one`/`queue`), Seek `±10s` | Controles nativos + gestos doble toque + persistencia en `DataStore` | Incluido |
| Storyboard seekbar preview + Capítulos | `BitmapRegionDecoder` con LRU estricto de 3 hojas + overlay de capítulo al arrastrar | Incluido |
| Cola persistente (hasta 200), Relacionados, Shuffle próximos, Limpiar | Room `queue_items` + `QueueRepository` + UI de cola y relacionados | Incluido |
| Historial (con `play_count` y `last_position` para reanudar) | Room `history` (máx. 200) + reanudación automática opcional | Incluido |
| Favoritos (videos y playlists) | Room `favorites` (máx. 100+) | Incluido |
| Búsquedas recientes (ver, usar, eliminar) | Room `recent_searches` (máx. 16) | Incluido |
| Caché API TTL + Caché miniaturas LRU acotada (32 MB) | Room `api_cache` + `Coil 3` (disco 32 MB, RAM máx. 16 MB, `RGB_565`) | Incluido |
| Descargas MP4 (`2160p..360p`) y MP3 (`V0/320k/192k/128k`) con carátula/tags | `WorkManager` + `OkHttp` + `MediaMuxer` (MP4) + `MediaCodec/libmp3lame` (MP3) | Incluido |
| Progreso en tiempo real (`%`, velocidad, ETA), cancelar limpio, historial | `DownloadRepository` + Room `downloads` + Notificación de progreso + borrado `.part` | Incluido |
| Configuración persistente (calidad, modo audio, loop, velocidad, carpetas) | `Preferences DataStore` + pantalla compacta de Ajustes (incl. limpiar caché y stats) | Incluido |

---

## 6. Presupuesto Estricto de Recursos (Infinix SMART 8 — 3.7 GB RAM)

Para evitar que Android mate la app en segundo plano o que el Unisoc T606 se caliente:
- **RAM objetivo (PSS):**
  - Reproducción video `720p/1080p` HW: **< 120 MB**
  - Modo Solo Música / Segundo plano: **< 65 MB**
- **ExoPlayer `DefaultLoadControl`:** `minBufferMs = 10_000`, `maxBufferMs = 25_000`, `targetBufferBytes = 16 MB`.
- **Selección de códec por defecto en `Auto`:** Preferir `720p` o `1080p` en **`H.264 (avc1)` / `VP9`** (decodificación por hardware en Mali-G57/T606); evitar `AV1` por software.
- **Imágenes (`Coil 3`):** Miniaturas ~360px, formato `RGB_565` en listas (50% menos RAM que `ARGB_8888`), tope de caché RAM `16 MB` y disco `32 MB`.
- **Storyboards:** Descarga perezosa únicamente al tocar el seekbar; máximo 3 sprite-sheets en caché y liberación inmediata al pasar a Solo Música o segundo plano.
- **SQLite (Room):** `JournalMode.WRITE_AHEAD_LOGGING`, `PRAGMA cache_size = -2000` (≤ 2 MB) y limpieza automática (`prune`) igual que `storage.py`.
- **Build optimizado:** `isMinifyEnabled = true` (R8), `isShrinkResources = true`, ABI split `arm64-v8a` para el teléfono.

---

## 7. Estructura Propuesta del Proyecto Android

```text
android/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml         # Catálogo centralizado de dependencias
├── core-model/                       # Modelos puros (VideoItem, StreamBundle, FormatOption, DownloadTask)
├── core-extractor/                   # InnerTubeClient + StreamResolver (InnerTube directo + NewPipeExtractor)
├── core-storage/                     # Room DB (WAL, mismas 7 tablas) + DataStore Preferences
├── core-download/                    # WorkManager + OkHttp chunked + MediaMuxer (MP4) + JNI libmp3lame (MP3)
└── app/
    └── src/main/
        ├── AndroidManifest.xml       # ForegroundService media/dataSync, PiP, Intent filters YouTube
        └── java/dev/jon/hyprtube/
            ├── HyprTubeApp.kt        # AppContainer + configuración Coil 3 acotada
            ├── MainActivity.kt       # Compose root, PiP lifecycle, manejo de Intents compartidos
            ├── player/
            │   ├── PlaybackService.kt      # Media3 MediaSessionService (segundo plano + BT + LockScreen)
            │   ├── PlayerController.kt     # Wrapper Reactivo StateFlow sobre MediaController
            │   └── StoryboardManager.kt    # BitmapRegionDecoder + LRU 3 sheets
            └── ui/
                ├── theme/            # ObsidianTheme (colores, tipografía tabular, bordes hairline)
                ├── components/       # CommandSearchBar, VideoRow, MiniPlayerBar, Quality/Speed/Download Sheets
                ├── search/           # Pantalla Explorar + Recientes + Filtros
                ├── player/           # PlayerSheet (Video + Solo Música + OSD + Capítulos + Storyboard)
                ├── library/          # Cola, Relacionados, Favoritos, Historial
                ├── downloads/        # Gestor de Descargas en tiempo real
                └── settings/         # Preferencias, caché, estadísticas y fallback opcional
```

---

## 8. Plan de Ejecución por Fases (Con Verificación Real por ADB)

### Fase 0 — Preparación del Entorno de Compilación (Arch Linux → ADB)
- Instalar **JDK 21** (`jdk21-openjdk`) y **Android SDK `cmdline-tools`** (`platforms;android-35`, `build-tools;35.0.0`, y `ndk` solo para `libmp3lame`).
- Crear el proyecto multi-módulo Gradle en `android/` con `gradlew`.
- **Verificación:** `./gradlew :app:assembleDebug` compila sin errores y `/opt/android-sdk/platform-tools/adb install -r` instala un esqueleto Obsidian en el Infinix SMART 8 y abre sin crashes (`logcat`).

### Fase 1 — Núcleo de Datos, Persistencia y Descubrimiento (`:core-model`, `:core-storage`, `:core-extractor`)
- Implementar modelos (`VideoItem`, `StreamBundle`, `FormatOption`, `StoryboardSpec`, `DownloadTask`, parser de URLs/Playlists).
- Implementar base de datos **Room (WAL)** con las 7 tablas (`app_state`, `queue_items`, `history`, `favorites`, `recent_searches`, `api_cache`, `downloads`) + `Preferences DataStore`.
- Implementar `InnerTubeClient` (búsqueda `Todo`/`Música`/`Videos`/`Playlists`, relacionados y playlists) y `StreamResolver` (InnerTube directo + `NewPipeExtractor` + caché TTL + prefetch).
- **Verificación:** Tests unitarios JVM (`./gradlew test`) verificando búsqueda real, resolución DASH de un video 1080p y extracción de playlist, midiendo latencia (< 1 s objetivo).

### Fase 2 — Motor de Reproducción Media3 + Segundo Plano + PiP
- Implementar `PlaybackService` (`MediaSessionService` + `ExoPlayer` + `MergingMediaSource` para DASH dual-stream + `DefaultLoadControl` acotado).
- Implementar cambio instantáneo de **Modo Solo Música** (desactivando pista de video sin cortar el audio), cambio de calidad manteniendo posición, velocidad (`0.5x..2.0x`), loop (`off/one/queue`), fallback automático ante HTTP 403 y soporte **PiP**.
- Integrar `StoryboardManager` con `BitmapRegionDecoder` (LRU 3 hojas).
- **Verificación en Infinix (ADB):** Reproducir video 1080p DASH, cambiar a Solo Música, apagar pantalla (audio sigue activo con controles en pantalla de bloqueo), entrar en PiP y medir memoria real con `adb shell dumpsys meminfo dev.jon.hyprtube`.

### Fase 3 — UI/UX Completa Estilo Obsidian (Jetpack Compose)
- Construir `ObsidianTheme` (paleta `#0E0E11` / `#16161B` / `#1E1E25`, bordes `1.dp`, acento `#8B7CF6`, números tabulares).
- Implementar las 3 pantallas principales (`Explorar`, `Biblioteca/Cola`, `Descargas`), `MiniPlayerBar` flotante persistente y `PlayerSheet` expandible (Video + Solo Música + OSD auto-ocultable + gestos `±10s` + preview de Storyboard + capítulos).
- Conectar `Intent` filters para abrir/compartir enlaces directamente desde YouTube, navegadores o WhatsApp/Telegram.
- **Verificación en Infinix (ADB):** Fluidez a 60 fps en listas con `Coil 3` (`adb shell dumpsys gfxinfo`), cero jank al hacer scroll y rotación fluida a pantalla completa.

### Fase 4 — Motor de Descargas MP4 & MP3 Sin `yt-dlp` (`:core-download`)
- Implementar descarga chunked con `OkHttp` + `WorkManager` (`ForegroundService`) reportando `%`, velocidad y ETA en vivo hacia Room y la notificación Android.
- Implementar **MP4 (`2160p..360p`)** mediante `MediaMuxer` nativo + guardado en `Movies/HyprTube` (`MediaStore`).
- Implementar **MP3 (`V0`, `320k`, `192k`, `128k`)** + carátula embebida + tags ID3 usando `MediaCodec` + `libmp3lame` (`arm64-v8a`) + guardado en `Music/HyprTube` (`MediaStore`), además de opción `M4A Directo`.
- Garantizar **cancelación limpia** (detención inmediata del worker y limpieza de archivos `.part`).
- **Verificación en Infinix (ADB):** Descargar un video MP4 1080p y un MP3 320k, cancelar una descarga en curso, verificar archivos reproducibles en la galería/reproductor de música del teléfono y revisar metadatos/carátula.

### Fase 5 — Pulido Final, Ajustes y Auditoría de Recursos
- Pantalla de Ajustes estilo Obsidian (calidad preferida, modo audio por defecto, estadísticas de caché, botón limpiar caché/historial, configurador de fallback opcional).
- Compilación `release` con R8 + `shrinkResources` + ABI `arm64-v8a`.
- **Verificación final en Infinix (ADB):**
  - Tamaño de APK < 15 MB.
  - Consumo RAM medido con `dumpsys meminfo`: < 120 MB video / < 65 MB solo música.
  - Test de estabilidad de 15 minutos en segundo plano y cambio entre redes Wi-Fi/datos.

---

## 9. Decisiones Pendientes Antes de Comenzar la Fase 0

1. **Nombre e icono de la app Android:** ¿Quieres llamarla **`HyprTube`** (igual que en escritorio) u otro nombre como **`ObsidianTube`**?
2. **Instalación de dependencias de compilación en Arch:** Para compilar el APK necesitaremos `jdk21-openjdk` y `android-sdk-cmdline-tools` (puedo indicarte el comando exacto cuando decidas iniciar la Fase 0).
3. **Formato de audio en descargas:** El plan incluye **MP3 real (`V0/320k/192k/128k`) con carátula/ID3** (vía `libmp3lame` ~250 KB) + opción **M4A directo** (instantáneo). ¿Confirmas que quieres ambos o solo MP3?
