# Windows (PowerShell 7.4+): creates secrets/jwt/private.pem + public.pem for core-service.
# Run from the repo root:  pwsh ./scripts/generate-jwt-keys.ps1
$ErrorActionPreference = 'Stop'

$root = Split-Path $PSScriptRoot -Parent
$dir = Join-Path $root 'secrets/jwt'
New-Item -ItemType Directory -Force -Path $dir | Out-Null

$privatePath = Join-Path $dir 'private.pem'
if (Test-Path $privatePath) {
    Write-Host "Keys already exist in $dir. Delete them first if you want to rotate."
    exit 0
}

$rsa = [System.Security.Cryptography.RSA]::Create(2048)
Set-Content -Path $privatePath -Value $rsa.ExportPkcs8PrivateKeyPem() -NoNewline
Set-Content -Path (Join-Path $dir 'public.pem') -Value $rsa.ExportSubjectPublicKeyInfoPem() -NoNewline

Write-Host "Created $dir/private.pem and public.pem"
Write-Host "AES key for APP_ENCRYPTION_KEY (copy into core-service/.env):"
Write-Host ([Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)))
