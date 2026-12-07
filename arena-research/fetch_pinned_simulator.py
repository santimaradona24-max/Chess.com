import concurrent.futures, hashlib, json, urllib.request
from pathlib import Path
base=Path(__file__).parent
repo=base/'sim'; repo.mkdir(exist_ok=True)
revision='ec28641b59e08967dca6b9b8c86d10f2f391182e'
index=base/'sim-tree.json'
if not index.exists():
 with urllib.request.urlopen(f'https://api.github.com/repos/itzik123/ClashRoyaleAi/git/trees/{revision}?recursive=1',timeout=30) as res:
  index.write_bytes(res.read())
tree=json.loads(index.read_text())
assert tree['sha']==revision, 'unexpected upstream commit'
root='https://raw.githubusercontent.com/itzik123/ClashRoyaleAi/'+tree['sha']+'/'
def wanted(p):
 return p.startswith('include/') or p in ('LICENSE','docs/CARDS.md')
rows=[i for i in tree['tree'] if i['type']=='blob' and wanted(i['path'])]
def work(i):
 data=urllib.request.urlopen(root+i['path'],timeout=14).read()
 check=hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()
 assert check==i['sha'],i['path']
 out=repo/i['path'];out.parent.mkdir(exist_ok=True,parents=True)
 out.write_bytes(data)
 return len(data)
with concurrent.futures.ThreadPoolExecutor(max_workers=10) as pool:
 print('Hash-verified',len(rows),'files',sum(pool.map(work,rows)),'bytes pinned at',tree['sha'])
