# Run locally on Windows with Java 17 and GitHub CLI. Never commit the keystore.
param([string]$KeystorePath = "$HOME\kart-release.p12", [string]$Alias = "kart-release")
$ErrorActionPreference = "Stop"
$repo = "muhammedyusufolgun/kart"
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw "Install GitHub CLI (gh) first." }
if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) { throw "Install JDK 17 first." }
gh auth status
if ($LASTEXITCODE -ne 0) { throw "Run gh auth login first." }
$secure = Read-Host "Keystore password (at least 12 characters; keep a backup)" -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
  $env:KART_LOCAL_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
  if ($env:KART_LOCAL_PASSWORD.Length -lt 12) { throw "Password too short." }
  if (-not (Test-Path -LiteralPath $KeystorePath)) {
    keytool -genkeypair -keystore "$KeystorePath" -storetype PKCS12 -storepass:env KART_LOCAL_PASSWORD -keypass:env KART_LOCAL_PASSWORD -alias "$Alias" -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Kart Release"
    if ($LASTEXITCODE -ne 0) { throw "Keystore generation failed." }
  }
  keytool -list -keystore "$KeystorePath" -storepass:env KART_LOCAL_PASSWORD -alias "$Alias"
  if ($LASTEXITCODE -ne 0) { throw "Existing key could not be verified." }
  $pairs = @{KART_KEYSTORE_BASE64=[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path -LiteralPath $KeystorePath).Path)); KART_STORE_PASSWORD=$env:KART_LOCAL_PASSWORD; KART_KEY_ALIAS=$Alias; KART_KEY_PASSWORD=$env:KART_LOCAL_PASSWORD}
  foreach ($name in $pairs.Keys) {
    $pairs[$name] | gh secret set $name --repo $repo
    if ($LASTEXITCODE -ne 0) { throw "Secret upload failed: $name" }
  }
  gh workflow run android.yml --repo $repo --ref main
  if ($LASTEXITCODE -ne 0) { throw "Workflow dispatch failed." }
  Write-Host "Keep a private backup of $KeystorePath and its password. Never share them."
} finally {
  Remove-Item Env:KART_LOCAL_PASSWORD -ErrorAction SilentlyContinue
  [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
}
