#!/usr/bin/env python3
"""Find additional *candidates* for missing car models. Metadata first; no mass image downloads."""
import argparse
import collections
import html
import json
import pathlib
import re
import time
import unicodedata
import urllib.parse
import urllib.request
from urllib.error import HTTPError

UA="MoeAvtoCatalogPreparation/1.1.1 (https://github.com/ant16300/moe-avto; offline photo catalog)"
def norm(s):
    s=unicodedata.normalize("NFKD",s.casefold())
    s="".join(c for c in s if not unicodedata.combining(c))
    return " ".join(re.findall(r"[^\W_]+",s))
def get(url,params):
    req=urllib.request.Request(url+"?"+urllib.parse.urlencode(params),headers={"User-Agent":UA,"Accept":"application/json"})
    try:
        with urllib.request.urlopen(req,timeout=60) as f:
            return json.load(f)
    except HTTPError as e:
        if e.code in (429,503):
            raise SystemExit("Service limited requests; stop this batch and retry later. Retry-After: "+str(e.headers.get("Retry-After")))
        raise
def clean(x):
    return html.unescape(re.sub(r"<[^>]*>","",x or "")).strip()
def main():
    p=argparse.ArgumentParser()
    p.add_argument("--audit",type=pathlib.Path,default=pathlib.Path("photo-audit/gaps.json"))
    p.add_argument("--out",type=pathlib.Path,default=pathlib.Path("new-photo-candidates"))
    p.add_argument("--limit",type=int,default=200)
    p.add_argument("--offset",type=int,default=0)
    p.add_argument("--matches",type=pathlib.Path)
    a=p.parse_args()
    a.out.mkdir(parents=True,exist_ok=True)
    gaps=json.loads(a.audit.read_text())
    missing=collections.defaultdict(list)
    for e in gaps:
        if e["status"]=="missing_photo":
            missing[norm(e["brand"])].append(e)
    query="""SELECT DISTINCT ?model ?modelLabel ?makeLabel ?image WHERE {
      ?model wdt:P31 wd:Q3231690; wdt:P176 ?make; wdt:P18 ?image.
      SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
    } LIMIT 25000"""
    raw=get("https://query.wikidata.org/sparql",{"query":query,"format":"json"}) if a.matches is None else {"results":{"bindings":[]}}
    by_title={}
    for row in raw["results"]["bindings"]:
        make=row["makeLabel"]["value"]
        label=row["modelLabel"]["value"]
        name=norm(label)
        title=urllib.parse.unquote(row["image"]["value"].rsplit("/",1)[-1]).replace("_"," ")
        for gap in missing[norm(make)]:
            words=set(norm(gap["model"]).split())
            if words and words<=set(name.split()):
                by_title.setdefault(title,{"id":row["model"]["value"].rsplit("/",1)[-1],
                    "brand":gap["brand"],"model":gap["model"],"wikidataLabel":label,"title":title})
    ordered=json.loads(a.matches.read_text(encoding="utf-8")) if a.matches else sorted(by_title.values(),key=lambda x:(x["brand"],x["model"],x["title"]))
    (a.out/"model-matches.json").write_text(json.dumps(ordered,ensure_ascii=False,indent=2))
    verified=[]
    upper=min(a.offset+a.limit,len(ordered))
    for i in range(a.offset,upper,20):
        batch=ordered[i:min(i+20,upper)]
        lookup={norm(e["title"]):e for e in batch}
        result=get("https://commons.wikimedia.org/w/api.php",{
            "action":"query","prop":"imageinfo","iiprop":"url|extmetadata|sha1",
            "iiurlwidth":640,"titles":"|".join("File:"+e["title"] for e in batch),
            "format":"json","formatversion":2,"maxlag":5})
        if "error" in result:
            raise SystemExit(str(result["error"]))
        for page in result["query"]["pages"]:
            entry=lookup.get(norm(page["title"].removeprefix("File:")))
            if not entry or not page.get("imageinfo"):
                continue
            info=page["imageinfo"][0]
            m=info.get("extmetadata",{})
            license=clean(m.get("LicenseShortName",{}).get("value"))
            url=clean(m.get("LicenseUrl",{}).get("value"))
            author=clean(m.get("Artist",{}).get("value"))
            if not re.fullmatch(r"CC BY(?:-SA)? (?:2\.0|2\.5|3\.0|4\.0)",license):
                continue
            if not re.fullmatch(r"https?://creativecommons\.org/licenses/(?:by|by-sa)/(?:2\.0|2\.5|3\.0|4\.0)/?",url) or not author:
                continue
            if m.get("Restrictions",{}).get("value"):
                continue
            verified.append(dict(entry,author=author,license=license,licenseUrl=url,source=info.get("descriptionurl"),
                   thumbnail=info.get("thumburl"),sourceSha1=info.get("sha1"),review="unreviewed model and front-view candidate"))
        (a.out/"licensed-candidates.json").write_text(json.dumps(verified,ensure_ascii=False,indent=2))
        time.sleep(2)
    print(json.dumps({"identityMatches":len(ordered),"licenseCandidates":len(verified)}))
if __name__=="__main__":
    main()
