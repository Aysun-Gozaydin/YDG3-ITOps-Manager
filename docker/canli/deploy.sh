#!/bin/sh
# Deploy: testlerden geçen imajı canlı ortama (docker-compose.canli.yml) kurar ve doğrular.
# Doğrulama kalırsa önceki sürüme döner. Jenkins'in "Deploy" aşaması çalıştırır.
#
# Gerekli ortam değişkenleri: CANLI_POSTGRES_PASSWORD, CANLI_JWT_SECRET, CANLI_ADMIN_PASSWORD, BUILD_NUMBER
# Yalnızca yerel deneme için: CANLI_PROJE, CANLI_PORT, API_IMAJ (test konteynerininki yerine başka imaj)
# Çıkış kodu: 0 yeni sürüm canlıda; 1 dağıtım kaldı (varsa önceki sürüm yeniden çalışıyor).
set -eu
echo "ERROR: deneme dalı canlıya dağıtım yapmaz"; exit 1   # DENEME DALI: ikinci kilit
cd "$(dirname "$0")/../.."

PROJE="${CANLI_PROJE:-ydg-canli}"
ADRES="http://127.0.0.1:${CANLI_PORT:-25173}"
YENI="build-${BUILD_NUMBER:?BUILD_NUMBER tanımlı olmalı}-$(git rev-parse --short=7 HEAD)"

canli() { docker compose -f docker-compose.canli.yml "$@"; }
hata()  { echo "ERROR: $*"; }

# Bir projedeki servisin konteyner kimliği (çalışmıyorsa boş).
konteyner() { docker ps -q --filter "label=com.docker.compose.project=$1" --filter "label=com.docker.compose.service=$2"; }

# Verilen sürümü başlatır; API sağlıklı olana kadar bekler.
# --force-recreate web için de gerekli: nginx, API'nin adresini yalnızca açılışta öğrenir.
baslat() {
    echo "== $1 başlatılıyor"
    SURUM="$1" canli up -d --no-build --no-deps --force-recreate --wait --wait-timeout 120 api web
}

# Üç kontrol: çalışan imaj doğru mu, sağlık adresi UP mı, web sayfası geliyor mu (son ikisi kullanıcının adresinden).
dogrula() {
    for servis in api web; do
        beklenen=$(docker image inspect -f '{{.Id}}' "ydg-itops-$servis:$1") || return 1
        calisan=$(docker inspect -f '{{.Image}}' "$(konteyner "$PROJE" $servis)") || return 1
        [ "$calisan" = "$beklenen" ] || { hata "$servis yanlış imajı çalıştırıyor: $calisan"; return 1; }
        echo "   $servis imajı: $calisan"
    done
    curl -fsS --max-time 10 "$ADRES/api/health" | grep '"status":"UP"' || { hata "sağlık adresi UP dönmedi"; return 1; }
    curl -fsS --max-time 10 "$ADRES/" | grep -q 'id="root"' || { hata "web sayfası açılmadı"; return 1; }
    echo "   web sayfası açılıyor: $ADRES"
}

# ---------- 1. Hazırlık ----------

[ "${#CANLI_JWT_SECRET}" -ge 32 ] || { hata "CANLI_JWT_SECRET en az 32 karakter olmalı"; exit 1; }
[ "${#CANLI_ADMIN_PASSWORD}" -ge 8 ] || { hata "CANLI_ADMIN_PASSWORD en az 8 karakter olmalı"; exit 1; }

# Testlerin üzerinde koştuğu konteynerlerin imajı etiketlenir; hiçbir şey yeniden derlenmez.
TEST_API=$(konteyner ydg-itops api); TEST_WEB=$(konteyner ydg-itops web)
[ -n "$TEST_API" ] && [ -n "$TEST_WEB" ] || { hata "test ortamı çalışmıyor; dağıtılacak imaj bulunamadı"; exit 1; }
docker tag "${API_IMAJ:-$(docker inspect -f '{{.Image}}' "$TEST_API")}" "ydg-itops-api:$YENI"
docker tag "$(docker inspect -f '{{.Image}}' "$TEST_WEB")" "ydg-itops-web:$YENI"

ESKI_API=$(konteyner "$PROJE" api)
ESKI=""
[ -z "$ESKI_API" ] || ESKI=$(docker inspect -f '{{.Config.Image}}' "$ESKI_API" | cut -d: -f2)
echo "== Yeni sürüm: $YENI, canlıdaki sürüm: ${ESKI:-yok (ilk dağıtım)}"

# ---------- 2. Veritabanı (kalıcı; yalnızca ilk dağıtımda kurulur) ----------

docker volume create "${PROJE}_db-data" > /dev/null
SURUM="$YENI" canli up -d --wait --wait-timeout 120 db

# ---------- 3. Yeni sürüm ve doğrulama ----------

if baslat "$YENI" && dogrula "$YENI"; then
    echo "== Dağıtım başarılı: $YENI canlıda"
    exit 0
fi

# ---------- 4. Geri dönüş ----------

hata "$YENI canlıda doğrulanamadı. API günlüğündeki hatalar:"
SURUM="$YENI" canli logs --no-log-prefix api | grep -E '^(Caused by: )?[a-z][A-Za-z0-9_.$]*(Exception|Error)\b' | sort -u | head -5 || true

if [ -z "$ESKI" ]; then
    SURUM="$YENI" canli rm -sf api web
    hata "dönülecek önceki sürüm yok; canlı API ve web durduruldu, veritabanı duruyor"
elif baslat "$ESKI" && dogrula "$ESKI"; then
    echo "== Geri dönüldü: $ESKI yeniden canlıda"
else
    hata "geri dönüş de kaldı ($ESKI); canlı ortam elle incelenmeli"
fi
exit 1
