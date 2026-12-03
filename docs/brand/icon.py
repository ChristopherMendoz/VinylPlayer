#!/usr/bin/env python3
"""VinylPlayer launcher icon, "Vinyl V".

One description of the artwork produces both the Android vector layers and an HTML canvas used to
export previews, so they cannot drift apart. Run from the repository root: python3 docs/brand/icon.py
"""
import json, math, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
OUT = ROOT / "docs/brand"
C = 54.0  # centre of the 108×108 adaptive icon canvas


def f(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


def circle(r, cx=C, cy=C):
    return f"M{f(cx-r)},{f(cy)}a{f(r)},{f(r)} 0 1,0 {f(2*r)},0a{f(r)},{f(r)} 0 1,0 {f(-2*r)},0Z"


def on(r, x):
    """Height of the circle of radius r at x, upper half."""
    return C - math.sqrt(r * r - (x - C) ** 2)


# The V: its three ends are cut along circles of the record, so it belongs to the disc.
TIP, FOOT = 25.2, 24.0
OUT_X, IN_X, FOOT_X, CROTCH = 18.0, 8.9, 4.4, 65.0
lo, li, ri, ro = C - OUT_X, C - IN_X, C + IN_X, C + OUT_X
foot_y = C + math.sqrt(FOOT ** 2 - FOOT_X ** 2)
V = (f"M{f(lo)},{f(on(TIP, lo))}A{f(TIP)},{f(TIP)} 0 0,1 {f(li)},{f(on(TIP, li))}"
     f"L{f(C)},{f(CROTCH)}L{f(ri)},{f(on(TIP, ri))}"
     f"A{f(TIP)},{f(TIP)} 0 0,1 {f(ro)},{f(on(TIP, ro))}"
     f"L{f(C+FOOT_X)},{f(foot_y)}A{f(FOOT)},{f(FOOT)} 0 0,1 {f(C-FOOT_X)},{f(foot_y)}Z")
# Chiselled facets: each arm has a ridge down its middle; the light comes from the upper left.
ml, mr = C - (OUT_X + IN_X) / 2, C + (OUT_X + IN_X) / 2
ridge_foot = (CROTCH + foot_y) / 2
SHADE_L = (f"M{f(ml)},{f(on(TIP, ml))}A{f(TIP)},{f(TIP)} 0 0,1 {f(li)},{f(on(TIP, li))}"
           f"L{f(C)},{f(CROTCH)}L{f(C)},{f(ridge_foot)}Z")
SHADE_R = (f"M{f(mr)},{f(on(TIP, mr))}A{f(TIP)},{f(TIP)} 0 0,1 {f(ro)},{f(on(TIP, ro))}"
           f"L{f(C+FOOT_X)},{f(foot_y)}A{f(FOOT)},{f(FOOT)} 0 0,1 {f(C)},{f(C+FOOT)}L{f(C)},{f(ridge_foot)}Z")
RIDGES = f"M{f(ml)},{f(on(TIP, ml))}L{f(C)},{f(ridge_foot)}L{f(mr)},{f(on(TIP, mr))}"


def linear(x1, y1, x2, y2, *stops):
    return ("linear", (x1, y1, x2, y2), stops)


def radial(cx, cy, r, *stops):
    return ("radial", (cx, cy, r), stops)


def sweep(*stops):
    return ("sweep", (C, C), stops)


def layer(path, fill=None, stroke=None, width=0.0, dy=0.0):
    return dict(path=path, fill=fill, stroke=stroke, width=width, dy=dy)


background = [
    layer("M0,0H108V108H0Z", radial(46, 38, 82, (0, "#FF2A2216"), (0.45, "#FF121009"), (1, "#FF040404"))),
]

DISC = 32.0
fg = [
    # Soft shadow that lifts the record off the background.
    layer(circle(37, C, C + 2), radial(C, C + 2, 37, (0, "#D9000000"), (0.84, "#A6000000"), (1, "#00000000"))),
    layer(circle(DISC), radial(44, 40, 52, (0, "#FF26241F"), (0.5, "#FF11100E"), (1, "#FF070707"))),
]
# Grooves, grouped in "tracks" of slightly different weight like a pressed record.
r, i = 11.0, 0
while r < 30.4:
    fg.append(layer(circle(r), stroke=("#24F3DDAF" if i % 4 == 0 else "#14FFFFFF"), width=0.34))
    r += 1.35
    i += 1
for r in (17.8, 27.9):  # gaps between songs
    fg.append(layer(circle(r), stroke="#FF060606", width=0.75))
# Two opposite glints across the grooves.
glint = sweep((0, "#00E4B45B"), (0.06, "#00E4B45B"), (0.13, "#26E4B45B"), (0.2, "#00E4B45B"),
              (0.52, "#00FFE8B8"), (0.6, "#33FFE8B8"), (0.625, "#4DFFF1D2"), (0.65, "#33FFE8B8"),
              (0.74, "#00FFE8B8"), (1, "#00E4B45B"))
fg.append(layer(circle(30.8) + circle(9.5), fill=glint))
# Bevelled outer edge.
fg.append(layer(circle(31.65), stroke=linear(28, 26, 82, 84, (0, "#FFD9B66F"), (0.32, "#40806A3E"),
                                             (0.68, "#26665533"), (1, "#B3A98243")), width=0.7))
# The V: shadow, the channel it is set into, metal, facets and highlights.
fg += [
    layer(V, fill="#99000000", stroke="#99000000", width=2.6, dy=1.5),
    layer(V, stroke="#FF080706", width=2.2),
    layer(V, linear(34, 28, 70, 82, (0, "#FFFFF0C2"), (0.22, "#FFEBC46F"), (0.45, "#FFC48F37"),
                    (0.62, "#FFF7DA8F"), (0.8, "#FFD3A248"), (1, "#FF8C6124"))),
    layer(SHADE_L, linear(48, 30, 54, 70, (0, "#8C5A3A0C"), (0.6, "#595A3A0C"), (1, "#8C3F2906"))),
    layer(SHADE_R, linear(72, 32, 56, 80, (0, "#995A3A0C"), (0.55, "#4D5A3A0C"), (1, "#993F2906"))),
    layer(RIDGES, stroke=linear(34, 30, 74, 78, (0, "#E6FFF6D8"), (0.5, "#80FFE9AE"), (1, "#4DFFE9AE")), width=0.32),
    layer(V, stroke=linear(34, 28, 74, 80, (0, "#F2FFF4D2"), (0.45, "#59F1CD7E"), (1, "#8C6E4A17")), width=0.38),
    # The spindle, cradled by the V at the exact centre of the record.
    layer(circle(3.1), fill="#FF080706"),
    layer(circle(2.35), linear(51.8, 51.8, 56.2, 56.2, (0, "#FFFFF0C2"), (0.5, "#FFD9A94E"), (1, "#FF7C551D"))),
    layer(circle(0.9), fill="#FF090807"),
]

# Themed icons (Android 13+) only use the shape.
mono = [
    layer(circle(30.6), stroke="#FFFFFFFF", width=2.6),
    layer(V, fill="#FFFFFFFF"),
    layer(circle(2.4), fill="#FFFFFFFF"),
]


# ---- Android vector drawables ----
def gradient_xml(name, g):
    kind, geo, stops = g
    if kind == "linear":
        attrs = 'android:type="linear" android:startX="%s" android:startY="%s" android:endX="%s" android:endY="%s"' % tuple(map(f, geo))
    elif kind == "radial":
        attrs = 'android:type="radial" android:centerX="%s" android:centerY="%s" android:gradientRadius="%s"' % tuple(map(f, geo))
    else:
        attrs = 'android:type="sweep" android:centerX="%s" android:centerY="%s"' % tuple(map(f, geo))
    items = "".join(f'\n                <item android:offset="{f(o) if o else 0}" android:color="{c}" />' for o, c in stops)
    return f'''
        <aapt:attr name="android:{name}">
            <gradient {attrs}>{items}
            </gradient>
        </aapt:attr>'''


def path_xml(l):
    attrs, children = [f'android:pathData="{l["path"]}"'], ""
    for key, name in (("fill", "fillColor"), ("stroke", "strokeColor")):
        paint = l[key]
        if isinstance(paint, str):
            attrs.append(f'android:{name}="{paint}"')
        elif paint:
            children += gradient_xml(name, paint)
    if l["stroke"]:
        attrs.append(f'android:strokeWidth="{f(l["width"])}"')
        attrs.append('android:strokeLineJoin="round"')
    if l["fill"] and "Z" in l["path"] and l["path"].count("Z") > 1:
        attrs.append('android:fillType="evenOdd"')
    head = "    <path\n        " + "\n        ".join(attrs)
    xml = head + (f">{children}\n    </path>" if children else " />")
    if l["dy"]:
        xml = f'    <group android:translateY="{f(l["dy"])}">\n{xml}\n    </group>'
    return xml


def vector(layers):
    body = "\n".join(map(path_xml, layers))
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by docs/brand/icon.py; edit the script, not this file. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
{body}
</vector>
'''


ADAPTIVE = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''

(RES / "drawable").mkdir(exist_ok=True)
(RES / "mipmap-anydpi-v26").mkdir(exist_ok=True)
for name, layers in (("background", background), ("foreground", fg), ("monochrome", mono)):
    (RES / f"drawable/ic_launcher_{name}.xml").write_text(vector(layers))
for name in ("ic_launcher", "ic_launcher_round"):
    (RES / f"mipmap-anydpi-v26/{name}.xml").write_text(ADAPTIVE)

# ---- Canvas preview: ?view=full (square 1:1) or ?view=sheet (masks and small sizes) ----
HTML = '''<!doctype html><meta charset="utf-8"><body style="margin:0;background:#2b2d31"><canvas id="c"></canvas><script>
const art=%s, mono=%s;
const col=c=>'#'+c.slice(3)+c.slice(1,3);
function paint(x,p){if(typeof p==='string')return col(p);const[k,g,s]=p;
 const gr=k==='linear'?x.createLinearGradient(...g):k==='radial'?x.createRadialGradient(g[0],g[1],0,g[0],g[1],g[2]):x.createConicGradient(0,g[0],g[1]);
 s.forEach(([o,c])=>gr.addColorStop(o,col(c)));return gr}
function draw(x,layers){for(const l of layers){x.save();x.translate(0,l.dy);const p=new Path2D(l.path);
 if(l.fill){x.fillStyle=paint(x,l.fill);x.fill(p,'evenodd')}
 if(l.stroke){x.strokeStyle=paint(x,l.stroke);x.lineWidth=l.width;x.lineJoin='round';x.stroke(p)}x.restore()}}
/* the launcher shows the central 72 of the 108 units */
function icon(x,ox,oy,size,shape,layers){const big=document.createElement('canvas');const n=Math.max(size,512);big.width=big.height=n;
 const b=big.getContext('2d');b.scale(n/72,n/72);b.translate(-18,-18);
 const m=new Path2D();if(shape==='circle')m.arc(54,54,36,0,7);else if(shape==='round')m.roundRect(18,18,72,72,18);else m.rect(18,18,72,72);
 b.clip(m);draw(b,layers);
 let src=big;while(src.width/2>=size){const h=document.createElement('canvas');h.width=h.height=src.width/2;const hx=h.getContext('2d');hx.imageSmoothingQuality='high';hx.drawImage(src,0,0,h.width,h.height);src=h}
 x.imageSmoothingQuality='high';x.drawImage(src,ox,oy,size,size)}
const c=document.getElementById('c'),x=c.getContext('2d');
if(location.search.includes('full')){c.width=c.height=1024;icon(x,0,0,1024,'square',art)}
else{c.width=1100;c.height=690;x.fillStyle='#2b2d31';x.fillRect(0,0,1100,690);
 icon(x,30,30,400,'circle',art);icon(x,460,30,400,'round',art);
 [192,96,72,48].reduce((px,s)=>{icon(x,px,470,s,'circle',art);return px+s+34},30);
 x.fillStyle='#e9e4da';x.fillRect(890,30,180,400);icon(x,920,60,120,'circle',art);icon(x,950,220,60,'round',art);icon(x,956,320,48,'circle',art);
 x.fillStyle='#31402f';x.beginPath();x.arc(700,540,70,0,7);x.fill();
 const t=document.createElement('canvas');t.width=t.height=140;const tx=t.getContext('2d');tx.scale(140/72,140/72);tx.translate(-18,-18);draw(tx,mono);
 tx.globalCompositeOperation='source-in';tx.fillStyle='#d5e8cf';tx.fillRect(0,0,108,108);x.drawImage(t,630,470)}
</script>''' % (json.dumps(background + fg), json.dumps(mono))
(OUT / "icon-preview.html").write_text(HTML)
