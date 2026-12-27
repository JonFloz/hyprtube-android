#!/usr/bin/env bash
set -euo pipefail

# Generador interactivo de keystore de release para HyprTube Android
# Crea el archivo .jks fuera del repositorio y facilita copiar los secretos a GitHub Actions.

trap 'unset KS_PASS KS_PASS_CONFIRM KEYSTORE_B64 2>/dev/null || true' EXIT

REPO_SECRETS_URL="https://github.com/JonFloz/hyprtube-android/settings/secrets/actions"
DEFAULT_KS_PATH="$HOME/.config/hyprtube/hyprtube-release.jks"
DEFAULT_ALIAS="hyprtube"
DEFAULT_VALIDITY="10000"
DEFAULT_CN="Jon"
DEFAULT_ORG="HyprTube"

# Colores (solo si es terminal interactiva)
if [[ -t 1 ]]; then
  BOLD="\033[1m"
  DIM="\033[2m"
  GREEN="\033[32m"
  YELLOW="\033[33m"
  RED="\033[31m"
  CYAN="\033[36m"
  RESET="\033[0m"
else
  BOLD="" DIM="" GREEN="" YELLOW="" RED="" CYAN="" RESET=""
fi

info()  { printf "${CYAN}[i]${RESET} %s\n" "$*"; }
ok()    { printf "${GREEN}[✓]${RESET} %s\n" "$*"; }
warn()  { printf "${YELLOW}[!]${RESET} %s\n" "$*"; }
err()   { printf "${RED}[✗]${RESET} %s\n" "$*" >&2; }

escape_dname() {
  local s="$1"
  s="${s//\\/\\\\}"
  s="${s//,/\\,}"
  s="${s//+/\\+}"
  s="${s//\"/\\\"}"
  s="${s//</\\<}"
  s="${s//>/\\>}"
  s="${s//;/\\;}"
  s="${s//=/\\=}"
  printf '%s' "$s"
}

copy_to_clipboard() {
  local label="$1"
  local value="$2"
  if command -v wl-copy >/dev/null 2>&1; then
    printf '%s' "$value" | wl-copy
    ok "$label copiado al portapapeles (wl-copy)."
  elif command -v xclip >/dev/null 2>&1; then
    printf '%s' "$value" | xclip -selection clipboard
    ok "$label copiado al portapapeles (xclip)."
  else
    warn "No se encontró wl-copy ni xclip. Valor de $label:"
    printf '\n%s\n\n' "$value"
  fi
}

# 1. Verificar dependencias
for cmd in keytool base64; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    err "Falta el comando requerido: '$cmd'. Instálalo antes de continuar."
    exit 1
  fi
done

printf "\n${BOLD}=== Generador de Keystore de Release — HyprTube Android ===${RESET}\n"
printf "${DIM}Pulsa Enter para aceptar el valor por defecto entre [corchetes].${RESET}\n\n"

# 2. Ruta del keystore
while true; do
  read -r -p "Ruta del archivo .jks [$DEFAULT_KS_PATH]: " KS_PATH
  KS_PATH="${KS_PATH:-$DEFAULT_KS_PATH}"
  # Expandir ~ si el usuario escribió ~/...
  KS_PATH="${KS_PATH/#\~/$HOME}"

  if [[ -e "$KS_PATH" ]]; then
    warn "Ya existe un archivo en: $KS_PATH"
    warn "Sobrescribir una firma existente te impediría actualizar apps firmadas con ella."
    read -r -p "¿Quieres elegir otra ruta? [S/n]: " CHANGE_PATH
    CHANGE_PATH="${CHANGE_PATH:-S}"
    if [[ "$CHANGE_PATH" =~ ^[SsYy]$ ]]; then
      continue
    else
      err "Operación cancelada para proteger el archivo existente."
      exit 1
    fi
  fi

  KS_DIR="$(dirname "$KS_PATH")"
  if [[ -d "$KS_DIR" ]] && git -C "$KS_DIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    warn "La ruta elegida ($KS_DIR) está dentro de un repositorio Git."
    read -r -p "No se recomienda guardar claves dentro de Git. ¿Elegir otra ruta? [S/n]: " CHANGE_GIT
    CHANGE_GIT="${CHANGE_GIT:-S}"
    if [[ "$CHANGE_GIT" =~ ^[SsYy]$ ]]; then
      continue
    fi
  fi
  break
done

# 3. Alias y validez
while true; do
  read -r -p "Alias de la clave [$DEFAULT_ALIAS]: " KEY_ALIAS
  KEY_ALIAS="${KEY_ALIAS:-$DEFAULT_ALIAS}"
  if [[ -n "$KEY_ALIAS" && ! "$KEY_ALIAS" =~ [[:space:]] ]]; then
    break
  fi
  warn "El alias no puede estar vacío ni contener espacios."
done

while true; do
  read -r -p "Validez en días [$DEFAULT_VALIDITY (~27 años)]: " VALIDITY
  VALIDITY="${VALIDITY:-$DEFAULT_VALIDITY}"
  if [[ "$VALIDITY" =~ ^[0-9]+$ ]] && (( VALIDITY >= 365 )); then
    break
  fi
  warn "Introduce un número entero de días (mínimo 365)."
done

# 4. Datos del certificado
printf "\n${BOLD}Datos del certificado${RESET} ${DIM}(puedes dejar los opcionales vacíos)${RESET}\n"
read -r -p "Nombre / Desarrollador (CN) [$DEFAULT_CN]: " DN_CN
DN_CN="${DN_CN:-$DEFAULT_CN}"

read -r -p "Organización / App (O) [$DEFAULT_ORG]: " DN_O
DN_O="${DN_O:-$DEFAULT_ORG}"

read -r -p "Ciudad (L) [opcional]: " DN_L
read -r -p "Estado / Provincia (ST) [opcional]: " DN_ST
read -r -p "Código de país de 2 letras, ej. VE/ES/MX/CO (C) [opcional]: " DN_C
DN_C="${DN_C^^}"

DNAME="CN=$(escape_dname "$DN_CN"), O=$(escape_dname "$DN_O")"
[[ -n "$DN_L" ]]  && DNAME+=", L=$(escape_dname "$DN_L")"
[[ -n "$DN_ST" ]] && DNAME+=", ST=$(escape_dname "$DN_ST")"
[[ -n "$DN_C" ]]  && DNAME+=", C=$(escape_dname "$DN_C")"

# 5. Contraseña (oculta, con confirmación)
printf "\n${BOLD}Contraseña del keystore${RESET} ${DIM}(mínimo 6 caracteres; no se mostrará al escribir)${RESET}\n"
while true; do
  read -r -s -p "Contraseña: " KS_PASS
  printf "\n"
  if (( ${#KS_PASS} < 6 )); then
    warn "La contraseña debe tener al menos 6 caracteres."
    continue
  fi
  read -r -s -p "Confirma la contraseña: " KS_PASS_CONFIRM
  printf "\n"
  if [[ "$KS_PASS" != "$KS_PASS_CONFIRM" ]]; then
    warn "Las contraseñas no coinciden. Inténtalo de nuevo."
    continue
  fi
  unset KS_PASS_CONFIRM
  break
done

# 6. Resumen y confirmación
printf "\n${BOLD}Resumen:${RESET}\n"
printf "  Archivo:     %s\n" "$KS_PATH"
printf "  Alias:       %s\n" "$KEY_ALIAS"
printf "  Validez:     %s días\n" "$VALIDITY"
printf "  Certificado: %s\n\n" "$DNAME"

read -r -p "¿Generar el keystore ahora? [S/n]: " CONFIRM
CONFIRM="${CONFIRM:-S}"
if [[ ! "$CONFIRM" =~ ^[SsYy]$ ]]; then
  info "Cancelado por el usuario."
  exit 0
fi

# 7. Crear directorio y generar keystore
mkdir -p "$KS_DIR"
chmod 700 "$KS_DIR" 2>/dev/null || true

export KS_PASS
keytool -genkeypair \
  -keystore "$KS_PATH" \
  -storetype PKCS12 \
  -keyalg RSA \
  -keysize 2048 \
  -validity "$VALIDITY" \
  -alias "$KEY_ALIAS" \
  -dname "$DNAME" \
  -storepass:env KS_PASS \
  -keypass:env KS_PASS

chmod 600 "$KS_PATH"

printf "\n"
ok "Keystore generado correctamente en: $KS_PATH"

printf "\n${BOLD}Huella del certificado (guárdala como referencia):${RESET}\n"
keytool -list -v -keystore "$KS_PATH" -storepass:env KS_PASS \
  | grep -E "Alias name:|Owner:|Valid from:|SHA256:" || true

KEYSTORE_B64="$(base64 -w 0 "$KS_PATH")"

printf "\n${YELLOW}${BOLD}IMPORTANTE:${RESET}\n"
printf "  1. Haz una copia de respaldo de ${BOLD}%s${RESET} y de tu contraseña fuera de Git.\n" "$KS_PATH"
printf "  2. Actualiza estos 4 secretos en GitHub:\n"
printf "     ${CYAN}%s${RESET}\n" "$REPO_SECRETS_URL"
printf "       - ANDROID_KEYSTORE_BASE64\n"
printf "       - ANDROID_KEYSTORE_PASSWORD\n"
printf "       - ANDROID_KEY_ALIAS\n"
printf "       - ANDROID_KEY_PASSWORD\n"

# 8. Menú rápido para copiar secretos al portapapeles
while true; do
  printf "\n${BOLD}¿Qué quieres copiar al portapapeles ahora?${RESET}\n"
  printf "  [1] Copiar ANDROID_KEYSTORE_BASE64\n"
  printf "  [2] Copiar ANDROID_KEYSTORE_PASSWORD (y ANDROID_KEY_PASSWORD)\n"
  printf "  [3] Copiar ANDROID_KEY_ALIAS (%s)\n" "$KEY_ALIAS"
  printf "  [4] Abrir página de GitHub Secrets en el navegador\n"
  printf "  [0] Salir\n"
  read -r -p "Opción [1/2/3/4/0]: " OPT

  case "$OPT" in
    1)
      copy_to_clipboard "ANDROID_KEYSTORE_BASE64" "$KEYSTORE_B64"
      ;;
    2)
      copy_to_clipboard "ANDROID_KEYSTORE_PASSWORD / ANDROID_KEY_PASSWORD" "$KS_PASS"
      ;;
    3)
      copy_to_clipboard "ANDROID_KEY_ALIAS" "$KEY_ALIAS"
      ;;
    4)
      if command -v xdg-open >/dev/null 2>&1; then
        xdg-open "$REPO_SECRETS_URL" >/dev/null 2>&1 &
        ok "Abriendo $REPO_SECRETS_URL ..."
      else
        info "Abre manualmente: $REPO_SECRETS_URL"
      fi
      ;;
    0|"")
      break
      ;;
    *)
      warn "Opción no válida."
      ;;
  esac
done

printf "\n"
ok "Listo. Recuerda limpiar el portapapeles si copiaste la contraseña."
