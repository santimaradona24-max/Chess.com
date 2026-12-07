"""Assemble private receipts from two independent native reads and a research detector."""
import csv
import sys
from collections import Counter,defaultdict
from pathlib import Path
import zlib

def arr(s):
    return s[1:-1].split(', ')

def main():
    root=Path(sys.argv[1])
    for label in 'ABC':
        p=root/label
        with p.with_suffix('.csv').open() as f:board=list(csv.DictReader(f))
        with p.with_suffix('.hud').open() as f:hud={int(j['time_ms']):j for j in csv.DictReader(f,delimiter='|')}
        pred=defaultdict(list);move={}
        seen=None
        for text in p.with_name(label+'-jvm-4.txt').read_text().splitlines():
            if text.startswith('FRAME'):
                _,t,count,l,r=text.split()
                seen=int(t);move[seen]=(max(0,int(l)),max(0,int(r)))
            elif text.startswith('BADGE'):
                _,x,y,yes,no,clock=text.split()
                pred[seen].append((int(x),int(y),float(yes),float(no),clock=='true'))
        checks=Counter()
        out=p.with_suffix('.tsv')
        with p.with_suffix('.rgb').open('rb') as rgb,out.open('w') as raw:
            raw.write('# Derived frames; no gameplay or APK connection.\n')
            for k,b in enumerate(board):
                img=rgb.read(384*345*3)
                if len(img)!=384*345*3:raise ValueError('truncated board witness')
                t=int(b['time_ms'])
                source_hash=b['source_frame_sha256']
                board_crc=zlib.crc32(img)
                h=hud[t]
                stable=b['valid']=='true'
                looked=h['atlas_stable']=='true'
                # Atlas alignment and checksums are always independently measured.
                hand_hash=h.get('source_frame_sha256') or '-'
                hand_crc=int(h['registered_board_crc']) if looked and h.get('registered_board_crc') else -1
                elixir=int(h['elixir']) if looked else -1
                slots=arr(h['independent_slots']) if looked else []
                prices=arr(h['printed']) if looked else []
                idxs=[i for i,name in enumerate(slots) if name=='MINI']
                slot=idxs[0] if len(idxs)==1 else -1
                price=int(prices[slot]) if slot>=0 else -1
                if stable and looked and source_hash==hand_hash and board_crc==hand_crc:checks['matched']+=1
                if stable and looked and (source_hash!=hand_hash or board_crc!=hand_crc):checks['mismatch']+=1
                if stable and (not looked or h['system_nav']=='true'):checks['hud_missing_or_covered']+=1
                candidates=[p for p in pred[t] if p[2]>=.78 and p[2]-p[3]>=.08]
                left=[p for p in candidates if p[0]<192]
                typed=len(left)==1;bare=len(candidates)>1
                x,y,_,_,clock=left[0] if typed else (0,0,0.,0.,True)
                motion=move.get(t,(0,0))[0]
                select=b['selection']=='true' or (looked and h['selection']=='true')
                visible=not (looked and h['system_nav']=='true')
                checks['detected_typed_left']+=typed
                checks['typed_and_clock_clear']+=typed and not clock
                checks['typed_and_clock_clear_and_own_mini']+=typed and not clock and slot>=0 and price==4 and elixir>=4
                # Original A is unavailable/unknown; in B the old control says Iniciar.
                # C shows Detener in this selected quiet interval. All are ARCHIVE, never live.
                values=(k%4,1,t,source_hash,board_crc,hand_hash,hand_crc,int(stable),int(label=='C'),
                        int(visible),int(select),int(b['dx']),int(b['dy']),slot,price,elixir,int(slot>=0),
                        int(typed),int(not clock),int(bare),x,y,motion,t+20)
                raw.write('\t'.join(map(str,values))+'\n')
            if rgb.read(1):raise ValueError('unexpected raw frames')
        print(label,len(board),dict(checks))
if __name__=='__main__':main()
