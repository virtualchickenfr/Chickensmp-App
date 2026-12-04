# Event lobby v2: clean, symmetric additions on top of the owner's build.
# Output: structure .nbt containing every changed block incl. air for removed old additions.
import json, sys, nbtlib
from nbtlib import tag
orig = {(x,y,z):(b,p) for x,y,z,b,p in json.load(open('/home/claude/el/blocks.json'))}
cur  = {(x,y,z):(b,p) for x,y,z,b,p in json.load(open(sys.argv[2]))} if len(sys.argv)>2 else dict(orig)
T = dict(orig)
MINE = set()
def put(x,y,z,n,force=False,**pr):
    k=(x,y,z)
    if k in orig and not force: return
    T[k]=(n,{a:str(v).lower() if isinstance(v,bool) else str(v) for a,v in pr.items()}); MINE.add(k)
def air(x,y,z): T.pop((x,y,z),None)
FY,G = -44,-43
XA,XB,ZA,ZB = -41,3,78,105
CX = -18
def octo(dx,dz,r,c): return abs(dx)<=r and abs(dz)<=r and abs(dx)+abs(dz)<=c
# ---------------- floor: main path + fountain ring ----------------
FZ = 87
for z in range(ZA+1,97):
    for x in range(-20,-15):
        put(x,FY,z,'polished_andesite' if x in (-20,-16) else 'smooth_stone',force=True)
for dx in range(-6,7):
    for dz in range(-6,7):
        x,z=CX+dx,FZ+dz
        if octo(dx,dz,5,7) and not octo(dx,dz,4,6): put(x,FY,z,'polished_andesite',force=True)
        if octo(dx,dz,6,8) and not octo(dx,dz,5,7): put(x,FY,z,'smooth_stone',force=True)
# inner floor band along the ring
for z in range(ZA+1,97):
    for x in (XA+1,XB-1): put(x,FY,z,'polished_andesite',force=True)
for x in range(XA+1,XB): 
    if not -21<=x<=-15: put(x,FY,ZA+1,'polished_andesite',force=True)
# ---------------- fountain ----------------
for dx in range(-4,5):
    for dz in range(-4,5):
        x,z=CX+dx,FZ+dz
        if octo(dx,dz,3,4):
            put(x,FY,z,'sea_lantern' if (abs(dx),abs(dz)) in ((2,0),(0,2),(2,2)) else 'dark_prismarine',force=True)
            if (dx,dz)!=(0,0): put(x,G,z,'water',level=0)
        elif octo(dx,dz,4,6):
            put(x,FY,z,'polished_andesite',force=True)
            put(x,G,z,'polished_andesite'); put(x,G+1,z,'smooth_stone_slab',type='bottom')
put(CX,G,FZ,'chiseled_stone_bricks'); put(CX,G+1,FZ,'stone_bricks'); put(CX,G+2,FZ,'chiseled_stone_bricks')
for dx,dz,f in ((1,0,'east'),(-1,0,'west'),(0,1,'south'),(0,-1,'north')):
    put(CX+dx,G+2,FZ+dz,'stone_brick_stairs',facing={'east':'west','west':'east','south':'north','north':'south'}[f],half='top',shape='straight')
for dx,dz in ((1,1),(1,-1),(-1,1),(-1,-1)): put(CX+dx,G+2,FZ+dz,'stone_brick_slab',type='top')
for dx in (-1,0,1):
    for dz in (-1,0,1):
        if (dx,dz)!=(0,0): put(CX+dx,G+3,FZ+dz,'smooth_stone_slab',type='bottom')
put(CX,G+3,FZ,'water',level=0)
# ---------------- lamp posts ----------------
def lamp(x,z,axis):
    for y in range(G,G+3): put(x,y,z,'stone_brick_wall')
    put(x,G+3,z,'chiseled_stone_bricks')
    for s in (-1,1):
        ax,az=(x+s,z) if axis=='x' else (x,z+s)
        put(ax,G+3,az,'stone_brick_slab',type='bottom'); put(ax,G+2,az,'lantern',hanging='true')
    put(x,G+4,z,'stone_brick_slab',type='bottom')
for x,z in ((CX-6,81),(CX+6,81),(CX-6,93),(CX+6,93)): lamp(x,z,'z')
# ---------------- tree planters in the plaza ----------------
def tplanter(cx,cz):
    for dx in range(-3,4):
        for dz in range(-3,4):
            if max(abs(dx),abs(dz))==3: put(cx+dx,FY,cz+dz,'polished_andesite',force=True)
    for dx in range(-2,3):
        for dz in range(-2,3):
            x,z=cx+dx,cz+dz
            if max(abs(dx),abs(dz))==2:
                put(x,G,z,'chiseled_stone_bricks' if abs(dx)==2 and abs(dz)==2 else 'stone_bricks')
                put(x,G+1,z,'stone_brick_slab',type='bottom') if abs(dx)==2 and abs(dz)==2 else None
            else:
                put(x,G,z,'grass_block',snowy=False)
                if (dx,dz)!=(0,0): put(x,G+1,z,['allium','cornflower','oxeye_daisy','azure_bluet'][(dx+1)*3+(dz+1)&3] if (dx+dz)%2 else 'short_grass')
    for y in range(G+1,G+5): put(cx,y,cz,'oak_log',axis='y')
    for y,r in ((G+3,2),(G+4,2),(G+5,1),(G+6,0)):
        for dx in range(-r,r+1):
            for dz in range(-r,r+1):
                if abs(dx)==r and abs(dz)==r and r==2: continue
                if (cx+dx,y,cz+dz) not in T: put(cx+dx,y,cz+dz,'oak_leaves',persistent=True,distance=1,waterlogged=False)
for cx in (-32,-4): tplanter(cx,FZ)
# ---------------- railing ----------------
def pillar(x,z,h=3):
    put(x,G,z,'chiseled_stone_bricks')
    for y in range(G+1,G+h-1): put(x,y,z,'stone_bricks')
    put(x,G+h-1,z,'chiseled_stone_bricks'); put(x,G+h,z,'lantern',hanging='false')
GATE=range(-23,-12)
north_p={-41,-35,-29,-23,-13,-9,-5,-1,3}
for x in range(XA,XB+1):
    if x in GATE: continue
    if x in north_p: pillar(x,ZA)
    else: put(x,G,ZA,'stone_brick_wall')
for z in range(ZA+1,97):
    for x in (XA,XB):
        if (z-ZA)%6==0: pillar(x,z)
        else: put(x,G,z,'stone_brick_wall')
for x in (XA,XB): pillar(x,96)
# ---------------- benches + planters ----------------
def run(cells):  # cells: list of (x,z,kind,face,armface)
    for x,z,k,f,a in cells:
        if k=='P': put(x,G,z,'moss_block'); put(x,G+1,z,'flowering_azalea' if (x+z)%2==0 else 'azalea')
        elif k=='B': put(x,G,z,'oak_stairs',facing=f,half='bottom',shape='straight')
        elif k=='A': put(x,G,z,'oak_trapdoor',facing=a,half='bottom',open=True)
SEQ='PABBBAPABBBAP'
def layout(start,step,fixed,axis,back):
    cells=[];
    for i,k in enumerate(SEQ):
        p=start+i*step
        x,z=(p,fixed) if axis=='x' else (fixed,p)
        a=None
        if k=='A':
            nb = SEQ[i+1] if i+1<len(SEQ) else 'P'
            towards = step if nb=='B' else -step   # direction of the bench
            if axis=='x': a='west' if towards>0 else 'east'
            else: a='north' if towards>0 else 'south'
        cells.append((x,z,k,back,a))
    run(cells)
layout(-38,1,ZA+1,'x','north'); layout(1,-1,ZA+1,'x','north')
layout(81,1,XA+1,'z','west');   layout(81,1,XB-1,'z','east')
# ---------------- gate ----------------
for x in (-23,-22,-14,-13):
    for zz in (ZA-1,ZA):
        for y in range(G,G+10):
            n='chiseled_stone_bricks' if y in (G,G+4,G+9) else 'stone_bricks'
            if y==G+9 and x in (-22,-14): n='stone_bricks'
            put(x,y,zz,n)
for x in range(-24,-11):
    put(x,FY,ZA-1,'stone_bricks'); put(x,FY,ZA-2,'stone_brick_slab',type='top')
    for zz in (ZA-1,ZA): put(x,G+10,zz,'stone_bricks'); put(x,G+11,zz,'smooth_stone_slab',type='bottom')
for x in range(-21,-14):
    for zz,f in ((ZA,'south'),(ZA-1,'north')):
        put(x,G+9,zz,'stone_bricks')
for x in (-21,-15):
    for zz in (ZA-1,ZA): put(x,G+8,zz,'stone_brick_stairs',facing='east' if x==-21 else 'west',half='top',shape='straight')
for x in (-24,-12):
    for zz in (ZA-1,ZA): put(x,G+10,zz,'chiseled_stone_bricks')
    put(x,G+11,ZA,'chiseled_stone_bricks',force=True); put(x,G+12,ZA,'lantern',hanging='false')
put(CX,G+10,ZA,'chiseled_stone_bricks')
put(CX,G+8,ZA,'chain',axis='y'); put(CX,G+7,ZA,'lantern',hanging='true')
for x in (-23,-13):
    put(x,G+7,ZA+1,'purple_wall_banner',facing='south')
for x in (-22,-14):
    put(x,G+3,ZA+1,'lantern',hanging='false') if False else None
for x in range(-21,-14): put(x,FY,ZA,'smooth_stone',force=True)
# steps in front of pillars
for x in (-24,-21,-15,-12):
    put(x,G,ZA+1,'stone_brick_stairs',facing='north' if x in (-24,-12) else ('east' if x==-21 else 'west'),half='bottom',shape='straight') if x in (-24,-12) else None
# ---------------- west garden (mirror of the owner's east garden) ----------------
for x in range(XA,-23):
    for z in (98,105): put(x,G,z,'stone_bricks')
for z in range(99,105):
    put(XA,G,z,'stone_bricks')
    for x in range(-40,-24): put(x,G,z,'grass_block',snowy=False)
for (x,y,z),(b,p) in list(orig.items()):
    if -11<=x<=2 and 99<=z<=104 and y>=G+1:
        mx=-36-x; p=dict(p)
        for a,c in (('east','west'),):
            if a in p and c in p: p[a],p[c]=p[c],p[a]
        if b=='oak_leaves': p['persistent']='true'
        put(mx,y,z,b,**p)
FLW=['poppy','dandelion','cornflower','azure_bluet','oxeye_daisy','allium','lily_of_the_valley']
for x in list(range(-40,-24))+list(range(-11,3)):
    for z in range(99,105):
        if (x*3+z*5)%7==0 and (x,G+1,z) not in T and T.get((x,G,z),('',))[0]=='grass_block':
            put(x,G+1,z,FLW[(x*7+z)%len(FLW)])
# lanterns on the stage corner towers
for x in (-24,-12): put(x,G+4,104,'lantern',hanging='false')
# ---------------- island underside (clean tiers) ----------------
BANDS=[(1,'stone_bricks'),(2,'stone_bricks'),(6,'stone'),(10,'andesite'),(14,'tuff'),(18,'deepslate')]
D=18
for k in range(1,D+1):
    ix=round((k-1)*1.2); iz=round((k-1)*0.75)
    n=next(m for kk,m in BANDS if k<=kk)
    for x in range(XA+ix,XB-ix+1):
        for z in range(ZA+iz,ZB-iz+1): put(x,FY-k,z,n)
# hanging lanterns under the first overhang corners
for x,z in ((XA,ZA),(XB,ZA),(XA,ZB),(XB,ZB)):
    sx=1 if x==XA else -1; sz=1 if z==ZA else -1
    put(x+sx,FY-2,z+sz*0,'chain',axis='y') if False else None
for x in range(XA+3,XB-2,6):
    for z in (ZA,ZB):
        if (x,FY-2,z) not in T: put(x,FY-2,z,'lantern',hanging='true')
# ---------------- wall connections ----------------
SOLID=('bricks','stone','andesite','tuff','deepslate','planks','log','block')
def solid(k):
    v=T.get(k)
    if not v: return False
    n=v[0]
    return n.endswith('_wall') or (any(s in n for s in SOLID) and not any(s in n for s in ('slab','stairs','wall','pressure','button','dripstone')))
for k in list(MINE):
    n,p=T[k]
    if n!='stone_brick_wall': continue
    x,y,z=k; pr={}
    for d,(dx,dz) in (('north',(0,-1)),('south',(0,1)),('west',(-1,0)),('east',(1,0))):
        pr[d]='low' if solid((x+dx,y,z+dz)) else 'none'
    straight=(pr['north']!='none' and pr['south']!='none' and pr['east']=='none' and pr['west']=='none') or \
             (pr['east']!='none' and pr['west']!='none' and pr['north']=='none' and pr['south']=='none')
    pr['up']='false' if straight and (x,y+1,z) not in T else 'true'
    pr['waterlogged']='false'
    T[k]=(n,pr)
# ---------------- diff -> structure ----------------
keys=set(T)|set(cur)
ch={}
for k in keys:
    t=T.get(k); c=cur.get(k)
    if t is None: ch[k]=('air',{})
    elif c is None or c[0]!=t[0] or (t[1] and dict(c[1])!=t[1]): ch[k]=t
print('target',len(T),'changes',len(ch),'air',sum(1 for v in ch.values() if v[0]=='air'))
xs=[k[0] for k in ch]; ys=[k[1] for k in ch]; zs=[k[2] for k in ch]
ox,oy,oz=min(xs),min(ys),min(zs)
pal=[];pidx={};blocks=[]
for (x,y,z),(n,pr) in sorted(ch.items(),key=lambda kv:(kv[0][1],kv[0][0],kv[0][2])):
    key=(n,tuple(sorted(pr.items())))
    if key not in pidx:
        pidx[key]=len(pal); e={'Name':tag.String('minecraft:'+n)}
        if pr: e['Properties']=tag.Compound({a:tag.String(v) for a,v in pr.items()})
        pal.append(tag.Compound(e))
    blocks.append(tag.Compound({'pos':tag.List[tag.Int]([x-ox,y-oy,z-oz]),'state':tag.Int(pidx[key])}))
nbtlib.File({'DataVersion':tag.Int(4671),'size':tag.List[tag.Int]([max(xs)-ox+1,max(ys)-oy+1,max(zs)-oz+1]),
   'palette':tag.List[tag.Compound](pal),'blocks':tag.List[tag.Compound](blocks),'entities':tag.List[tag.Compound]([])}).save(sys.argv[1],gzipped=True)
json.dump([ox,oy,oz],open(sys.argv[1]+'.origin','w')); print('origin',ox,oy,oz)
