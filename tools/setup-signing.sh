#!/usr/bin/env bash
# Owner-only setup. Run in a private terminal or a personal GitHub Codespace.
set -euo pipefail
umask 077
repo=muhammedyusufolgun/kart
keydir="$HOME/.kart-signing"
key="$keydir/kart-release.p12"
alias=kart-release
command -v gh >/dev/null || { echo "GitHub CLI gerekli."; exit 1; }
command -v keytool >/dev/null || { echo "JDK keytool gerekli."; exit 1; }
gh auth status
existing="$(gh secret list --repo "$repo" --json name --jq '.[].name')"
if [[ ! -f "$key" ]] && grep -q '^KART_KEYSTORE_BASE64$' <<< "$existing"; then
  echo "Mevcut bir yayin anahtari GitHub Secrets alaninda var. Yeni anahtar olusturmayin; mevcut anahtarinizi geri yukleyin."
  exit 1
fi
mkdir -p "$keydir"
read -rsp "Yayin anahtari sifresi (en az 12 karakter): " KART_LOCAL_PASSWORD
echo
export KART_LOCAL_PASSWORD
trap 'unset KART_LOCAL_PASSWORD confirm' EXIT
[[ "${#KART_LOCAL_PASSWORD}" -ge 12 ]] || { echo "Sifre cok kisa."; exit 1; }
if [[ ! -f "$key" ]]; then
  read -rsp "Sifre tekrar: " confirm
  echo
  [[ "$confirm" == "$KART_LOCAL_PASSWORD" ]] || { echo "Sifreler eslesmiyor."; exit 1; }
  unset confirm
  keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass:env KART_LOCAL_PASSWORD -keypass:env KART_LOCAL_PASSWORD -alias "$alias" -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Kart Release"
fi
keytool -list -keystore "$key" -storepass:env KART_LOCAL_PASSWORD -alias "$alias"
keytool -exportcert -rfc -keystore "$key" -storepass:env KART_LOCAL_PASSWORD -alias "$alias" -file "$keydir/kart-release-certificate.pem"
echo "Ozel anahtar: $key"
echo "Bu dosyayi ve sifresini guvenli bir yedekte saklayin. Codespace silinirse yerel dosya kaybolabilir."
echo "Sadece public certificate dosyasi paylasilabilir. Ozel anahtari GitHub deposuna eklemeyin."
read -rp "GitHub Secrets alanina kaydet ve yayin derlemesi baslat? [e/H]: " answer
[[ "$answer" == e || "$answer" == E ]] || exit 0
base64 -w0 "$key" | gh secret set KART_KEYSTORE_BASE64 --repo "$repo"
printf '%s' "$KART_LOCAL_PASSWORD" | gh secret set KART_STORE_PASSWORD --repo "$repo"
printf '%s' "$alias" | gh secret set KART_KEY_ALIAS --repo "$repo"
printf '%s' "$KART_LOCAL_PASSWORD" | gh secret set KART_KEY_PASSWORD --repo "$repo"
gh workflow run android.yml --repo "$repo" --ref main
echo "Yayin derlemesi tetiklendi: https://github.com/$repo/actions"
