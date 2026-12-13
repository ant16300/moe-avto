"""Review-only validation of Commons file references and declared licenses."""
import re
from urllib.parse import urlparse,unquote,parse_qs

def source_params(url):
    p=urlparse(url)
    if p.scheme!="https" or p.hostname!="commons.wikimedia.org" or p.username or p.password or p.fragment:
        raise ValueError("Unsupported Commons source")
    if p.path.startswith("/wiki/File:") and not p.query:
        return {"titles":unquote(p.path.removeprefix("/wiki/"))}
    if p.path=="/w/index.php":
        q=parse_qs(p.query,strict_parsing=True)
        if set(q)=={"curid"} and len(q["curid"])==1 and re.fullmatch(r"[1-9][0-9]{0,11}",q["curid"][0]):
            return {"pageids":q["curid"][0]}
    if not p.query:
        match=re.fullmatch(r"/wiki/Special:Redirect/page/([1-9][0-9]{0,11})",p.path)
        if match:return {"pageids":match.group(1)}
    raise ValueError("Unsupported Commons file reference")

def check_license(meta,claim,allow_by=False,allow_sa=False):
    by=claim=="CC BY 4.0" and allow_by
    sa=claim=="CC BY-SA 4.0" and allow_sa
    if not (by or sa) and claim!="CC0":raise ValueError("License not allowed in this review")
    name=meta.get("LicenseShortName","").upper()
    if name not in (("CC BY-SA 4.0",) if sa else ("CC BY 4.0",) if by else ("CC0","CC0 1.0")):
        raise ValueError("Individual file license mismatch")
    url=urlparse(meta.get("LicenseUrl",""))
    prefix=r"/licenses/by-sa/4\.0" if sa else r"/licenses/by/4\.0" if by else r"/publicdomain/zero/1\.0"
    if (url.scheme not in ("https","http") or url.hostname!="creativecommons.org" or url.username or url.password or
        not re.fullmatch(prefix+r"(?:/deed(?:\.[a-zA-Z-]+)?|/legalcode(?:\.[a-zA-Z-]+)?)?/?",url.path)):
        raise ValueError("License URL mismatch")
    if meta.get("AttributionRequired","").lower()!=("true" if by or sa else "false"):
        raise ValueError("Attribution condition not confirmed")
    if not meta.get("Artist","").strip():raise ValueError("Missing author")
    if (by or sa) and meta.get("Credit","")!="Own work":raise ValueError("CC BY source authorship requires independent review")
