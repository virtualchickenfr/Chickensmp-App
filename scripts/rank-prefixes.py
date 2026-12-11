import json
def lerp(cs, t):
    if len(cs)==1: return cs[0]
    seg=(len(cs)-1)*t; i=min(int(seg), len(cs)-2); f=seg-i
    a=[int(cs[i][k:k+2],16) for k in (1,3,5)]; b=[int(cs[i+1][k:k+2],16) for k in (1,3,5)]
    return '#%02X%02X%02X'%tuple(round(a[j]+(b[j]-a[j])*f) for j in range(3))
def cols(text, cs):
    vis=[c for c in text if c!=' ']; n=len(vis); out=[]; k=0
    for c in text:
        if c==' ': out.append((c,None)); continue
        out.append((c, lerp(cs, k/(n-1) if n>1 else 0))); k+=1
    return out
def legacy(text, cs):
    return ''.join(' ' if h is None else '&'+h+'&l'+c for c,h in cols(text,cs))
def mini(text, cs):
    return '<b>'+''.join(' ' if h is None else '<'+h+'>'+c for c,h in cols(text,cs))+'</b>'
G = [  # group, priority, text, colours, accent
 ('hero',2,'ᴘʟᴜꜱ ✦',['#8AF1FF','#3A86FF'],'#5AB8FF'),
 ('elite',3,'ᴇʟɪᴛᴇ ❂',['#B4FFB8','#22D873','#0E9F57'],'#2EDB7A'),
 ('titan',4,'ꜱᴜᴘʀᴇᴍᴇ ♛',['#FFE775','#FF9A1F','#FF4433'],'#FF8A1F'),
 ('prestige',5,'ᴘʀᴇꜱᴛɪɢᴇ ⚜',['#FFB0F6','#C25CFF','#6B47FF'],'#B25CFF'),
 ('booster',6,'ʙᴏᴏꜱᴛᴇʀ ❤',['#FFC2EF','#FF58D2'],'#FF6FD9'),
 ('media',100,'ᴍᴇᴅɪᴀ ▶',['#FF8C8C','#FF2D55'],'#FF4D6A'),
 ('servermedia',101,'ꜱᴇʀᴠᴇʀ ᴍᴇᴅɪᴀ ✸',['#FF92DA','#B36CFF','#5C86FF'],'#B36CFF'),
 ('jr.helper',8,'ᴊʀ.ʜᴇʟᴘᴇʀ ✚',['#A8FFA8','#00FC00'],'#00FC00'),
 ('helper',9,'ʜᴇʟᴘᴇʀ ✚',['#A8FFA8','#00FC00'],'#00FC00'),
 ('mod',10,'ᴍᴏᴅ ⚔',['#8FD8FF','#00A4FC'],'#00A4FC'),
 ('sr.mod',11,'ꜱʀ.ᴍᴏᴅ ⚔',['#8FD8FF','#0077E6'],'#00A4FC'),
 ('socialmedia',11,'ꜱᴏᴄɪᴀʟ ᴍᴇᴅɪᴀ ✎',['#FF9CF2','#FC00E3'],'#FC00E3'),
 ('admin',12,'ᴀᴅᴍɪɴ ⚡',['#FF8A8A','#FC0000'],'#FC0000'),
 ('dev',13,'ᴅᴇᴠᴇʟᴏᴘᴇʀ ⚙',['#8FD8FF','#00A4FC'],'#00A4FC'),
 ('manager',14,'ᴍᴀɴᴀɢᴇʀ ✪',['#DDA0FF','#A303F9'],'#A303F9'),
 ('owner',98,'ᴏᴡɴᴇʀ ☬',['#9FE6FA','#1EB8E9'],'#1EB8E9'),
]
cmds=[]; out={}
for g,p,t,cs,acc in G:
    lg=legacy(t,cs)+' &r'; mn=mini(t,cs)+' '
    out[g]={'prefix':lg,'npc':mn,'score':legacy(t,cs),'colors':cs,'accent':acc,'len':len(lg)}
    cmds += [f'lp group {g} meta removeprefix {p}', f'lp group {g} meta removeprefix -1', f'lp group {g} meta addprefix {p} "{lg}"',
             f'lp group {g} meta set npcrank "{mn}"', f'lp group {g} meta set scorerank "{legacy(t,cs)}"']
cmds += ['lp group dev meta removeprefix 12', 'lp group default meta removeprefix -1',
         'lp group default meta set scorerank "&7&lᴍᴇᴍʙᴇʀ"', 'lp group default meta set npcrank "<gray><b>ᴍᴇᴍʙᴇʀ</b></gray> "']
json.dump({'cmds':cmds,'ranks':out}, open('plan.json','w'), ensure_ascii=False, indent=1)
print(len(cmds), max(v['len'] for v in out.values()), max(len(v['npc']) for v in out.values()))
