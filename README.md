# HyprTube Android

Cliente ligero y privado de código abierto para reproducción multimedia y gestión de biblioteca local en **Android**, construido en **Kotlin + Jetpack Compose + Media3**.

## Módulos

- `app/` — Interfaz **Hypr Ambient**, reproductor Media3, PiP y ajustes
- `core-model/` — Modelos de dominio y selección de formatos
- `core-extractor/` — Extracción de metadatos y streams con protección ante `HTTP 429`
- `core-download/` — Motor secuencial de descargas (`Semaphore(1)`, MP4/WebM `MediaMuxer`, MP3 `libmp3lame`)
- `core-storage/` — Persistencia local Room + DataStore (sin respaldo automático en la nube)

## Compilación

```bash
# Compilación estándar (con descargas habilitadas)
./gradlew :app:assembleRelease

# Variante "Solo Reproductor" (sin módulo de descargas)
./gradlew :app:assembleRelease -Phyprtube.enableDownloads=false
```

## Privacidad, Licencias y Aviso Legal

- **Independencia:** HyprTube es un cliente alternativo open-source bajo licencia **GNU GPLv3** ([`../LICENSE`](../LICENSE)), sin afiliación, patrocinio ni respaldo de Google LLC ni YouTube.
- **Uso responsable:** El usuario es responsable de respetar los derechos de autor y términos aplicables al contenido que reproduzca o guarde (uso personal, Creative Commons o dominio público).
- **Privacidad local:** Historial, favoritos, búsquedas recientes y caché se guardan exclusivamente en el dispositivo (`allowBackup="false"`), sin cuentas ni telemetría.
- **SponsorBlock opcional:** Desactivable en Ajustes; cuando está activo consulta únicamente el ID público del video contra la API comunitaria de SponsorBlock.
- **Apertura de enlaces externos:** Los `intent-filter` de enlaces multimedia en `AndroidManifest.xml` solo actúan cuando el usuario elige explícitamente abrir o compartir un enlace en HyprTube.
- **Atribuciones de terceros:** Ver [`../NOTICE`](../NOTICE) (NewPipeExtractor GPLv3, LAME/libmp3lame LGPLv2.1+, AndroidX/Media3, OkHttp, Coil 3, Inter SIL OFL 1.1).

## Documentación

- [`docs/ANDROID_ACTION_PLAN.md`](./docs/ANDROID_ACTION_PLAN.md) — Arquitectura y plan de acción
- [`docs/ANDROID_COMPLIANCE_AND_RATE_LIMIT_TODO.md`](./docs/ANDROID_COMPLIANCE_AND_RATE_LIMIT_TODO.md) — Registro de hardening de concurrencia, manejo de 429 y cumplimiento
