# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
"""16 icon directions on one contact sheet. Usage: python3 options.py <out.png>"""
import math, os, sys
os.environ["ICON_DESIGN"] = "mi"
from PIL import Image, ImageDraw, ImageChops, ImageFont
import make_icon as M
from make_icon import circle_pts, poly_cmds, flatten, rect, crescent

INK = (0x2E, 0x33, 0x78); CREAM = M.MOON; STAR = M.STAR
SKY = (M.SKY_TOP, M.SKY_BOTTOM)
RED = (0xD8, 0x56, 0x4C); WHITE = (255, 255, 255)
HB, HF = (0x27, 0x2B, 0x66), (0x1C, 0x1F, 0x4C)
ROAD = (0x44, 0x48, 0x88)

def disc(x, y, r): return poly_cmds(circle_pts(x, y, r, n=96))
def stars(*pts): return list(pts)
S5 = [(33, 30, 1.1), (45, 22, 0.8), (76, 27, 1.0), (84, 44, 0.7), (26, 46, 0.7), (63, 21, 0.6)]
hill_b = [('M', 0, 62), ('C', 10, 54, 22, 46, 34, 49), ('C', 44, 52, 48, 56, 56, 52), ('C', 68, 44, 84, 42, 94, 48), ('C', 100, 52, 104, 55, 108, 57), ('L', 108, 108), ('L', 0, 108)]
hill_f = [('M', 0, 66), ('C', 30, 61, 72, 62, 108, 65), ('L', 108, 108), ('L', 0, 108)]
road_h = [('M', 0, 71), ('C', 22, 67, 42, 77, 66, 72.5), ('C', 82, 69.8, 96, 67.4, 108, 67),
          ('L', 108, 69.8), ('C', 96, 70.4, 83, 73.4, 67, 77.2), ('C', 42, 83, 21, 76.5, 0, 81)]
def glyph(ch, h, x, y): return M.glyph_contours(ch, h, x, y)
def torii(dy=0, sx=1.0, cx=54, cy=0):
    T = [[('M', 26, 34), ('C', 40, 40.5, 68, 40.5, 82, 34), ('L', 80, 39.5), ('C', 67, 45, 41, 45, 28, 39.5)],
         rect(32, 43.5, 76, 47), rect(36.5, 47, 41.5, 73), rect(66.5, 47, 71.5, 73), rect(34.5, 54, 73.5, 57.5), rect(52, 47, 56, 54)]
    out = []
    for t in T:
        out.append([(c[0],) + tuple((cx + (v - 54) * sx) if i % 2 == 0 else (v * sx + dy + cy) for i, v in enumerate(c[1:])) for c in t])
    return out
def sakura(cx, cy, r):
    petals = []
    for k in range(5):
        a = math.radians(-90 + 72 * k)
        px, py = cx + r * 0.55 * math.cos(a), cy + r * 0.55 * math.sin(a)
        pts = []
        for j in range(40):
            t = 2 * math.pi * j / 40
            ex, ey = r * 0.5 * math.cos(t), r * 0.62 * math.sin(t)
            pts.append((px + ex * math.cos(a + math.pi / 2) - ey * math.sin(a + math.pi / 2),
                        py + ex * math.sin(a + math.pi / 2) + ey * math.cos(a + math.pi / 2)))
        petals.append(poly_cmds(pts))
    return petals

D = []  # (label, sky, stars, layers)
# 1 the original: crescent over hills with a road across
D.append(("road+crescent", SKY, S5, [(CREAM, [poly_cmds(M.crescent(67, 36, 8, 71.2, 32.6, 7.2))]), (HB, [hill_b]), (HF, [hill_f]), (ROAD, [road_h])]))
# 2 same, full moon
D.append(("road+full moon", SKY, S5, [(CREAM, [disc(70, 36, 10)]), (HB, [hill_b]), (HF, [hill_f]), (ROAD, [road_h])]))
# 3 road to the moon (perspective)
road_p = [('M', 40, 108), ('L', 68, 108), ('L', 57, 62), ('L', 51, 62)]
D.append(("road to moon", SKY, S5[:4], [(CREAM, [disc(54, 44, 14)]), (HB, [hill_b]), (HF, [hill_f]), (ROAD, [road_p])]))
# 4 torii + moon behind
D.append(("torii+moon", SKY, S5, [(CREAM, [disc(54, 51, 17)]), (HB, [hill_b]), (HF, [hill_f]), (RED, torii(4))]))
# 5 torii small with road through it toward the moon
D.append(("torii on road", SKY, S5[:4], [(CREAM, [disc(54, 38, 12)]), (HB, [hill_b]), (HF, [hill_f]), (ROAD, [road_p]), (RED, torii(15, 0.5, 54, 8))]))
# 6 Fuji + moon
fuji = [('M', 8, 78), ('C', 28, 66, 42, 50, 49.5, 34), ('L', 58.5, 34), ('C', 66, 50, 80, 66, 100, 78), ('L', 100, 86), ('L', 8, 86)]
cap = [('M', 49.5, 34), ('L', 58.5, 34), ('C', 61, 40, 63, 44, 64.5, 47), ('L', 60, 45), ('L', 57, 50), ('L', 54, 45.5), ('L', 51, 50), ('L', 48, 45), ('L', 43.5, 47), ('C', 45, 44, 47, 40, 49.5, 34)]
D.append(("Fuji+moon", SKY, S5, [(CREAM, [disc(76, 36, 9)]), (INK, [fuji]), (WHITE, [cap]), (HF, [hill_f])]))
# 7 み on moon (current)
D.append(("mi moon", SKY, M.MI_STARS, M.MI))
# 8 満 on moon
D.append(("man (full) moon", SKY, M.MI_STARS, [(CREAM, [disc(54, 54, 29)]), (INK, glyph("満", 36, 54, 54))]))
# 9 道 on moon
D.append(("michi (road) moon", SKY, M.MI_STARS, [(CREAM, [disc(54, 54, 29)]), (INK, glyph("道", 36, 54, 54))]))
# 10 道 cream, big, moon dot
D.append(("michi big", SKY, S5[:3], [(CREAM, glyph("道", 46, 54, 56)), (CREAM, [disc(78, 28, 5)])]))
# 11 あ on moon
D.append(("a moon", SKY, M.MI_STARS, [(CREAM, [disc(54, 54, 29)]), (INK, glyph("あ", 31, 54, 54))]))
# 12 gibbous big + level dots
def gib(cx, cy, R, p):
    lit = [(cx + R * math.cos(math.radians(-90 + 180 * k / 60)), cy + R * math.sin(math.radians(-90 + 180 * k / 60))) for k in range(61)]
    lit += [(cx + p * R * math.cos(math.radians(90 + 180 * k / 60)), cy + R * math.sin(math.radians(90 + 180 * k / 60))) for k in range(1, 60)]
    return poly_cmds(lit)
D.append(("gibbous+levels", SKY, S5[:3], [(INK, [disc(54, 48, 24)]), (CREAM, [gib(54, 48, 24, 0.45)])] + [(CREAM if i < 4 else (0x5A, 0x60, 0xA8), [disc(34 + 10 * i, 82, 2.6)]) for i in range(5)]))
# 13 ink-brush crescent
brush = []
for k in range(61):
    a = math.radians(40 + 280 * k / 60); w = 3 + 9 * math.sin(math.pi * k / 60)
    brush.append((54 + 24 * math.cos(a) + (w / 2) * math.cos(a), 54 + 24 * math.sin(a) + (w / 2) * math.sin(a)))
for k in range(60, -1, -1):
    a = math.radians(40 + 280 * k / 60); w = 3 + 9 * math.sin(math.pi * k / 60)
    brush.append((54 + 24 * math.cos(a) - (w / 2) * math.cos(a), 54 + 24 * math.sin(a) - (w / 2) * math.sin(a)))
D.append(("brush crescent", SKY, S5[:4], [(CREAM, [poly_cmds(brush)]), (CREAM, [disc(54, 54, 4)])]))
# 14 speech bubble moon with あ
bub = circle_pts(54, 52, 27, n=96)
tail = [(40, 74), (52, 78), (34, 88)]
D.append(("bubble a", SKY, M.MI_STARS, [(CREAM, [poly_cmds(bub), poly_cmds(tail)]), (INK, glyph("あ", 28, 54, 52))]))
# 15 stepping stones up to the moon
stones = []
for i in range(5):
    t = i / 4
    stones.append((CREAM if i == 4 else ROAD, [disc(30 + 8 * i, 80 - 9 * i - (3 if i else 0), 3.5 + i * 0.8)]))
D.append(("stones to moon", SKY, S5, [(CREAM, [disc(72, 34, 13)]), (HB, [hill_b])] + [(ROAD if i < 4 else CREAM, [disc(24 + 10 * i, 84 - 7 * i, 3.2 + 0.4 * i)]) for i in range(5)]))
# 16 sakura + moon
D.append(("sakura+moon", SKY, S5[:3], [(CREAM, [disc(60, 48, 22)])] + [((0xF3, 0xA8, 0xC0), sakura(42, 62, 15))] + [((0xF3, 0xA8, 0xC0), sakura(70, 40, 9))]))

def render(design, size=360):
    label, sky, stars_, layers = design
    S = 3; W = 108 * 4 * S // 4
    W = 108 * S * 2
    k = W / 108
    img = Image.new("RGB", (W, W)); d = ImageDraw.Draw(img)
    for y in range(W):
        t = min(1, y / (60 * k))
        d.line([(0, y), (W, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(sky[0], sky[1])))
    sc = lambda pts: [(x * k, y * k) for x, y in pts]
    for x, y, r in stars_: d.ellipse([(x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k], fill=STAR)
    for color, contours in layers:
        mask = Image.new("1", (W, W), 0)
        for cmds in contours:
            m = Image.new("1", (W, W), 0); ImageDraw.Draw(m).polygon(sc(flatten(cmds)), fill=1)
            mask = (ImageChops.logical_xor if isinstance(contours, M.XorList) else ImageChops.logical_or)(mask, m)
        img.paste(Image.new("RGB", (W, W), color), (0, 0), mask.convert("L"))
    off = int(W * 18 / 108); crop = img.crop((off, off, W - off, W - off)).resize((size, size), Image.LANCZOS)
    m = Image.new("L", (size * 4, size * 4), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=size * 4 * 0.2, fill=255)
    crop = crop.convert("RGBA"); crop.putalpha(m.resize((size, size), Image.LANCZOS))
    return crop

if __name__ == "__main__":
    cell, gap = 300, 30
    sheet = Image.new("RGB", (4 * cell + 5 * gap, 4 * (cell + 40) + gap), (236, 236, 240))
    dr = ImageDraw.Draw(sheet)
    try: font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 26)
    except Exception: font = None
    for i, des in enumerate(D):
        im = render(des, cell)
        x = gap + (i % 4) * (cell + gap); y = gap + (i // 4) * (cell + 40)
        sheet.paste(im, (x, y), im)
        dr.text((x + 4, y + cell + 6), f"{i + 1}  {des[0]}", fill=(40, 40, 60), font=font)
    sheet.save(sys.argv[1]); print("saved", len(D))
