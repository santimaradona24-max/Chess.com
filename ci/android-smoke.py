#!/usr/bin/env python3
"""Install real APKs and exercise the signed beta using the same launcher as a phone."""
import pathlib,re,subprocess,sys,time,xml.etree.ElementTree as ET
out=pathlib.Path("ci-out")
out.mkdir(exist_ok=True)
def adb(*args, secs=45, check=True):
    return subprocess.run(["adb",*args],check=check,timeout=secs,capture_output=True)
def ui():
    adb("shell","uiautomator","dump","/sdcard/studio.xml")
    return ET.fromstring(adb("shell","cat","/sdcard/studio.xml").stdout)
def wait_text(pat, timeout=70):
    limit=time.monotonic()+timeout
    while time.monotonic() < limit:
        try:
            tree=ui()
            for n in tree.iter("node"):
                if re.search(pat,n.get("text","")): return n
                if re.match("No pude (preparar|calcular)",n.get("text","")):
                    raise RuntimeError(n.get("text"))
        except (subprocess.SubprocessError,ET.ParseError):
            pass
        time.sleep(1)
    raise RuntimeError(f"Expected UI text not found: {pat}")
def tap(node):
    x,y,r,b=map(int,re.findall(r"\d+",node.attrib["bounds"]))
    adb("shell","input","tap",str((x+r)//2),str((y+b)//2))
def screenshot(name):
    image=adb("exec-out","screencap","-p").stdout
    assert image.startswith(b"\x89PNG\r\n\x1a\n") and len(image)>3000
    (out/name).write_bytes(image)
pkg="org.chessvision.studio.beta"
old="org.chessvision.diagnostics"
try:
    adb("install","--no-incremental",sys.argv[1],secs=130)
    adb("install","--no-incremental",sys.argv[2],secs=130)
    for p in (old,pkg):
        assert adb("shell","pm","path",p).stdout.startswith(b"package:"),p
    adb("shell","svc","wifi","disable",check=False)
    adb("shell","svc","data","disable",check=False)
    adb("shell","am","start","-W","-n",pkg+"/com.chessvision.lab.ManualActivity",secs=60)
    mode=wait_text("Práctica híbrida")
    screenshot("inicio-android.png")
    tap(mode)
    wait_text("Elegí blancas o negras")
    black=wait_text("^Jugar con negras$")
    assert black.get("enabled")=="true"
    tap(black)
    first=wait_text(r"^Tu turno · [a-h][12][a-h][1-4]$",timeout=90)
    uci=first.get("text").split()[-1]
    legal={f"{f}2{f}{r}" for f in "abcdefgh" for r in "34"}|{"b1a3","b1c3","g1f3","g1h3"}
    assert uci in legal,uci
    screenshot("primera-jugada-hibrida.png")
    print(f"Side-by-side installation and first real, legal offline hybrid move verified: {uci}")
    (out/"resultado.txt").write_text(f"Emerald and Studio installed together. Legal hybrid first move: {uci}\n")
finally:
    log=adb("logcat","-d","-b","all",secs=35,check=False).stdout
    (out/"android-logcat.txt").write_bytes(log)
if re.search(rb"(?:Process:|ANR in)\s+org\.chessvision\.studio\.beta",log):
    raise RuntimeError("Studio crash or ANR in logcat")
