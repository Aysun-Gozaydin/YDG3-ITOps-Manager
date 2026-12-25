#!/bin/sh
# PostgreSQL konteyneri ilk kez kurulurken bir kez çalışır (/docker-entrypoint-initdb.d).
#   iots_manager       : şema (01-05) + örnek veri (06) + Selenium test kullanıcıları
#   iots_manager_test  : yalnızca şema (01-05); entegrasyon testleri kendi verisini yazıp geri alır
# Herhangi bir SQL hatasında kurulum durur (set -e, ON_ERROR_STOP).
set -e

PSQL="psql -v ON_ERROR_STOP=1 --username postgres --quiet"

for db in iots_manager iots_manager_test; do
    echo "== $db oluşturuluyor"
    $PSQL --dbname postgres -c "CREATE DATABASE $db"
    for f in 01_schema 02_indexes 03_views 04_functions 05_triggers; do
        $PSQL --dbname "$db" -f "/sql/$f.sql"
    done
done

echo "== iots_manager: örnek veri"
$PSQL --dbname iots_manager -f /sql/06_sample_data.sql

# E2E parolasının bcrypt hash'i burada üretilir; ne parola ne hash repoda durur.
# pgcrypto yalnızca varsayılan "postgres" veritabanında açılır, uygulama şemasına eklenmez.
echo "== iots_manager: Selenium test kullanıcıları"
$PSQL --dbname postgres -c "CREATE EXTENSION IF NOT EXISTS pgcrypto"
E2E_HASH=$($PSQL --dbname postgres -tA -v pw="$E2E_PASSWORD" <<'SQL'
SELECT crypt(:'pw', gen_salt('bf', 10));
SQL
)
$PSQL --dbname iots_manager -v e2e_hash="$E2E_HASH" -f /e2e/e2e_users.sql

echo "== Kurulum tamam"
