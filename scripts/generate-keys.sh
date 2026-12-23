#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$root/keys/software" "$root/keys/taxpayer"
openssl genrsa -out "$root/keys/software/demo-private.pem" 2048
openssl rsa -in "$root/keys/software/demo-private.pem" -pubout -out "$root/keys/software/demo.pem"
openssl genrsa -out "$root/keys/taxpayer/5000000000-private.pem" 2048
openssl rsa -in "$root/keys/taxpayer/5000000000-private.pem" -pubout -out "$root/keys/taxpayer/5000000000.pem"
echo "Public keys written under $root/keys. Private keys stay local and are gitignored."
