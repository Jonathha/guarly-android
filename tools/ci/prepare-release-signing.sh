#!/usr/bin/env bash
set +x
set -euo pipefail
fail() { printf '::error::%s\n' "$1" >&2; exit 1; }
for name in RUNNER_TEMP GITHUB_ENV KEYSTORE_BASE64 STORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do
  [[ -n "${!name:-}" ]] || fail "Configuração de assinatura obrigatória ausente: $name."
done
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd -P)"
[[ ! -e "$root/keystore.properties" && ! -L "$root/keystore.properties" ]] ||
  fail "keystore.properties não é permitido no CI: ele sobrescreveria os Secrets."
pin="$root/keys/signing/release-signing-certificate.sha256"
[[ -r "$pin" ]] || fail "Fingerprint oficial de release ausente."
expected="$(tr -d '[:space:]:' < "$pin" | tr '[:upper:]' '[:lower:]')"
[[ "$expected" =~ ^[a-f0-9]{64}$ ]] || fail "Fingerprint oficial de release inválido."
umask 077
tmp="$(mktemp -d "$RUNNER_TEMP/ff-release-signing.XXXXXXXX")"
keystore="$tmp/release.keystore"
cleanup() { rm -f -- "$keystore"; rmdir -- "$tmp"; }
trap cleanup EXIT
if ! printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$keystore" 2>/dev/null || [[ ! -s "$keystore" ]]; then
  fail "ANDROID_KEYSTORE_BASE64 inválido ou vazio."
fi
unset KEYSTORE_BASE64
if ! actual="$(keytool -exportcert -keystore "$keystore" -storepass:env STORE_PASSWORD -alias "$KEY_ALIAS" 2>/dev/null | sha256sum)"; then
  fail "Não foi possível ler o certificado do alias de release. Confira o keystore, a senha e o alias."
fi
[[ "${actual%% *}" == "$expected" ]] || fail "O certificado da keystore não corresponde ao certificado oficial do FF."
if ! java "$root/tools/ci/VerifyReleaseSigningKey.java" "$keystore" </dev/null >/dev/null 2>&1; then
  fail "A chave privada de release não pôde ser usada. Confira o alias e a senha da chave."
fi
printf 'KEYSTORE_PATH=%s\n' "$keystore" >> "$GITHUB_ENV"
trap - EXIT
printf 'Assinatura oficial do FF validada antes do Gradle.\n'
