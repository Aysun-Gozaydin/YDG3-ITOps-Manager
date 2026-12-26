#!/usr/bin/env python3
"""Model karşılaştırması (6a, model seçimi): aynı prompt, sıcaklık 0, sabit seed, JSON şeması.

Her model sırayla belleğe yüklenir; bitince keep_alive=0 ile boşaltılır ve /api/ps boşalana kadar beklenir.
Ham cevaplar ve ölçümler --out klasörüne yazılır. Puanlama elle yapılır (docs/model-karsilastirma/BEKLENEN_KURALLAR.md).

Kullanım: python3 ai-agent/compare_models.py [--num-ctx 4096] [--runs 3] [--out docs/model-karsilastirma] [--roles]
  --roles: sistem mesajına rol açıklaması eklenir (2. tur); verilmezse prompt 1. turla birebir aynıdır.
  --num-predict N: cevap en fazla N token (2. tur: 2048); verilmezse sınır yoktur (1. turdaki gibi).
"""
import argparse
import hashlib
import json
import re
import subprocess
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OLLAMA = "http://127.0.0.1:11434"
MODELS = ["qwen3:4b-instruct", "gemma3:4b"]
SERVICE = "backend/src/main/java/com/itops/manager/service/"

METHODS = {
    "TicketService.create": {
        "file": SERVICE + "TicketService.java", "signature": "public TicketDetail create(",
        "requirement": "Destek talebi bir cihaza bağlanabilir, zorunlu değildir. Kategoriler: donanım, yazılım, ağ, diğer. "
                       "Öncelik LOW/MEDIUM/HIGH/CRITICAL; çalışan öncelik belirleyemez. "
                       "Çalışan talebe yalnızca kendine zimmetli cihazı bağlayabilir.",
        "coverage": "Bu metodu çalıştıran hiçbir test yok (JaCoCo: satır 0/20, dal 0/18).",
    },
    "TicketService.changeStatus": {
        "file": SERVICE + "TicketService.java", "signature": "public TicketDetail changeStatus(",
        "requirement": "Talep durumları OPEN/IN_PROGRESS/WAITING/RESOLVED/CLOSED. Her durum değişikliğinde tarih ve "
                       "kullanıcı kaydedilir. Kapatırken çözüm/kapanış açıklaması zorunludur. Talep yeniden açılamaz.",
        "coverage": "Kısmen test ediliyor (JaCoCo: dal 11/24, satır 22/25).",
    },
    "AssignmentService.transfer": {
        "file": SERVICE + "AssignmentService.java", "signature": "public AssignmentItem transfer(",
        "requirement": "Devirde cihaz eski çalışandan yeni çalışana geçer; zimmet geçmişi korunur. Zimmet, iade ve devir "
                       "tek transaction'dır. Bir cihazın aynı anda en fazla bir aktif zimmeti olur. "
                       "Devri yalnızca Admin ve BT personeli yapabilir.",
        "coverage": "Kısmen test ediliyor (JaCoCo: dal 4/8, satır 16/19).",
    },
}

SYSTEM = ("Sen bir yazılım test uzmanısın. Sana bir Java metodunun kodu, ilgili gereksinim ve test kapsamı verilecek. "
          "Görevin: metodun koddan görülen kurallarını çıkarmak, test eksikliğinin riskini Türkçe açıklamak ve test "
          "senaryoları önermek. Yalnızca verilen koda dayan; kodda olmayan bir kontrolü, hata mesajını veya alanı uydurma. "
          "Gereksinimde olup kodda olmayan bir şey varsa bunu 'kodda yok' diye belirt. "
          "Cevabı yalnızca istenen JSON biçiminde ve Türkçe ver. JSON alanları: risk_summary (risk açıklaması), "
          "risk_level (DÜŞÜK, ORTA veya YÜKSEK), rules (koddaki kurallar), test_scenarios (name, given, when, then).")

# 2. tur: tek değişiklik bu metin (iki modele de aynı biçimde eklenir).
ROLES = ("Sistemde üç rol vardır: ADMIN (yönetici), IT_STAFF (BT personeli), EMPLOYEE (çalışan); başka rol yoktur. "
         "caller.isEmployee() yalnızca EMPLOYEE rolü için true döner; BT personeli ve yönetici için false döner. "
         "Bir uca hangi rolün erişebileceği Spring Security'de belirlenir, bu metodun içinde değil.")

SCHEMA = {
    "type": "object",
    "properties": {
        "risk_summary": {"type": "string"},
        "risk_level": {"type": "string", "enum": ["DÜŞÜK", "ORTA", "YÜKSEK"]},
        "rules": {"type": "array", "items": {"type": "string"}},
        "test_scenarios": {"type": "array", "items": {
            "type": "object",
            "properties": {k: {"type": "string"} for k in ("name", "given", "when", "then")},
            "required": ["name", "given", "when", "then"]}},
    },
    "required": ["risk_summary", "risk_level", "rules", "test_scenarios"],
}


def method_source(path, signature):
    """Metodun kaynağını imzadan kapanan süslü paranteze kadar keser."""
    text = (ROOT / path).read_text(encoding="utf-8")
    start = text.index(signature)
    start = text.rfind("\n", 0, start) + 1
    depth = 0
    for i in range(text.index("{", start), len(text)):
        depth += {"{": 1, "}": -1}.get(text[i], 0)
        if depth == 0:
            return text[start:i + 1]
    raise ValueError(signature)


def user_prompt(name, m):
    return (f"Metot: {name}\nGereksinim: {m['requirement']}\nTest kapsamı: {m['coverage']}\n\n"
            f"Kod:\n```java\n{method_source(m['file'], m['signature'])}\n```")


def post(path, body, timeout=900):
    request = urllib.request.Request(OLLAMA + path, data=json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read())


def loaded_models():
    with urllib.request.urlopen(OLLAMA + "/api/ps", timeout=30) as response:
        return json.loads(response.read())["models"]


def memory_snapshot():
    """ollama ps boyutu, runner süreçlerinin RSS'i ve macOS boş bellek yüzdesi."""
    ps = subprocess.run(["ps", "-axo", "rss,command"], capture_output=True, text=True).stdout
    rss_kb = sum(int(line.split()[0]) for line in ps.splitlines() if "ollama runner" in line)
    free = re.search(r"(\d+)%", subprocess.run(["memory_pressure"], capture_output=True, text=True).stdout)
    return {"ollama_ps": [{"name": m["name"], "size_mb": m["size"] // 2**20, "vram_mb": m.get("size_vram", 0) // 2**20}
                          for m in loaded_models()],
            "runner_rss_mb": rss_kb // 1024, "system_free_percent": int(free.group(1)) if free else None}


def valid(content):
    try:
        data = json.loads(content)
    except json.JSONDecodeError:
        return False
    return all(k in data for k in SCHEMA["required"]) and data["risk_level"] in ("DÜŞÜK", "ORTA", "YÜKSEK")


def run_model(model, runs, num_ctx, out, system, num_predict=None):
    results = []
    for name, m in METHODS.items():
        for n in range(1, runs + 1):
            body = {"model": model, "stream": False, "format": SCHEMA,
                    "options": {"temperature": 0, "seed": 42, "num_ctx": num_ctx,
                                **({"num_predict": num_predict} if num_predict else {})},
                    "messages": [{"role": "system", "content": system}, {"role": "user", "content": user_prompt(name, m)}]}
            started = time.monotonic()
            reply = post("/api/chat", body)
            wall = round(time.monotonic() - started, 1)
            content = reply["message"]["content"]
            record = {
                "model": model, "method": name, "run": n, "options": body["options"], "wall_seconds": wall,
                "done_reason": reply.get("done_reason"),
                "load_seconds": round(reply.get("load_duration", 0) / 1e9, 1),
                "prompt_tokens": reply.get("prompt_eval_count"), "output_tokens": reply.get("eval_count"),
                "tokens_per_second": round(reply["eval_count"] / (reply["eval_duration"] / 1e9), 1)
                if reply.get("eval_duration") else None,
                "json_valid": valid(content), "sha256": hashlib.sha256(content.encode()).hexdigest()[:16],
                "memory": memory_snapshot(), "content": content,
            }
            folder = out / "ham" / model.replace(":", "_")
            folder.mkdir(parents=True, exist_ok=True)
            (folder / f"{name}-{n}.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n",
                                                     encoding="utf-8")
            print(f"{model:18} {name:28} #{n}  {wall:6}s  done={record['done_reason']}  "
                  f"json={record['json_valid']}  sha={record['sha256']}", flush=True)
            results.append(record)
    post("/api/generate", {"model": model, "keep_alive": 0})          # modeli bellekten boşalt
    while loaded_models():
        time.sleep(1)
    print(f"{model} bellekten boşaltıldı.", flush=True)
    return results


def main():
    parser = argparse.ArgumentParser(description="Ollama model karşılaştırması")
    parser.add_argument("--num-ctx", type=int, default=4096)
    parser.add_argument("--runs", type=int, default=3)
    parser.add_argument("--out", default="docs/model-karsilastirma")
    parser.add_argument("--num-predict", type=int, help="cevap için en fazla token (verilmezse sınırsız)")
    parser.add_argument("--roles", action="store_true", help="sistem mesajına rol açıklamasını ekle (2. tur)")
    args = parser.parse_args()
    out = ROOT / args.out
    out.mkdir(parents=True, exist_ok=True)
    system = f"{SYSTEM} {ROLES}" if args.roles else SYSTEM
    for name, m in METHODS.items():                                     # gönderilen promptlar da saklanır
        (out / f"prompt-{name}.txt").write_text(f"[system]\n{system}\n\n[user]\n{user_prompt(name, m)}\n",
                                                encoding="utf-8")
    if loaded_models():
        raise SystemExit("Bellekte yüklü model var; önce boşaltın (ollama stop <model>).")
    print(f"Başlangıç: {memory_snapshot()}", flush=True)
    for model in MODELS:
        run_model(model, args.runs, args.num_ctx, out, system, args.num_predict)


if __name__ == "__main__":
    main()
