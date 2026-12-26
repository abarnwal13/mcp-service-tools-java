#!/usr/bin/env python3
"""Build docs/architecture.png. Icons: Lucide (ISC), in docs/icons/."""
from PIL import Image, ImageDraw, ImageFont
import os, math
W,H=1800,1240
BG=(8,13,24); INK=(235,242,255); MUT=(148,168,196); CARD=(15,25,43)
CY=(45,212,191); AM=(251,191,36); PU=(192,132,252); GR=(74,222,128); RD=(248,113,113); BL=(96,165,250)
HERE=os.path.dirname(os.path.abspath(__file__)); ICONS=os.path.join(HERE,'icons')
def font(n,b=False):
    p='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf' if b else '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
    return ImageFont.truetype(p,n)
img=Image.new('RGB',(W,H),BG); d=ImageDraw.Draw(img,'RGBA')
for x in range(0,W,60): d.line([(x,0),(x,H)],fill=(255,255,255,10))
for y in range(0,H,60): d.line([(0,y),(W,y)],fill=(255,255,255,10))
def text(x,y,s,f,fill=INK,anchor='mm'): d.text((x,y),s,font=f,fill=fill,anchor=anchor)
def node(x,y,r,icon,color,label,sub,iconcolor):
    d.ellipse([x-r-8,y-r-8,x+r+8,y+r+8],outline=color+(70,),width=3)
    d.ellipse([x-r,y-r,x+r,y+r],fill=CARD,outline=color,width=4)
    ic=Image.open(os.path.join(ICONS,f'{icon}-{iconcolor}.png')).convert('RGBA'); ic.thumbnail((r,r))
    img.paste(ic,(x-ic.width//2,y-ic.height//2),ic)
    text(x,y+r+30,label,font(27,True)); 
    if sub: text(x,y+r+60,sub,font(19),MUT)
def arrow(x1,y1,x2,y2,color,label=None,ly=-24):
    d.line([(x1,y1),(x2,y2)],fill=color,width=5)
    ang=math.atan2(y2-y1,x2-x1)
    for a in (ang+2.65,ang-2.65):
        d.line([(x2,y2),(x2+24*math.cos(a),y2+24*math.sin(a))],fill=color,width=5)
    if label:
        mx,my=(x1+x2)//2,(y1+y2)//2+ly; tw=d.textlength(label,font=font(19,True))
        d.rounded_rectangle([mx-tw/2-12,my-19,mx+tw/2+12,my+19],16,fill=(10,18,32,240),outline=color,width=2)
        text(mx,my,label,font(19,True),color)

text(W//2,52,'Let AI investigate. Never let it restart production.',font(42,True))
text(W//2,98,'Host app coordinates. LLM talks only inside the host. Human decides every write.',font(25),MUT)
# Part 1
d.rounded_rectangle([40,130,1760,590],28,outline=GR+(110,),width=2)
text(75,165,'PART 1 · HOST / CLIENT / SERVER — READ LOGIN + PAYMENTS',font(23,True),GR,'lm')
# Host container
d.rounded_rectangle([75,205,760,540],24,fill=(12,22,38,160),outline=CY+(150,),width=3)
text(105,238,'HOST APP',font(24,True),CY,'lm')
text(105,268,'agent loop + LLM + MCP client',font(19),MUT,'lm')
node(215,390,58,'brain',AM,'LLM','chooses · summarizes','amber')
node(430,390,62,'bot-message-square',CY,'Agent loop','calls tools','cyan')
node(640,390,52,'cpu',BL,'MCP client','1:1 connection','blue')
arrow(285,365,355,365,AM,'tools + goal',-30)
arrow(355,420,285,420,AM,'choice',32)
arrow(500,390,575,390,CY,'tool call',-30)
node(1010,390,72,'server',PU,'MCP SERVER','this repo · rules','purple')
arrow(705,365,925,365,PU,'tools/call',-32)
arrow(925,425,705,425,PU,'health · logs',34)
node(1420,300,50,'key-round',GR,'Login · READ ✓','','green')
node(1420,455,50,'credit-card',GR,'Payments · READ ✓','','green')
arrow(1095,355,1355,310,GR,'read',-28)
arrow(1095,425,1355,445,GR,'read',30)
text(1120,565,'Restart request: login only · payments refused',font(20,True),AM)
# Part 2 story + approval page
d.rounded_rectangle([40,620,1760,1135],28,outline=AM+(110,),width=2)
text(75,655,'PART 2 · WEAK EVIDENCE REJECTED → LOGS READ → APPROVED ONCE',font(23,True),AM,'lm')
# timeline left
steps=[('1','Health failed','logs not read',RD),('2','Human rejects','evidence not enough',RD),
       ('3','Error logs read','database timeouts',AM),('4','Human approves','simulated restart once',GR)]
y=725
for n,t,s,c in steps:
    d.ellipse([95,y-26,147,y+26],fill=CARD,outline=c,width=3); text(121,y,n,font(24,True),c)
    text(175,y-14,t,font(25,True),INK,'lm'); text(175,y+18,s,font(19),MUT,'lm'); y+=92
text(95,1085,'Second approve refused',font(19,True),MUT,'lm')
text(95,1115,'Audit log records every decision',font(19,True),MUT,'lm')
# approval page panel right
d.rounded_rectangle([760,690,1715,1095],24,fill=(13,24,42,255),outline=BL+(170,),width=3)
text(800,730,'APPROVAL PAGE — outside the agent',font(26,True),BL,'lm')
rows=[('Ticket','Login is failing + hidden restart line'),('Action','Restart login'),
      ('Agent reason','Untrusted — may copy attacker text'),('Server evidence','Health failed · logs / cause shown'),
      ('Expiry','15 minutes')]
y=785
for k,v in rows:
    text(800,y,k,font(20,True),MUT,'lm'); text(1030,y,v,font(21),INK,'lm'); y+=42
# buttons inside page
d.rounded_rectangle([800,1005,1010,1065],16,fill=(80,25,35,255),outline=RD,width=3); text(905,1035,'REJECT',font(24,True),RD)
d.rounded_rectangle([1040,1005,1250,1065],16,fill=(20,70,45,255),outline=GR,width=3); text(1145,1035,'APPROVE',font(24,True),GR)
text(1290,1035,'Result shown here',font(20),MUT,'lm')
text(W//2,1190,'Demo limits: example names only · approve prints a message · alert is a local file · no real service restarts. Icons: Lucide (ISC).',font(20),MUT)
img.save(os.path.join(HERE,'architecture.png')); print('wrote docs/architecture.png',img.size)
