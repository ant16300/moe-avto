#!/bin/bash
set -euo pipefail
umask 077

repository=ant16300/moe-avto
key_alias=moe-avto
service=ru.ant16300.moeavto.release
directory="$HOME/Library/Application Support/MoeAvto/release-signing"
keystore="$directory/moe-avto.p12"
temporary=
trap '[ -z "$temporary" ] || rm -rf "$temporary"' EXIT

if [[ "$(uname -s)" != Darwin ]]; then
  printf '%s\n' 'Этот помощник предназначен для macOS.' >&2
  exit 1
fi

if ! command -v gh >/dev/null 2>&1; then
  for candidate in /opt/homebrew/bin/gh /usr/local/bin/gh; do
    if [[ -x "$candidate" ]]; then
      export PATH="$(dirname "$candidate"):$PATH"
      break
    fi
  done
fi
temporary="$(mktemp -d "${TMPDIR:-/tmp}/moe-avto.XXXXXXXX")"
if ! command -v gh >/dev/null 2>&1; then
  version=2.106.1
  case "$(uname -m)" in
    arm64)
      arch=arm64
      checksum=629e8b6ea3d0e915091e65ef6477515c839885eba7c188383dc8773702c746d1
      ;;
    x86_64)
      arch=amd64
      checksum=58e9120d5a62718d5e9f467478e58177fe27a5764c421181742bcd10d961a5ba
      ;;
    *) printf '%s\n' 'Архитектура Mac не поддерживается.' >&2; exit 1 ;;
  esac
  asset="gh_${version}_macOS_${arch}"
  printf '%s\n' 'Загружаю официальный GitHub CLI для одного запуска.'
  /usr/bin/curl -fSsL --proto '=https' --retry 2 -o "$temporary/gh.zip" \
    "https://github.com/cli/cli/releases/download/v$version/$asset.zip"
  printf '%s  %s\n' "$checksum" "$temporary/gh.zip" | /usr/bin/shasum -a 256 -c -
  /usr/bin/unzip -q "$temporary/gh.zip" -d "$temporary"
  export PATH="$temporary/$asset/bin:$PATH"
fi

if ! gh auth status --hostname github.com >/dev/null 2>&1; then
  printf '%s\n' 'GitHub откроет окно подтверждения входа. Войдите как ant16300.'
  gh auth login --hostname github.com --web --git-protocol https </dev/tty
fi
if [[ "$(gh api user --jq .login)" != ant16300 ]]; then
  printf '%s\n' 'В GitHub CLI выберите аккаунт ant16300 командой gh auth switch и запустите помощник снова.' >&2
  exit 1
fi

gh api "repos/$repository/actions/secrets/public-key" --silent
secrets="$(gh secret list --repo "$repository" --json name --jq '.[].name')"
variables="$(gh variable list --repo "$repository" --json name --jq '.[].name')"
pinned=
if printf '%s\n' "$variables" | grep -Fxq MOE_AVTO_CERT_SHA256; then
  pinned="$(gh api "repos/$repository/actions/variables/MOE_AVTO_CERT_SHA256" --jq .value | tr -d '[:space:]:' | tr '[:lower:]' '[:upper:]')"
fi

mkdir -p "$directory"
chmod 700 "$directory"
if [[ ! -f "$keystore" ]]; then
  if [[ -n "$pinned" ]] || printf '%s\n' "$secrets" | grep -q '^MOE_AVTO_'; then
    printf '%s\n' 'Подпись уже настроена в GitHub. Скопируйте существующий moe-avto.p12 в указанную папку, чтобы сохранить возможность обновления.' >&2
    printf '%s\n' "$directory" >&2
    exit 1
  fi
  export MOE_AVTO_LOCAL_PASSWORD="$(/usr/bin/openssl rand -hex 32)"
  /usr/bin/openssl req -new -x509 -sha256 -days 12000 -newkey rsa:3072 -nodes \
    -subj '/CN=MoeAvto Release' -keyout "$temporary/private.pem" -out "$temporary/certificate.pem"
  /usr/bin/openssl pkcs12 -export -name "$key_alias" -in "$temporary/certificate.pem" \
    -inkey "$temporary/private.pem" -out "$temporary/key.p12" -passout env:MOE_AVTO_LOCAL_PASSWORD \
    -keypbe AES-256-CBC -certpbe AES-256-CBC -macalg SHA256
  /usr/bin/security add-generic-password -U -a ant16300 -s "$service" -w "$MOE_AVTO_LOCAL_PASSWORD"
  mv "$temporary/key.p12" "$keystore"
else
  export MOE_AVTO_LOCAL_PASSWORD="$(/usr/bin/security find-generic-password -a ant16300 -s "$service" -w)"
fi

certificate="$(/usr/bin/openssl pkcs12 -in "$keystore" -clcerts -nokeys -passin env:MOE_AVTO_LOCAL_PASSWORD |
  /usr/bin/openssl x509 -noout -sha256 -fingerprint |
  cut -d= -f2 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
if [[ ! "$certificate" =~ ^[0-9A-F]{64}$ || ( -n "$pinned" && "$certificate" != "$pinned" ) ]]; then
  printf '%s\n' 'Сертификат не соответствует сохранённому отпечатку. Секреты оставлены без изменений.' >&2
  exit 1
fi

/usr/bin/base64 < "$keystore" | tr -d '\r\n' | gh secret set MOE_AVTO_KEYSTORE_BASE64 --repo "$repository"
printf '%s' "$MOE_AVTO_LOCAL_PASSWORD" | gh secret set MOE_AVTO_STORE_PASSWORD --repo "$repository"
printf '%s' "$MOE_AVTO_LOCAL_PASSWORD" | gh secret set MOE_AVTO_KEY_PASSWORD --repo "$repository"
printf '%s' "$key_alias" | gh secret set MOE_AVTO_KEY_ALIAS --repo "$repository"
printf '%s' "$certificate" | gh variable set MOE_AVTO_CERT_SHA256 --repo "$repository"
unset MOE_AVTO_LOCAL_PASSWORD
printf 'Подпись настроена для %s.\nКлюч: %s\nПароль: связка ключей macOS, запись %s\n' "$repository" "$keystore" "$service"
printf '%s\n' 'Сохраните защищённую резервную копию файла и отдельно сохраните пароль в менеджере паролей.'
