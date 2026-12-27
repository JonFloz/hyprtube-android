# Android (`HyprTube`): Concurrencia, Manejo de 429 y Hardening Legal (Implementado)

Estado: **Completado** (Plan B + Plan A aplicados y verificados).

- [x] **1. Concurrencia de Descargas (Plan B):** Serialización estricta 1 descarga activa a la vez mediante `Semaphore(permits = 1)` compartido en `MediaDownloadWorker.kt`, manteniendo nombres únicos por tarea en `DownloadCoordinator.kt` para cancelación individual aislada sin afectar el resto de la cola.
- [x] **2. Manejo de HTTP `429 Too Many Requests` (Plan B):**
  - `RateLimitException` tipada en `core-extractor` propagada por `DirectInnerTubeStreamExtractor.kt`, `NewPipeStreamExtractor.kt` y `StreamResolver.kt` (corta tiers directos ante `429`/anti-bot).
  - `ChunkedDownloader.kt` detecta `429` (y `403`/`404`/`410`) con lectura de `Retry-After` en `probeContentLength`, descarga por chunks y descarga única sin reintentar en bucle rápido.
  - `MediaDownloadWorker.kt` y `PlayerController.kt` abortan reintentos automáticos ante `429`/`ReCaptcha`/sin espacio/permisos y muestran mensajes claros al usuario.
  - Emparejamiento estricto de codecs (`H.264 + AAC → MP4`, `VP9 + Opus → WebM`) en `MediaModels.kt`, `MediaDownloadWorker.kt` y `Mp4Muxer.kt`.
- [x] **3. Hardening Legal y Privacidad (Plan A):**
  - `LICENSE` (GNU GPLv3) y `NOTICE` (atribuciones NewPipeExtractor, LAME LGPLv2.1+, AndroidX/Media3, OkHttp, Coil, Inter OFL).
  - Sección **Acerca de y licencias** + hoja `Licencias Open Source` en `SettingsScreen.kt` con aviso de no afiliación y privacidad local.
  - Flag de compilación `BuildConfig.ENABLE_DOWNLOADS` (`-Phyprtube.enableDownloads=false` para variante Solo Reproductor).
  - Limpieza de strings visibles con marca registrada, `android:allowBackup="false"` en `AndroidManifest.xml` y actualización de `README.md` y `android/README.md`.

---

## Referencia técnica original

---

## 1. Concurrencia de Descargas (Plan B)

### Problema actual
En `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/DownloadCoordinator.kt` (`scheduleWorker`, líneas 114–137), cada descarga se encola con un nombre único por tarea:

```kotlin
workManager.enqueueUniqueWork(uniqueWorkName(task.id), ExistingWorkPolicy.REPLACE, req)
```

Como cada `taskId` genera una cadena distinta (`"hyprtube_dl_$taskId"`), `WorkManager` puede ejecutar **múltiples workers en paralelo** cuando el usuario encola varios videos o una playlist. Cada worker además hace peticiones de chunks de 2 MB en `ChunkedDownloader.kt`, multiplicando las conexiones simultáneas hacia `googlevideo.com` desde la misma IP y aumentando el riesgo de `429` / throttling.

### Pasos para solucionar
1. **Serializar o acotar la cola de descargas** en `DownloadCoordinator.kt`:
   - **Opción A (cola estrictamente secuencial, recomendada para máxima seguridad de IP):**
     Usar una sola cola única en `WorkManager`:
     ```kotlin
     workManager.enqueueUniqueWork(
         "hyprtube_dl_queue",
         ExistingWorkPolicy.APPEND_OR_REPLACE,
         req,
     )
     ```
     *Nota:* Verificar que al cancelar una descarga en cola (`cancelDownload(taskId)`), se cancele por tag o `WorkRequest.id` guardado en `DownloadTask` / Room, o bien que `MediaDownloadWorker.doWork()` consulte en Room si la tarea sigue en estado `QUEUED`/`DOWNLOADING` antes de empezar (para no cancelar toda la cola al cancelar un solo ítem).
   - **Opción B (límite de 1–2 descargas simultáneas manteniendo nombres únicos):**
     Mantener `uniqueWorkName(task.id)` para cancelación individual limpia, pero proteger el inicio efectivo de la descarga en `MediaDownloadWorker.kt` con un `Semaphore(permits = 1)` (o `2`) compartido a nivel de proceso/singleton, o configurar un `Configuration.Builder().setExecutor(...)` acotado en `HyprTubeApp.kt` (implementando `Configuration.Provider`).
2. **Probar:** Encolar 4 descargas seguidas y confirmar que solo 1 (o máximo 2) descargan activamente a la vez y que cancelar una tarea en `QUEUED` no rompe las demás.

---

## 2. Manejo de HTTP `429 Too Many Requests` (Plan B)

### Problema actual
1. En `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/ChunkedDownloader.kt` (líneas 71–101):
   - Los códigos `403`, `404` y `410` lanzan `HttpStatusException` y cortan el bucle de reintentos de fragmento inmediatamente para no insistir sobre la misma URL.
   - Sin embargo, un **`429`** cae en el `else` genérico (`!resp.isSuccessful && resp.code != 206`), provocando hasta **3 reintentos seguidos sin pausa** dentro del mismo chunk (y en el modo de descarga única sin chunks, línea 118, lanza `IOException` genérica).
2. En `android/core-download/src/main/kotlin/dev/jon/hyprtube/download/MediaDownloadWorker.kt` (líneas 92–155):
   - Ante cualquier error, vuelve a llamar a `resolver.resolve(...)` tras solo `800L * attempt` ms (800 ms / 1600 ms). Si el origen del error fue un `429` (rate limit de IP), re-extraer y reintentar en menos de 2 segundos agrava el bloqueo.

### Pasos para solucionar
1. **En `ChunkedDownloader.kt`:**
   - Incluir `429` (y revisar la descarga única sin chunks en la línea 118) en el manejo explícito de `HttpStatusException`:
     ```kotlin
     if (resp.code == 403 || resp.code == 404 || resp.code == 410 || resp.code == 429) {
         val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()
         throw HttpStatusException(resp.code, "HTTP ${resp.code}", retryAfterSec)
     }
     ```
   - Cortar el bucle de reintentos inmediatamente ante `HttpStatusException` tanto en descarga por chunks como en descarga única.
2. **En `MediaDownloadWorker.kt`:**
   - Si la excepción capturada es `HttpStatusException` con código `429` (o `ReCaptchaException` de `NewPipeExtractor`):
     - **No reintentar automáticamente en bucle rápido** (o aplicar un backoff largo respetando `Retry-After`, p. ej. mínimo 15–30 s si no se cancela, o fallar directo).
     - Actualizar `formatFriendlyError(t)` para mostrar un mensaje claro al usuario: *"Límite temporal de peticiones alcanzado (HTTP 429). Espera unos minutos antes de reintentar."*
3. **Opcional en `DirectInnerTubeStreamExtractor.kt` / `NewPipeStreamExtractor.kt`:**
   - Si el endpoint `/player` devuelve `429` o estado `LOGIN_REQUIRED` / anti-bot, propagar una excepción tipada para evitar que `StreamResolver` siga golpeando los demás tiers innecesariamente si la IP ya está limitada.

---

## 3. Opciones Adicionales a Revisar para Hacer el Proyecto Más "Legal" / Defendible (Plan A)

Para revisar en la próxima sesión antes de publicar en GitHub / F-Droid / IzzyOnDroid:

1. **Licencia y avisos de terceros (`LICENSE` / `NOTICE`):**
   - Incluir archivo `LICENSE` claro en la raíz (ej. GPLv3, compatible con `NewPipeExtractor` y `libmp3lame`/LGPL).
   - Revisar compatibilidad de licencias de `android/core-download/src/main/cpp/lame/` (LGPL) con el resto del proyecto y añadir atribución en `NOTICE` o sección "Acerca de / Licencias Open Source" dentro de `SettingsScreen.kt`.
2. **Política de uso y descargo de responsabilidad (Disclaimer):**
   - Añadir en el `README.md` y opcionalmente en `SettingsScreen.kt` que la app es un cliente alternativo open-source sin afiliación con Google/YouTube y que el usuario es responsable de respetar los derechos de autor del contenido que reproduzca o descargue (uso personal / Creative Commons / dominio público).
3. **Modo "Solo Reproductor" / Flag de compilación (estilo F-Droid / builds sin descargas):**
   - Evaluar añadir un `BuildConfig` flag (p. ej. `ENABLE_DOWNLOADS`) o ajuste para poder generar variantes sin módulo de descarga si se quisiera distribuir en repositorios más estrictos.
4. **Limpieza de strings y marcas registradas en UI y código:**
   - Revisar los strings visibles al usuario en `ExploreScreen.kt`, `ObsidianComponents.kt` y `strings.xml` para evitar usar la marca "YouTube" donde baste un término genérico (p. ej., *"Buscar videos o pegar enlace…"* en lugar de *"Buscando en YouTube…"*).
   - Revisar el `AndroidManifest.xml` (`intent-filter` con hosts de YouTube es estándar en clientes alternativos como NewPipe/LibreTube y no suele ser problema, pero conviene documentarlo como apertura de enlaces externos).
5. **Documentación y marketing del repositorio (`README.md` y GitHub Releases):**
   - Evitar términos como *"YouTube Premium gratis"*, *"sin anuncios de YouTube"*, *"adblocker"* o *"bypass"*.
   - Describir el proyecto como *"Cliente ligero y privado de código abierto para reproducción multimedia y gestión de biblioteca local"*.
6. **SponsorBlock (`SponsorBlockClient.kt`):**
   - Verificar que sea **opcional y configurable** (ya existe `sponsorBlockEnabled` en `SettingsStore.kt`) y documentar que consulta la API comunitaria de SponsorBlock solo con el hash/ID del video sin telemetría del usuario.
7. **Seguridad y privacidad local:**
   - Confirmar que `allowBackup="true"` en `AndroidManifest.xml` (línea 21) es lo deseado, o cambiarlo a `false` / configurar reglas de backup si se busca privacidad estricta (para no subir historial/caché local a Google Drive Auto Backup).
