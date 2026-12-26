#!/usr/bin/env python3
"""AI test ajanı, 6a: kural denetimi (yalnızca Python standart kütüphanesi).

Girdiler: birleşik JaCoCo raporu, git farkı (<base>..HEAD), kritik metotlar ve kayıtlı dal kapsamları (JSON).
Aşamayı durduran kararı bu kurallar verir; model (Ollama) yalnızca açıklar ve öneri yapar (sonraki parça).

  Kural 1: Artık çalışmayan test varsa (silinmiş, yoruma alınmış veya @Disabled; E2E dahil) aşama kalır.
           Bir test dosyasındaki assert sayısı azaldıysa yalnızca uyarı verilir.
  Kural 2: service paketine eklenen yeni public metot hiç test edilmemişse aşama kalır.
  Kural 3: Kritik bir metodun dal kapsamı kayıtlı değerin altına düştüyse aşama kalır.
  Kural 4: Kritik bir metot hiç test edilmemişse (veya raporda yoksa) aşama kalır.

Kullanım:
  python3 ai-agent/agent.py --base <commit>     denetim; dosyaya yazmaz
  python3 ai-agent/agent.py --update-baseline   kayıtlı değerleri rapordan günceller (yalnızca elle)
Çıkış kodu: 0 sorun yok, 1 sorun var, 2 ajan çalışamadı (rapor yok, commit yok, JSON bozuk).
"""
import argparse
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_REPORT = "backend/target/site/jacoco-merged/jacoco.xml"
DEFAULT_CONFIG = "ai-agent/critical_methods.json"
TEST_DIR = "backend/src/test/"
SERVICE_DIR = "backend/src/main/java/com/itops/manager/service/"

TEST_METHOD = re.compile(r"@(?:Test|ParameterizedTest)\b[\s\S]*?\bvoid\s+(\w+)\s*\(")
PUBLIC_METHOD = re.compile(r"^\s*public\s+(?!record\b|class\b|interface\b|enum\b)[\w<>\[\],.?\s]+?\s+(\w+)\s*\(", re.M)
# Metin sabitleri olduğu gibi kalır (içlerindeki "//" yorum sanılmasın); yorumlar silinir.
STRING_OR_COMMENT = re.compile(r'"(?:\\.|[^"\\\n])*"|//[^\n]*|/\*[\s\S]*?\*/')
DISABLED_CLASS = re.compile(r"@Disabled\b[^{;]*?\bclass\s")
ASSERT_CALL = re.compile(r"\bassert\w*\s*\(")


class AgentError(Exception):
    """Ajanın çalışamadığı durum (çıkış kodu 2)."""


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
            problems.append(f"Test dosyası silinmiş: {path} ({len(running_before)} test)")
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
            problems.append(f"Test artık çalışmıyor ({why}): {class_of(path)}.{name}")
    return problems


def warnings_fewer_asserts(changes, base):
    """Test dosyasında assert sayısı azaldıysa uyarı (aşamayı durdurmaz; sonraki parçada AI yorumlar)."""
    warnings = []
    for status, path in changes:
        if path.startswith(TEST_DIR) and path.endswith("Test.java") and status == "M":
            before, after = (len(ASSERT_CALL.findall(strip_comments(file_at(c, path)))) for c in (base, "HEAD"))
            if after < before:
                warnings.append(f"{class_of(path)}: assert sayısı azaldı ({before} -> {after})")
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
                problems.append(f"Yeni metot raporda yok (rapor güncel değil mi?): {key}")
            elif coverage[key]["line"][1] == 0:
                problems.append(f"Yeni service metodu hiç test edilmemiş: {key}")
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
            problems.append(f"{key} dal kapsamı düştü: kayıtlı {saved['covered']}/{saved['total']}, "
                            f"şimdi {covered}/{total}")
    return problems


def rule4_critical_untested(coverage, critical):
    """Kritik metot hiç çalışmamış veya raporda yok."""
    problems = []
    for key in critical:
        if key not in coverage:
            problems.append(f"Kritik metot raporda yok (adı değişmiş veya silinmiş olabilir): {key}")
        elif coverage[key]["line"][1] == 0:
            line, branch = coverage[key]["line"], coverage[key]["branch"]
            problems.append(f"{key} hiç test edilmemiş (satır 0/{sum(line)}, dal 0/{sum(branch)})")
    return problems


def warnings_untested_service_methods(coverage, critical):
    """Kritik olmayan, hiç çalışmamış service metotları: yalnızca uyarı."""
    return sorted(key for key, c in coverage.items()
                  if c["package"].endswith("/service") and c["line"][1] == 0 and key not in critical)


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


def check(base, report, config):
    coverage = load_coverage(report)
    critical = load_config(config)["critical"]
    changes = changed_files(base)
    commits = git("rev-list", "--count", f"{base}..HEAD").strip()
    print("AI test ajanı: kural denetimi")
    print(f"Karşılaştırma: {base[:10]}..HEAD ({commits} commit, {len(changes)} dosya)")

    rules = [
        ("Kural 1", "Çalışmayı bırakan test yok.", rule1_tests_no_longer_run(changes, base)),
        ("Kural 2", "Testsiz yeni service metodu yok.", rule2_untested_new_service_methods(changes, base, coverage)),
        ("Kural 3", "Kritik metotların dal kapsamı düşmedi.", rule3_critical_coverage_dropped(coverage, critical)),
        ("Kural 4", "Kritik metotların hepsi test ediliyor.", rule4_critical_untested(coverage, critical)),
    ]
    total = 0
    for name, ok_message, problems in rules:
        if not problems:
            print(f"[GEÇTİ] {name}: {ok_message}")
        for problem in problems:
            print(f"[KALDI] {name}: {problem}")
        total += len(problems)

    for warning in warnings_fewer_asserts(changes, base):
        print(f"Uyarı (aşamayı durdurmaz): {warning}")
    warnings = warnings_untested_service_methods(coverage, critical)
    if warnings:
        print(f"Uyarı (aşamayı durdurmaz): kritik olmayan {len(warnings)} service metodu hiç test edilmemiş:")
        by_class = {}
        for key in warnings:
            class_name, method = key.split(".", 1)
            by_class.setdefault(class_name, []).append(method)
        for class_name, methods in by_class.items():
            print(f"  {class_name} ({len(methods)}): {', '.join(methods)}")
    if total:
        print(f"Sonuç: {total} sorun, aşama başarısız (çıkış kodu 1).")
        return 1
    print("Sonuç: sorun yok (çıkış kodu 0).")
    return 0


def main():
    parser = argparse.ArgumentParser(description="AI test ajanı, 6a: kural denetimi")
    parser.add_argument("--base", help="karşılaştırılacak commit (Jenkins'te son başarılı build'in commit'i)")
    parser.add_argument("--report", default=DEFAULT_REPORT, help="birleşik JaCoCo XML raporu")
    parser.add_argument("--config", default=DEFAULT_CONFIG, help="kritik metotlar ve kayıtlı dal kapsamları")
    parser.add_argument("--update-baseline", action="store_true", help="kayıtlı değerleri rapordan güncelle")
    args = parser.parse_args()
    try:
        if args.update_baseline:
            update_baseline(args.report, args.config)
            return 0
        if not args.base:
            parser.error("--base gerekli (ör. --base HEAD~1)")
        return check(args.base, args.report, args.config)
    except AgentError as e:
        print(f"HATA: {e}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
