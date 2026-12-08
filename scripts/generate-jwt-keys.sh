#!/usr/bin/env bash
# Creates the RSA key pair core-service signs JWTs with: secrets/jwt/private.pem + public.pem
# (git-ignored). Optional in local dev: without keys, core generates an in-memory pair on startup.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DIR="$ROOT/secrets/jwt"
mkdir -p "$DIR"

if [[ -f "$DIR/private.pem" ]]; then
  echo "Keys already exist in $DIR. Delete them first if you want to rotate."
  exit 0
fi

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$DIR/private.pem"
openssl pkey -in "$DIR/private.pem" -pubout -out "$DIR/public.pem"
chmod 600 "$DIR/private.pem"

echo "Created $DIR/private.pem (PKCS#8) and $DIR/public.pem"
echo "In core-service/.env set:"
echo "  JWT_PRIVATE_KEY_PATH=../secrets/jwt/private.pem"
echo "  JWT_PUBLIC_KEY_PATH=../secrets/jwt/public.pem"
