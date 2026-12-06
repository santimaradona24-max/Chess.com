"""Build a channel manifest from an already release-signed APK; does not publish."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
from urllib.parse import urlsplit

def checked_origin(url: str, host: str):
    p=urlsplit(url)
    return p.scheme=="https" and p.hostname==host.lower() and p.username is None and p.password is None and not p.fragment and p.port in (None,443)

def manifest(apk, *, url, host, pinned, previous, expected, aapt, signer):
    if not checked_origin(url,host):raise ValueError("bad APK origin")
    if not apk.is_file() or not 0<apk.stat().st_size<=96*1024*1024:raise ValueError("bad APK size")
    fingerprint=pinned.lower().replace(":","")
    if not re.fullmatch(r"[0-9a-f]{64}",fingerprint):raise ValueError("bad pinned fingerprint")
    signed=subprocess.check_output([signer,"verify","--verbose","--print-certs",apk],text=True)
    detected=re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)",signed)
    if detected!=[fingerprint]:raise ValueError("not signed by the release key")
    identity=subprocess.check_output([aapt,"dump","badging",apk],text=True)
    match=re.search(r"^package: name='([^']+)' versionCode='(\d+)'",identity,re.M)
    if not match or match[1]!=expected or int(match[2])<=previous:
        raise ValueError("wrong package or version did not increase")
    with apk.open("rb") as f:digest=hashlib.file_digest(f,"sha256").hexdigest()
    return dict(packageName=match[1],versionCode=int(match[2]),size=apk.stat().st_size,sha256=digest,apk=url)

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("apk",type=Path);p.add_argument("--url",required=True);p.add_argument("--host",required=True)
    p.add_argument("--certificate-sha256",required=True);p.add_argument("--previous",required=True,type=int)
    p.add_argument("--package",required=True);p.add_argument("--aapt",required=True);p.add_argument("--apksigner",required=True)
    a=p.parse_args()
    print(json.dumps(manifest(a.apk,url=a.url,host=a.host,pinned=a.certificate_sha256,previous=a.previous,
                              expected=a.package,aapt=a.aapt,signer=a.apksigner),sort_keys=True))
