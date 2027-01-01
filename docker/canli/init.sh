#!/bin/sh
# Canlı veritabanı ilk kez kurulurken bir kez çalışır (/docker-entrypoint-initdb.d).
# Şema (01-05) + bir departman + ilk yönetici. Örnek veri ve test hesapları (docker/db/e2e_users.sql) bilerek yok.
# Herhangi bir hatada kurulum durur (set -e, ON_ERROR_STOP).
set -e

PSQL="psql -v ON_ERROR_STOP=1 --username postgres --quiet"

echo "== iots_manager oluşturuluyor"
$PSQL --dbname postgres -c "CREATE DATABASE iots_manager"
for f in 01_schema 02_indexes 03_views 04_functions 05_triggers; do
    $PSQL --dbname iots_manager -f "/sql/$f.sql"
done

# Geçici parolanın bcrypt özeti burada üretilir; parolanın kendisi veritabanına yazılmaz.
# pgcrypto yalnızca varsayılan "postgres" veritabanında açılır, uygulama şemasına eklenmez.
echo "== İlk yönetici"
$PSQL --dbname postgres -c "CREATE EXTENSION IF NOT EXISTS pgcrypto"
ADMIN_HASH=$($PSQL --dbname postgres -tA -v pw="$CANLI_ADMIN_PASSWORD" <<'SQL'
SELECT crypt(:'pw', gen_salt('bf', 10));
SQL
)
$PSQL --dbname iots_manager -v admin_hash="$ADMIN_HASH" -f /canli/ilk_yonetici.sql

echo "== Canlı kurulum tamam"
