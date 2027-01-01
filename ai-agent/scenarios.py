#!/usr/bin/env python3
"""AI test ajanı, 6b: gereksinimden senaryo üretme ve çalışan API'de deneme (yalnızca Python standart kütüphanesi).

  1. Model (Ollama) yalnızca gereksinim cümlelerini ve sabit işlem/rol listesini görür; kaynak kod görmez.
     Kod veya adres yazmaz, listeden seçerek JSON senaryo üretir. Beklenen sonuç: KABUL veya RED.
  2. Her senaryo denetlenir. Geçersiz senaryo çalıştırılmaz, nedeni rapora yazılır.
  3. Her senaryo kendi yeni cihazını/talebini hazırlar, tek işlemi dener, verinin değişip değişmediğine bakar.
  4. Beklenen ile gerçek karşılaştırılır.

Gerçek sonuç: 2xx = KABUL; 400, 403, 409 = RED; 5xx = sunucu hatası; ötekiler (401, 404 dahil) = beklenmeyen cevap.

Kullanım (uygulama docker compose ile açık, E2E_PASSWORD tanımlı olmalı):
  python3 ai-agent/scenarios.py                      modelle üret, çalıştır
  python3 ai-agent/scenarios.py --save dosya.json    modelin ham senaryolarını da kaydet
  python3 ai-agent/scenarios.py --load dosya.json    modeli çağırma, kayıtlı senaryoları çalıştır
Çıkış kodu: 0 devam (uyuşmazlık olsa bile; model yanılabilir), 1 API 5xx verdi, 2 ajan çalışamadı.
"""
import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime
from itertools import product
from pathlib import Path

sys.dont_write_bytecode = True
import advisor  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
API = "http://localhost:18080"          # yalnızca Docker'daki uygulama; bilerek parametre değil
DEFAULT_OUT = "backend/target/ai-agent-senaryolar.md"
MAX_SCENARIOS = 3                       # işlem başına (her işlem için ayrı model çağrısı)
MODEL_TIMEOUT = 180
MODEL_TOKENS = 1024
REJECTED = (400, 403, 409)              # uygulamanın kural reddi

# ---------- Modele verilenler ----------

ROLES = {"ADMIN": "yönetici", "BT": "BT personeli", "CALISAN": "çalışan"}
ACCOUNTS = {"ADMIN": "serkan.aydemir@itops.local", "BT": "derya.kocak@itops.local", "CALISAN": "emre.yalcin@itops.local"}

# Senaryoların oluşturduğu kayıtların arayüzde görünen adları (modele gitmez).
LAPTOPS = "Dizüstü Bilgisayar"
MODELS = [("Lenovo", "ThinkPad E16"), ("Dell", "Latitude 5450"), ("HP", "EliteBook 640")]
TITLES = ["Kablosuz ağ bağlantısı kopuyor", "E-posta uygulaması açılmıyor", "Harici monitör algılanmıyor"]

ASSET_STATES = {"BOSTA": "cihaz kimseye zimmetli değil",
                "CALISANDA": "cihaz şu anda CALISAN rolündeki kişiye zimmetli",
                "BASKASINDA": "cihaz şu anda başka bir personele zimmetli"}

# Açıklamalar nötrdür: kimin yapabileceğini söylemez, yoksa cevabı modele biz vermiş oluruz.
# "alanlar": senaryoda bulunması gereken ek alanlar ve izin verilen değerleri.
OPERATIONS = {
    "cihaz_zimmetle": {"anlam": "cihazı CALISAN rolündeki kişiye zimmetlemeyi dener",
                       "alanlar": {"cihaz": list(ASSET_STATES)}},
    "cihaz_iade_al": {"anlam": "zimmetli cihazın iadesini almayı dener",
                      "alanlar": {"cihaz": ["CALISANDA", "BASKASINDA"]}},
    "talep_ac": {"anlam": "yeni destek talebi açmayı dener; oncelik VAR ise öncelik de gönderir, "
                          "cihaz YOK değilse talebe o cihazı bağlar",
                 "alanlar": {"oncelik": ["VAR", "YOK"], "cihaz": ["YOK", *ASSET_STATES]}},
    "talep_kapat": {"anlam": "açık bir destek talebini kapatmayı dener; aciklama VAR ise kapanış açıklaması yazar",
                    "alanlar": {"aciklama": ["VAR", "YOK"]}},
    "cihaz_goruntule": {"anlam": "cihazın bilgilerini görüntülemeyi dener", "alanlar": {"cihaz": list(ASSET_STATES)}},
    "konum_degistir": {"anlam": "cihazın konumunu değiştirmeyi dener", "alanlar": {"cihaz": list(ASSET_STATES)}},
}

# Modele yalnızca "cumle" gider; "kaynak" ve "alinti" insanın denetlemesi için rapora yazılır.
REQUIREMENTS = {
    "Zimmet": {
        "islemler": ["cihaz_zimmetle", "cihaz_iade_al"],
        "cumleler": [
            {"cumle": "Zimmet ve iade işlemlerini Admin ve BT personeli yapar; çalışan yapamaz.",
             "kaynak": "docs/VERITABANI_TASARIMI.md bölüm 4 (yetki tablosu)",
             "alinti": "| Cihaz, zimmet, iade, talep atama, bakım, garanti, satın alma | Evet | Evet"},
            {"cumle": "İade yetkisi yalnızca Admin ve BT personelindedir.",
             "kaynak": "CLAUDE.md bölüm 3, Zimmet", "alinti": "İade yetkisi yalnızca Admin/BT."},
            {"cumle": "Bir cihazın aynı anda en fazla bir aktif zimmeti olur.",
             "kaynak": "CLAUDE.md bölüm 3, Zimmet", "alinti": "Bir cihazın aynı anda en fazla bir aktif zimmeti olur."},
        ]},
    "Talep": {
        "islemler": ["talep_ac", "talep_kapat"],
        "cumleler": [
            {"cumle": "Admin, BT personeli ve çalışan destek talebi açabilir.",
             "kaynak": "docs/VERITABANI_TASARIMI.md bölüm 4 (yetki tablosu)",
             "alinti": "| Talep açma, yorum, kendi cihazlarını/zimmetlerini görme | Evet | Evet | Yalnızca kendi verisi |"},
            {"cumle": "Talep önceliğini Admin ve BT personeli belirler; çalışan belirleyemez.",
             "kaynak": "docs/VERITABANI_TASARIMI.md bölüm 4 (yetki tablosu)",
             "alinti": "| Talep önceliği belirleme | Evet | Evet | Hayır |"},
            {"cumle": "Talep bir cihaza bağlanabilir, zorunlu değildir.",
             "kaynak": "CLAUDE.md bölüm 3, Destek talebi", "alinti": "cihaza bağlanabilir (zorunlu değil)"},
            {"cumle": "Çalışan talebe yalnızca kendine zimmetli cihazı bağlayabilir.",
             "kaynak": "CLAUDE.md bölüm 7c", "alinti": "talebe yalnızca kendine zimmetli cihazı bağlar"},
            {"cumle": "Talebi kapatırken kapanış açıklaması zorunludur.",
             "kaynak": "CLAUDE.md bölüm 3, Destek talebi", "alinti": "Kapatırken çözüm/kapanış açıklaması zorunlu."},
            {"cumle": "Talebi Admin ve BT personeli kapatır.",
             "kaynak": "CLAUDE.md bölüm 2 (Admin: her şey; BT Personeli)", "alinti": "talep çözme/kapatma"},
        ]},
    "Yetki": {
        "islemler": ["cihaz_goruntule", "konum_degistir"],
        "cumleler": [
            {"cumle": "Admin ve BT personeli bütün cihazları görebilir.",
             "kaynak": "CLAUDE.md bölüm 2 (Admin: her şey; BT Personeli)",
             "alinti": "kurum genelinde cihaz ve talep yönetimi"},
            {"cumle": "Çalışan yalnızca kendisine zimmetli cihazları görebilir; başkasının verisini göremez.",
             "kaynak": "CLAUDE.md bölüm 2, Çalışan", "alinti": "Başkasının verisini göremez."},
            {"cumle": "Cihaz konumunu yalnızca Admin değiştirebilir.",
             "kaynak": "CLAUDE.md bölüm 2, Admin", "alinti": "cihaz konumu değiştirme (yalnızca Admin)"},
        ]},
}

SYSTEM = ("Sen bir yazılım test uzmanısın. Sana bir uygulamanın gereksinim cümleleri ve deneyebileceğin işlemler verilecek. "
          "Yalnızca listedeki işlem, rol ve değerlerden seçerek test senaryosu yaz. Beklenen sonucu yalnızca gereksinim "
          "cümlelerinden çıkar: işleme izin varsa KABUL, izin yoksa veya kural bozuluyorsa RED. "
          "Hem KABUL hem RED beklenen senaryolar yaz; aynı senaryoyu tekrarlama. Cevabı yalnızca istenen JSON biçiminde ver.")


def user_prompt(requirement, name):
    op = OPERATIONS[name]
    fields = "; ".join(f"{field}: {' / '.join(values)}" for field, values in op["alanlar"].items())
    lines = ["Gereksinimler:"]
    lines += [f"{n}. {s['cumle']}" for n, s in enumerate(requirement["cumleler"], 1)]
    lines += ["", "İşlem:", f"- {name}: {op['anlam']}. Alanlar: {fields}"]
    lines += ["", "rol, işlemi deneyen kişidir: " + ", ".join(f"{k} = {v}" for k, v in ROLES.items()) + ".",
              "Cihaz durumları: " + "; ".join(f"{k} = {v}" for k, v in ASSET_STATES.items()) + ".", "",
              f"Bu işlemle ilgili gereksinimleri sınayan {MAX_SCENARIOS} farklı senaryo yaz. "
              "gereksinim: dayandığı cümlenin numarası. gerekce: beklenen sonucun tek cümlelik nedeni."]
    return "\n".join(lines)


def answer_schema(requirement, name):
    """Ollama'ya verilen JSON şeması: yalnızca bu işlem, kendi alanları ve izinli değerleri."""
    fields = {"gereksinim": {"type": "integer", "enum": list(range(1, len(requirement["cumleler"]) + 1))},
              "islem": {"type": "string", "enum": [name]},
              "rol": {"type": "string", "enum": list(ROLES)}}
    fields |= {f: {"type": "string", "enum": values} for f, values in OPERATIONS[name]["alanlar"].items()}
    fields |= {"gerekce": {"type": "string"}, "beklenen": {"type": "string", "enum": ["KABUL", "RED"]}}
    item = {"type": "object", "properties": fields, "required": list(fields)}
    return {"type": "object", "required": ["senaryolar"],
            "properties": {"senaryolar": {"type": "array", "maxItems": MAX_SCENARIOS, "items": item}}}


# ---------- Model ----------

def generate(url):
    """Her işlem için bir model çağrısı. Dönüş: ({gereksinim adı: ham senaryo listesi}, notlar)."""
    raw, notes = {}, []
    for name, op in [(name, op) for name, requirement in REQUIREMENTS.items() for op in requirement["islemler"]]:
        requirement = REQUIREMENTS[name]
        body = {"model": advisor.MODEL, "stream": False, "format": answer_schema(requirement, op),
                "options": {"temperature": 0, "seed": 42, "num_ctx": advisor.NUM_CTX, "num_predict": MODEL_TOKENS},
                "messages": [{"role": "system", "content": SYSTEM},
                             {"role": "user", "content": user_prompt(requirement, op)}]}
        print(f"Model çağrılıyor: {op}", flush=True)
        started = time.monotonic()
        try:
            answer = advisor._post(url, "/api/chat", body, MODEL_TIMEOUT)
        except Exception as e:      # model arızası uygulama hatası değildir; kalan çağrılar yapılmaz
            notes.append(f"{op}: senaryo alınamadı, kalan çağrılar yapılmadı. {advisor._call_error(e, url, MODEL_TIMEOUT)}")
            break
        try:
            scenarios = json.loads(answer["message"]["content"])["senaryolar"]
            raw.setdefault(name, []).extend(scenarios)
            notes.append(f"{op}: {len(scenarios)} senaryo, {time.monotonic() - started:.0f} sn, "
                         f"{answer.get('eval_count')} token.")
        except (KeyError, TypeError, ValueError):
            notes.append(f"{op}: modelin cevabı bozuk JSON, senaryo alınamadı.")
    notes.append(advisor.unload(url))
    return raw, notes


# ---------- Denetim ----------

def invalid_reason(scenario, requirement):
    """Senaryo çalıştırılamazsa nedenini, geçerliyse None döndürür."""
    if not isinstance(scenario, dict):
        return "senaryo bir JSON nesnesi değil"
    name = scenario.get("islem")
    if name not in requirement["islemler"]:
        return f"listede olmayan işlem: {name}"
    allowed = {"gereksinim": list(range(1, len(requirement["cumleler"]) + 1)), "islem": [name], "rol": list(ROLES),
               **OPERATIONS[name]["alanlar"], "beklenen": ["KABUL", "RED"]}
    for field, values in allowed.items():
        if field not in scenario:
            return f"eksik alan: {field}"
        if scenario[field] not in values:
            return f"geçersiz değer: {field} = {scenario[field]}"
    extra = set(scenario) - set(allowed) - {"gerekce"}
    if extra:
        return f"bilinmeyen alan: {', '.join(sorted(extra))}"
    return None


def action_key(scenario):
    """Senaryonun yaptığı iş; gerekçe, cümle numarası ve beklenti hariç. Tekrarı bulmak için."""
    return tuple(scenario[f] for f in ("islem", "rol", *OPERATIONS[scenario["islem"]]["alanlar"]))


def split_scenarios(raw):
    """Dönüş: (geçerliler [(gereksinim adı, senaryo)], geçersizler [(gereksinim adı, senaryo, neden)])."""
    valid, invalid, seen = [], [], set()
    for name, scenarios in raw.items():
        if name not in REQUIREMENTS or not isinstance(scenarios, list):
            invalid.append((name, scenarios, "bilinmeyen gereksinim adı veya liste değil"))
            continue
        for scenario in scenarios:
            reason = invalid_reason(scenario, REQUIREMENTS[name])
            if reason is None and action_key(scenario) in seen:
                reason = "tekrar: aynı işlem, rol ve durum daha önce var"
            elif reason is None and sum(s["islem"] == scenario["islem"] for _, s in valid) >= MAX_SCENARIOS:
                reason = f"işlem başına {MAX_SCENARIOS} senaryo sınırı aşıldı"
            if reason:
                invalid.append((name, scenario, reason))
            else:
                seen.add(action_key(scenario))
                valid.append((name, scenario))
    return valid, invalid


# ---------- API ----------

class AgentError(Exception):
    """API'ye ulaşılamadı veya hazırlık yapılamadı (çıkış kodu 2)."""


class NoRedirect(urllib.request.HTTPRedirectHandler):
    """Yönlendirme izlenmez: istek başka bir adrese gidemez."""
    def redirect_request(self, *args):
        return None


OPENER = urllib.request.build_opener(NoRedirect, urllib.request.ProxyHandler({}))


def call(method, path, token=None, body=None):
    """Tek HTTP isteği. Dönüş: (durum kodu, JSON gövde veya None)."""
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    request = urllib.request.Request(API + "/api/v1" + path, method=method, headers=headers,
                                     data=None if body is None else json.dumps(body).encode())
    try:
        with OPENER.open(request, timeout=30) as response:
            status, text = response.status, response.read()
    except urllib.error.HTTPError as e:
        status, text = e.code, e.read()
    except OSError as e:
        raise AgentError(f"API'ye ulaşılamadı ({method} {path}): {e}") from e
    try:
        return status, json.loads(text)
    except ValueError:
        return status, None


def need(method, path, token=None, body=None):
    """Hazırlık veya kontrol isteği: başarılı olmak zorunda."""
    status, data = call(method, path, token, body)
    if not 200 <= status < 300:
        raise AgentError(f"hazırlık isteği başarısız: {method} {path} -> {status}")
    return data


class Runner:
    """Senaryoları test hesaplarıyla (docker/db/e2e_users.sql) çalıştırır. Hazırlığı ve veri kontrolünü ADMIN yapar."""

    def __init__(self, password):
        self.tokens, self.employees = {}, {}
        for role, email in ACCOUNTS.items():
            self.tokens[role] = need("POST", "/auth/login", body={"email": email, "password": password})["accessToken"]
            self.employees[role] = need("GET", "/auth/me", self.tokens[role])["employeeId"]
        self.admin = self.tokens["ADMIN"]
        categories = need("GET", "/asset-categories", self.admin)
        self.category = next((c for c in categories if c["name"] == LAPTOPS), categories[0])["categoryId"]
        self.stamp = f"{datetime.now():%y%m%d-%H%M%S}"     # her çalıştırmada benzersiz etiket ve başlık
        self.count = 0

    def new_asset(self, state):
        """İstenen durumda yeni cihaz. Dönüş: (cihaz id, zimmet id veya None)."""
        brand, model = MODELS[self.count % len(MODELS)]
        asset = need("POST", "/assets", self.admin, {"assetTag": f"LT-{self.stamp}-{self.count:02d}", "brand": brand,
                                                     "model": model, "categoryId": self.category})["assetId"]
        if state == "BOSTA":
            return asset, None
        holder = self.employees["CALISAN" if state == "CALISANDA" else "BT"]
        return asset, need("POST", "/assignments", self.admin, {"assetId": asset, "employeeId": holder})["assignmentId"]

    def asset_data(self, asset):
        """Cihazın değişebilecek verisi: durum, zimmetler, konumlar."""
        return (need("GET", f"/assets/{asset}", self.admin)["status"],
                [(a["assignmentId"], a["returnedAt"]) for a in need("GET", f"/assets/{asset}/assignments", self.admin)],
                [place["locationId"] for place in need("GET", f"/assets/{asset}/locations", self.admin)])

    def prepare(self, s):
        """Senaryonun verisini hazırlar. Dönüş: (yöntem, yol, gövde, veriyi okuyan fonksiyon)."""
        self.count += 1
        op = s["islem"]
        title = f"{TITLES[self.count % len(TITLES)]} ({self.stamp}-{self.count:02d})"
        if op == "talep_kapat":
            ticket = need("POST", "/tickets", self.admin, {"title": title})["ticket"]["ticketId"]
            body = {"status": "CLOSED"} | ({"note": "Sorun giderildi, kullanıcı onayladı"} if s["aciklama"] == "VAR" else {})
            return "PATCH", f"/tickets/{ticket}/status", body, \
                lambda: need("GET", f"/tickets/{ticket}", self.admin)["ticket"]["status"]

        asset, assignment = (None, None) if s["cihaz"] == "YOK" else self.new_asset(s["cihaz"])
        if op == "talep_ac":
            body = {"title": title} | ({"priority": "HIGH"} if s["oncelik"] == "VAR" else {}) \
                | ({"assetId": asset} if asset else {})
            query = "/tickets?q=" + urllib.parse.quote(title)
            return "POST", "/tickets", body, lambda: need("GET", query, self.admin)["totalElements"]

        request = {
            "cihaz_zimmetle": ("POST", "/assignments", {"assetId": asset, "employeeId": self.employees["CALISAN"]}),
            "cihaz_iade_al": ("POST", f"/assignments/{assignment}/return", {"returnCondition": "GOOD"}),
            "cihaz_goruntule": ("GET", f"/assets/{asset}", None),
            "konum_degistir": ("POST", f"/assets/{asset}/locations", {"building": "Merkez Bina", "floor": "2", "room": "Toplantı Odası"}),
        }[op]
        return *request, lambda: self.asset_data(asset)

    def run(self, scenario):
        """Dönüş: rapora yazılacak sonuç sözlüğü."""
        method, path, body, read_data = self.prepare(scenario)
        before = read_data()
        status, answer = call(method, path, self.tokens[scenario["rol"]], body)
        changed = read_data() != before
        message = answer.get("message", "") if isinstance(answer, dict) else ""
        return {"istek": f"{method} {path}", "kod": status, "mesaj": message or "",
                **judge(scenario, status, changed)}


def judge(scenario, status, changed):
    """Beklenen ile gerçeği karşılaştırır. Yalnızca 5xx hattı durdurur."""
    check = "Beklenmeyen {}, insan kontrol etmeli"
    if status >= 500:
        return {"gercek": "5xx", "sonuc": "SUNUCU HATASI", "not": "geçerli bir isteğin cevabı 5xx olamaz"}
    if 200 <= status < 300:
        actual = "KABUL"
    elif status in REJECTED:
        actual = "RED"
    else:
        return {"gercek": "?", "sonuc": check.format("cevap"),
                "not": f"{status} kural reddi (400, 403, 409) sayılmaz" + ("; veri değişti" if changed else "")}
    if actual != scenario["beklenen"]:
        return {"gercek": actual, "sonuc": check.format("davranış"), "not": "beklenen ile gerçek farklı"}
    should_change = actual == "KABUL" and scenario["islem"] != "cihaz_goruntule"
    if changed != should_change:
        return {"gercek": actual, "sonuc": check.format("davranış"),
                "not": "istek kabul edildi ama veri değişmedi" if should_change else "veri değişmemeliydi, değişti"}
    return {"gercek": actual, "sonuc": "Uyumlu", "not": ""}


# ---------- Rapor ----------

def cell(text):
    return str(text).replace("|", "\\|").replace("\n", " ")


def describe(scenario):
    if not isinstance(scenario, dict):
        return str(scenario)
    return ", ".join(f"{k}={v}" for k, v in scenario.items() if k not in ("gereksinim", "gerekce", "beklenen"))


def untried(results):
    """Sabit listedeki geçerli rol × işlem × durum birleşimlerinden denenmeyenler (yalnızca bilgi).
    Dönüş: (hiç denenmeyen roller, tablo satırları [(işlem, rol, denenen, toplam, denenmeyen durumlar)])."""
    tried = {action_key(s) for _, s, _ in results}
    rows = []
    for op, role in product(OPERATIONS, ROLES):
        fields = OPERATIONS[op]["alanlar"]
        states = list(product(*fields.values()))
        missing = [", ".join(f"{f}={v}" for f, v in zip(fields, state)) for state in states if (op, role, *state) not in tried]
        rows.append((op, role, len(states) - len(missing), len(states), missing))
    return [role for role in ROLES if not any(key[1] == role for key in tried)], rows


def untried_summary(results):
    roles, rows = untried(results)
    total = sum(row[3] for row in rows)
    text = f"{total} geçerli birleşimden {sum(row[2] for row in rows)} tanesi denendi."
    return (f"Hiç denenmeyen rol: {', '.join(roles)}. " if roles else "") + text


def write_report(out, summary, results, invalid, notes):
    lines = ["# AI Test Ajanı Raporu, 6b: senaryolar", "", f"Tarih: {datetime.now():%d.%m.%Y %H:%M}", "", f"**{summary}**", "",
             "> Senaryoları ve beklenen sonuçları model yazdı, doğrulanmadı. Uyuşmazlık uygulama hatası da olabilir, "
             "modelin yanlış beklentisi de; hattı durdurmaz. Hattı yalnızca 5xx veya ajanın çalışamaması durdurur.", "",
             "## Çalıştırılan senaryolar", "",
             "| # | Gereksinim | Senaryo | Beklenen | Gerçek | Kod ve mesaj | Sonuç | Modelin gerekçesi |", "|---|---|---|---|---|---|---|---|"]
    for n, (name, s, r) in enumerate(results, 1):
        result = r["sonuc"] + (f" ({r['not']})" if r["not"] else "")
        lines.append("| " + " | ".join(map(cell, (n, f"{name} {s['gereksinim']}", describe(s), s["beklenen"], r["gercek"],
                                                  f"{r['kod']} {r['mesaj']}", result, s.get("gerekce", "")))) + " |")
    lines += ["", "## Geçersiz sayılan senaryolar (çalıştırılmadı)", ""]
    lines += [f"- {name}: `{describe(s)}`. Neden: {reason}" for name, s, reason in invalid] or ["Yok."]
    lines += ["", "## Denenmeyen durumlar", "", f"**{untried_summary(results)}**", "",
              "Yalnızca bilgi; çıkış kodunu değiştirmez.", "",
              "| İşlem | Rol | Denenen | Denenmeyen durumlar |", "|---|---|---|---|"]
    lines += [f"| {op} | {role} | {done}/{total} | {'; '.join(missing) or '-'} |"
              for op, role, done, total, missing in untried(results)[1]]
    lines += ["", "## Gereksinimlerin kaynağı", "", "| No | Modele giden cümle | Kaynak | Belgedeki ifade |", "|---|---|---|---|"]
    lines += [f"| {name} {n} | {s['cumle']} | {s['kaynak']} | {cell(s['alinti'])} |"
              for name, requirement in REQUIREMENTS.items() for n, s in enumerate(requirement["cumleler"], 1)]
    lines += ["", "## Model", "", *(f"- {note}" for note in notes)]
    path = ROOT / out
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


# ---------- Akış ----------

def main():
    parser = argparse.ArgumentParser(description="AI test ajanı, 6b: senaryo üretme ve çalıştırma")
    parser.add_argument("--save", help="modelin ham senaryolarını bu dosyaya yaz")
    parser.add_argument("--load", help="modeli çağırma, bu dosyadaki senaryoları kullan")
    parser.add_argument("--out", default=DEFAULT_OUT, help="Markdown rapor dosyası")
    parser.add_argument("--ollama-url", default="http://127.0.0.1:11434")
    args = parser.parse_args()

    if args.load:
        raw, notes = json.loads(Path(args.load).read_text(encoding="utf-8")), [f"Model çağrılmadı; senaryolar: {args.load}"]
    else:
        raw, notes = generate(args.ollama_url)
    if args.save:
        Path(args.save).write_text(json.dumps(raw, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    valid, invalid = split_scenarios(raw)

    results, error = [], None
    if valid:
        try:
            password = os.environ.get("E2E_PASSWORD")
            if not password:
                raise AgentError("E2E_PASSWORD tanımlı değil")
            runner = Runner(password)
            for name, scenario in valid:
                results.append((name, scenario, runner.run(scenario)))
        except AgentError as e:
            error = str(e)

    server_errors = sum(r["sonuc"] == "SUNUCU HATASI" for _, _, r in results)
    unexpected = sum(r["sonuc"].startswith("Beklenmeyen") for _, _, r in results)
    exit_code = 1 if server_errors else 2 if error else 0
    if not valid:
        summary = "6b hiçbir senaryo çalıştırmadı: geçerli senaryo yok."
    else:
        summary = (f"{len(results)}/{len(valid)} senaryo çalıştı: {len(results) - unexpected - server_errors} uyumlu, "
                   f"{unexpected} insan kontrolü bekliyor, {server_errors} sunucu hatası; {len(invalid)} senaryo geçersiz.")
    if error:
        summary += f" Ajan çalışamadı: {error}."
    summary += f" Çıkış kodu {exit_code}."

    for n, (name, s, r) in enumerate(results, 1):
        print(f"{n:2} [{r['sonuc']}] {name}: {describe(s)} | beklenen {s['beklenen']}, gerçek {r['gercek']} ({r['kod']}) {r['not']}")
    for name, s, reason in invalid:
        print(f"   [GEÇERSİZ] {name}: {describe(s)} | {reason}")
    for note in notes:
        print(f"   {note}")
    print(f"Denenmeyen durumlar (bilgi): {untried_summary(results)}")
    print(summary)
    write_report(args.out, summary, results, invalid, notes)
    print(f"Rapor: {args.out}")
    return exit_code


if __name__ == "__main__":
    sys.exit(main())
