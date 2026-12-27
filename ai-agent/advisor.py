"""AI test ajanı, 6a: modelin yorumu (yalnızca Python standart kütüphanesi).

Kuralların bulduğu sorunlar ve azalan assert uyarıları için yerel modele (Ollama, qwen3:4b-instruct) riski
açıklatır ve test senaryosu önerir. Model pipeline kararını vermez: buradaki hiçbir hata ajanın çıkış kodunu
değiştirmez, yalnızca rapora "AI yorumu alınamadı" ve nedeni olarak yazılır.

Prompt, model karşılaştırmasının 1. turundaki promptun aynısıdır (SYSTEM ve SCHEMA compare_models.py'den gelir,
rol açıklaması eklenmez). Seçim gerekçesi: docs/model-karsilastirma/SONUC.md, tur2/SONUC.md.
"""
import json
import re
import socket
import time
import urllib.error
import urllib.request

from compare_models import SCHEMA, SYSTEM

MODEL = "qwen3:4b-instruct"
NUM_CTX = 4096
ANSWER_TOKENS = 2048                       # cevap için ayrılan yer
PROMPT_TOKENS = NUM_CTX - ANSWER_TOKENS    # prompt için kalan yer
# 1. turda prompt'ta token başına 3,56-3,65 karakter ölçüldü. Kod ve diff token başına daha az karakter tutabileceği için 3 alındı;
# sistem mesajı ve sohbet şablonu için 300 token ayrıldı. Kullanıcı mesajı bu sınırı geçmez.
USER_MAX_CHARS = (PROMPT_TOKENS - 300) * 3


class AdvisorError(Exception):
    """Ollama'ya ulaşılamadı veya cevap vermedi: kalan çağrılar yapılmaz."""


def _post(url, path, body, timeout):
    request = urllib.request.Request(url + path, data=json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read())


def _call_error(e, url, timeout):
    """urllib hatasını rapora yazılacak kısa nedene çevirir."""
    reason = getattr(e, "reason", e)
    if isinstance(e, (TimeoutError, socket.timeout)) or isinstance(reason, (TimeoutError, socket.timeout)):
        return f"zaman aşımı ({timeout} sn içinde cevap gelmedi)"
    if isinstance(e, urllib.error.HTTPError):
        return f"Ollama hata döndürdü: HTTP {e.code} ({e.read().decode(errors='replace')[:200]})"
    return f"Ollama'ya bağlanılamadı ({url}): {reason}"


def user_prompt(item):
    """1. turun kullanıcı mesajı biçimi. Kod kısmı sınırı aşarsa kesilir ve bu hem prompt'ta hem raporda yazar."""
    head = (f"Metot: {item['name']}\nGereksinim: {item['requirement']}\nTest kapsamı: {item['coverage']}\n\n"
            f"{item.get('code_title', 'Kod')}:\n```{item.get('lang', 'java')}\n")
    tail = "\n```"
    code, cut = item["code"], None
    room = USER_MAX_CHARS - len(head) - len(tail)
    if len(code) > room:
        note = f"\n[KESİLDİ: kodun ilk {{}} karakteri verildi, toplam {len(code)} karakter. Kalanını görmedin.]"
        keep = room - len(note.format(room))
        cut = f"kod {len(code)} karakter, prompt'a ilk {keep} karakteri sığdı"
        code = code[:keep] + note.format(keep)
    return head + code + tail, cut


def valid(data):
    return (isinstance(data, dict) and all(k in data for k in SCHEMA["required"])
            and data["risk_level"] in ("DÜŞÜK", "ORTA", "YÜKSEK")
            and isinstance(data["rules"], list) and isinstance(data["test_scenarios"], list))


def ask(item, url, timeout, max_tokens):
    """Tek çağrı. Dönüş: (cevap sözlüğü veya None, neden veya None, ölçüm bilgisi)."""
    prompt, cut = user_prompt(item)
    body = {"model": MODEL, "stream": False, "format": SCHEMA,
            "options": {"temperature": 0, "seed": 42, "num_ctx": NUM_CTX, "num_predict": max_tokens},
            "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": prompt}]}
    started = time.monotonic()
    try:
        r = _post(url, "/api/chat", body, timeout)
    except Exception as e:                  # bağlantı, zaman aşımı, HTTP: kalan çağrılar da başarısız olur
        raise AdvisorError(_call_error(e, url, timeout)) from e
    info = {"seconds": round(time.monotonic() - started, 1), "prompt_tokens": r.get("prompt_eval_count"),
            "output_tokens": r.get("eval_count"), "prompt_cut": cut}
    if (info["prompt_tokens"] or 0) > PROMPT_TOKENS:
        info["prompt_cut"] = (cut + "; " if cut else "") + \
            f"prompt {info['prompt_tokens']} token, ayrılan {PROMPT_TOKENS} token'ı aştı (baştan kırpılmış olabilir)"
    try:
        data = json.loads(r["message"]["content"])
    except (KeyError, TypeError, json.JSONDecodeError):
        data = None
    if r.get("done_reason") == "length":    # sınıra dayanan cevap, JSON'u tam olsa bile kesilmiş sayılır
        return None, f"cevap {max_tokens} token sınırında kesildi" + ("" if data else "; JSON yarım kaldı (bozuk)"), info
    if data is None:
        return None, "bozuk JSON (cevap ayrıştırılamadı)", info
    if not valid(data):
        return None, "JSON beklenen alanları içermiyor", info
    return data, None, info


def unload(url):
    """Modeli bellekten çıkarır ve /api/ps ile doğrular. Dönüş: rapora yazılacak tek cümle."""
    try:
        _post(url, "/api/generate", {"model": MODEL, "keep_alive": 0}, 30)
        for _ in range(15):
            with urllib.request.urlopen(url + "/api/ps", timeout=10) as response:
                if not any(m["name"] == MODEL for m in json.loads(response.read())["models"]):
                    return "Model bellekten çıkarıldı (/api/ps ile doğrulandı)."
            time.sleep(1)
        return "Model bellekten çıkarılamadı: /api/ps'te hâlâ görünüyor."
    except Exception as e:
        return f"Model bellekten çıkarılamadı: {_call_error(e, url, 30)}"


def advise(items, url, timeout, max_calls, max_tokens):
    """Maddeleri sırayla sorar. Hiçbir durumda istisna dışarı çıkmaz.
    Dönüş: {'results': [(madde, cevap, neden, ölçüm)], 'stopped': neden veya None, 'unload': cümle}"""
    results, stopped, called = [], None, False
    try:
        for n, item in enumerate(items):
            if stopped:
                results.append((item, None, stopped, {}))
            elif n >= max_calls:
                results.append((item, None, f"çağrı sınırı ({max_calls}) doldu", {}))
            else:
                called = True
                try:
                    results.append((item, *ask(item, url, timeout, max_tokens)))
                except AdvisorError as e:
                    stopped = str(e)
                    results.append((item, None, stopped, {}))
                except Exception as e:      # beklenmeyen hata da çıkış kodunu değiştirmez
                    stopped = f"beklenmeyen hata: {type(e).__name__}: {e}"
                    results.append((item, None, stopped, {}))
    finally:
        unloaded = unload(url) if called else "Model çağrılmadı; bellekten çıkarmaya gerek yok."
    if stopped and re.match(r"Ollama'ya bağlanılamadı", stopped):
        unloaded = "Ollama'ya ulaşılamadı; bellekte model yok."
    return {"results": results, "stopped": stopped, "unload": unloaded}
