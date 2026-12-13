"""Fail-closed metadata requirements for reviewed vehicle photos."""
import re
from urllib.parse import urlparse
LICENSES={"cc0":"https://creativecommons.org/publicdomain/zero/1.0/",
          "public-domain":"https://creativecommons.org/publicdomain/mark/1.0/",
          "cc-by":"https://creativecommons.org/licenses/by/4.0/"}
def nonblank(entry,key):
    return isinstance(entry.get(key),str) and bool(entry[key].strip())
def check_rights(entry):
    source_type=entry.get("sourceType")
    if source_type=="generated":return
    if source_type not in LICENSES:raise ValueError("Unapproved artwork source type")
    source=urlparse(entry.get("sourceUrl") or "")
    if (entry.get("rightsVerified") is not True or not nonblank(entry,"rightsEvidence") or
        not re.fullmatch(r"[a-f0-9]{64}",entry.get("sourceSha256") or "") or
        source.scheme!="https" or not source.hostname or source.username or source.password or
        entry.get("licenseUrl")!=LICENSES[source_type]):
        raise ValueError("Unverified artwork rights")
    if source_type=="cc-by":
        if (entry.get("license")!="CC BY 4.0" or
            any(not nonblank(entry,k) for k in ("author","title","changes","attributionEvidence")) or
            entry.get("thirdPartyRightsReviewed") is not True or
            any(k in entry and not isinstance(entry[k],str) for k in ("copyrightNotice","attributionNotice","disclaimerNotice","priorChanges"))):
            raise ValueError("Incomplete CC BY attribution or rights review")
