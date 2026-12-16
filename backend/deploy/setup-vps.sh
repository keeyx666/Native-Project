#!/usr/bin/env bash
# Pasang server KeeyX (API + PostgreSQL + HTTPS otomatis) di VPS Ubuntu 22.04/24.04.
# Pakai:  sudo bash setup-vps.sh api.domainmu.com email@kamu.com
# Jalankan dari folder backend/ hasil ekstrak KeeyX.zip (yang berisi docker-compose.yml).
set -euo pipefail

DOMAIN="${1:-}"; EMAIL="${2:-}"
if [ -z "$DOMAIN" ] || [ -z "$EMAIL" ]; then
  echo "Pakai: sudo bash deploy/setup-vps.sh api.domainmu.com email@kamu.com"; exit 1
fi
[ "$(id -u)" = "0" ] || { echo "Jalankan dengan sudo."; exit 1; }
cd "$(dirname "$0")/.."
test -f docker-compose.yml || { echo "docker-compose.yml tidak ada. Jalankan dari folder backend/."; exit 1; }

echo "== 1/6 Paket sistem, Docker, Caddy, firewall"
apt-get update -y
apt-get install -y ca-certificates curl gnupg openssl ufw debian-keyring debian-archive-keyring apt-transport-https
if ! command -v docker >/dev/null; then curl -fsSL https://get.docker.com | sh; fi
if ! command -v caddy >/dev/null; then
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' > /etc/apt/sources.list.d/caddy-stable.list
  apt-get update -y && apt-get install -y caddy
fi
ufw allow OpenSSH >/dev/null; ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null; ufw --force enable >/dev/null

echo "== 2/6 Rahasia server (dibuat sekali, tidak ditimpa)"
mkdir -p secrets && chmod 755 secrets
if [ ! -f secrets/keeyx-vip-private.pem ]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out secrets/keeyx-vip-private.pem
fi
chmod 644 secrets/keeyx-vip-private.pem
PUB_B64=$(openssl pkey -in secrets/keeyx-vip-private.pem -pubout -outform DER | base64 -w0)

if [ ! -f .env ]; then
  cp .env.example .env
  rnd() { openssl rand -hex "$1"; }
  sed -i "s|^OTP_HMAC_SECRET=.*|OTP_HMAC_SECRET=$(rnd 32)|" .env
  sed -i "s|^ADMIN_MFA_ENCRYPTION_KEY=.*|ADMIN_MFA_ENCRYPTION_KEY=$(rnd 32)|" .env
  sed -i "s|^TRUST_PROXY=.*|TRUST_PROXY=true|" .env
  sed -i "s|^MIDTRANS_FINISH_URL=.*|MIDTRANS_FINISH_URL=https://$DOMAIN/payments/finish|" .env
  sed -i "s|^PAYPAL_RETURN_URL=.*|PAYPAL_RETURN_URL=https://$DOMAIN/payments/paypal/return|" .env
  sed -i "s|^PAYPAL_CANCEL_URL=.*|PAYPAL_CANCEL_URL=https://$DOMAIN/payments/paypal/cancel|" .env
  echo "POSTGRES_PASSWORD=$(rnd 24)" >> .env
  chmod 600 .env
fi
set -a; . ./.env; set +a

echo "== 3/6 HTTPS otomatis (Let's Encrypt) untuk $DOMAIN"
cat > /etc/caddy/Caddyfile <<CADDY
{
  email $EMAIL
}
$DOMAIN {
  encode gzip
  reverse_proxy 127.0.0.1:8080
}
CADDY
systemctl enable --now caddy
systemctl reload caddy

echo "== 4/6 Database + API (Docker)"
docker compose up -d --build db
for i in $(seq 1 30); do docker compose exec -T db pg_isready -U keeyx -d keeyx >/dev/null 2>&1 && break; sleep 2; done

echo "== 5/6 Struktur database (migrasi)"
docker compose run --rm --no-deps -e PGSSLMODE=disable api node src/migrate.js

MISSING=""
for k in GOOGLE_WEB_CLIENT_ID SMTP_HOST SMTP_USER SMTP_PASS SMTP_FROM; do
  v="${!k:-}"; case "$v" in ""|*example*|*replace*|your-*) MISSING="$MISSING $k";; esac
done
if [ -n "$MISSING" ]; then
  echo
  echo "!! API belum dinyalakan: isi dulu di $(pwd)/.env ->$MISSING"
  echo "   lalu jalankan:  docker compose up -d --build api"
else
  docker compose up -d --build api
fi

echo "== 6/6 Selesai"
echo
echo "Alamat server     : https://$DOMAIN   (cek: https://$DOMAIN/healthz)"
echo "Webhook Midtrans  : https://$DOMAIN/v1/payments/midtrans/webhook"
echo
echo "Isi di GitHub › Settings › Secrets and variables › Actions › Variables, lalu build APK:"
echo "  KEEYX_API_BASE_URL          = https://$DOMAIN"
echo "  KEEYX_VIP_PUBLIC_KEY_BASE64 = $PUB_B64"
echo
echo "SIMPAN cadangan folder secrets/ dan file .env di tempat aman. Kunci hilang = semua VIP harus diterbitkan ulang."
