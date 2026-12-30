# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
"""16 more icon directions, more varied in style and palette. Usage: python3 options2.py <out.png>"""
import math, os, sys
os.environ["ICON_DESIGN"] = "mi"
from PIL import Image, ImageDraw, ImageFont
import make_icon as M
import options as O
from make_icon import circle_pts, poly_cmds, rect

def C(h): return ((h >> 16) & 255, (h >> 8) & 255, h & 255)
def disc(x, y, r, n=96): return poly_cmds(circle_pts(x, y, r, n=n))
def lerpc(a, b, t): return tuple(int(x + (y - x) * t) for x, y in zip(a, b))
def rrect(x0, y0, x1, y1, r, n=10):
    pts = []
    for (cx, cy, a0) in ((x1 - r, y0 + r, -90), (x1 - r, y1 - r, 0), (x0 + r, y1 - r, 90), (x0 + r, y0 + r, 180)):
        for k in range(n + 1):
            a = math.radians(a0 + 90 * k / n); pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return poly_cmds(pts)
def rot(cmds, deg, cx=54, cy=54):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    def f(x, y): return (cx + (x - cx) * c - (y - cy) * s, cy + (x - cx) * s + (y - cy) * c)
    out = []
    for cmd in cmds:
        vals = cmd[1:]; pts = [f(vals[i], vals[i + 1]) for i in range(0, len(vals), 2)]
        out.append((cmd[0],) + tuple(v for p in pts for v in p))
    return out
def glyph(ch, h, x, y, deg=0):
    g = M.glyph_contours(ch, h, x, y)
    return M.XorList([rot(c, deg) if deg else c for c in g])
def poly(*pts): return [('M',) + pts[0]] + [('L',) + p for p in pts[1:]]
def stroke(points, w0, w1):
    """Thick brush line through points, tapering from w0 to w1."""
    n = len(points); L, R = [], []
    for i, (x, y) in enumerate(points):
        ax, ay = points[max(i - 1, 0)]; bx, by = points[min(i + 1, n - 1)]
        dx, dy = bx - ax, by - ay; d = math.hypot(dx, dy) or 1
        w = (w0 + (w1 - w0) * i / (n - 1)) / 2
        L.append((x - dy / d * w, y + dx / d * w)); R.append((x + dy / d * w, y - dx / d * w))
    return poly_cmds(L + R[::-1])
def flat(c): return (c, c)

D = []
# 1 hanko seal on paper
paper = C(0xF1E8D4); red = C(0xC5392F)
D.append(("hanko seal", flat(paper), [], [(red, [rot(rrect(28, 28, 80, 80, 9), -5)]), (paper, glyph("満", 40, 54, 54, -5))]))
# 2 seigaiha waves + moon
blue1, blue2, white = C(0x1E4F8F), C(0x3A7BC8), C(0xE8EEF5)
sg = []
for row in range(9):
    for col in range(-1, 6):
        cx = col * 24 + (12 if row % 2 else 0); cy = 40 + row * 8
        for r, c in ((12, blue2), (9.5, white), (7, blue2), (4.5, white), (2, blue2)):
            sg.append((c, [disc(cx, cy, r, 32)]))
D.append(("seigaiha moon", flat(blue1), [], sg + [(white, [disc(54, 40, 18)]), (C(0xF6E6B4), [disc(54, 40, 15)])]))
# 3 dawn paper-cut layers
sun = C(0xFFD27A)
far = [('M', 0, 62), ('C', 20, 50, 34, 46, 50, 56), ('C', 66, 44, 90, 48, 108, 60), ('L', 108, 108), ('L', 0, 108)]
mid = [('M', 0, 72), ('C', 24, 60, 44, 66, 60, 64), ('C', 80, 60, 94, 66, 108, 70), ('L', 108, 108), ('L', 0, 108)]
near = [('M', 0, 84), ('C', 30, 76, 60, 90, 108, 78), ('L', 108, 108), ('L', 0, 108)]
D.append(("dawn layers", (C(0x5A3E8F), C(0xF48A6B)), [], [(sun, [disc(54, 54, 19)]), (C(0x8A4F9E), [far]), (C(0x5C2F7E), [mid]), (C(0x341C55), [near])]))
# 4 sumi ensō + red seal
paper2 = C(0xF1ECE0)
ens = [(54 + 25 * math.cos(math.radians(-70 + 320 * k / 80)), 54 + 25 * math.sin(math.radians(-70 + 320 * k / 80))) for k in range(81)]
D.append(("sumi enso", flat(paper2), [], [(C(0x22222A), [stroke(ens, 10, 2)]), (red, [rrect(60, 62, 76, 78, 2)]), (paper2, glyph("み", 11, 68, 70))]))
# 5 origami crane
tl = C(0x1E8C8A)
crane = [(C(0xF4F1EA), [poly((54, 54), (22, 36), (46, 60))]), (C(0xD9D5CC), [poly((54, 54), (86, 32), (62, 62))]),
         (C(0xEDE9DF), [poly((38, 58), (74, 58), (58, 76))]), (C(0xF4F1EA), [poly((70, 58), (82, 42), (88, 46), (76, 63))]),
         (C(0xD9D5CC), [poly((40, 58), (24, 74), (46, 64))]), (red, [poly((82, 42), (88, 46), (85, 41))])]
D.append(("origami crane", (C(0x1E8C8A), C(0x0F5560)), [], crane))
# 6 koi yin-yang
orange, cream = C(0xF0773A), C(0xF6E6B4)
half = [(54 + 27 * math.cos(math.radians(-90 + 180 * k / 60)), 54 + 27 * math.sin(math.radians(-90 + 180 * k / 60))) for k in range(61)]
D.append(("koi pair", (C(0x14305A), C(0x0E2040)), [], [(orange, [disc(54, 54, 27)]), (cream, [poly_cmds(half)]), (cream, [disc(54, 40.5, 13.5)]),
    (orange, [disc(54, 67.5, 13.5)]), (orange, [disc(54, 40.5, 3.6)]), (cream, [disc(54, 67.5, 3.6)])]))
# 7 bamboo
bam = []
for x in (32, 54, 76):
    top = 6 + (x % 3) * 4
    bam.append((C(0x6BBF8A), [rect(x - 4, top, x + 4, 102)]))
    for ny in range(top + 18, 100, 22): bam.append((C(0x2F7A55), [rect(x - 5, ny, x + 5, ny + 2.2)]))
D.append(("bamboo", (C(0x16473A), C(0x2E7D5B)), [], [(C(0xBFE8CF), [disc(54, 44, 22)])] + bam))
# 8 chochin lantern
lan = [(red, [disc(54, 56, 22)]), (red, [poly((32, 56), (76, 56), (76, 57), (32, 57))])]
body = [(54 + 22 * math.cos(math.radians(a)), 56 + 26 * math.sin(math.radians(a))) for a in range(0, 360, 4)]
ribs = [(C(0x8E1F1A), [rect(32.5, 56 + o - 0.8, 75.5, 56 + o + 0.8)]) for o in (-18, -9, 9, 18)]
D.append(("lantern", (C(0x1B1F4A), C(0x0F1230)), [(24, 26, 1), (84, 28, 1), (86, 80, 0.9)], [(C(0x2A2A2A), [rect(44, 24, 64, 30), rect(44, 82, 64, 88)]), (red, [poly_cmds(body)])] + ribs + [(C(0xF6E6B4), glyph("み", 22, 54, 56))]))
# 9 Hinomaru 語
D.append(("hinomaru go", flat(C(0xF7F3EC)), [], [(C(0xC8303A), [disc(54, 54, 29)]), (C(0xF7F3EC), glyph("語", 32, 54, 54))]))
# 10 kana tiles
tiles = []
for i, (ch, col) in enumerate((("あ", C(0xE5566D)), ("い", C(0x4CB88A)), ("う", C(0x4F8DE8)), ("え", C(0xF0A93A)))):
    x0 = 25 + (i % 2) * 31; y0 = 25 + (i // 2) * 31
    tiles.append((col, [rrect(x0, y0, x0 + 27, y0 + 27, 6)])); tiles.append((C(0xFFFFFF), glyph(ch, 16, x0 + 13.5, y0 + 13.5)))
D.append(("kana tiles", (C(0x2A2D60), C(0x3B408A)), [], tiles))
# 11 level bars + moon
bars = []
cols = [C(0x5A8DE8), C(0x4FB7C8), C(0x6BCB8A), C(0xE8C95A), C(0xF08A5A)]
for i in range(5):
    h = 14 + 8 * i; x0 = 26 + i * 12.5
    bars.append((cols[i], [rrect(x0, 82 - h, x0 + 10, 82, 3)]))
D.append(("level bars", (C(0x1B2150), C(0x2D3A7A)), [(24, 24, 1), (84, 22, 1)], bars + [(C(0xF6E6B4), [disc(79, 30, 7)])]))
# 12 teal day layers + small torii
t1 = [('M', 0, 58), ('C', 20, 40, 36, 44, 52, 54), ('C', 70, 36, 92, 44, 108, 56), ('L', 108, 108), ('L', 0, 108)]
t2 = [('M', 0, 72), ('C', 28, 56, 54, 70, 74, 62), ('C', 90, 58, 100, 64, 108, 66), ('L', 108, 108), ('L', 0, 108)]
t3 = [('M', 0, 86), ('C', 34, 78, 70, 92, 108, 82), ('L', 108, 108), ('L', 0, 108)]
D.append(("day layers+torii", (C(0xD6F0E8), C(0xF8EBCB)), [], [(C(0xFFE7A8), [disc(78, 30, 11)]), (C(0x7FC3B5), [t1]), (C(0x3E9C98), [t2]), (C(0x1C6B73), [t3])] + [(red, O.torii(24, 0.42, 54, 14))]))
# 13 moon on water
refl = []
for i in range(6):
    w = 30 - i * 4.5; y = 62 + i * 5.2
    refl.append((lerpc(C(0xF6E6B4), C(0x1D5A73), i / 7), [rect(54 - w / 2, y, 54 + w / 2, y + 2.6)]))
D.append(("moon on water", (C(0x0E2A3F), C(0x1D5A73)), [(26, 24, 1), (82, 22, 0.9), (70, 34, 0.7)], [(C(0xF6E6B4), [disc(54, 40, 16)])] + refl))
# 14 book + rising moon
D.append(("book moon", (C(0x3B2A6B), C(0xC96B8A)), [(24, 26, 1), (86, 30, 0.9)], [(C(0xF6E6B4), [disc(54, 46, 17)]),
    (C(0xFFF6E0), [poly((54, 68), (24, 59), (22, 78), (54, 87))]), (C(0xE8DCC2), [poly((54, 68), (84, 59), (86, 78), (54, 87))]),
    (C(0xC9BFA6), [poly((53, 68), (55, 68), (55, 87), (53, 87))])]))
# 15 cherry branch + moon
branch = [(14 + 66 * t, 86 - 52 * t - 8 * math.sin(math.pi * t)) for t in [i / 30 for i in range(31)]]
bl = [(C(0xF3A8C0), O.sakura(x, y, r)) for x, y, r in ((30, 72, 8), (46, 62, 9), (62, 44, 8), (74, 34, 7), (40, 78, 6), (54, 52, 6))]
D.append(("cherry branch", (C(0x2B163A), C(0x4A2255)), [(24, 24, 1), (88, 78, 0.9)], [(C(0xF8E4EE), [disc(62, 46, 24)]), (C(0x5B3A2E), [stroke(branch, 3.6, 1.2)])] + bl))
# 16 vivid 学
D.append(("vivid gaku", (C(0x1FB5A8), C(0x2E6BE0)), [], [(C(0xFFFFFF), glyph("学", 46, 54, 56)), (C(0xF6E6B4), [disc(80, 26, 5.5)])]))

if __name__ == "__main__":
    cell, gap = 300, 30
    sheet = Image.new("RGB", (4 * cell + 5 * gap, 4 * (cell + 40) + gap), (236, 236, 240))
    dr = ImageDraw.Draw(sheet)
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 26)
    for i, des in enumerate(D):
        im = O.render(des, cell)
        x = gap + (i % 4) * (cell + gap); y = gap + (i // 4) * (cell + 40)
        sheet.paste(im, (x, y), im)
        dr.text((x + 4, y + cell + 6), f"{i + 17}  {des[0]}", fill=(40, 40, 60), font=font)
    sheet.save(sys.argv[1]); print("saved", len(D))
