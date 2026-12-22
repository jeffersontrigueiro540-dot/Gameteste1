#!/usr/bin/env bash
# Assinar localmente. A pasta privada nunca deve estar no repositório.
set -euo pipefail
umask 077
: "${1:?APK de teste}" "${2:?Pasta privada}" "${3:?APK de saída}"
test ! -e "$3"
expected=$(cat "$(dirname "$0")/certificado.sha256")
actual=$(keytool -exportcert -keystore "$2/oryx.p12" -alias oryx -storepass:file "$2/senha" | sha256sum | cut -d' ' -f1)
[[ "$expected" == "$actual" ]]
signer=(apksigner)
if [[ -n "${APKSIGNER_JAR:-}" ]]; then signer=(java -jar "$APKSIGNER_JAR"); fi
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
"${signer[@]}" sign --ks "$2/oryx.p12" --ks-key-alias oryx --ks-pass "file:$2/senha" --v4-signing-enabled false --out "$tmp/app.apk" "$1"
info=$("${signer[@]}" verify --verbose --print-certs "$tmp/app.apk")
grep -Fx "Signer #1 certificate SHA-256 digest: $expected" <<< "$info"
grep -F 'Verified using v3 scheme (APK Signature Scheme v3): true' <<< "$info"
cp "$tmp/app.apk" "$3"
