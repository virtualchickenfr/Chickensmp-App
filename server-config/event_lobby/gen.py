# Generates the event-lobby additions as a structure .nbt (only non-air blocks, existing blocks untouched)
import json, math, random, nbtlib, sys
from nbtlib import tag
random.seed(7)
pts = json.load(open('/home/claude/el/blocks.json'))
have = {(x,y,z): b for x,y,z,b,p in pts}
B = {}
def put(x,y,z,name,force=False,**props):
    if (x,y,z) in have and not force: return
    B[(x,y,z)] = (name, {k:str(v) for k,v in props.items()})
X0,X1,Z0,Z1,FY = -41,3,78,105,-44  # floor bounds, floor layer y
G = FY+1                            # standing level
# ---------- 1. mirrored west garden (copy of the owner's east garden) ----------
CX = -18  # stage centre
for (x,y,z),b in list(have.items()):
    if -12 <= x <= 3 and 97 <= z <= 105 and y >= G:
        mx = 2*CX - x
        if (mx,y,z) in have: continue
        p = next(pp[4] for pp in pts if (pp[0],pp[1],pp[2])==(x,y,z))
        p = dict(p)
        for a,c in (('east','west'),('west','east')):
            if a in p and c in p: p[a],p[c] = p[c],p[a]
        if 'facing' in p: p['facing'] = {'east':'west','west':'east'}.get(p['facing'],p['facing'])
        if b=='oak_leaves': p['persistent']='true'
        put(mx,y,z,b,**p)
# ---------- 2. railing with lantern pillars around the open edge ----------
def pillar(x,z):
    put(x,G,z,'chiseled_stone_bricks'); put(x,G+1,z,'stone_bricks'); put(x,G+2,z,'stone_brick_slab',type='bottom')
    put(x,G+3,z,'lantern',hanging='false')
edge = [(x,Z0) for x in range(X0,X1+1)] + [(X0,z) for z in range(Z0+1,97)] + [(X1,z) for z in range(Z0+1,97)]
gate = set(range(-21,-14))  # opening north for the event gate
for x,z in edge:
    if z==Z0 and x in gate: continue
    if (x - X0) % 6 == 0 and z==Z0 or (z - Z0) % 6 == 0 and x in (X0,X1) or (x,z) in ((X0,Z0),(X1,Z0)):
        pillar(x,z)
    else:
        put(x,G,z,'stone_brick_wall', up='false', north='low' if x in (X0,X1) else 'none', south='low' if x in (X0,X1) else 'none',
            east='low' if z==Z0 else 'none', west='low' if z==Z0 else 'none')
for z in (96,):  # close railing ends at the garden border
    for x in (X0,X1): pillar(x,z)
# ---------- 3. fountain in the plaza ----------
FX,FZ,R = -18,87,4
for dx in range(-R-1,R+2):
    for dz in range(-R-1,R+2):
        d = math.hypot(dx,dz); x,z = FX+dx,FZ+dz
        if d <= R-0.5:
            put(x,FY,z,'sea_lantern' if (dx+dz)%3==0 else 'prismarine_bricks',force=True)
            put(x,G,z,'water',level=0)
        elif d <= R+0.6:
            put(x,G,z,'polished_andesite'); put(x,G+1,z,'stone_brick_slab',type='bottom')
# centre column + basin
for y in range(G,G+3): put(FX,y,FZ,'chiseled_stone_bricks',force=True)
put(FX,G+3,FZ,'stone_brick_wall',up='true',north='none',south='none',east='none',west='none',force=True)
for dx,dz in ((1,0),(-1,0),(0,1),(0,-1),(1,1),(1,-1),(-1,1),(-1,-1)):
    put(FX+dx,G+4,FZ+dz,'stone_brick_slab',type='bottom',force=True)
put(FX,G+4,FZ,'water',level=0,force=True)
for dx,dz,f in ((1,0,'east'),(-1,0,'west'),(0,1,'south'),(0,-1,'north')):
    put(FX+dx,G+2,FZ+dz,'stone_brick_stairs',facing={'east':'west','west':'east','south':'north','north':'south'}[f],half='top',shape='straight',force=True)
put(FX,G+5,FZ,'stone_brick_wall',up='true',north='none',south='none',east='none',west='none',force=True)
put(FX,G+6,FZ,'lantern',hanging='false',force=True)
# ---------- 4. path cross (smooth stone) from gate to stage + inlay ----------
for z in range(Z0+1,97):
    for x in (-20,-19,-18,-17,-16):
        if math.hypot(x-FX,z-FZ) > R+0.6: put(x,FY,z,'smooth_stone',force=True)
for x in range(X0+1,X1):
    for z in (86,87,88):
        if math.hypot(x-FX,z-FZ) > R+0.6: put(x,FY,z,'smooth_stone',force=True)
# ---------- 5. benches + planters along the sides ----------
def bench(x,z,face):  # 3 long oak bench, back to the wall
    put(x,G,z,'oak_stairs',facing=face,half='bottom',shape='straight')
def planter(x,z):
    put(x,G,z,'oak_trapdoor' if False else 'moss_block'); put(x,G+1,z,'azalea' if random.random()<0.5 else 'flowering_azalea')
for z in (81,82,83, 91,92,93):
    bench(X0+1,z,'east' if False else 'west'); bench(X1-1,z,'east')
for z in (80,85,89,94):
    planter(X0+1,z); planter(X1-1,z)
for x in list(range(-38,-24,4)) + list(range(-11,2,4)):
    bench(x,Z0+1,'north'); bench(x+1,Z0+1,'north')
    planter(x+2,Z0+1)
# ---------- 6. event gate on the north edge ----------
GX = -18
for y in range(G, G+9):
    for x in (-22,-14):
        put(x,y,Z0,'chiseled_stone_bricks' if y in (G,G+8) else 'stone_bricks')
        put(x,y,Z0-1,'stone_bricks')
for x in range(-23,-12):
    for zz in (Z0,Z0-1):
        put(x,G+9,zz,'stone_bricks'); put(x,G+10,zz,'stone_brick_slab',type='bottom')
for x in range(-21,-14):
    put(x,G+8,Z0,'stone_brick_stairs',facing='south',half='top',shape='straight')
    put(x,G+8,Z0-1,'stone_brick_stairs',facing='north',half='top',shape='straight')
for x in (-21,-15): put(x,G+7,Z0,'stone_brick_stairs',facing='east' if x==-21 else 'west',half='top',shape='straight')
for x in (-23,-13): put(x,G+11,Z0,'lantern',hanging='false'); put(x,G+10,Z0,'chiseled_stone_bricks',force=True)
for x in (-20,-16): put(x,G+7,Z0-1,'lantern',hanging='true') if False else None
# gate floor ledge out over the void
for x in range(-21,-14):
    put(x,FY,Z0-1,'stone_bricks'); put(x,FY,Z0-2,'stone_brick_slab',type='top')
# banners
for x in (-22,-14):
    put(x,G+6,Z0+1,'purple_wall_banner',facing='south')
# ---------- 7. floating island underneath ----------
def noise(x,z):
    return math.sin(x*0.31)*1.6+math.cos(z*0.27)*1.4+math.sin((x+z)*0.17)*1.2
cx,cz = (X0+X1)/2,(Z0+Z1)/2
hx,hz = (X1-X0)/2+0.5,(Z1-Z0)/2+0.5
for x in range(X0-1,X1+2):
    for z in range(Z0-1,Z1+2):
        r = max(abs(x-cx)/hx, abs(z-cz)/hz)**2*0.6 + math.hypot((x-cx)/hx,(z-cz)/hz)*0.55
        depth = min(18, int(max(0, (1.15-r)*17 + noise(x,z))))
        inside = X0<=x<=X1 and Z0<=z<=Z1
        if not inside and depth < 3: continue
        for k in range(1, depth+1):
            y = FY-k
            if k<=2: n='dirt' if k==1 else 'coarse_dirt'
            elif k<=4: n=random.choice(['stone','stone','andesite','cobblestone'])
            else: n=random.choice(['stone','stone','tuff','andesite','deepslate'] if k>9 else ['stone','andesite','cobblestone','stone'])
            if not inside and k==1: n='moss_block'
            put(x,y,z,n)
        if depth>2 and random.random()<0.18:
            put(x,FY-depth-1,z,'hanging_roots' if depth<8 else 'pointed_dripstone',
                **({} if depth<8 else {'vertical_direction':'down','thickness':'tip','waterlogged':'false'}))
        if not inside and depth>=3 and random.random()<0.35:
            put(x,FY+1-1,z,'moss_carpet')
print(len(B),'blocks')
# ---------- write structure ----------
xs=[p[0] for p in B]; ys=[p[1] for p in B]; zs=[p[2] for p in B]
ox,oy,oz=min(xs),min(ys),min(zs)
pal=[];pidx={}
blocks=[]
for (x,y,z),(n,pr) in sorted(B.items(),key=lambda kv:(kv[0][1],kv[0][0],kv[0][2])):
    key=(n,tuple(sorted(pr.items())))
    if key not in pidx:
        pidx[key]=len(pal); e={'Name':tag.String('minecraft:'+n)}
        if pr: e['Properties']=tag.Compound({k:tag.String(v) for k,v in pr.items()})
        pal.append(tag.Compound(e))
    blocks.append(tag.Compound({'pos':tag.List[tag.Int]([x-ox,y-oy,z-oz]),'state':tag.Int(pidx[key])}))
st=nbtlib.File({'DataVersion':tag.Int(4671),'size':tag.List[tag.Int]([max(xs)-ox+1,max(ys)-oy+1,max(zs)-oz+1]),
   'palette':tag.List[tag.Compound](pal),'blocks':tag.List[tag.Compound](blocks),'entities':tag.List[tag.Compound]([])})
st.save(sys.argv[1],gzipped=True)
print('origin',ox,oy,oz,'size',max(xs)-ox+1,max(ys)-oy+1,max(zs)-oz+1)
json.dump([ox,oy,oz],open(sys.argv[1]+'.origin','w'))
