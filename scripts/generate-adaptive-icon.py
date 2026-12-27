from PIL import Image,ImageDraw,ImageChops,ImageOps
from math import hypot
from pathlib import Path
import sys
root=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[1]
N=1080
bg=Image.new("RGB",(N,N))
pixels=bg.load()
for y in range(N):
 for x in range(N):
  r=hypot((x-N*.52)/(N*.8),(y-N*.36)/(N*.75))
  glow=max(0,1-r)
  diag=max(0,1-abs(y/N-(.89-.45*x/N))*10)
  pixels[x,y]=(int(8+10*glow),int(31+48*glow+10*diag),int(27+35*glow+5*diag))
fg=Image.new("RGBA",(N,N),(0,0,0,0)); d=ImageDraw.Draw(fg)
def pt(x,y):return (round(x*10),round(y*10))
def poly(points,color):d.polygon([pt(*v) for v in points],fill=color)
def path(points,color):
 # smooth quadratic samples; explicit cubic form for curved corners
 out=[]
 for cmd,values in points:
  if cmd=='M' or cmd=='L':out.append(values);continue
  if cmd=='Q':
   x0,y0=out[-1];x1,y1,x2,y2=values
   for i in range(1,21):
    t=i/20;out.append(((1-t)**2*x0+2*(1-t)*t*x1+t*t*x2,(1-t)**2*y0+2*(1-t)*t*y1+t*t*y2))
 d.polygon([pt(*v) for v in out],fill=color)
# Maximum width 62 of 108, height 44; centered and inside Android safe circle.
# Wheel shadows separated from recognizable body.
d.rounded_rectangle((*pt(27.5,65),*pt(34.5,73)),radius=22,fill='#071917')
d.rounded_rectangle((*pt(73.5,65),*pt(80.5,73)),radius=22,fill='#071917')
path([('M',(31,48)),('L',(36.5,37)),('Q',(39,32,45,32)),('L',(63,32)),('Q',(69,32,71.5,37)),('L',(77,48)),('Q',(84,50,84,57)),('L',(84,66)),('Q',(84,70,80,70)),('L',(28,70)),('Q',(24,70,24,66)),('L',(24,57)),('Q',(24,50,31,48))],'#77dcbf')
# Windshield, roof detail
path([('M',(35.8,46.6)),('L',(40,36.8)),('Q',(41.5,34.8,45.5,34.8)),('L',(62.4,34.8)),('Q',(66.5,34.8,68,36.8)),('L',(72.2,46.6)),('Q',(54,44.5,35.8,46.6))],'#102d2c')
poly([(38.2,45.2),(42,37.1),(63,37.1),(66.5,40.5),(45,39.6),(42,44.7)],'#315957')
# Front upper body, smooth grille and central lower tone
path([('M',(31,48)),('Q',(54,44.8,77,48)),('L',(81,52)),('L',(74,55)),('L',(34,55)),('L',(27,52))],'#b4edda')
path([('M',(27,52)),('L',(35,56)),('L',(73,56)),('L',(81,52)),('Q',(83,54,83,60)),('L',(83,66)),('Q',(83,68,80,68)),('L',(28,68)),('Q',(25,68,25,66)),('L',(25,60)),('Q',(25,54,27,52))],'#3e9b87')
# Grille tapered and modern, no brand emblem
poly([(43,54.8),(65,54.8),(68,57.4),(65.5,63.8),(42.5,63.8),(40,57.4)],'#0a2825')
for y in (57.5,60.1,62.2):d.line([pt(44,y),pt(64,y)],fill='#39766a',width=15)
# Eye shape, expressive clean LED lamps
poly([(28.8,53),(41,56),(39,59.7),(30.2,58.4)],'#133a34')
poly([(79.2,53),(67,56),(69,59.7),(77.8,58.4)],'#133a34')
poly([(29.5,53.8),(39.5,56.2),(38.4,57.7),(30.3,56.3)],'#f1fff9')
poly([(78.5,53.8),(68.5,56.2),(69.6,57.7),(77.7,56.3)],'#f1fff9')
poly([(28.5,63.2),(37.4,63.8),(36.3,65.2),(29.2,65.2)],'#b6ffda')
poly([(79.5,63.2),(70.6,63.8),(71.7,65.2),(78.8,65.2)],'#b6ffda')
# Lower sculpted bumper
path([('M',(40,65)),('L',(68,65)),('L',(66,67.5)),('L',(42,67.5))],'#153b34')
# The approved preview uses the central 72 dp viewport.
layer_dir = root / "app/src/main/res/drawable-xxxhdpi"
layer_dir.mkdir(parents=True, exist_ok=True)
bg.resize((432,432),Image.Resampling.LANCZOS).save(layer_dir/"car_adaptive_background.png")
fg.resize((432,432),Image.Resampling.LANCZOS).save(layer_dir/"car_adaptive_foreground.png")
mono=Image.new("RGBA",fg.size,(255,255,255,0))
luminance=ImageOps.grayscale(fg.convert("RGB")).point(lambda x:255 if x>80 else 0)
mono.putalpha(ImageChops.multiply(fg.getchannel("A"),luminance))
mono.resize((432,432),Image.Resampling.LANCZOS).save(layer_dir/"car_adaptive_mono.png")
complete=bg.convert("RGBA")
complete.alpha_composite(fg)
central=complete.crop((180,180,900,900)).convert("RGB")
(root/"docs").mkdir(parents=True,exist_ok=True)
central.resize((512,512),Image.Resampling.LANCZOS).save(root/"docs/rustore-icon.png")
# Square, full-bleed fallbacks do not bake a particular launcher mask.
for density,size in [("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)]:
 destination=root/"app/src/main/res"/("mipmap-"+density)
 destination.mkdir(parents=True,exist_ok=True)
 central.resize((size,size),Image.Resampling.LANCZOS).save(destination/"ic_car.png")
