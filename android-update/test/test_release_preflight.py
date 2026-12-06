import sys
import gzip
from pathlib import Path
import unittest
import tempfile
import zipfile
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from release_preflight import require_public_channel, inspected_manifest, check_embedded_channel, check_release_assets

REFERENCE='''
E: manifest (line=1)
  E: uses-permission (line=2)
    A: android:name(0x01010003)="android.permission.INTERNET"
  E: uses-permission (line=3)
    A: android:name(0x01010003)="android.permission.REQUEST_INSTALL_PACKAGES"
  E: application (line=4)
    A: android:usesCleartextTraffic(0x010104ec)=(type 0x12)0x0
    E: activity (line=5)
      A: android:name(0x01010003)="org.arena.update.UpdateActivity"
      A: android:exported(0x01010010)=(type 0x12)0x0
    E: receiver (line=6)
      A: android:name(0x01010003)="org.arena.update.UpdateResult"
      A: android:exported(0x01010010)=(type 0x12)0x0
'''

class PreflightTest(unittest.TestCase):
    def test_channel(self):
        require_public_channel('https://arena-updates.net/beta/channel.json','arena-updates.net')
    def test_no_other_hosts(self):
        with self.assertRaises(ValueError):
            require_public_channel('https://arena-updates.net.evil.net/a','arena-updates.net')
    def test_no_labs(self):
        for h in ('127.0.0.1','arena.invalid','arena.local','localhost','example.com','arena.test'):
            with self.subTest(h=h), self.assertRaises(ValueError):require_public_channel(f'https://{h}/a',h)
    def test_reject_url_features(self):
        for url in ('http://arena-updates.net/a','https://arena-updates.net:444/a','https://u@arena-updates.net/a','https://arena-updates.net/a#frag','https://arena-updates.net/a?private=1'):
            with self.subTest(url=url), self.assertRaises(ValueError):require_public_channel(url,'arena-updates.net')
    def test_manifest(self):
        inspected_manifest(REFERENCE)
    def test_installed_aapt_output_form(self):
        alternate=REFERENCE.replace('A: android:', 'A: http://schemas.android.com/apk/res/android:').replace('(type 0x12)0x0','false')
        inspected_manifest(alternate)
        with self.assertRaises(ValueError):
            inspected_manifest(alternate.replace('0x01010010)=false','0x01010010)=true',1))
    def test_public_component(self):
        with self.assertRaises(ValueError):
            inspected_manifest(REFERENCE.replace('android:exported(0x01010010)=(type 0x12)0x0','android:exported(0x01010010)=(type 0x12)0xffffffff',1))
    def test_missing_permissions(self):
        with self.assertRaises(ValueError):
            inspected_manifest(REFERENCE.replace('android.permission.REQUEST_INSTALL_PACKAGES','android.permission.ACCESS_NETWORK_STATE'))
    def test_channel_read_from_apk(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk=Path(tmp)/'app.apk'
            c='https://arena-updates.net/beta.json'
            host='arena-updates.net'
            with zipfile.ZipFile(apk,'w') as z:
                z.writestr('assets/arena-release.json','{"channel":"'+c+'","host":"'+host+'"}')
            check_embedded_channel(apk,c,host)
            with self.assertRaises(ValueError):check_embedded_channel(apk,c+'2',host)
    def test_no_embedded_channel(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk=Path(tmp)/'app.apk'
            with zipfile.ZipFile(apk,'w') as z:z.writestr('unrelated.json','{}')
            with self.assertRaises(ValueError):check_embedded_channel(apk,'https://arena-updates.net/beta.json','arena-updates.net')
    def test_lab_manifest_attrs(self):
        for value in ('android:debuggable(1)=(type 0x12)0xffffffff','android:networkSecurityConfig(1)=@0x7f000000','android:usesCleartextTraffic(1)=(type 0x12)0xffffffff'):
            tree=REFERENCE.replace('android:usesCleartextTraffic(0x010104ec)=(type 0x12)0x0',value)
            with self.subTest(value=value), self.assertRaises(ValueError):inspected_manifest(tree)
    def test_release_assets(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk=Path(tmp)/'app.apk'
            good={'scene-castle.bin':b'ARL1','castle-giant.bin':b'CRG1',
                  'castle-quick-hand.bin':b'CQH1','metal-tactics.bin.gz':gzip.compress(b'AMT1'),
                  'arena-update-key.txt':b'a'*64}
            def pack(items):
                with zipfile.ZipFile(apk,'w') as z:
                    for key,value in items.items():
                        z.writestr('assets/'+key,value)
            pack(good)
            check_release_assets(apk)
            for bad in ({'scene-castle.bin':b'ARL1'},
                        {**good,'castle-quick-hand.bin':b'not a bank'},
                        {**good,'metal-tactics.bin.gz':b'not a gzip bank'},
                        {**good,'coach-ready.png':b'internal fixture'}):
                pack(bad)
                with self.assertRaises(ValueError):check_release_assets(apk)
