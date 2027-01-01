#!/usr/bin/env python3
"""AI test ajanı, 6a: kural denetimi (yalnızca Python standart kütüphanesi).

Girdiler: birleşik JaCoCo raporu, git farkı (<base>..HEAD), kritik metotlar ve kayıtlı dal kapsamları (JSON).
Aşamayı durduran kararı bu kurallar verir. Model (Ollama, advisor.py) yalnızca kuralların bulduğu sorunlar ve
azalan assert uyarıları için riski açıklar ve test senaryosu önerir; çıkış kodunu hiçbir durumda değiştirmez.

  Kural 1: Artık çalışmayan test varsa (silinmiş, yoruma alınmış veya @Disabled; E2E dahil) aşama kalır.
           Bilinçli silme ai-agent/accepted_removals.json'a gerekçeyle yazılır; kayıt yalnızca bu aralıkta
           eklenmişse geçerlidir (eski kayıt yeni bir silmeyi gizlemez).
           Bir test dosyasındaki assert sayısı azaldıysa yalnızca uyarı verilir.
  Kural 2: service paketine eklenen yeni public metot hiç test edilmemişse aşama kalır.
  Kural 3: Kritik bir metodun dal kapsamı kayıtlı değerin altına düştüyse aşama kalır.
  Kural 4: Kritik bir metot hiç test edilmemişse (veya raporda yoksa) aşama kalır.

Kullanım:
  python3 ai-agent/agent.py --base <commit>     denetim + AI önerisi; Markdown rapor: --out (varsayılan aşağıda)
  python3 ai-agent/agent.py --base <commit> --no-ai   yalnızca kurallar
  python3 ai-agent/agent.py --update-baseline   kayıtlı değerleri rapordan günceller (yalnızca elle)
Çıkış kodu: 0 sorun yok, 1 sorun var, 2 ajan çalışamadı (rapor yok, commit yok, JSON bozuk).
"""
import argparse
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import namedtuple
from datetime import datetime
from pathlib import Path

sys.dont_write_bytecode = True   # ai-agent/__pycache__ oluşmasın (Jenkins çalışma alanı dahil)
import advisor  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_REPORT = "backend/target/site/jacoco-merged/jacoco.xml"
DEFAULT_CONFIG = "ai-agent/critical_methods.json"
DEFAULT_ACCEPTED = "ai-agent/accepted_removals.json"
ACCEPTED_FIELDS = ("test", "reason", "by", "date")
DEFAULT_OUT = "backend/target/ai-agent-rapor.md"
MAIN_DIR = "backend/src/main/java/"
TEST_DIR = "backend/src/test/"
SERVICE_DIR = "backend/src/main/java/com/itops/manager/service/"

TEST_METHOD = re.compile(r"@(?:Test|ParameterizedTest)\b[\s\S]*?\bvoid\s+(\w+)\s*\(")
# Açıklama (ör. @Transactional) metotla aynı satırda da olabilir.
PUBLIC_METHOD = re.compile(r"^\s*(?:@[\w.]+(?:\([^)]*\))?\s+)*public\s+(?!record\b|class\b|interface\b|enum\b)[\w<>\[\],.?\s]+?\s+(\w+)\s*\(", re.M)
# Metin sabitleri olduğu gibi kalır (içlerindeki "//" yorum sanılmasın); yorumlar silinir.
STRING_OR_COMMENT = re.compile(r'"(?:\\.|[^"\\\n])*"|//[^\n]*|/\*[\s\S]*?\*/')
DISABLED_CLASS = re.compile(r"@Disabled\b[^{;]*?\bclass\s")
ASSERT_CALL = re.compile(r"\bassert\w*\s*\(")


class AgentError(Exception):
    """Ajanın çalışamadığı durum (çıkış kodu 2)."""


# text: konsola ve rapora yazılan cümle; subject: modele gönderilecek kaynak (yoksa None)
Problem = namedtuple("Problem", "text subject")


# ---------- Girdiler ----------

def load_coverage(report):
    """JaCoCo XML'inden her 'Sınıf.metot' için satır ve dal sayıları. Aşırı yüklenmiş metotlar toplanır."""
    path = ROOT / report
    if not path.is_file():
        raise AgentError(f"JaCoCo raporu bulunamadı: {report}\n"
                         "Önce birim ve entegrasyon testlerini çalıştırıp raporu üretin (ör. 'mvn verify').")
    coverage = {}
    for cls in ET.parse(path).getroot().iter("class"):
        package, _, class_name = cls.get("name").rpartition("/")
        for method in cls.findall("method"):
            name = method.get("name")
            if name.startswith("lambda$") or name in ("<init>", "<clinit>"):
                continue
            entry = coverage.setdefault(f"{class_name}.{name}",
                                        {"package": package, "line": [0, 0], "branch": [0, 0]})
            for counter in method.findall("counter"):
                kind = counter.get("type").lower()
                if kind in ("line", "branch"):
                    entry[kind][0] += int(counter.get("missed"))
                    entry[kind][1] += int(counter.get("covered"))
    return coverage


def load_config(config):
    try:
        return json.loads((ROOT / config).read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as e:
        raise AgentError(f"Kritik metot dosyası okunamadı: {config} ({e})")


def load_accepted(path, base):
    """Kabul listesi. Eksik alanlı kayıt AgentError (çıkış 2). Her kayda 'old' eklenir: base'deki listede
    birebir aynısı varsa True (eski kayıt; yeni bir silmeyi kabul etmez)."""
    file = ROOT / path
    if not file.is_file():
        return []
    try:
        entries = json.loads(file.read_text(encoding="utf-8")).get("accepted", [])
    except (OSError, json.JSONDecodeError, AttributeError) as e:
        raise AgentError(f"Kabul listesi okunamadı: {path} ({e})")
    for n, entry in enumerate(entries, 1):
        empty = [f for f in ACCEPTED_FIELDS if not isinstance(entry, dict) or not str(entry.get(f) or "").strip()]
        if empty:
            raise AgentError(f"Kabul listesinde geçersiz kayıt (#{n}, {path}): boş alan: {', '.join(empty)}. "
                             "Test, neden, kabul eden ve tarih zorunludur.")
    try:
        before = json.loads(file_at(base, path)).get("accepted", [])
    except (AgentError, json.JSONDecodeError, AttributeError):
        before = []                          # base'de liste yok veya okunamıyor: bütün kayıtlar yeni
    old = [{f: e.get(f) for f in ACCEPTED_FIELDS} for e in before if isinstance(e, dict)]
    return [dict(e, old={f: e[f] for f in ACCEPTED_FIELDS} in old) for e in entries]


def split_accepted(problems, accepted):
    """Kural 1 sorunlarını kabul edilen ve kalan diye ayırır; karşılığı olmayan kayıtlar için uyarı üretir."""
    kept, taken, used = [], [], set()
    for p in problems:
        sub = p.subject
        name = f"{class_of(sub['path'])}.{sub['name']}" if sub["name"] else class_of(sub["path"])
        match = [i for i, e in enumerate(accepted) if e["test"] == name]
        used.update(match)
        new = [accepted[i] for i in match if not accepted[i]["old"]]
        if new:
            e = new[0]
            taken.append(f"{p.text} — {e['reason']} ({e['by']}, {e['date']})")
        elif match:
            kept.append(p._replace(text=p.text + " (kabul kaydı eski: son başarılı build'de de vardı, bu silmeyi "
                                                  "kapsamaz; yeniden kabul için yeni tarihli kayıt gerekir)"))
        else:
            kept.append(p)
    unused = [f"Kabul kaydı artık gerekli değil, listeden çıkar: {e['test']} ({e['by']}, {e['date']})"
              for i, e in enumerate(accepted) if i not in used]
    return kept, taken, unused


def git(*args):
    result = subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True)
    if result.returncode != 0:
        raise AgentError(f"git {' '.join(args)} başarısız: {result.stderr.strip()}")
    return result.stdout


def changed_files(base):
    """<base> ile HEAD arasındaki toplam fark: aradaki bütün commit'ler birlikte. [(durum, yol)]"""
    try:
        git("rev-parse", "--verify", "--quiet", f"{base}^{{commit}}")
    except AgentError:
        raise AgentError(f"Karşılaştırılacak commit bulunamadı: {base}")
    lines = git("diff", "--name-status", "--no-renames", base, "HEAD").splitlines()
    return [tuple(line.split("\t", 1)) for line in lines if line]


def file_at(commit, path):
    """Dosyanın o commit'teki içeriği."""
    return git("show", f"{commit}:{path}")


def class_of(path):
    return Path(path).stem


def strip_comments(source):
    """Java yorumlarını siler; yoruma alınmış kod aranırken sayılmasın."""
    return STRING_OR_COMMENT.sub(lambda m: m.group(0) if m.group(0).startswith('"') else " ", source)


def test_methods(source):
    """Yorumsuz kaynaktaki test metotları: {ad: True (çalışır) / False (@Disabled)}; sınıf @Disabled ise hepsi False."""
    code = strip_comments(source)
    class_disabled = bool(DISABLED_CLASS.search(code))
    tests = {}
    for m in TEST_METHOD.finditer(code):
        start = max(code.rfind(c, 0, m.start()) for c in ";{}")   # metodun açıklamaları bir önceki ifadeden sonra başlar
        tests[m.group(1)] = not class_disabled and "@Disabled" not in code[start:m.end()]
    return tests


# ---------- Kurallar: her biri bulunan sorunların listesini döndürür ----------

def rule1_tests_no_longer_run(changes, base):
    """Base'de çalışan ama artık çalışmayan test: silinmiş, yoruma alınmış veya @Disabled (E2E dahil)."""
    problems = []
    for status, path in changes:
        if not (path.startswith(TEST_DIR) and path.endswith("Test.java")) or status == "A":
            continue
        running_before = [name for name, runs in test_methods(file_at(base, path)).items() if runs]
        if status == "D":
            problems.append(Problem(f"Test dosyası silinmiş: {path} ({len(running_before)} test)",
                                    {"kind": "test", "path": path, "name": None, "why": "dosya silinmiş"}))
            continue
        source = file_at("HEAD", path)
        now, written = test_methods(source), set(TEST_METHOD.findall(source))
        for name in sorted(running_before):
            if name not in now:
                why = "yoruma alınmış" if name in written else "silinmiş"
            elif not now[name]:
                why = "@Disabled ile kapatılmış"
            else:
                continue
            problems.append(Problem(f"Test artık çalışmıyor ({why}): {class_of(path)}.{name}",
                                    {"kind": "test", "path": path, "name": name, "why": why}))
    return problems


def warnings_fewer_asserts(changes, base):
    """Test dosyasında assert sayısı azaldıysa uyarı (aşamayı durdurmaz; AI yorumlar)."""
    warnings = []
    for status, path in changes:
        if path.startswith(TEST_DIR) and path.endswith("Test.java") and status == "M":
            before, after = (len(ASSERT_CALL.findall(strip_comments(file_at(c, path)))) for c in (base, "HEAD"))
            if after < before:
                warnings.append(Problem(f"{class_of(path)}: assert sayısı azaldı ({before} -> {after})",
                                        {"kind": "asserts", "path": path, "before": before, "after": after}))
    return warnings


def rule2_untested_new_service_methods(changes, base, coverage):
    """service paketine eklenen yeni public metot hiç çalışmamışsa (satır kapsamı 0)."""
    problems = []
    for status, path in changes:
        if not (path.startswith(SERVICE_DIR) and path.endswith(".java")) or status == "D":
            continue
        old = set() if status == "A" else set(PUBLIC_METHOD.findall(strip_comments(file_at(base, path))))
        for name in sorted(set(PUBLIC_METHOD.findall(strip_comments(file_at("HEAD", path)))) - old):
            key = f"{class_of(path)}.{name}"
            if key not in coverage:
                problems.append(Problem(f"Yeni metot raporda yok (rapor güncel değil mi?): {key}",
                                        {"kind": "method", "key": key, "path": path}))
            elif coverage[key]["line"][1] == 0:
                problems.append(Problem(f"Yeni service metodu hiç test edilmemiş: {key}",
                                        {"kind": "method", "key": key, "path": path}))
    return problems


def rule3_critical_coverage_dropped(coverage, critical):
    """Kritik metodun dal oranı kayıtlı orandan düşük (tam sayılarla karşılaştırılır)."""
    problems = []
    for key, saved in critical.items():
        if key not in coverage or saved["total"] == 0:
            continue
        missed, covered = coverage[key]["branch"]
        total = missed + covered
        if covered * saved["total"] < saved["covered"] * total:
            problems.append(Problem(f"{key} dal kapsamı düştü: kayıtlı {saved['covered']}/{saved['total']}, "
                                    f"şimdi {covered}/{total}", {"kind": "method", "key": key}))
    return problems


def rule4_critical_untested(coverage, critical):
    """Kritik metot hiç çalışmamış veya raporda yok."""
    problems = []
    for key in critical:
        if key not in coverage:
            problems.append(Problem(f"Kritik metot raporda yok (adı değişmiş veya silinmiş olabilir): {key}", None))
        elif coverage[key]["line"][1] == 0:
            line, branch = coverage[key]["line"], coverage[key]["branch"]
            problems.append(Problem(f"{key} hiç test edilmemiş (satır 0/{sum(line)}, dal 0/{sum(branch)})",
                                    {"kind": "method", "key": key}))
    return problems


def warnings_untested_service_methods(coverage, critical):
    """Kritik olmayan, hiç çalışmamış service metotları: yalnızca uyarı."""
    return sorted(key for key, c in coverage.items()
                  if c["package"].endswith("/service") and c["line"][1] == 0 and key not in critical)


# ---------- AI'ye gönderilecek maddeler ----------

def method_code(source, name):
    """Metodun kaynağı: imza satırından kapanan süslü paranteze kadar (aşırı yüklemede ilki). Bulunamazsa None."""
    m = re.search(rf"^[ \t]*(?:(?:public|protected|private|static|final|synchronized)\s+)*[\w<>\[\],.? ]+?\s+{name}"
                  rf"\s*\([^;{{]*\)\s*(?:throws[^{{;]*)?\{{", source, re.M)
    if not m:
        return None
    depth = 0
    for i in range(m.end() - 1, len(source)):
        depth += {"{": 1, "}": -1}.get(source[i], 0)
        if depth == 0:
            return source[m.start():i + 1]
    return None


def coverage_text(c):
    """1. turdaki biçim: 'Bu metodu çalıştıran hiçbir test yok (...)' veya 'Kısmen test ediliyor (...)'."""
    (lm, lc), (bm, bc) = c["line"], c["branch"]
    if lc == 0:
        return f"Bu metodu çalıştıran hiçbir test yok (JaCoCo: satır 0/{lm + lc}, dal 0/{bm + bc})."
    word = "Tamamen" if lm == 0 and bm == 0 else "Kısmen"
    return f"{word} test ediliyor (JaCoCo: dal {bc}/{bm + bc}, satır {lc}/{lm + lc})."


def ai_item(problem, coverage, critical, base):
    """Sorunu modele gidecek maddeye çevirir. Kaynak bulunamazsa nedeni döner (madde yerine metin)."""
    sub = problem.subject
    if sub is None:
        return "metodun kaynağı bulunamadı"
    if sub["kind"] == "method":
        key = sub["key"]
        class_name, name = key.split(".", 1)
        path = sub.get("path") or f"{MAIN_DIR}{coverage[key]['package']}/{class_name}.java"
        code = method_code(file_at("HEAD", path), name)   # 1. turdaki gibi yorumlarıyla
        if code is None:
            return f"{name} metodunun kaynağı {path} içinde bulunamadı"
        saved = critical.get(key, {})
        cov = coverage_text(coverage[key]) if key in coverage else "JaCoCo raporunda yok."
        if key in coverage and saved.get("total") and \
                list(reversed(coverage[key]["branch"])) != [saved["covered"], saved["total"] - saved["covered"]]:
            cov += f" Kayıtlı dal kapsamı {saved['covered']}/{saved['total']} idi."   # Kural 3: düşüş
        return {"name": key, "requirement": saved.get("requirement", "Kayıtlı gereksinim yok (yeni metot)."),
                "coverage": cov, "code": code}
    requirement = tested_requirements(class_of(sub["path"]), critical)
    if sub["kind"] == "test":
        source = strip_comments(file_at(base, sub["path"]))
        code = method_code(source, sub["name"]) if sub["name"] else source
        title = f"{class_of(sub['path'])}.{sub['name']}" if sub["name"] else class_of(sub["path"])
        return {"name": f"{title} (test)", "requirement": requirement,
                "coverage": f"Bu test {sub['why']}; artık çalışmıyor. Kod, testin önceki ({base[:10]}) hâlidir.",
                "code_title": "Testin önceki kodu", "code": code or source}
    diff = git("diff", base, "HEAD", "--", sub["path"])
    return {"name": f"{class_of(sub['path'])} (test dosyası)", "lang": "diff", "code_title": "Değişiklik (git diff)",
            "requirement": requirement,
            "coverage": f"Test dosyasındaki assert sayısı {sub['before']} -> {sub['after']} azaldı; testler çalışıyor, "
                        "ama daha az şey kontrol ediyor olabilir.", "code": diff}


def tested_requirements(test_class, critical):
    """Test sınıfının bağlı olduğu kritik metotların gereksinimleri ('tests' alanı); eşleşme yoksa 'kayıtlı değil'."""
    found = [f"{key}: {c['requirement']}" for key, c in critical.items()
             if test_class in c.get("tests", []) and c.get("requirement")]
    return " ".join(found) if found else f"Kayıtlı gereksinim yok ({test_class} hiçbir kritik metoda bağlı değil)."


# ---------- Markdown rapor ----------

def cell(text):
    return str(text).replace("|", "\\|").replace("\n", "<br>")


def write_report(out, header, rule_lines, warning_lines, ai):
    lines = ["# AI Test Ajanı Raporu", "", *header, "", "## Kural sonuçları", "",
             "Aşamanın kararını yalnızca bu bölüm verir.", "", "| Kural | Sonuç | Ayrıntı |", "|---|---|---|"]
    lines += [f"| {name} | {status} | {cell(text)} |" for name, status, text in rule_lines]
    if warning_lines:
        lines += ["", "**Uyarılar (aşamayı durdurmaz)**", ""] + [w if w.startswith("  - ") else f"- {w}" for w in warning_lines]
    lines += ["", "## AI önerisi, doğrulanmadı", "",
              f"> Model `{advisor.MODEL}`, sıcaklık 0, seed 42, `num_ctx` {advisor.NUM_CTX}. Bu bölüm pipeline kararını "
              "etkilemez. Model yanlış veya uydurma bilgi verebilir; her öneri kodla karşılaştırılmadan kullanılmamalı.", ""]
    if ai is None:
        lines.append("Model çağrılmadı: `--no-ai` verildi.")
    elif not ai["results"]:
        lines.append("Model çağrılmadı: yorumlanacak sorun yok.")
    else:
        if ai["stopped"]:
            lines += [f"**AI yorumu alınamadı:** {ai['stopped']}", ""]
        for n, (title, data, reason, info) in enumerate(ai["results"], 1):
            lines += [f"### {n}. {title}", ""]
            if info.get("prompt_cut"):
                lines += [f"*Prompt kısaltıldı: {info['prompt_cut']}.*", ""]
            if data is None:
                lines += [f"AI yorumu alınamadı: {reason}.", ""]
                continue
            lines += [f"**Risk:** {data['risk_level']} ({info['seconds']} sn, {info['output_tokens']} token)", "",
                      data["risk_summary"], "", "**Modelin koddan çıkardığı kurallar**", ""]
            lines += [f"- {r}" for r in data["rules"]] or ["- (yok)"]
            lines += ["", "**Önerilen test senaryoları**", "", "| Senaryo | Verilen | Ne zaman | Beklenen |",
                      "|---|---|---|---|"]
            lines += [f"| {cell(t.get('name', ''))} | {cell(t.get('given', ''))} | {cell(t.get('when', ''))} | "
                      f"{cell(t.get('then', ''))} |" for t in data["test_scenarios"]]
            lines.append("")
        lines += ["", ai["unload"]]
    path = ROOT / out
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


# ---------- Komutlar ----------

def update_baseline(report, config):
    """Kayıtlı dal kapsamlarını rapordaki şu anki değerlerle değiştirir. Yalnızca elle çalıştırılır."""
    coverage, data = load_coverage(report), load_config(config)
    for key, saved in data["critical"].items():
        if key not in coverage:
            raise AgentError(f"Kritik metot raporda yok: {key}")
        missed, covered = coverage[key]["branch"]
        print(f"{key:40} {saved.get('covered')}/{saved.get('total')} -> {covered}/{missed + covered}")
        saved["covered"], saved["total"] = covered, missed + covered
    (ROOT / config).write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Kayıtlı değerler güncellendi: {config}")


def check(base, report, config, out, ai_options, accepted_path=DEFAULT_ACCEPTED):
    coverage = load_coverage(report)
    critical = load_config(config)["critical"]
    changes = changed_files(base)
    accepted = load_accepted(accepted_path, base)
    commits = git("rev-list", "--count", f"{base}..HEAD").strip()
    print("AI test ajanı: kural denetimi")
    print(f"Karşılaştırma: {base[:10]}..HEAD ({commits} commit, {len(changes)} dosya)")

    rule1, taken, unused = split_accepted(rule1_tests_no_longer_run(changes, base), accepted)
    rules = [
        ("Kural 1", "Çalışmayı bırakan test yok" + (" (kabul edilenler dışında)." if taken else "."), rule1),
        ("Kural 2", "Testsiz yeni service metodu yok.", rule2_untested_new_service_methods(changes, base, coverage)),
        ("Kural 3", "Kritik metotların dal kapsamı düşmedi.", rule3_critical_coverage_dropped(coverage, critical)),
        ("Kural 4", "Kritik metotların hepsi test ediliyor.", rule4_critical_untested(coverage, critical)),
    ]
    rule_lines = []
    for text in taken:
        print(f"[KABUL] Kural 1: {text}")
        rule_lines.append(("Kural 1", "KABUL", text))
    for name, ok_message, problems in rules:
        if not problems:
            print(f"[GEÇTİ] {name}: {ok_message}")
            rule_lines.append((name, "GEÇTİ", ok_message))
        for problem in problems:
            print(f"[KALDI] {name}: {problem.text}")
            rule_lines.append((name, "**KALDI**", problem.text))
    found = [p for _, _, problems in rules for p in problems]
    # Çıkış kodu burada, model çağrılmadan önce kesinleşir.
    exit_code = 1 if found else 0

    warning_lines = []
    for text in unused:
        print(f"Uyarı (aşamayı durdurmaz): {text}")
        warning_lines.append(text)
    fewer_asserts = warnings_fewer_asserts(changes, base)
    for warning in fewer_asserts:
        print(f"Uyarı (aşamayı durdurmaz): {warning.text}")
        warning_lines.append(warning.text)
    warnings = warnings_untested_service_methods(coverage, critical)
    if warnings:
        print(f"Uyarı (aşamayı durdurmaz): kritik olmayan {len(warnings)} service metodu hiç test edilmemiş:")
        warning_lines.append(f"Kritik olmayan {len(warnings)} service metodu hiç test edilmemiş:")
        by_class = {}
        for key in warnings:
            class_name, method = key.split(".", 1)
            by_class.setdefault(class_name, []).append(method)
        for class_name, methods in by_class.items():
            print(f"  {class_name} ({len(methods)}): {', '.join(methods)}")
            warning_lines.append(f"  - {class_name} ({len(methods)}): {', '.join(methods)}")
    result = (f"Sonuç: {len(found)} sorun, aşama başarısız (çıkış kodu 1)." if found
              else "Sonuç: sorun yok (çıkış kodu 0).")

    ai = None
    if ai_options is not None:
        ai = ai_section(found + fewer_asserts, coverage, critical, base, ai_options)
        print(f"AI önerisi: {ai['summary']}")
    header = [f"- Tarih: {datetime.now():%d.%m.%Y %H:%M}",
              f"- Karşılaştırma: `{base[:10]}..HEAD` ({commits} commit, {len(changes)} dosya)",
              f"- **{result}**"]
    try:
        write_report(out, header, rule_lines, warning_lines, ai)
        print(f"Rapor: {out}")
    except OSError as e:                     # rapor yazılamasa da karar kurallarındır
        print(f"Uyarı: rapor yazılamadı ({e})")
    print(result)
    return exit_code


def ai_section(selected, coverage, critical, base, options):
    """Modelin bölümü. Hiçbir hata dışarı çıkmaz; sonuç yalnızca rapora gider."""
    try:
        items, results = [], []
        for problem in selected:
            item = ai_item(problem, coverage, critical, base)
            if isinstance(item, str):
                results.append((problem.text, None, item, {}))
            else:
                items.append((problem.text, item))
        asked = advisor.advise([i for _, i in items], **options)
        results += [(title, data, reason, info) for (title, _), (_, data, reason, info) in zip(items, asked["results"])]
        ai = {"results": results, "stopped": asked["stopped"], "unload": asked["unload"]}
    except Exception as e:
        ai = {"results": [(p.text, None, f"beklenmeyen hata: {type(e).__name__}: {e}", {}) for p in selected],
              "stopped": f"beklenmeyen hata: {type(e).__name__}: {e}", "unload": "Model durumu bilinmiyor."}
    done = sum(1 for _, data, _, _ in ai["results"] if data is not None)
    ai["summary"] = (f"yorumlanacak sorun yok, model çağrılmadı." if not ai["results"] else
                     f"{done}/{len(ai['results'])} madde yorumlandı" +
                     ("" if done == len(ai["results"]) else f"; AI yorumu alınamadı: "
                      + (ai["stopped"] or next(r for _, d, r, _ in ai["results"] if d is None))) + ". " + ai["unload"])
    return ai


def main():
    parser = argparse.ArgumentParser(description="AI test ajanı, 6a: kural denetimi")
    parser.add_argument("--base", help="karşılaştırılacak commit (Jenkins'te son başarılı build'in commit'i)")
    parser.add_argument("--report", default=DEFAULT_REPORT, help="birleşik JaCoCo XML raporu")
    parser.add_argument("--config", default=DEFAULT_CONFIG, help="kritik metotlar ve kayıtlı dal kapsamları")
    parser.add_argument("--update-baseline", action="store_true", help="kayıtlı değerleri rapordan güncelle")
    parser.add_argument("--out", default=DEFAULT_OUT, help="Markdown rapor dosyası")
    parser.add_argument("--accepted", default=DEFAULT_ACCEPTED, help="bilinçli silinen testlerin kabul listesi")
    parser.add_argument("--no-ai", action="store_true", help="modeli çağırma, yalnızca kurallar")
    parser.add_argument("--ollama-url", default="http://127.0.0.1:11434")
    parser.add_argument("--ai-max-calls", type=int, default=3, help="en fazla model çağrısı")
    parser.add_argument("--ai-timeout", type=int, default=180, help="her çağrı için zaman aşımı (sn)")
    parser.add_argument("--ai-max-tokens", type=int, default=advisor.ANSWER_TOKENS, help="cevap için en fazla token")
    args = parser.parse_args()
    try:
        if args.update_baseline:
            update_baseline(args.report, args.config)
            return 0
        if not args.base:
            parser.error("--base gerekli (ör. --base HEAD~1)")
        ai_options = None if args.no_ai else {"url": args.ollama_url, "timeout": args.ai_timeout,
                                              "max_calls": args.ai_max_calls, "max_tokens": args.ai_max_tokens}
        return check(args.base, args.report, args.config, args.out, ai_options, args.accepted)
    except AgentError as e:
        print(f"HATA: {e}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
