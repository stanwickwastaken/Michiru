# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
"""16 variants of the koi icon. Usage: python3 options3.py <out.png>"""
import math, os, sys
os.environ["ICON_DESIGN"] = "koi"
from PIL import Image, ImageDraw, ImageFont
import make_icon as M
import options as O
import options2 as O2
from make_icon import circle_pts, poly_cmds

def C(h): return ((h >> 16) & 255, (h >> 8) & 255, h & 255)
ORANGE, CREAM, NAVY = C(0xF0773A), C(0xF6E6B4), C(0x14305A)
def disc(x, y, r, n=64): return poly_cmds(circle_pts(x, y, r, n=n))

def ripples(radii, color, w=0.9):
    out = []
    for r_ in radii:
        out.append((color, M.XorList([poly_cmds(circle_pts(54, 54, r_ + w / 2, n=120)), poly_cmds(circle_pts(54, 54, r_ - w / 2, n=120)[::-1])])))
    return out

def fish(a0, span, rfun, wmax, headr, body, spot, fin, eye, spots=((0.34, 2.6), (0.56, 2.0)), tail=1.0, finsz=1.0):
    def pos(t):
        a = math.radians(a0 - span * t); r = rfun(t)
        # direction of travel and outward normal (spiral drift ignored)
        return (54 + r * math.cos(a), 54 + r * math.sin(a)), (math.sin(a), -math.cos(a)), (math.cos(a), math.sin(a))
    L, R_ = [], []
    n = 56
    for i in range(n + 1):
        t = i / n; (x, y), _, (ox, oy) = pos(t)
        w = wmax * (1 - t) ** 0.7 + 1.0
        L.append((x + ox * w, y + oy * w)); R_.append((x - ox * w, y - oy * w))
    out = [(body, [poly_cmds(L + R_[::-1])])]
    (hx, hy), (htx, hty), (hox, hoy) = pos(0)
    out.append((body, [disc(hx, hy, headr, 48)]))
    (ex, ey), (tx, ty), (ox, oy) = pos(1.0)
    s = tail
    tl = [(ex, ey), (ex + tx * 3 * s + ox * 5.5 * s, ey + ty * 3 * s + oy * 5.5 * s), (ex + tx * 10 * s + ox * 5 * s, ey + ty * 10 * s + oy * 5 * s),
          (ex + tx * 6.5 * s, ey + ty * 6.5 * s), (ex + tx * 10 * s - ox * 5 * s, ey + ty * 10 * s - oy * 5 * s), (ex + tx * 3 * s - ox * 5.5 * s, ey + ty * 3 * s - oy * 5.5 * s)]
    out.append((fin, [poly_cmds(tl)]))
    for sgn, tt in ((1, 0.16), (-1, 0.22)):
        (px, py), (ptx, pty), (pox, poy) = pos(tt); k = finsz
        f = [(px + pox * sgn * 4 * k, py + poy * sgn * 4 * k), (px + pox * sgn * 9.5 * k - ptx, py + poy * sgn * 9.5 * k - pty),
             (px + pox * sgn * 8 * k - ptx * 6, py + poy * sgn * 8 * k - pty * 6), (px + pox * sgn * 4 * k - ptx * 4, py + poy * sgn * 4 * k - pty * 4)]
        out.append((fin, [poly_cmds(f)]))
    for tt, r_ in spots:
        (px, py), _, _ = pos(tt); out.append((spot, [disc(px, py, r_, 24)]))
    out.append((eye, [disc(hx + htx * 2.6 + hox * 3.0, hy + hty * 2.6 + hoy * 3.0, 1.1, 16), disc(hx + htx * 2.6 - hox * 3.0, hy + hty * 2.6 - hoy * 3.0, 1.1, 16)]))
    return out

def pair(Rc=21, span=134, wmax=6.3, headr=7.1, c1=(ORANGE, CREAM, C(0xF59A62)), c2=(CREAM, ORANGE, C(0xFFF3D2)), eye=NAVY, n=2, spots=((0.34, 2.6), (0.56, 2.0)), tail=1.0, finsz=1.0, a0=-15):
    out = []
    for i in range(n):
        c = (c1, c2, c1)[i % 3] if n != 2 else (c1, c2)[i]
        out += fish(a0 + i * 360 / n, span, lambda t: Rc, wmax, headr, c[0], c[1], c[2], eye, spots, tail, finsz)
    return out

D = []
def add(label, sky, bg, layers): D.append((label, sky, [], bg + layers))
water = (C(0x14305A), C(0x0E2040)); rip = C(0x24528C)
# 1 baseline
add("1 current", water, ripples((31, 39, 47), rip), pair())
# 2 kohaku red & white
RED, WHITE = C(0xE23B3B), C(0xF7F3EC)
add("2 kohaku red/white", (C(0x0F3B3F), C(0x0A2A30)), ripples((31, 39, 47), C(0x1F6B6E)), pair(c1=(WHITE, RED, C(0xFFFFFF)), c2=(RED, WHITE, C(0xFF8A80)), spots=((0.3, 4.0), (0.58, 3.0))))
# 3 moon behind
add("3 moon behind", water, [(C(0xF6E6B4), [disc(54, 54, 30, 96)]), (C(0x14305A), [disc(54, 54, 14, 64)])] if False else [(C(0xE9E2BC), [disc(54, 54, 31, 96)])], pair(c1=(ORANGE, CREAM, C(0xF59A62)), c2=(C(0x14305A), ORANGE, C(0x2A4F8C)), eye=CREAM))
# 4 slim & long
add("4 long & slim", water, ripples((33, 42), rip), pair(Rc=22, span=152, wmax=4.6, headr=5.6, tail=1.25, finsz=0.9))
# 5 fat & round
add("5 fat & round", water, ripples((31, 39, 47), rip), pair(Rc=19, span=112, wmax=8.5, headr=8.6, tail=0.9, finsz=1.1, spots=((0.3, 3.2), (0.52, 2.6))))
# 6 three koi
add("6 three koi", water, ripples((33, 41), rip), pair(n=3, Rc=22, span=96, wmax=5.0, headr=6.0, c1=(ORANGE, CREAM, C(0xF59A62)), c2=(CREAM, ORANGE, C(0xFFF3D2)), tail=0.9, a0=-20))
# 7 sakura petals
petals = [(C(0xF3A8C0), O.sakura(x, y, r)) for x, y, r in ((24, 28, 5), (86, 30, 4.5), (80, 84, 5.5), (22, 80, 4), (56, 14, 3.5))]
add("7 sakura on the pond", (C(0x0F3B3F), C(0x0A2A30)), ripples((31, 39), C(0x1F6B6E)), petals + pair())
# 8 lily pads
def pad(x, y, r, a):
    pts = [(x, y)] + [(x + r * math.cos(math.radians(a + 20 + 320 * k / 40)), y + r * math.sin(math.radians(a + 20 + 320 * k / 40))) for k in range(41)]
    return poly_cmds(pts)
pads = [(C(0x3E9C5A), [pad(24, 26, 9, 30)]), (C(0x2F8449), [pad(84, 30, 7, 200)]), (C(0x3E9C5A), [pad(82, 84, 9, 100)]), (C(0x2F8449), [pad(24, 82, 6.5, 300)])]
add("8 lily pads", (C(0x16405A), C(0x0F2D44)), ripples((31, 39), C(0x2A6A8E)), pads + pair())
# 9 daylight
add("9 daylight pond", (C(0xCFEAF2), C(0xA6D3E6)), ripples((31, 39, 47), C(0x8CC0D8)), pair(c1=(ORANGE, CREAM, C(0xF59A62)), c2=(C(0x2E3378), CREAM, C(0x5A60A8)), eye=CREAM))
# 10 gold on indigo
GOLD = C(0xE8C560)
add("10 gold on indigo", (C(0x1B2150), C(0x2D3A7A)), ripples((31, 39, 47), C(0x3E4A8E)), pair(c1=(GOLD, C(0xB8923A), C(0xF2DC96)), c2=(C(0xF2DC96), C(0xB8923A), GOLD), eye=C(0x1B2150), spots=((0.34, 2.4), (0.56, 1.8))))
# 11 mi in the middle
add("11 mi at the centre", water, ripples((33, 41, 49), rip), pair() + [(CREAM, O2.glyph("み", 17, 54, 54))])
# 12 moon in the middle
add("12 moon at the centre", water, ripples((33, 41, 49), rip), [(C(0xF6E6B4), [disc(54, 54, 11.5, 64)])] + pair())
# 13 sunset
add("13 sunset pond", (C(0x3B2166), C(0xE8795A)), ripples((31, 39, 47), C(0xF2A27A)), pair(c1=(C(0xFFE9B0), C(0xF0773A), C(0xFFF6DA)), c2=(C(0x2A1747), C(0xF0773A), C(0x5A3A8A)), eye=C(0xFFE9B0)))
# 14 single spiral koi
add("14 one koi, spiral", water, ripples((33, 41, 49), rip), fish(-20, 290, lambda t: 25 - 11 * t, 7.0, 7.6, ORANGE, CREAM, C(0xF59A62), NAVY, spots=((0.2, 2.8), (0.42, 2.3), (0.66, 1.8)), tail=1.0))
# 15 koi in a cream badge
add("15 badge", (C(0xF3E9D2), C(0xF3E9D2)), [(C(0x14305A), [disc(54, 54, 34, 120)])] + ripples((29, 37), C(0x24528C)), pair())
# 16 ink on washi (showa)
add("16 ink on washi", (C(0xF1ECE0), C(0xEAE3D2)), ripples((31, 39, 47), C(0xD9D0BC)), pair(c1=(C(0x22222A), C(0xE23B3B), C(0x55555E)), c2=(C(0xE23B3B), C(0xF1ECE0), C(0xF08A80)), eye=C(0xF1ECE0)))

if __name__ == "__main__":
    cell, gap = 300, 30
    sheet = Image.new("RGB", (4 * cell + 5 * gap, 4 * (cell + 40) + gap), (236, 236, 240))
    dr = ImageDraw.Draw(sheet)
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 24)
    for i, des in enumerate(D):
        im = O.render(des, cell)
        x = gap + (i % 4) * (cell + gap); y = gap + (i // 4) * (cell + 40)
        sheet.paste(im, (x, y), im)
        dr.text((x + 4, y + cell + 6), des[0], fill=(40, 40, 60), font=font)
    sheet.save(sys.argv[1]); print("saved", len(D))
