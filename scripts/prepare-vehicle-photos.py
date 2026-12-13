#!/usr/bin/env python3
"""Build a redistributable, offline photo library from pinned sources.

Only vehicle identity facts and individually freely licensed Commons images
are used. No source-site code, logo, or unlicensed photo is copied.
No runtime downloads or API keys. Run at build preparation time.
"""
import base64
import collections
import concurrent.futures
import hashlib
import io
import json
import pathlib
import re
import shutil
import sys
import time
import urllib.parse
import urllib.error
import urllib.request

from PIL import Image, ImageOps

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/vehicle-photo-library"
PIN = "491917deada70d809d89113af165b0a1e9127ddc"
BASE = "https://raw.githubusercontent.com/pujiverse/Vehicle-Universe/" + PIN + "/"
# Road vehicles only: passenger cars, vans, pickups, motorcycles, trucks and buses.
# Never import rail (VT27–VT30), water, air or space categories.
TYPES = ("VT08","VT09","VT10","VT11","VT12","VT05","VT13","VT14","VT15","VT16")
ROAD_TYPES = frozenset(TYPES)
RAIL_NAME = re.compile(r"\b(?:locomotive|railcar|railbus|steam engine|trainset|streetcar|tramcar|электровоз|тепловоз|паровоз|трамвай|поезд)\b", re.IGNORECASE)
BUDGET = 48 * 1024 * 1024
MAX_PHOTO = 160 * 1024
LICENSE = re.compile(r"CC BY(?:-SA)? (?:2\.0|2\.5|3\.0|4\.0)$")
LICENSE_URL = re.compile(r"https?://creativecommons\.org/licenses/(?:by|by-sa)/(?:2\.0|2\.5|3\.0|4\.0)/?$")
UA = "MoeAvtoPhotoPreparation/1.1.1 (https://github.com/ant16300/moe-avto; offline photo catalog preparation)"
CURATED = [
    dict(id="kalina-2192-2013",name="Lada Kalina 2 (VAZ-2192)",brand="Lada",year="2013",
         aliases="Лада Калина II Калина 2 ВАЗ 2192",
         title="Lada Kalina II (VAZ-2192) front.JPG",author="ShinePhantom",
         license="CC BY-SA 3.0",licenseUrl="https://creativecommons.org/licenses/by-sa/3.0/",
         sha1="68c1f1ca074eaa9f291c95153ad3bd70eb608e27",
         headlightRegions=[[.468,.553,.588,.621],[.737,.529,.773,.591]]),
    dict(id="monjaro-2023-russia",name="Geely Monjaro (2023, Russia)",brand="Geely",year="2023",
         aliases="Джили Монджаро Монжаро",
         title="Geely Monjaro.jpg",author="Milhouse35",
         license="CC BY-SA 4.0",licenseUrl="https://creativecommons.org/licenses/by-sa/4.0/",
         sha1="7d1a00c9b96df7decbc08c3ec01a7f4ee580ccc8",
         headlightRegions=[[.325,.452,.458,.516],[.084,.446,.109,.501]]),
    dict(id="lada-2107-2012",name="Lada 2107 (VAZ-210740, 2012)",brand="Lada",year="2012",
         aliases="ВАЗ 2107 Лада 2107",
         title="2012 VAZ 210740 silver front.jpg",author="Throwawayacc222",
         license="CC0 1.0",licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/",
         sha1="216dc6cdf7922aa104071d6556e585bcac5e2375",
         headlightRegions=[[.032,.462,.087,.575],[.268,.566,.354,.679]]),
    dict(id="lada-vesta-ng-2023", name="Lada Vesta NG (2023, sedan)", brand="Lada", year="2023", aliases="Лада Веста НГ седан", title="2023 Lada Vesta white front.jpg", author="Throwawayacc222", license="CC0 1.0", licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/", sha1="8af0270b391a3497b178d6367bda998ce81f464f", headlightRegions=[[0.353,0.465,0.563,0.634]]),
    dict(id="lada-granta-fl-liftback-2020", name="Lada Granta FL (2020, liftback)", brand="Lada", year="2020", aliases="Лада Гранта лифтбек рестайлинг", title="2020 Lada Granta liftback white front.jpg", author="Throwawayacc222", license="CC0 1.0", licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/", sha1="f9c96115253b5883a47555666fcc193994f589e8", headlightRegions=[[0.529,0.505,0.742,0.663],[0.94,0.452,0.963,0.582]]),
    dict(id="lada-granta-fl-classic-sedan", name="Lada Granta FL Classic (sedan)", brand="Lada", year="", aliases="Лада Гранта Классик седан рестайлинг", title="Lada Granta Classic sedan white front.jpg", author="Throwawayacc222", license="CC0 1.0", licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/", sha1="4627e65b478830d26101caf44e335ea4f43c1ceb", headlightRegions=[[0.541,0.482,0.765,0.635]]),
    dict(id="haval-jolion-2020", name="Haval Jolion I (2020)", brand="Haval", year="2020", aliases="Хавал Джолион Джолион Хавейл", title="2020 Great Wall Haval Jolion (front).jpg", author="User 3204", license="CC BY-SA 4.0", licenseUrl="https://creativecommons.org/licenses/by-sa/4.0/", sha1="e8e2ae50985f81bb846821b89af367530fe3378c", headlightRegions=[[0.51,0.413,0.721,0.528]]),
    dict(id="renault-duster-i-fl", name="Renault Duster I (рестайлинг)", brand="Renault", year="2015", aliases="Рено Дастер 1 рестайлинг", title="Renault Duster Mk1 - Front View.jpg", author="(G)jabz", license="CC BY 4.0", licenseUrl="https://creativecommons.org/licenses/by/4.0/", sha1="4ad8874064f786f70b0eda9811c31fcdb70997a9", headlightRegions=[[0.484,0.476,0.588,0.554],[0.742,0.416,0.762,0.475]]),
    dict(id="chery-tiggo7-pro-max-2024", name="Chery Tiggo 7 Pro Max (2024)", brand="Chery", year="2024", aliases="Чери Тигго 7 Про Макс", title="2024 Chery Tiggo7 Pro Max white front.jpg", author="Throwawayacc222", license="CC0 1.0", licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/", sha1="99fc4c2eda6cc2b310bd55462ab270c8a357d4ae", headlightRegions=[[0.402,0.407,0.652,0.53],[0.057,0.394,0.103,0.461]]),
    dict(id="skoda-octavia-ii-fl-2011", name="Skoda Octavia II (рестайлинг, 2011)", brand="Skoda", year="2011", aliases="Шкода Октавия 2 А5 A5 рестайлинг", title="2011 Skoda Octavia dark blue front.jpg", author="Throwawayacc222", license="CC0 1.0", licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/", sha1="9fed9ae80a451368dc2725494f05e13e328ddc48", headlightRegions=[[0.222,0.537,0.422,0.692],[0.046,0.565,0.068,0.646]]),
    dict(id="lada-niva-travel-2021", name="Lada Niva Travel (2021)", brand="Lada", year="2021", aliases="Лада Нива Тревел ВАЗ 21230", title="2021 Lada Niva Travel 21230 silver front.jpg", author="Throwawayacc222", license="CC0 1.0", licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/", sha1="6eaeb983a20214bc7ec097b889b29ae3d08182b0", headlightRegions=[[0.209,0.46,0.416,0.556]])
]

# Additional front-view photos from individually checked Commons file pages.
# Identity, redistribution rights and reviewed lamp geometry are pinned
# to both the original and the encoded image.
EXTRA_PHOTOS = [
    dict(id="audi-a4-b8-sedan",name="Audi A4 (B8, sedan)",brand="Audi",year="2008",aliases="Ауди А4 B8 седан",title="Audi A4 B8 front.jpg",author="M 93",license="CC BY-SA 3.0",licenseUrl="https://creativecommons.org/licenses/by-sa/3.0/",sha1="be15b13821ad84c8b1a33abb9dee169e02e2eb20",reviewedWebpSha256="c2dd4fe7a4c2e3582454c848968b0e83663ce59781c1aa8977f050ed573bb384",headlightRegions=[[0.4673,0.5,0.6735,0.6184],[0.9184,0.4868,0.9408,0.5724]]),
    dict(id="nissan-qashqai-j11-fl",name="Nissan Qashqai (J11, facelift)",brand="Nissan",year="2017",aliases="Ниссан Кашкай J11 рестайлинг Кашкай 2",title="2017 Nissan Qashqai N-Connecta DCi 1.5 facelift Front.jpg",author="Vauxford",license="CC BY-SA 4.0",licenseUrl="https://creativecommons.org/licenses/by-sa/4.0/",sha1="c19a4e8d250b222bf4bf2874dc7c6625cc9dadb3",reviewedWebpSha256="433dc9f0b05243759e4022928a55f1b7ae31a4afbba206e638cbd0a63efc43b4",headlightRegions=[[0.3122,0.433,0.5449,0.5567],[0.0592,0.4089,0.1102,0.5017]]),
    dict(id="mazda-cx5-kf",name="Mazda CX-5 (KF)",brand="Mazda",year="2017",aliases="Мазда СХ-5 CX5 второе поколение",title="2017 Mazda CX-5 CDTi 2.2 Front.jpg",author="Vauxford",license="CC BY-SA 4.0",licenseUrl="https://creativecommons.org/licenses/by-sa/4.0/",sha1="b195d18801f3df7cae978552fff7daf056a631ca",reviewedWebpSha256="323d53a60f18df5bb3e662aa73a052976042811a914f9532c649393a1f4b1624",headlightRegions=[[0.5204,0.4747,0.8122,0.5949]]),
    dict(id="skoda-rapid-russia-2017",name="Skoda Rapid (2017, Russia)",brand="Skoda",year="2017",aliases="Шкода Рапид",title="2017 Skoda Rapid green front.jpg",author="Throwawayacc222",license="CC0 1.0",licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/",sha1="e73e74ec7a09f40fbc46efd6276c85e823b6a548",reviewedWebpSha256="2b2863d7954b4bdc134575141b6349aed84b9783559560ff587f122cee4316cc",headlightRegions=[[0.6469,0.5181,0.8061,0.6064]]),
    dict(id="renault-logan-ii-stepway",name="Renault Logan II Stepway (2020)",brand="Renault",year="2020",aliases="Рено Логан 2 Степвей",title="2020 Renault Logan Stepway front.jpg",author="Throwawayacc222",license="CC0 1.0",licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/",sha1="76315f42fca1b6a15b10a51dbe728dfd3c0c2ab5",reviewedWebpSha256="5eec2a3a25340eb59be4960e25eaea6b83f439a28b31756e2b7c5a49580e9291",headlightRegions=[[0.1653,0.4755,0.3224,0.6075]]),
    dict(id="mitsubishi-outlander-iv",name="Mitsubishi Outlander (IV)",brand="Mitsubishi",year="2021",aliases="Митсубиси Аутлендер 4",title="Mitsubishi Outlander (front), Manhattan, New York City.jpg",author="Jason Lawrence",license="CC BY 4.0",licenseUrl="https://creativecommons.org/licenses/by/4.0/",sha1="ee2374898326fef0dded1ffc0f52bb7036e57d79",reviewedWebpSha256="152111c84843f988212f699812c77138be037ff82fba26c78ef163acb2a1f89b",headlightRegions=[[0.3435,0.5507,0.4239,0.6435]]),
]


def fetch(url, limit=8*1024*1024):
    last=None
    for attempt in range(4):
        try:
            request=urllib.request.Request(url,headers={"User-Agent":UA,"Accept":"*/*"})
            with urllib.request.urlopen(request,timeout=35) as response:
                data=response.read(limit+1)
            if len(data)>limit: raise ValueError("source exceeds limit")
            return data
        except urllib.error.HTTPError as err:
            last=err
            if err.code not in (429, 500, 502, 503, 504): break
            if attempt==3: break
            delay=30*(2**attempt)
            retry=err.headers.get("Retry-After","")
            if retry:
                try:
                    delay=max(delay,int(retry))
                except ValueError:
                    from email.utils import parsedate_to_datetime
                    try: delay=max(delay,parsedate_to_datetime(retry).timestamp()-time.time())
                    except (ValueError,TypeError,OverflowError): pass
            if delay>300: break  # Respect longer server-requested pauses; fail closed.
            print(f"Source HTTP {err.code}; retrying after {delay:.0f} seconds",flush=True)
            time.sleep(delay)
        except (OSError,ValueError) as err:
            last=err
            if attempt<3: time.sleep(2**attempt)
    raise RuntimeError(f"Unable to read {url}: {last}")

def source_url(title):
    return "https://commons.wikimedia.org/wiki/File:" + urllib.parse.quote(title.replace(" ","_"),safe="")

def compact(value, limit=600):
    return " ".join(str(value or "").split())[:limit]

def webp(data,maxedge=960):
    with Image.open(io.BytesIO(data)) as original:
        if original.width*original.height>50_000_000: raise ValueError("oversized image")
        image=ImageOps.exif_transpose(original).convert("RGB")
        image.thumbnail((maxedge,maxedge),Image.Resampling.LANCZOS)
        for quality in (84,74,64,54):
            result=io.BytesIO()
            image.save(result,format="WEBP",quality=quality,method=4)
            if result.tell()<=MAX_PHOTO: return result.getvalue()
    raise ValueError("image does not fit byte limit")

def direct_photo(entry):
    title=entry["title"].replace(" ","_")
    md5=hashlib.md5(title.encode()).hexdigest()
    url="https://upload.wikimedia.org/wikipedia/commons/"+md5[0]+"/"+md5[:2]+"/"+urllib.parse.quote(title,safe="")
    data=fetch(url)
    if hashlib.sha1(data).hexdigest()!=entry["sha1"]: raise ValueError("Commons original changed")
    result=dict(entry)
    result.pop("sha1")
    result["vehicleType"]="passenger"
    result["source"]=source_url(entry["title"])
    result["changes"]="Уменьшение размера и кодирование WebP; возможна визуальная подсветка фар."
    encoded=webp(data)
    reviewed_hash=result.pop("reviewedWebpSha256", None)
    if reviewed_hash and hashlib.sha256(encoded).hexdigest()!=reviewed_hash:
        raise ValueError("Reviewed WebP differs from visually checked image")
    return result,encoded

def cc0_credit(c):
    return (c.get("license") in ("CC0", "CC0 1.0")
            and re.fullmatch(r"https?://creativecommons\.org/publicdomain/zero/1\.0(?:/|/deed\.[A-Za-z-]+)?", str(c.get("license_url",""))) is not None)

# The upstream S-Class entry is a close-up of the Mercedes emblem, not a car.
# Exclude the exact reviewed record rather than a whole make/model.
REJECTED_PHOTO_IDS = {"Q461469": "Mercedes-Benz emblem; no vehicle visible"}
# Individually identified rail and maritime records incorrectly included in
# the upstream road-vehicle types. Use exact IDs, not brand-wide exclusions.
REJECTED_PHOTO_IDS.update({id: "Rail or maritime vehicle; outside garage categories"
    for id in ["Q1648680","Q891794","Q16986671","Q5011973","Q458933","Q5903351","Q22328892","Q837016","Q3332996","Q2033291","Q961538","Q687696","Q1326211","Q10874156","Q10874163","Q2618190","Q10874174","Q1490004","Q1816018","Q46204","Q75732387","Q83571696","Q117022943","Q83631135","Q83638550","Q83631234","Q117020723","Q751742","Q20828944","Q135914764","Q140634783","Q110446271","Q56859242","Q95139790","Q52341023"]})

def eligible(record, include_cc0=False):
    # Check individual records too, not only the requested source category.
    if record.get("type_id") not in ROAD_TYPES or RAIL_NAME.search(str(record.get("name") or "")):
        return False
    if record.get("id") in REJECTED_PHOTO_IDS:
        return False
    c=record.get("image_credit") or {}
    allowed=(LICENSE.fullmatch(str(c.get("license",""))) and LICENSE_URL.fullmatch(str(c.get("license_url",""))))
    if include_cc0:
        allowed=cc0_credit(c)
    return (re.fullmatch(r"[A-Za-z0-9_-]+",str(record.get("id","")))
            and re.fullmatch(r"VT\d{2}-b\d+-\d+",str(record.get("img_chunk","")))
            and record.get("image") and record.get("name") and record.get("brand")
            and compact(c.get("artist")) and allowed)

def metadata(record):
    c=record["image_credit"]
    title=compact(record["image"],800)
    kind=record.get("type_id","")
    category=("motorcycle" if kind=="VT05" else "lightCommercial" if kind in ("VT11","VT12")
              else "commercial" if kind in ("VT13","VT14","VT15","VT16") else "passenger")
    return dict(id=record["id"],name=compact(record["name"],180),brand=compact(record["brand"],120),vehicleType=category,
        year=compact(record.get("first_launched"),20),title=title,author=compact(c["artist"],800),
        license="CC0 1.0" if cc0_credit(c) else c["license"],
        licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/" if cc0_credit(c) else c["license_url"].replace("http:","https:",1),
        source=source_url(title),changes="Уменьшение размера и кодирование WebP; возможна визуальная подсветка фар.")

def get_json(path):
    return json.loads(fetch(BASE+path))

def chunk_data(chunk):
    return get_json("img/"+chunk+".json")

def main():
    tmp=OUT.with_name(OUT.name+".tmp")
    if tmp.exists(): shutil.rmtree(tmp)
    tmp.mkdir(parents=True)
    records=[]; used=set(); used_sources=set(); errors=[]; total=0
    def add(entry,content):
        nonlocal total
        if entry["id"] in used or entry["source"] in used_sources or total+len(content)>BUDGET:return False
        entry=dict(entry,file=entry["id"]+".webp")
        (tmp/entry["file"]).write_bytes(content)
        records.append(entry);used.add(entry["id"]);used_sources.add(entry["source"]);total+=len(content)
        return True

    # Direct photos have visually checked lamp coordinates, bound to verified originals.
    for entry in CURATED:
        try:
            time.sleep(3)  # Keep requests to Wikimedia sequential and spaced.
            item,photo=direct_photo(entry);add(item,photo)
        except Exception as error:
            errors.append({"id":entry["id"],"error":str(error)})
            print("Curated photo unavailable:",entry["id"],error, file=sys.stderr)

    missing_curated = sorted({entry["id"] for entry in CURATED} - used)
    if missing_curated:
        raise RuntimeError("Required reviewed vehicle photos unavailable: " + ", ".join(missing_curated))

    # Keep optional new photos separate from mandatory, previously reviewed assets.
    # A missing original must be reported, not replaced with a different model.
    for entry in EXTRA_PHOTOS:
        try:
            time.sleep(3)
            item,photo=direct_photo(entry)
            if not add(item,photo):
                raise ValueError("Duplicate or insufficient photo budget")
        except Exception as error:
            errors.append({"id":entry["id"],"error":str(error)})
            print("Additional photo unavailable:",entry["id"],error,file=sys.stderr)

    missing_extra=sorted(e["id"] for e in EXTRA_PHOTOS if e.get("headlightRegions") and e["id"] not in used)
    if missing_extra:
        raise RuntimeError("Required reviewed additional photos unavailable: " + ", ".join(missing_extra))

    reviewed=json.loads((ROOT / 'scripts/reviewed-headlights.json').read_text(encoding='utf-8'))
    matched_reviewed=set()
    groups=collections.OrderedDict()
    cc0_groups=collections.OrderedDict()
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
        futures=[executor.submit(get_json,"data/p/"+kind+".json") for kind in TYPES]
        for kind,future in zip(TYPES,futures):
            try:
                for record in future.result():
                    if eligible(record):
                        groups.setdefault(record["img_chunk"],[]).append(record)
                    elif eligible(record,include_cc0=True):
                        cc0_groups.setdefault(record["img_chunk"],[]).append(record)
            except Exception as error:
                errors.append({"type":kind,"error":str(error)})
        # Fetch in bounded groups: avoid keeping the entire source image corpus in RAM.
        # Preserve the existing licensed corpus and reviewed photo IDs first.
        for group in (groups,cc0_groups):
            chunks=list(group)
            for start in range(0,len(chunks),4):
                if total>=BUDGET:break
                batch=chunks[start:start+4]
                jobs=[executor.submit(chunk_data,chunk) for chunk in batch]
                for chunk,job in zip(batch,jobs):
                    try: images=job.result()
                    except Exception as error:
                        errors.append({"chunk":chunk,"error":str(error)});continue
                    for record in group[chunk]:
                        encoded=images.get(record["id"],"")
                        prefix="data:image/webp;base64,"
                        if not isinstance(encoded,str) or not encoded.startswith(prefix):continue
                        try:
                            data=base64.b64decode(encoded[len(prefix):],validate=True)
                            if len(data)>MAX_PHOTO:
                                data=webp(data)
                            else:
                                with Image.open(io.BytesIO(data)) as image:
                                    if image.format!="WEBP" or image.width>1440 or image.height>1440:
                                        raise ValueError("Unexpected thumbnail format")
                                    image.verify()
                            item=metadata(record)
                            review=reviewed.get(item["id"])
                            if review and hashlib.sha256(data).hexdigest()==review["sha256"]:
                                item.update(name=review["name"],year=review["year"],
                                            headlightRegions=review["headlightRegions"])
                            if add(item,data) and review and item.get("headlightRegions"):
                                matched_reviewed.add(item["id"])
                        except (ValueError,OSError) as error:
                            errors.append({"id":record["id"],"error":str(error)})
    missing_reviewed=sorted(set(reviewed)-matched_reviewed)
    if missing_reviewed:
        raise RuntimeError('Reviewed photo bytes unavailable or changed: '+', '.join(missing_reviewed))
    brand_counts=collections.Counter(e["brand"] for e in records)
    if len(records)<2151 or len(brand_counts)<60:
        raise RuntimeError(f"Photo library regressed: {len(records)} photos, {len(brand_counts)} brands; expected at least 2151 / 60 after explicit rejection of non-road photos")
    records.sort(key=lambda e:(e["brand"].casefold(),e["name"].casefold(),e["id"]))
    (tmp/"index.json").write_text(json.dumps(records,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
    report={"sourceCommit":PIN,"photos":len(records),"brands":len({e["brand"] for e in records}),
        "photoBytes":total,"photosByBrand":dict(sorted(brand_counts.items())),
        "photosByType":dict(sorted(collections.Counter(e["vehicleType"] for e in records).items())),
        "rejectedPhotos":REJECTED_PHOTO_IDS,
        "extraPhotosIncluded":[e["id"] for e in EXTRA_PHOTOS if e["id"] in used],
        "extraPhotosMissing":[e["id"] for e in EXTRA_PHOTOS if e["id"] not in used],
        "curatedMasks":[e["id"] for e in records if e.get("headlightRegions")],
        "errors":errors,"note":"Model candidates from source metadata, not individually visually verified; user confirms generation."}
    (tmp/"coverage.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
    if OUT.exists():shutil.rmtree(OUT)
    tmp.rename(OUT)
    print(json.dumps({k:v for k,v in report.items() if k!="errors"},ensure_ascii=False))

if __name__=="__main__":
    main()
