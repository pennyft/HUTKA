#!/usr/bin/env python3
"""
Скачивает настоящие фото машин из Wikimedia Commons (свободные лицензии) в seed-photos/<набор>/ для DemoDataSeeder.

Запуск из корня проекта:   python scripts/fetch_photos.py            (все 15 наборов, до 8 фото на набор)
                           python scripts/fetch_photos.py skoda-octavia vw-polo
                           python scripts/fetch_photos.py --per-set 10

Только стандартная библиотека Python 3.9+. Рядом создаётся seed-photos/CREDITS.csv: автор, лицензия и страница файла
(лицензии Commons требуют указывать автора; для публичного показа оставьте эти данные у себя).

ВАЖНО: поиск по тексту находит и салоны, моторы, логотипы. После скачивания просмотрите папки и удалите лишнее:
в каждой должно остаться не меньше 5 хороших снимков машины. Скрипт отсеивает только по формату, размеру и пропорциям.
"""
import csv
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://commons.wikimedia.org/w/api.php"
# Политика Wikimedia требует User-Agent с контактом: подставьте свой email или адрес репозитория.
USER_AGENT = "HutkaDemoSeed/1.0 (student project; contact: you@example.com)"

# набор -> строка поиска
SETS = {
    "skoda-octavia": "Skoda Octavia",
    "vw-polo": "Volkswagen Polo sedan",
    "vw-passat": "Volkswagen Passat",
    "vw-tiguan": "Volkswagen Tiguan",
    "kia-rio": "Kia Rio",
    "kia-sportage": "Kia Sportage",
    "hyundai-solaris": "Hyundai Solaris",
    "renault-logan": "Renault Logan",
    "toyota-corolla": "Toyota Corolla",
    "toyota-camry": "Toyota Camry",
    "toyota-rav4": "Toyota RAV4",
    "ford-focus": "Ford Focus",
    "geely-coolray": "Geely Coolray",
    "bmw-3-series": "BMW 3 Series",
    "tesla-model-3": "Tesla Model 3",
}
ALLOWED_MIME = {"image/jpeg", "image/png"}  # ImageCompressor на бэке читает JPEG/PNG, WebP не умеет
MIN_WIDTH = 1000
ASPECT = (1.2, 2.2)  # ширина/высота: горизонтальные кадры, без вертикальных и квадратных
LICENSE_OK = re.compile(r"^(CC BY|CC0|Public domain|PD)", re.I)
# Wikimedia отдаёт миниатюры только стандартных ширин (…, 1280, 1920, 3840): нестандартная ширина может давать отказ
THUMB_WIDTH = 1920
RETRY_WAITS = [10, 20, 40, 80, 120]  # секунды ожидания при 429/503, если сервер не прислал Retry-After
PAUSE_FILE = 2.5
PAUSE_SET = 6.0


def open_with_retry(url, timeout):
    """urlopen с ожиданием и повтором при 429/503: Wikimedia ограничивает частоту запросов."""
    for attempt in range(len(RETRY_WAITS) + 1):
        req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        try:
            return urllib.request.urlopen(req, timeout=timeout)
        except urllib.error.HTTPError as e:
            if e.code not in (429, 503) or attempt == len(RETRY_WAITS):
                raise
            header = e.headers.get("Retry-After") if e.headers else None
            wait = int(header) if header and header.isdigit() else RETRY_WAITS[attempt]
            print(f"    сервер просит подождать ({e.code}), жду {wait} с...")
            time.sleep(min(wait, 300))


def api_get(params):
    with open_with_retry(API + "?" + urllib.parse.urlencode(params), 30) as r:
        return json.load(r)


def search(query, limit):
    return api_get({
        "action": "query", "format": "json", "generator": "search", "gsrnamespace": 6, "gsrlimit": limit,
        "gsrsearch": f"{query} filetype:bitmap -interior -engine -logo -badge -wheel",
        "prop": "imageinfo", "iiprop": "url|mime|size|extmetadata", "iiurlwidth": THUMB_WIDTH,
    })


def strip_html(s):
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", s or "")).strip()


def pick_candidates(response, want):
    """Из ответа API оставляет подходящие файлы (формат, размер, пропорции, лицензия), по порядку релевантности."""
    pages = (response.get("query") or {}).get("pages") or {}
    out = []
    for page in sorted(pages.values(), key=lambda p: p.get("index", 0)):
        info = (page.get("imageinfo") or [None])[0]
        if not info or info.get("mime") not in ALLOWED_MIME:
            continue
        w, h = info.get("width") or 0, info.get("height") or 0
        if w < MIN_WIDTH or h <= 0 or not (ASPECT[0] <= w / h <= ASPECT[1]):
            continue
        meta = info.get("extmetadata") or {}
        lic = (meta.get("LicenseShortName") or {}).get("value", "")
        if not LICENSE_OK.match(lic):
            continue
        out.append({
            "url": info.get("thumburl") or info["url"],
            "original": info["url"],
            "mime": info["mime"],
            "title": page.get("title", ""),
            "author": strip_html((meta.get("Artist") or {}).get("value", "")),
            "license": lic,
            "page": info.get("descriptionurl", ""),
        })
        if len(out) >= want:
            break
    return out


def download(c, dest):
    """Сначала миниатюра нужной ширины; если отказ (403/404), пробуем оригинал."""
    last = None
    for url in dict.fromkeys([c["url"], c.get("original") or c["url"]]):
        try:
            with open_with_retry(url, 60) as r:
                dest.write_bytes(r.read())
            return
        except urllib.error.HTTPError as e:
            last = e
    raise last


def next_index(folder):
    """Следующий свободный номер файла: не перезаписывает уже скачанные, даже если в нумерации есть пропуски."""
    used = [int(m.group(1)) for p in folder.iterdir() if (m := re.match(r"^(\d+)\.(jpg|jpeg|png)$", p.name, re.I))]
    return max(used, default=0) + 1


def downloaded_titles(credits_path, name):
    """Названия файлов Commons, уже скачанных для набора (по CREDITS.csv): при повторном запуске их пропускаем."""
    if not credits_path.exists():
        return set()
    with credits_path.open(newline="", encoding="utf-8") as f:
        return {row["title"] for row in csv.DictReader(f) if row.get("file", "").startswith(name + "/")}


def main(argv):
    per_set = 8
    names = []
    it = iter(argv)
    for a in it:
        if a == "--per-set":
            per_set = int(next(it))
        else:
            names.append(a)
    names = names or list(SETS)
    unknown = [n for n in names if n not in SETS]
    if unknown:
        sys.exit(f"Неизвестные наборы: {unknown}. Допустимые: {list(SETS)}")

    root = Path("seed-photos")
    root.mkdir(exist_ok=True)
    credits_path = root / "CREDITS.csv"
    new_file = not credits_path.exists()
    already = {n: downloaded_titles(credits_path, n) for n in names}
    with credits_path.open("a", newline="", encoding="utf-8") as cf:
        w = csv.writer(cf)
        if new_file:
            w.writerow(["file", "title", "author", "license", "source_page"])
        for name in names:
            folder = root / name
            folder.mkdir(exist_ok=True)
            have = len([p for p in folder.iterdir() if p.suffix.lower() in (".jpg", ".jpeg", ".png")])
            if have >= per_set:
                print(f"{name}: уже есть {have} файлов, пропуск")
                continue
            try:
                # берём с запасом: часть результатов отсеется фильтрами, часть не скачается
                found = pick_candidates(search(SETS[name], per_set * 6), per_set * 3)
            except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as e:
                print(f"{name}: ошибка поиска ({e}); запустите скрипт ещё раз позже, он продолжит с места остановки")
                continue
            found = [c for c in found if c["title"] not in already[name]]
            print(f"{name}: новых кандидатов {len(found)}, нужно ещё {per_set - have}")
            idx = next_index(folder)
            got = 0
            for c in found:
                if got >= per_set - have:
                    break
                ext = ".png" if c["mime"] == "image/png" else ".jpg"
                dest = folder / f"{idx:02d}{ext}"
                try:
                    download(c, dest)
                except (urllib.error.URLError, TimeoutError) as e:
                    print(f"  пропуск {c['title']}: не скачалось ({e})")
                    continue
                w.writerow([f"{name}/{dest.name}", c["title"], c["author"], c["license"], c["page"]])
                cf.flush()
                print(f"  {dest.name}  {c['license']}  {c['title']}")
                idx += 1
                got += 1
                time.sleep(PAUSE_FILE)
            time.sleep(PAUSE_SET)


if __name__ == "__main__":
    main(sys.argv[1:])