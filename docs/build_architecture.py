#!/usr/bin/env python3
"""Build docs/architecture.png. Icons: Lucide (ISC), pre-rendered PNGs."""
from PIL import Image, ImageDraw, ImageFont
import os, math
W,H=1800,1120
BG=(8,13,24); INK=(235,242,255); MUT=(148,168,196); CARD=(15,25,43)
CY=(45,212,191); AM=(251,191,36); PU=(192,132,252); GR=(74,222,128); RD=(248,113,113); BL=(96,165,250)
ICONS=os.path.expanduser('~/workspace/youtube/mcp-approval-demo/animated-draft-v4/icons')
def font(n,b=False):
    p='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf' if b else '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
    return ImageFont.truetype(p,n)
img=Image.new('RGB',(W,H),BG); d=ImageDraw.Draw(img,'RGBA')
for x in range(0,W,60): d.line([(x,0),(x,H)],fill=(255,255,255,10))
for y in range(0,H,60): d.line([(0,y),(W,y)],fill=(255,255,255,10))
def text(x,y,s,f,fill=INK,anchor='mm'): d.text((x,y),s,font=f,fill=fill,anchor=anchor)
def node(x,y,r,icon,color,label,sub,iconcolor):
    d.ellipse([x-r-10,y-r-10,x+r+10,y+r+10],outline=color+(70,),width=3)
    d.ellipse([x-r,y-r,x+r,y+r],fill=CARD,outline=color,width=4)
    p=os.path.join(ICONS,f'{icon}-{iconcolor}.png')
    ic=Image.open(p).convert('RGBA'); ic.thumbnail((r,r))
    img.paste(ic,(x-ic.width//2,y-ic.height//2),ic)
    text(x,y+r+34,label,font(30,True))
    text(x,y+r+68,sub,font(21),MUT)
def arrow(x1,y1,x2,y2,color,label=None,ly=-24,dashed=False,bend=0):
    # quadratic curve
    mx,my=(x1+x2)/2,(y1+y2)/2+bend
    pts=[]
    for i in range(41):
        t=i/40; pts.append(((1-t)**2*x1+2*(1-t)*t*mx+t*t*x2,(1-t)**2*y1+2*(1-t)*t*my+t*t*y2))
    for i in range(len(pts)-1):
        if dashed and i%4>=2: continue
        d.line([pts[i],pts[i+1]],fill=color,width=5)
    ang=math.atan2(pts[-1][1]-pts[-3][1],pts[-1][0]-pts[-3][0])
    for a in (ang+2.65,ang-2.65):
        d.line([pts[-1],(pts[-1][0]+24*math.cos(a),pts[-1][1]+24*math.sin(a))],fill=color,width=5)
    if label:
        lx,lyy=mx,my+ly; tw=d.textlength(label,font=font(21,True))
        d.rounded_rectangle([lx-tw/2-14,lyy-20,lx+tw/2+14,lyy+20],18,fill=(10,18,32,235),outline=color,width=2)
        text(lx,lyy,label,font(21,True),color)
text(W//2,58,'Safe AI agents in Java — one repo, two parts',font(44,True))
text(W//2,108,'Agent is the hub. LLM talks only to the agent. Human decides every write.',font(26),MUT)
# Part bands
d.rounded_rectangle([45,150,1755,560],28,outline=GR+(110,),width=2)
text(80,185,'PART 1 · READ-ONLY INVESTIGATION',font(24,True),GR,'lm')
d.rounded_rectangle([45,590,1755,1010],28,outline=AM+(110,),width=2)
text(80,625,'PART 2 · HUMAN APPROVAL GATE',font(24,True),AM,'lm')
# Part1 nodes
node(250,355,78,'brain',AM,'LLM','chooses + summarizes','amber')
node(720,355,95,'bot-message-square',CY,'AI AGENT','','cyan')
node(1180,355,82,'server',PU,'MCP SERVER','this repo · scope check','purple')
node(1555,270,54,'key-round',GR,'Login · READ ✓','','green')
node(1555,440,54,'credit-card',GR,'Payments · READ ✓','','green')
arrow(610,330,340,330,AM,'tools + goal · records',-34)
arrow(340,385,610,385,AM,'chooses · suggests',38)
arrow(828,330,1085,330,CY,'tool calls',-34)
arrow(1085,385,828,385,CY,'health + error logs',38)
arrow(1270,320,1488,275,GR,'read',-28)
arrow(1270,395,1488,435,GR,'read',30)
text(650,535,'No LLM → MCP arrow.  No agent → service write.',font(23,True),MUT)
# Part2 flow left to right
node(220,800,70,'bot-message-square',CY,'Agent','restart request','cyan')
node(565,800,76,'shield-check',PU,'MCP gate','login only · payments ✗','purple')
node(905,800,70,'bell',AM,'On-call alert','server notifies human','amber')
node(1240,800,72,'user-round',BL,'Human','approve / reject','blue')
node(1565,800,72,'scroll-text',GR,'Audit log','every decision','green')
arrow(300,800,475,800,CY,'creates request only',-42)
arrow(650,800,820,800,AM,'evidence + expiry',-42)
arrow(985,800,1155,800,BL,'approval page',-42)
arrow(1325,800,1478,800,GR,'decision recorded',-42)
text(905,965,'Reject = nothing runs   ·   Approve = agent executes once   ·   Second approve refused   ·   Expires in 15 min',font(25,True),INK)
text(W//2,1075,'Example services only: no real login/payments service is contacted or restarted. Icons: Lucide (ISC).',font(21),MUT)
img.save(os.path.join(os.path.dirname(__file__),'architecture.png'))
print('wrote docs/architecture.png',img.size)
