#!/usr/bin/env python3
"""AI test ajanı, 6c: build özeti ve log analizi (yalnızca Python standart kütüphanesi).

  1. Python, Jenkins'in diskteki build kaydından (log, junitResult.xml, arşivlenen 6a/6b raporları) kesin bilgiyi
     çıkarır: kalan ve atlanan aşamalar, kalan testler, hata satırları. Jenkins'te ayrıca API konteynerinin günlüğüne bakar.
  2. Parola, token gibi gizli değerler **** olur.
  3. Build yeşil değilse model (Ollama) yalnızca bu özeti görür; tek çağrıda olası nedeni ve ilk bakılacak yeri yazar.
     Cevap raporda "AI yorumu, doğrulanmadı" başlığında durur. Yeşil build'de model çağrılmaz.

Kullanım:
  python3 ai-agent/build_report.py --build-dir ~/.jenkins/jobs/<iş>/builds/<no>     eski bir build'in kaydı
  python3 ai-agent/build_report.py --docker                                         Jenkins'in içinden, süren build
Bu betik build sonucunu değiştirmez. Çıkış kodu: 0 rapor yazıldı, 2 build kaydı okunamadı.
"""
import argparse
import json
import os
import re
import signal
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path

sys.dont_write_bytecode = True
import advisor  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUT = "backend/target/ai-agent-ozet.md"
TIME_LIMIT = 300                        # betiğin toplam süresi (sn); aşılırsa işletim sistemi betiği durdurur.
                                        # Jenkins'in timeout adımı kullanılmaz: catchError içinde bile yeşil build'i ABORTED yapıyor.
SUMMARY_LINES = 40                      # modele de giden özetin en fazla satır sayısı
LINE_CHARS = 300
LOG_WAIT = 30                           # süren build'de Jenkins'in günlüğü diske yazmasını bekleme (sn)
POST_STAGE = "Declarative: Post Actions"
MODEL_TIMEOUT = 150                     # TIME_LIMIT'in içinde kalmalı
MODEL_TOKENS = 512
SECRET_VARIABLES = ("POSTGRES_PASSWORD", "JWT_SECRET", "E2E_PASSWORD", "DB_PASSWORD",
                    "CANLI_POSTGRES_PASSWORD", "CANLI_JWT_SECRET", "CANLI_ADMIN_PASSWORD")


# ---------- Gizleme ----------

SECRET_PATTERNS = [
    (r"\beyJ[\w-]+\.[\w-]+(?:\.[\w-]*)?", "****"),                                  # JWT
    (r"\$2[abxy]\$\d\d\$[./A-Za-z0-9]{20,}", "****"),                               # bcrypt
    (r"\bgh[pousr]_\w{20,}|\bgithub_pat_\w{20,}", "****"),                          # GitHub token
    (r"(?i)\b(bearer|basic)\s+[\w.~+/=-]{8,}", r"\1 ****"),
    (r"(://[^/\s:@]+:)[^@\s/]+@", r"\1****@"),                                      # adres içindeki parola
    # password=..., "password": "...", JWT_SECRET: ... (anahtar kelime adın sonunda olmalı: test adları bozulmasın)
    (r"""(?i)((?:password|passwd|parola|secret|token|api[_-]?key)["']?\s*[=:]\s*)("(?:\\.|[^"\\])*"|'[^']*'|[^\s"']+)""", r"\1****"),
]


def mask(text):
    """Önce bilinen parolaların kendisini, sonra parola ve token kalıplarını siler."""
    values = {os.environ.get(name, "") for name in SECRET_VARIABLES} - {""}
    for value in sorted(values, key=len, reverse=True):
        text = text.replace(value, "****")
    for pattern, replacement in SECRET_PATTERNS:
        text = re.sub(pattern, replacement, text)
    return text


def short(line):
    """Önce gizler, sonra keser: yarısı kesilmiş bir parola artık tanınamazdı."""
    line = " ".join(mask(line).split())
    return line if len(line) <= LINE_CHARS else line[:LINE_CHARS] + " […]"


def unique(lines, limit):
    """Tekrarları atar; sınırı aşan kısmı sessizce kesmez, sayısını yazar."""
    lines = list(dict.fromkeys(short(line) for line in lines))
    return lines[:limit] + ([f"(… {len(lines) - limit} satır daha var)"] if len(lines) > limit else [])


# ---------- Jenkins günlüğü ----------

def read_log(build_dir, running):
    """Günlüğü okur. Süren build'de Jenkins satırları gecikmeli yazar; son aşamanın satırı görünene kadar beklenir."""
    deadline = time.monotonic() + LOG_WAIT
    while True:
        text = (build_dir / "log").read_text(encoding="utf-8", errors="replace")
        text = re.sub(r"\x1b\[8m.*?\x1b\[0m|\x1b\[[0-9;]*m", "", text)      # Jenkins'in gizli notları ve renkler
        if not running or f"{{ ({POST_STAGE})" in text:
            return text.splitlines(), None
        if time.monotonic() > deadline:
            return text.splitlines(), f"Jenkins günlüğü {LOG_WAIT} sn içinde tamamlanmadı; son satırlar eksik olabilir."
        time.sleep(1)


def read_stages(lines):
    """Dönüş: [{'name', 'skipped', 'lines'}], çalışma sırasıyla."""
    stages = []
    for line in lines:
        start = re.fullmatch(r"\[Pipeline\] \{ \((.+)\)", line)
        if start:
            stages.append({"name": start[1], "skipped": False, "lines": []})
        elif stages:
            if line.startswith(f'Stage "{stages[-1]["name"]}" skipped due to'):
                stages[-1]["skipped"] = True
            stages[-1]["lines"].append(line)
    return [s for s in stages if s["name"] != POST_STAGE]


def mark_stages(stages, result, tests):
    """Kalan aşama: başarısız build'de çalışan son aşama (Declarative hatta sonrakiler atlanır)."""
    ran = [s for s in stages if not s["skipped"]]
    failed = {t["stage"] for t in tests["failed"]}
    for s in stages:
        s["status"] = "ATLANDI" if s["skipped"] else "KALDI" if s["name"] in failed else "GEÇTİ"
    if ran and result not in ("SUCCESS", "UNSTABLE"):
        ran[-1]["status"] = "DURDURULDU" if result == "ABORTED" else "KALDI"


ERROR_LINE = re.compile(r"ERROR|FATAL|Exception|\[KALDI\]|SUNUCU HATASI|Timeout has been exceeded|unhealthy|çalışamadı|bulunamadı"
                        r"|\b(?:error|failed|cannot|refused|denied|no such|not found|timed out)\b", re.IGNORECASE)
NOISE = re.compile(r"^\[ERROR\]\s*(?:$|Errors:|Failures:|->|See |To see |Re-run |For more |\[Help)|^\[INFO\]|^WARNING:|^\s+at |^\+|^Also:"
                   r"|Error when executing|AbortException|script returned exit code|skipped due to|^\[Pipeline\]")


def error_lines(stage):
    """Kalan aşamadaki son komut ve hata satırları. Maven [ERROR] yazdıysa yalnızca onlar alınır:
    entegrasyon testleri veritabanının reddettiği işlemleri bilerek dener ve günlüğe zararsız hatalar yazar."""
    found = [(n, line) for n, line in enumerate(stage["lines"]) if ERROR_LINE.search(line) and not NOISE.search(line)]
    maven = [(n, line) for n, line in found if line.startswith("[ERROR]")]
    found = maven or found
    end = found[0][0] if found else len(stage["lines"])
    commands = [line for line in stage["lines"][:end] if re.match(r"\++ ", line)]
    return commands[-1] if commands else None, [line for _, line in found]


# ---------- Testler, 6a ve 6b ----------

def parse_xml(path):
    """Jenkins XML 1.1 yazar; ElementTree 1.0 okur. 1.0'da yasak olan karakter kodları atılır."""
    text = path.read_text(encoding="utf-8", errors="replace").replace("version='1.1'", "version='1.0'", 1)
    return ET.fromstring(re.sub(r"&#(?:x0*(?:[0-8bcef]|1[0-9a-f])|0*(?:[0-8]|1[124-9]|2\d|3[01]));", "", text).encode())


def read_tests(build_dir):
    tests, path = {"total": 0, "skipped": 0, "failed": []}, build_dir / "junitResult.xml"
    if not path.exists():
        return tests
    for suite in parse_xml(path).iter("suite"):
        stage = suite.findtext("enclosingBlockNames/string", "?")
        for case in suite.iter("case"):
            tests["total"] += 1
            tests["skipped"] += case.findtext("skipped") == "true"
            details, trace = case.findtext("errorDetails"), case.findtext("errorStackTrace")
            if details is None and trace is None:
                continue
            frames = re.findall(r"at (com\.itops\.manager\.\S+)", trace or "")
            tests["failed"].append({"name": f"{case.findtext('className', '?').split('.')[-1]}.{case.findtext('testName', '?')}",
                                    "stage": stage, "message": (details or trace).strip().split("\n")[0], "frames": frames[:3]})
    return tests


def read_agents(build_dir):
    """6a ve 6b sonuç satırları. Raporlar bu build'in arşivinden okunur; başka build'in raporu karışamaz."""
    lines, folder = [], build_dir / "archive" / "backend" / "target"
    report = folder / "ai-agent-rapor.md"
    if report.exists():
        text = report.read_text(encoding="utf-8")
        result = re.search(r"\*\*Sonuç: (.+?)\*\*", text)
        lines.append(f"6a: {result[1] if result else 'sonuç satırı okunamadı'}")
        lines += [f"6a {rule} KALDI: {detail}" for rule, detail in re.findall(r"^\| (Kural \d) \| \**KALDI\** \| (.+) \|$", text, re.M)]
    else:
        lines.append("6a: bu build'de rapor yok (çalışmadı veya yarıda kaldı).")
    report = folder / "ai-agent-senaryolar.md"
    if report.exists():
        text = report.read_text(encoding="utf-8")
        result = re.search(r"^\*\*(.+)\*\*$", text, re.M)
        lines.append(f"6b: {result[1] if result else 'sonuç satırı okunamadı'}")
        for row in re.findall(r"^\| \d+ \|.+$", text, re.M):
            cells = [c.strip() for c in re.split(r"(?<!\\)\|", row)[1:-1]]
            if len(cells) == 8 and cells[6].startswith("SUNUCU HATASI"):
                lines.append(f"6b senaryo {cells[0]} SUNUCU HATASI: {cells[2]}; cevap {cells[5]}")
    else:
        lines.append("6b: bu build'de rapor yok (çalışmadı veya yarıda kaldı).")
    return lines


# ---------- Konteynerler ----------

def docker(*args):
    done = subprocess.run(["docker", *args], capture_output=True, text=True, errors="replace", timeout=30)
    if done.returncode:
        raise OSError(done.stderr.strip()[:200] or f"docker çıkış kodu {done.returncode}")
    return done.stdout + done.stderr


def container_errors(text):
    """Günlükteki ERROR satırları, ardından gelen istisna adı ve uygulamamızdaki ilk satır."""
    found, in_error, frame = [], False, False
    for line in text.splitlines():
        if re.match(r"\d{4}-\d\d-\d\dT", line):
            in_error, frame = bool(re.search(r" (ERROR|FATAL) ", line)), False
            if in_error:
                found.append(re.sub(r"^\S+\s+(ERROR|FATAL) .*?\] (?=\S+\s+:)", r"\1 ", line))
        elif in_error and re.match(r"(Caused by: )?[\w.$]+(Exception|Error)\b", line):
            found.append(line)
        elif in_error and not frame and re.match(r"\s+at com\.itops\.manager\.", line):
            found.append(line.strip())
            frame = True
    return found


def read_containers(build_dir, run_stage):
    """Yalnızca bu build'in Run aşaması çalıştıysa ve yalnızca build başladıktan sonraki satırlar okunur."""
    if run_stage is None or run_stage["skipped"]:
        return ["Konteyner günlüğü okunmadı: bu build'de Run aşaması çalışmadı."]
    try:
        started = int(re.search(r"<startTime>(\d+)", (build_dir / "build.xml").read_text(encoding="utf-8", errors="replace"))[1]) // 1000
        rows = docker("ps", "-a", "--filter", "label=com.docker.compose.project=ydg-itops",
                      "--format", '{{.ID}}\t{{.Label "com.docker.compose.service"}}\t{{.Status}}').splitlines()
        containers = [row.split("\t") for row in rows]
        lines = ["Konteynerler: " + ("; ".join(f"{service} {status}" for _, service, status in containers) or "yok")]
        for container, service, _ in containers:
            if service == "api":
                errors = container_errors(docker("logs", "--since", str(started), container))
                lines += [f"API günlüğü: {line}" for line in unique(errors, 8)] or ["API günlüğünde ERROR satırı yok."]
        return lines
    except (OSError, TypeError, subprocess.SubprocessError) as e:
        return [f"Konteyner günlüğü okunamadı: {e}"]


# ---------- Model yorumu ----------

SYSTEM = """Sen Jenkins hattında kalan build'leri inceleyen bir yazılım test mühendisisin.
Sana bir build'in kısa özeti verilir: aşamalar, kalan testler, günlükteki hata satırları.
Yalnızca bu özete dayan. Özette olmayan dosya, sınıf, ayar veya olay uydurma. Kaynak kodu görmüyorsun.
Özet kesin bir neden göstermiyorsa bunu açıkça söyle.
olasi_neden: hatanın en olası nedeni, en fazla 3 cümle.
ilk_bakilacak_yer: geliştiricinin ilk açacağı dosya, satır veya denetleyeceği şey, en fazla 2 cümle.
Türkçe yaz."""
SCHEMA = {"type": "object", "required": ["olasi_neden", "ilk_bakilacak_yer"],
          "properties": {"olasi_neden": {"type": "string"}, "ilk_bakilacak_yer": {"type": "string"}}}


def ask_model(summary, url):
    """Tek çağrı. Dönüş: (cevap sözlüğü veya None, rapora yazılacak notlar). Hiçbir hata dışarı çıkmaz."""
    prompt, room = "Build özeti:\n" + "\n".join(summary), (advisor.NUM_CTX - MODEL_TOKENS - 400) * 3
    notes = [f"özet {len(prompt)} karakter; modele ilk {room} karakteri verildi"] if len(prompt) > room else []
    body = {"model": advisor.MODEL, "stream": False, "format": SCHEMA,
            "options": {"temperature": 0, "seed": 42, "num_ctx": advisor.NUM_CTX, "num_predict": MODEL_TOKENS},
            "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": prompt[:room]}]}
    started, answer = time.monotonic(), None
    try:
        r = advisor._post(url, "/api/chat", body, MODEL_TIMEOUT)
        notes.append(f"{time.monotonic() - started:.0f} sn, prompt {r.get('prompt_eval_count')} token, cevap {r.get('eval_count')} token")
        if r.get("done_reason") == "length":
            notes.append(f"cevap {MODEL_TOKENS} token sınırında kesildi, kullanılmadı")
        else:
            data = json.loads(r["message"]["content"])
            if all(isinstance(data.get(key), str) and data[key].strip() for key in SCHEMA["required"]):
                answer = data
            else:
                notes.append("cevapta beklenen alanlar yok, kullanılmadı")
    except (KeyError, TypeError, AttributeError, json.JSONDecodeError) as e:
        notes.append(f"cevap ayrıştırılamadı ({type(e).__name__})")
    except Exception as e:                  # bağlantı, zaman aşımı, HTTP
        notes.append(advisor._call_error(e, url, MODEL_TIMEOUT))
        if "bağlanılamadı" in notes[-1]:
            return None, notes
    return answer, notes + [advisor.unload(url)]


# ---------- Özet ve rapor ----------

def summarize(stages, tests, agents, containers):
    """Kesin bilginin kısa özeti; model yalnızca bunu görür."""
    lines = [f"{title}: {', '.join(names)}" for title, status in (("Kalan aşama", "KALDI"), ("Durdurulan aşama", "DURDURULDU"),
                                                                 ("Geçen aşamalar", "GEÇTİ"), ("Atlanan aşamalar", "ATLANDI"))
             if (names := [s["name"] for s in stages if s["status"] == status])]
    lines.append(f"Testler: {tests['total']} test, {len(tests['failed'])} kaldı, {tests['skipped']} atlandı")
    for t in tests["failed"][:5]:
        lines.append(f"Kalan test: {t['name']} ({t['stage']}): {t['message']}")
        if t["frames"]:
            lines.append(f"  Kod yolu: {' <- '.join(t['frames'])}")
    if len(tests["failed"]) > 5:
        lines.append(f"(… {len(tests['failed']) - 5} kalan test daha var)")
    for stage in (s for s in stages if s["status"] in ("KALDI", "DURDURULDU")):
        command, errors = error_lines(stage)
        if command:
            lines.append(f"{stage['name']} aşamasında hatadan önceki son komut: {command}")
        lines += [f"Günlük: {line}" for line in unique(errors, 12)] or ["Günlükte tanınan bir hata satırı yok."]
    lines += agents + containers
    lines = [("  " if line.startswith("  ") else "") + short(line) for line in lines]
    if len(lines) > SUMMARY_LINES:
        lines = lines[:SUMMARY_LINES - 1] + [f"(… {len(lines) - SUMMARY_LINES + 1} satır daha var)"]
    return lines


def write_report(out, title, result, commit, stages, summary, notes, answer, model_notes):
    lines = ["# AI Test Ajanı Raporu, 6c: build özeti", "",
             f"- Build: {title}", f"- Sonuç: **{result}**", f"- Commit: {commit}", f"- Rapor tarihi: {datetime.now():%d.%m.%Y %H:%M}", "",
             "## Kesin bilgi", "", "Jenkins'in build kaydından Python ile çıkarıldı; model kullanılmadı.", "",
             "| Aşama | Durum |", "|---|---|", *(f"| {s['name']} | {s['status']} |" for s in stages), "",
             "```text", *(line.replace("```", "'''") for line in summary), "```", "",
             *(f"> {note}" for note in notes), *([""] if notes else []),
             "## AI yorumu, doğrulanmadı", ""]
    if answer:
        lines += [f"> Model `{advisor.MODEL}` yalnızca yukarıdaki özeti gördü. Yorum yanlış olabilir ve build sonucunu etkilemez.", "",
                  f"- **Olası neden:** {' '.join(answer['olasi_neden'].split())}",
                  f"- **İlk bakılacak yer:** {' '.join(answer['ilk_bakilacak_yer'].split())}", ""]
    lines += [f"- {note}" for note in model_notes]
    path = ROOT / out
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(mask("\n".join(lines).rstrip() + "\n"), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description="AI test ajanı, 6c: build özeti ve log analizi")
    parser.add_argument("--build-dir", help="Jenkins build klasörü (verilmezse süren build)")
    parser.add_argument("--docker", action="store_true", help="API konteynerinin günlüğünü de oku (yalnızca süren build için)")
    parser.add_argument("--no-ai", action="store_true", help="modeli çağırma")
    parser.add_argument("--ollama-url", default="http://127.0.0.1:11434")
    parser.add_argument("--out", default=DEFAULT_OUT, help="Markdown rapor dosyası")
    args = parser.parse_args()

    signal.alarm(TIME_LIMIT)
    running = args.build_dir is None
    try:
        if running:
            build_dir = Path(os.environ["JENKINS_HOME"], "jobs", os.environ["JOB_NAME"], "builds", os.environ["BUILD_NUMBER"])
        else:
            build_dir = Path(args.build_dir).expanduser().resolve()
        log, warning = read_log(build_dir, running)
    except (KeyError, OSError) as e:
        print(f"6c: build kaydı okunamadı: {type(e).__name__}: {e}")
        return 2
    notes = [warning] if warning else []
    finished = re.fullmatch(r"Finished: (\w+)", log[-1]) if log else None
    result = finished[1] if finished else os.environ.get("BUILD_SONUCU", "BİLİNMİYOR")
    revision = next((m[1] for line in log if (m := re.match(r"Checking out Revision ([0-9a-f]{10})", line))), "bilinmiyor")

    stages = read_stages(log)
    try:
        tests = read_tests(build_dir)
    except ET.ParseError as e:
        tests = {"total": 0, "skipped": 0, "failed": []}
        notes.append(f"junitResult.xml okunamadı: {e}")
    mark_stages(stages, result, tests)
    run_stage = next((s for s in stages if s["name"] == "Run"), None)
    containers = read_containers(build_dir, run_stage) if args.docker else []
    summary = summarize(stages, tests, read_agents(build_dir), containers)

    if result == "SUCCESS":
        answer, model_notes = None, ["Model çağrılmadı: build yeşil, açıklanacak hata yok."]
    elif args.no_ai:
        answer, model_notes = None, ["Model çağrılmadı (--no-ai)."]
    else:
        answer, model_notes = ask_model(summary, args.ollama_url)

    title = f"{build_dir.parent.parent.name} #{build_dir.name}"
    write_report(args.out, title, result, revision, stages, summary, notes, answer, model_notes)
    print(f"6c: {title} {result}\n" + mask("\n".join(summary + notes)))
    print("AI yorumu: " + mask(f"{answer['olasi_neden']} İlk bakılacak yer: {answer['ilk_bakilacak_yer']}" if answer else "yok")
          + f" ({'; '.join(model_notes)})")
    print(f"Rapor: {args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
