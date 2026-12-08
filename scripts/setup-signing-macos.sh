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
if ! command -v gh >/dev/null 2>&1; then
  for brew in /opt/homebrew/bin/brew /usr/local/bin/brew; do
    if [[ -x "$brew" ]]; then
      printf '%s\n' 'Устанавливаю GitHub CLI через Homebrew.'
      "$brew" install gh
      export PATH="$(dirname "$brew"):$PATH"
      break
    fi
  done
fi
if ! command -v gh >/dev/null 2>&1; then
  printf '%s\n' 'Установите GitHub CLI с https://cli.github.com/ и запустите помощник снова.' >&2
  exit 1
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
  pinned="$(gh variable get MOE_AVTO_CERT_SHA256 --repo "$repository" | tr -d '[:space:]:' | tr '[:lower:]' '[:upper:]')"
fi

mkdir -p "$directory"
chmod 700 "$directory"
if [[ ! -f "$keystore" ]]; then
  if [[ -n "$pinned" ]] || printf '%s\n' "$secrets" | grep -q '^MOE_AVTO_'; then
    printf '%s\n' 'Подпись уже настроена в GitHub. Скопируйте существующий moe-avto.p12 в указанную папку, чтобы сохранить возможность обновления.' >&2
    printf '%s\n' "$directory" >&2
    exit 1
  fi
  temporary="$(mktemp -d "${TMPDIR:-/tmp}/moe-avto.XXXXXXXX")"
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
