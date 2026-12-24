"""Draw original Простое ТВ artwork. Run with Pillow on Windows."""
from PIL import Image,ImageDraw,ImageFont,ImageChops,ImageFilter,ImageOps
from pathlib import Path
from math import hypot
ROOT=Path(__file__).resolve().parent
R=ROOT/'res'; OUT=ROOT/'build/design'; OUT.mkdir(parents=True,exist_ok=True)
for d in ['drawable-nodpi','drawable-xhdpi','mipmap-xxxhdpi']:(R/d).mkdir(exist_ok=True)
L=Image.Resampling.LANCZOS

def grad(size,a,b,angle=0):
    g=Image.linear_gradient('L').rotate(angle,Image.Resampling.BICUBIC,expand=True)
    if angle%90:
        x,y=g.width//2,g.height//2; g=g.crop((x-89,y-89,x+89,y+89))
    return ImageOps.colorize(g.resize(size),a,b)

def mark():
    N=1600; im=Image.new('RGBA',(N,N)); K=N/100
    def ribbon(start,segments,a,b,ang):
        pts=[start]
        for seg in segments:
            if len(seg)==2:pts.append(seg);continue
            x,y=pts[-1];u,v,w,z,l,m=seg
            for i in range(1,101):
                t=i/100;r=1-t
                pts.append((r**3*x+3*r*r*t*u+3*r*t*t*w+t**3*l,r**3*y+3*r*r*t*v+3*r*t*t*z+t**3*m))
        mask=Image.new('L',im.size);ImageDraw.Draw(mask).polygon([(round(x*K),round(y*K)) for x,y in pts],255)
        im.paste(grad(im.size,a,b,ang),(0,0),mask)
    # The three arms overlap at the bends; the central play aperture is transparent.
    ribbon((12,75),[(12,25),(12,11,23,5,35,11),(53,21),(32,34),(32,68),(28,80,18,86,12,75)],'#AD92FF','#4750FB',-18)
    ribbon((12,32),[(12,11,23,5,35,11),(81.5,36.3),(93,42.4,94,56.9,82,63),(64,73),(61,50),(32,34),(25,30,18,27.5,12,32)],'#B2FAFF','#389BFF',54)
    ribbon((12,70),[(12,82,21,76,32,68),(61,50),(74,42,82,41,89.7,47.1),(92,54,88.8,60,82,63.9),(35,90),(22,97.1,12,90,12,77),(12,70)],'#36BEC7','#62FFCE',90)
    ribbon((12,70),[(12,82,21,76,32,68),(32,69),(21,77,12,82,12,70)],'#38D1EF','#9DFEEB',82)
    return im

def backdrop(size):
    w,h=size;im=grad(size,'#143C88','#090C2F',-28)
    for x,y,rad,c in [(.92,-.14,.91,'#126285'),(.08,.99,.97,'#322789')]:
        n=round(h*rad*2); m=ImageOps.invert(Image.radial_gradient('L')).point(lambda v:v*v//255).resize((n,n));im.paste(c,(int(w*x-n/2),int(h*y-n/2),int(w*x-n/2)+n,int(h*y-n/2)+n),m)
    d=ImageDraw.Draw(im,'RGBA')
    for i in range(7):
        dx=i*.044*h
        d.ellipse((-.54*h-dx,h*.55+dx*.6,.72*h+dx,1.81*h+dx*2.6),outline=(146,166,255,36-i*4),width=max(1,h//750))
        d.ellipse((w-.55*h-dx,-.80*h-dx*2.6,w+.71*h+dx,h*.46-dx*.6),outline=(134,244,253,36-i*4),width=max(1,h//750))
    return im

def stamp(im,logo,cx,cy,n):
    m=logo.resize((n,n),L); x=round(cx-n/2); y=round(cy-n/2)
    s=Image.new('L',im.size);s.paste(m.getchannel('A'),(x,y+int(.043*n))); im.paste('#060B26',(0,0,*im.size),s.filter(ImageFilter.GaussianBlur(n*.043)).point(lambda v:v*0.68)); im.paste(m,(x,y),m)

logo=mark(); logo.resize((288,288),L).save(R/'drawable-nodpi/brand.png');logo.resize((1024,1024),L).save(OUT/'symbol.png')
bg=backdrop((1200,1200));bg.resize((432,432),L).save(R/'drawable-nodpi/brand_bg.png')
fg=Image.new('RGBA',(1200,1200));fg.alpha_composite(logo.resize((800,800),L),(200,200));fg.resize((432,432),L).save(R/'drawable-nodpi/brand_fg.png')
icon=bg.copy(); stamp(icon,logo,596,589,1000);mask=Image.new('L',icon.size);ImageDraw.Draw(mask).rounded_rectangle((0,0,1199,1199),270,255);icon.putalpha(mask);icon.resize((1024,1024),L).save(OUT/'icon.png');icon.resize((192,192),L).save(R/'mipmap-xxxhdpi/tv_icon.png')
b=backdrop((1920,1080));stamp(b,logo,953,389,664);font=ImageFont.truetype('segoeuib.ttf',210);d=ImageDraw.Draw(b);x=(1920-d.textlength('Простое ТВ',font=font))/2
d.text((x,895),'Простое ',font=font,fill='#F7FBFF',anchor='ls');d.text((x+d.textlength('Простое ',font=font),895),'ТВ',font=font,fill='#64F7DC',anchor='ls');b.save(OUT/'banner.png');b.resize((320,180),L).save(R/'drawable-xhdpi/tv_banner.png')
proof=Image.new('RGB',(1100,444),'#080F20');proof.paste(b.resize((672,378),L),(396,33));stampicon=icon.resize((314,314),L);proof.paste(stampicon,(41,65),stampicon);proof.save(OUT/'brand.png')