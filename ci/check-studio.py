import hashlib
from pathlib import Path
from xml.etree import ElementTree as E

p=Path("app/src/main")
ns="{http://schemas.android.com/apk/res/android}"
manifest=E.parse(p/"AndroidManifest.xml")
app=manifest.find("application")
assert app.get(ns+"label") == "Chess Vision Studio"
assert 'org.chessvision.studio.beta' in Path("app/build.gradle.kts").read_text()
assert not any(x.get(ns+"name")=="android.permission.INTERNET" and x.get("{http://schemas.android.com/tools}node")!="remove" for x in manifest.findall('uses-permission'))
s=(p/"java/com/chessvision/lab/ManualActivity.kt").read_bytes()
board=b"class ManualBoardService"+s.split(b"class ManualBoardService",1)[1]
assert hashlib.sha256(board).hexdigest()==Path("ci/emerald-board.sha").read_text().strip()
assert b'HybridPracticeActivity::class.java' in s
assert manifest.find("./application/activity[@"+ns+"name='.HybridPracticeActivity']").get(ns+"exported")=="false"
print("Studio package, offline manifest and unchanged Emerald overlay verified")
