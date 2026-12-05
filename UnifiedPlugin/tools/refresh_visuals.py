#!/usr/bin/env python3
"""Refresh the existing resource pack. Pixel-art is generated at native UV sizes."""
from pathlib import Path
from PIL import Image, ImageDraw
import io, json, zipfile, hashlib, random, sys
ROOT=Path(__file__).resolve().parents[2]
pack=ROOT/"resourcepacks/TalismanForge-2.0.0-ResourcePack.zip"
if len(sys.argv)>1: pack=Path(sys.argv[1])
with zipfile.ZipFile(pack) as z:
    data={n:z.read(n) for n in z.namelist() if not n.endswith("/")}
if json.loads(data["pack.mcmeta"])["pack"].get("description")=="Land of Losers | Mirror, Goblins, Wings & Obsidian Maw":
    print("Visuals already updated");sys.exit(0)
def image(n):
    return Image.open(io.BytesIO(data[n])).convert("RGBA")
def put(n,im):
    buf=io.BytesIO();im.save(buf,format="PNG",optimize=True);data[n]=buf.getvalue()
def j(n,obj):
    data[n]=json.dumps(obj,separators=(",",":")).encode()
def icon(ns,key,im):
    put(f"assets/{ns}/textures/item/{key}.png",im)
    j(f"assets/{ns}/items/{key}.json",{"model":{"type":"minecraft:model","model":f"{ns}:item/{key}"}})
    j(f"assets/{ns}/models/item/{key}.json",{"parent":"minecraft:item/generated","textures":{"layer0":f"{ns}:item/{key}"}})
def canvas(n=32):
    im=Image.new("RGBA",(n,n));return im,ImageDraw.Draw(im)
# A folded scroll, copper end caps, luminous recall rune.
im,d=canvas()
d.polygon([(6,4),(24,4),(28,8),(25,25),(21,28),(5,28),(3,24),(7,8)],fill="#3c252a")
d.polygon([(8,5),(23,5),(25,9),(22,24),(7,25),(9,9)],fill="#e7c792")
d.polygon([(9,7),(23,7),(22,11),(11,12),(8,23),(7,24)],fill="#fff0b9")
d.rectangle((5,4,24,7),fill="#9b653f");d.line((6,4,24,4),fill="#f3c577",width=2)
d.rectangle((5,24,23,27),fill="#ad7146");d.line((5,24,22,24),fill="#ffd08a",width=2)
d.line([(13,12),(18,10),(21,14),(20,19),(15,21),(11,18)],fill="#146c83",width=3)
d.polygon([(10,14),(10,20),(16,19)],fill="#54e7db");d.line((15,12,19,14),fill="#b5fff0",width=2)
d.ellipse((20,20,26,26),fill="#702e61");d.ellipse((21,21,25,25),fill="#c45e87")
icon("enchantmentforge","return_charm",im)
# Obsidian jaw: two eyes, irregular gray pointed teeth, violet highlights.
im,d=canvas()
d.polygon([(4,5),(10,2),(22,2),(28,5),(30,14),(28,25),(22,30),(10,30),(4,25),(2,14)],fill="#160e23")
d.polygon([(5,7),(11,4),(21,4),(27,7),(27,23),(21,28),(11,28),(5,23)],fill="#39294c")
d.rectangle((7,13,24,22),fill="#0d0a14")
for x,y in [(7,12),(12,11),(17,12),(22,11)]:d.polygon([(x,y),(x+3,y),(x+1,y+7)],fill="#a9a0ad")
for x,y in [(8,23),(13,24),(18,23),(23,24)]:d.polygon([(x,y),(x+3,y),(x+1,y-5)],fill="#6e687e")
d.rectangle((8,6,12,8),fill="#cb74ff");d.rectangle((19,6,23,8),fill="#cb74ff")
d.line([(5,10),(4,17),(6,23)],fill="#74499f",width=2);d.line((25,10,27,16),fill="#8b5bb9",width=2)
icon("minecraftunified","obsidian_trap",im)
# Mirror chest: faceted silver and cyan glass, no translucent holes in the armor.
im,d=canvas()
outline=[(4,3),(11,3),(13,8),(18,8),(20,3),(27,3),(30,8),(28,15),(23,14),(23,29),(8,29),(8,14),(3,15),(1,8)]
d.polygon(outline,fill="#25374b");d.polygon([(4,5),(10,5),(13,10),(18,10),(21,5),(27,5),(28,9),(26,12),(21,11),(21,27),(10,27),(10,11),(5,12),(3,9)],fill="#8babc2")
d.polygon([(11,12),(21,12),(21,17),(13,26),(10,26)],fill="#d3f8ff")
d.polygon([(10,11),(20,11),(10,22)],fill="#6595ad");d.line([(11,25),(21,15)],fill="#ffffff",width=2)
d.line((11,26,21,26),fill="#44647f",width=2);d.line((15,12,19,12),fill="#f0ffff",width=2)
for key in ("mirror_chestplate","mirror_chestplate_v2"): icon("minecraftunified",key,im)
# Standard 64x32 humanoid armor UV, chest and sleeve faces only.
im,d=canvas(64);im=Image.new("RGBA",(64,32));d=ImageDraw.Draw(im)
def mirror_face(x,y,w,h):
    d.rectangle((x,y,x+w-1,y+h-1),fill="#6d8ba5")
    d.polygon([(x,y),(x+w-1,y),(x,y+h-1)],fill="#c5e6f5")
    d.line((x,y+h-1,x+w-1,y),fill="#f2ffff",width=1)
    d.line((x,y+h-1,x+w-1,y+h-1),fill="#314b68")
    d.point((x+w-2,y+1),fill="#ffffff")
for x,w in ((16,4),(20,8),(28,4),(32,8),(40,4),(44,4),(48,4),(52,4)):mirror_face(x,20,w,12)
for x,w in ((20,8),(28,8),(44,4),(48,4)):mirror_face(x,16,w,4)
for key in ("mirror_chestplate","mirror_chestplate_v2"):
    put(f"assets/minecraftunified/textures/entity/equipment/humanoid/{key}.png",im)
# Goblin costumes: cover the zombie face completely with opaque UV pixels.
for variant in ("forest","mushroom"):
    base=f"assets/minecraftunified/textures/entity/equipment/"
    key="goblin_"+variant
    skin="#708e42" if variant=="forest" else "#a6896c"
    shadow="#405d30" if variant=="forest" else "#705342"
    cloth="#50382b" if variant=="forest" else "#782f40"
    for layer in ("humanoid","humanoid_leggings"):
        im=image(base+layer+"/"+key+".png");d=ImageDraw.Draw(im)
        # Retain the original UV mask, but replace the flat material with a textured palette.
        rng=random.Random(42 if variant=="forest" else 83)
        for y in range(im.height):
            for x in range(im.width):
                r,g,b,a=im.getpixel((x,y))
                if a:
                    delta=rng.choice((-14,-7,0,0,8,13));im.putpixel((x,y),(max(0,min(255,r+delta)),max(0,min(255,g+delta)),max(0,min(255,b+delta)),255))
        if layer=="humanoid":
            for x,y,w,h in [(0,8,8,8),(8,8,8,8),(16,8,8,8),(24,8,8,8),(8,0,8,8),(16,0,8,8)]:
                d.rectangle((x,y,x+w-1,y+h-1),fill=skin)
                d.line((x,y+h-1,x+w-1,y+h-1),fill=shadow)
            d.rectangle((8,8,15,9),fill=cloth)
            d.line((8,10,10,10),fill=shadow);d.line((13,10,15,10),fill=shadow)
            d.point((10,11),fill="#ffe36c");d.point((13,11),fill="#ffe36c")
            d.rectangle((11,11,12,13),fill=shadow)
            d.line((10,14,13,14),fill="#302024");d.point((10,14),fill="#e8d5a1");d.point((13,14),fill="#e8d5a1")
            if variant=="mushroom":
                for x,y in [(9,1),(12,2),(14,0),(8,8),(14,8)]:d.rectangle((x,y,x+1,y+1),fill="#f0d4ae")
            d.rectangle((20,20,27,22),fill=cloth);d.line((20,28,27,28),fill="#2d2224");d.rectangle((23,28,24,29),fill="#c99d56")
        put(base+layer+"/"+key+".png",im)
# Elytra: one folded wing is mirrored by the vanilla client. Preserve the existing wing UV mask.
source=image("assets/swampsky/textures/entity/equipment/wings/frog_wings.png")
for ns,key,palette in [
    ("minecraft","elytra",("#24283d","#5b638d","#b8d9ea","#e7f7ff")),
    ("swampsky","frog_wings",("#24422f","#477b42","#96d95b","#e2ffa1"))]:
    from PIL import ImageColor
    colors=[ImageColor.getrgb(c) for c in palette]
    im=source.copy()
    for y in range(im.height):
        for x in range(im.width):
            r,g,b,a=source.getpixel((x,y))
            if not a:continue
            edge=any(xx<0 or yy<0 or xx>=im.width or yy>=im.height or source.getpixel((xx,yy))[3]==0 for xx,yy in ((x-1,y),(x+1,y),(x,y-1),(x,y+1)))
            i=0 if edge else 3 if (x+2*y)%13==0 else 2 if (x-y)%7==0 else 1
            im.putpixel((x,y),(*colors[i],255))
    put(f"assets/{ns}/textures/entity/equipment/wings/{key}.png",im)
    if ns=="minecraft":put("assets/minecraft/textures/entity/elytra.png",im)
    im,d=canvas()
    for s in (-1,1):
        pts=[(16,4),(16+s*6,5),(16+s*12,12),(16+s*14,26),(16+s*8,29),(16+s*3,20)]
        d.polygon(pts,fill=palette[0]);d.line(pts[:4],fill=palette[2],width=2)
        d.polygon([(16,7),(16+s*5,8),(16+s*11,23),(16+s*8,26),(16+s*3,17)],fill=palette[1])
        for k in range(3):d.line((16+s*3,10+k*4,16+s*(8+k),17+k*4),fill=palette[2],width=1)
    if ns=="minecraft":
        put("assets/minecraft/textures/item/elytra.png",im)
        broken=im.copy();dd=ImageDraw.Draw(broken);dd.line((8,12,12,18,7,24),fill="#00000000",width=2);put("assets/minecraft/textures/item/broken_elytra.png",broken)
    else:icon(ns,key,im)
meta=json.loads(data["pack.mcmeta"]);meta["pack"]["description"]="Land of Losers | Mirror, Goblins, Wings & Obsidian Maw"
data["pack.mcmeta"]=json.dumps(meta,separators=(",",":")).encode()
tmp=pack.with_suffix(".tmp")
with zipfile.ZipFile(tmp,"w",zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    for n,v in sorted(data.items()):
        info=zipfile.ZipInfo(n,date_time=(2026,11,30,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,v,compresslevel=9)
with zipfile.ZipFile(tmp) as z:assert z.testzip() is None
tmp.replace(pack)
pack.with_suffix(".sha1").write_text(hashlib.sha1(pack.read_bytes()).hexdigest()+"\n")
print("Updated",pack,len(data),"entries")
