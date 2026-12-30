#!/bin/sh
# GitHub webhook'u için ngrok tüneli. Yalnızca sunumda açılır.
#   ngrok/tunel.sh ac      tüneli açar ve dışarıdan yalnızca /github-webhook/ yolunun açık olduğunu doğrular
#   ngrok/tunel.sh kapat   tüneli kapatır
#   ngrok/tunel.sh durum   açık mı, adresi ne?
# Token ngrok'un kendi ayarında, webhook secret'ı Jenkins Credentials'tadır; bu dosyada gizli değer yoktur.
set -eu
cd "$(dirname "$0")"

JENKINS="http://127.0.0.1:8081"
GUNLUK="${TMPDIR:-/tmp}/ydg-ngrok.log"

numara() { pgrep -f "^ngrok http $JENKINS" || true; }
adres()  { curl -s http://127.0.0.1:4040/api/tunnels | sed -n 's/.*"public_url":"\(https:[^"]*\)".*/\1/p'; }
kod()    { curl -s -o /dev/null --max-time 15 -w '%{http_code}' "$@" || true; }

# Var olmayan bir depo için yanlış imzalı push. Secret tanımlı değilse Jenkins bunu 200 ile kabul eder.
yanlis_imza() {
    kod -X POST -H 'Content-Type: application/json' -H 'X-GitHub-Event: push' -H 'X-Hub-Signature-256: sha256=00' \
        -d '{"repository":{"url":"https://github.com/ornek/yok","html_url":"https://github.com/ornek/yok"}}' "$1/github-webhook/"
}

kapat() {
    [ -z "$(numara)" ] || kill $(numara)
    while [ -n "$(numara)" ]; do sleep 1; done
    echo "Tünel kapalı."
}

ac() {
    [ -z "$(numara)" ] || { echo "Tünel zaten açık: $(adres)"; exit 0; }
    [ "$(kod $JENKINS/login)" = 200 ] || { echo "ERROR: Jenkins çalışmıyor; tünel açılmadı"; exit 1; }
    [ "$(yanlis_imza $JENKINS)" = 400 ] || { echo "ERROR: Jenkins yanlış imzayı reddetmiyor (secret tanımlı mı?); tünel açılmadı"; exit 1; }

    nohup ngrok http "$JENKINS" --traffic-policy-file kural.yml --log "$GUNLUK" > /dev/null 2>&1 &
    ADRES=""
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do ADRES=$(adres); [ -z "$ADRES" ] || break; sleep 1; done
    [ -n "$ADRES" ] || { echo "ERROR: tünel açılamadı; günlük: $GUNLUK"; kapat; exit 1; }

    [ "$(kod "$ADRES/login")" = 404 ] && [ "$(yanlis_imza "$ADRES")" = 400 ] \
        || { echo "ERROR: dışarıya açılan yollar beklendiği gibi değil"; kapat; exit 1; }
    echo "Tünel açık. GitHub'daki Payload URL: $ADRES/github-webhook/"
}

case "${1:-}" in
    ac) ac ;;
    kapat) kapat ;;
    durum) if [ -n "$(numara)" ]; then echo "Açık: $(adres)"; else echo "Kapalı."; fi ;;
    *) echo "Kullanım: ngrok/tunel.sh ac | kapat | durum"; exit 1 ;;
esac
