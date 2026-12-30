# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
"""Michiru launcher icon: a moonlit path at night. One shape spec -> Android vectors,
legacy PNG/WebP icons and a preview. Usage: python3 -I make_icon.py <res_dir> <preview_dir>"""
import math, os, sys
from PIL import Image, ImageDraw

SKY_TOP, SKY_BOTTOM = (0x16, 0x1A, 0x40), (0x3A, 0x3F, 0x8A)
MOON = (0xF6, 0xE6, 0xB4)
STAR = (0xE9, 0xE6, 0xFF)
HILL_BACK, HILL_FRONT = (0x27, 0x2B, 0x66), (0x1C, 0x1F, 0x4C)
PATH = (0x44, 0x48, 0x88)  # dusky, moonlit; a step lighter than the ground

def cubic(p0, p1, p2, p3, n=24):
    return [tuple((1-t)**3*a + 3*(1-t)**2*t*b + 3*(1-t)*t*t*c + t**3*d for a, b, c, d in zip(p0, p1, p2, p3))
            for t in (i / n for i in range(1, n + 1))]

def flatten(cmds):
    """cmds: list of ('M',x,y) ('L',x,y) ('C',x1,y1,x2,y2,x,y). Returns polygon points."""
    pts, cur = [], None
    for c in cmds:
        if c[0] in 'ML':
            cur = (c[1], c[2]); pts.append(cur)
        elif c[0] == 'C':
            pts += cubic(cur, c[1:3], c[3:5], c[5:7]); cur = pts[-1]
    return pts

def path_data(cmds):
    out = []
    for c in cmds:
        out.append(c[0] + ",".join(f"{v:.2f}".rstrip('0').rstrip('.') for v in c[1:]))
    return " ".join(out) + " Z"

def circle_pts(cx, cy, r, a0=0, a1=2*math.pi, n=72):
    return [(cx + r*math.cos(a0 + (a1-a0)*i/n), cy + r*math.sin(a0 + (a1-a0)*i/n)) for i in range(n + 1)]

def crescent(cx, cy, r, ox, oy, r2):
    """Points of circle (cx,cy,r) not inside circle (ox,oy,r2), as one polygon (outer arc + inner arc)."""
    # intersection angles found numerically
    inside = lambda a: math.hypot(cx + r*math.cos(a) - ox, cy + r*math.sin(a) - oy) < r2
    N = 720
    angs = [2*math.pi*i/N for i in range(N)]
    flags = [inside(a) for a in angs]
    start = next(i for i in range(N) if flags[i-1] and not flags[i])
    outer = []
    i = start
    while not flags[i % N]:
        outer.append(angs[i % N]); i += 1
    p_end = (cx + r*math.cos(outer[-1]), cy + r*math.sin(outer[-1]))
    p_start = (cx + r*math.cos(outer[0]), cy + r*math.sin(outer[0]))
    b_end = math.atan2(p_end[1]-oy, p_end[0]-ox); b_start = math.atan2(p_start[1]-oy, p_start[0]-ox)
    pts = [(cx + r*math.cos(a), cy + r*math.sin(a)) for a in outer[::6]] + [p_end]
    # inner arc of the cutting circle, going back from end to start the short way through the moon
    d = (b_start - b_end) % (2*math.pi)
    if d > math.pi: d -= 2*math.pi
    pts += [(ox + r2*math.cos(b_end + d*k/40), oy + r2*math.sin(b_end + d*k/40)) for k in range(41)]
    return pts

def poly_cmds(pts):
    return [('M',) + pts[0]] + [('L',) + p for p in pts[1:]]

# ---- the design, in the 108x108 adaptive-icon grid (safe zone: circle r=33 around 54,54) ----
STARS = [(33, 30, 1.1), (45, 22, 0.8), (76, 27, 1.0), (84, 44, 0.7), (26, 46, 0.7), (63, 21, 0.6)]
# Lowered so it fills the gap between the beams, and cut off behind the lower tie beam (y 58-61.5)
# so no sliver of it shows underneath the gate.
MOON_SHAPE = [(x, min(y, 59.5)) for x, y in circle_pts(54, 51, 17)]
TORII_COLOR = (0xD8, 0x56, 0x4C)
def rect(x0, y0, x1, y1): return [('M', x0, y0), ('L', x1, y0), ('L', x1, y1), ('L', x0, y1)]
TORII_DY = 4
_T = [
    [('M', 26, 34), ('C', 40, 40.5, 68, 40.5, 82, 34), ('L', 80, 39.5), ('C', 67, 45, 41, 45, 28, 39.5)],
    rect(32, 43.5, 76, 47),
    rect(36.5, 47, 41.5, 73), rect(66.5, 47, 71.5, 73),
    rect(34.5, 54, 73.5, 57.5), rect(52, 47, 56, 54)]
TORII = [[(c[0],) + tuple(v + (TORII_DY if i % 2 == 1 and c[0] != 'M' or (c[0] == 'M' and i % 2 == 1) else 0) for i, v in enumerate(c[1:])) for c in t] for t in _T]
HILL_B = [('M', 0, 62), ('C', 10, 54, 22, 46, 34, 49), ('C', 44, 52, 48, 56, 56, 52), ('C', 68, 44, 84, 42, 94, 48), ('C', 100, 52, 104, 55, 108, 57), ('L', 108, 108), ('L', 0, 108)]
HILL_F = [('M', 0, 66), ('C', 30, 61, 72, 62, 108, 65), ('L', 108, 108), ('L', 0, 108)]
# A path curving into the distance: wide at the bottom, a thin line at the horizon.
# A road crossing the near hill from left to right: wider on the left (closer), narrowing
# toward the right as it winds away.
PATH_SHAPE = [('M', 0, 71), ('C', 22, 67, 42, 77, 66, 72.5), ('C', 82, 69.8, 96, 67.4, 108, 67),
              ('L', 108, 69.8), ('C', 96, 70.4, 83, 73.4, 67, 77.2), ('C', 42, 83, 21, 76.5, 0, 81)]

def vector(paths, gradient=False):
    body = []
    if gradient:
        body.append(f'''    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="0" android:endX="54" android:endY="60"
                android:startColor="#FF{''.join(f'{c:02X}' for c in SKY_TOP)}" android:endColor="#FF{''.join(f'{c:02X}' for c in SKY_BOTTOM)}"/>
        </aapt:attr>
    </path>''')
    for color, data in paths:
        body.append(f'    <path android:fillColor="#FF{"".join(f"{c:02X}" for c in color)}" android:pathData="{data}"/>')
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/icon/make_icon.py -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    xmlns:aapt="http://schemas.android.com/aapt"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n' + "\n".join(body) + "\n</vector>\n")

def star_cmds(x, y, r):
    return poly_cmds(circle_pts(x, y, r, n=16))

# ---- design "wax": Michiru = 満ちる ("to fill, to wax"). A moon that is filling up, ringed by a
# brushed ensō: the path from first kana to N1, one phase at a time. ----
def _wax_layers():
    cx, cy, R = 54, 54, 21
    disc = poly_cmds(circle_pts(cx, cy, R, n=96))
    lit = []
    for i in range(0, 61):          # right half, top to bottom
        a = math.radians(-90 + 180 * i / 60)
        lit.append((cx + R * math.cos(a), cy + R * math.sin(a)))
    for i in range(1, 60):          # left bulge (gibbous), bottom back to top
        a = math.radians(90 + 180 * i / 60)
        lit.append((cx + 9.5 * math.cos(a), cy + R * math.sin(a)))
    ring = []
    r, start, sweep = 31.0, math.radians(-60), math.radians(305)
    n = 90
    outer, inner = [], []
    for i in range(n + 1):
        t = i / n
        a = start + sweep * t
        w = 3.6 * (1 - t) ** 0.8 + 0.7   # thick where the brush lands, thin where it lifts
        outer.append((cx + (r + w / 2) * math.cos(a), cy + (r + w / 2) * math.sin(a)))
        inner.append((cx + (r - w / 2) * math.cos(a), cy + (r - w / 2) * math.sin(a)))
    ring = outer + inner[::-1]
    return [((0x2E, 0x33, 0x78), disc), (MOON, poly_cmds(lit)), (STAR, poly_cmds(ring))]

def _phase_layers():
    """Five moons climbing a gentle path, from a thin crescent to a full moon: N5 -> N1, 満ちる."""
    layers = []
    n = 5
    radii = [5.2, 6.4, 7.8, 9.2, 11.2]
    phases = [-0.75, -0.25, 0.25, 0.7, 1.0]       # terminator: <0 crescent, 0 half, >0 gibbous, 1 full
    for i in range(n):
        t = i / (n - 1)
        cx = 30 + 44 * t
        cy = 66 - 24 * t - 6 * math.sin(math.pi * t)   # a slight swell, like a path over a rise
        R, p = radii[i], phases[i]
        layers.append(((0x2E, 0x33, 0x78), poly_cmds(circle_pts(cx, cy, R, n=64))))
        lit = []
        for k in range(0, 41):
            a = math.radians(-90 + 180 * k / 40)
            lit.append((cx + R * math.cos(a), cy + R * math.sin(a)))
        for k in range(1, 40):
            a = math.radians(90 + 180 * k / 40)
            lit.append((cx + p * R * math.cos(a), cy + R * math.sin(a)))
        layers.append((MOON, poly_cmds(lit)))
    return layers

PHASES = _phase_layers()
PHASE_STARS = [(26, 30, 1.0), (50, 24, 0.8), (84, 66, 0.9), (66, 78, 0.7), (40, 82, 0.8), (78, 28, 0.7)]

class XorList(list):
    """Contours of one glyph: filled with even-odd so counters stay open."""

def glyph_contours(ch, target_h, cx, cy, font_path="/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"):
    """Outline of one character as a list of contours of ('M'/'L'/'C') commands in icon units."""
    from fontTools.ttLib import TTCollection
    from fontTools.pens.recordingPen import DecomposingRecordingPen
    coll = TTCollection(font_path)
    font = next(f for f in coll.fonts if "JP" in f["name"].getDebugName(1))
    gs = font.getGlyphSet()
    name = font.getBestCmap()[ord(ch)]
    pen = DecomposingRecordingPen(gs); gs[name].draw(pen)
    # bounds for scaling/centering
    pts = [p for op, args in pen.value for p in args]
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    k = target_h / (max(ys) - min(ys))
    ox = cx - k * (max(xs) + min(xs)) / 2; oy = cy + k * (max(ys) + min(ys)) / 2
    f = lambda p: (ox + k * p[0], oy - k * p[1])
    contours, cur = [], []
    for op, args in pen.value:
        if op == "moveTo": cur = [('M',) + f(args[0])]
        elif op == "lineTo": cur.append(('L',) + f(args[0]))
        elif op == "curveTo": cur.append(('C',) + f(args[0]) + f(args[1]) + f(args[2]))
        elif op == "qCurveTo":
            # TrueType quadratic: convert each segment to a cubic
            last = cur[-1][-2:]
            ctrl = list(args)
            if ctrl[-1] is None: ctrl = ctrl[:-1]
            pts2 = [f(q) for q in ctrl]
            on = [last]
            for i, q in enumerate(pts2[:-1]):
                nxt = pts2[i + 1] if i + 1 < len(pts2) - 1 else pts2[-1]
                end = ((q[0] + pts2[i + 1][0]) / 2, (q[1] + pts2[i + 1][1]) / 2) if i + 1 < len(pts2) - 1 else pts2[-1]
                p0 = on[-1]
                cur.append(('C', p0[0] + 2 * (q[0] - p0[0]) / 3, p0[1] + 2 * (q[1] - p0[1]) / 3,
                            end[0] + 2 * (q[0] - end[0]) / 3, end[1] + 2 * (q[1] - end[1]) / 3, end[0], end[1]))
                on.append(end)
        elif op in ("closePath", "endPath"):
            if cur: contours.append(cur); cur = []
    return XorList(contours)

def _mi_layers():
    """A full moon (満ちる: to fill, to wax) carrying み, the first sound of Michiru."""
    shade = poly_cmds(circle_pts(54, 54, 29, n=120))      # the moon's dark rim
    lit = poly_cmds(circle_pts(56, 54, 27, n=120))        # almost full: a sliver is still to fill
    return [((0xBF, 0xB3, 0x8E), [shade]), (MOON, [lit]), ((0x2E, 0x33, 0x78), glyph_contours("み", 30, 55, 54))]

MI = _mi_layers()
MI_STARS = [(22, 28, 1.1), (88, 26, 0.9), (84, 84, 1.0), (24, 80, 0.8), (60, 14, 0.7)]

WAX = _wax_layers()
WAX_STARS = [(24, 26, 1.0), (86, 30, 0.9), (30, 84, 0.8), (82, 80, 1.0), (54, 15, 0.7)]

def _bamboo():
    """Three bamboo stalks (growth, one node at a time) in front of a pale moon, on deep green."""
    stalk, node, leaf = (0x6B, 0xBF, 0x8A), (0x2F, 0x7A, 0x55), (0x9A, 0xDB, 0xAE)
    layers = []
    def leaf_shape(x, y, ang, L=14, W=3.2):
        a = math.radians(ang); ca, sa = math.cos(a), math.sin(a)
        pts = []
        for k in range(0, 21):
            t = k / 20; w = W * math.sin(math.pi * t) ** 0.9
            pts.append((x + ca * L * t - sa * w, y + sa * L * t + ca * w))
        for k in range(20, -1, -1):
            t = k / 20; w = W * math.sin(math.pi * t) ** 0.9
            pts.append((x + ca * L * t + sa * w, y + sa * L * t - ca * w))
        return poly_cmds(pts)
    for x in (33, 54, 75):
        top = 4 + (x % 5) * 2
        layers.append((stalk, [rect(x - 4.2, top, x + 4.2, 104)]))
        layers.append(((0x86, 0xD2, 0xA1), [rect(x - 1.6, top, x - 0.2, 104)]))   # soft highlight
        for ny in range(top + 20, 102, 24):
            layers.append((node, [rect(x - 5.2, ny, x + 5.2, ny + 2.4)]))
    # a few leaves off the middle and right stalks
    for (x, y, ang) in ((58.5, 38, -35), (58.5, 62, -20), (79.5, 50, -30), (79.5, 74, -18), (49.5, 52, 215), (28.5, 66, 200)):
        layers.append((leaf, [leaf_shape(x, y, ang)]))
    return layers

BAMBOO = _bamboo()

def _koi():
    """Two koi chasing each other in a circle, on dark water with faint ripples."""
    Rc, span = 21.0, 134.0
    layers = []
    def pos(a0, t):
        a = math.radians(a0 - span * t)
        return (54 + Rc * math.cos(a), 54 + Rc * math.sin(a)), (math.sin(a), -math.cos(a)), (math.cos(a), math.sin(a))  # point, travel dir, outward dir
    def fish(a0, body, spot, fin):
        pts_l, pts_r = [], []
        n = 48
        for i in range(n + 1):
            t = i / n
            (x, y), (tx, ty), (ox, oy) = pos(a0, t)
            w = 6.3 * (1 - t) ** 0.7 + 1.0
            pts_l.append((x + ox * w, y + oy * w)); pts_r.append((x - ox * w, y - oy * w))
        out = [(body, [poly_cmds(pts_l + pts_r[::-1])])]
        (hx, hy), _, _ = pos(a0, 0)
        out.append((body, [poly_cmds(circle_pts(hx, hy, 7.1, n=48))]))
        # tail: a forked fan continuing along the swimming arc
        (ex, ey), (tx, ty), (ox, oy) = pos(a0, 1.0)
        tail = [(ex, ey), (ex + tx * 3 + ox * 5.5, ey + ty * 3 + oy * 5.5), (ex + tx * 10 + ox * 5, ey + ty * 10 + oy * 5),
                (ex + tx * 6.5, ey + ty * 6.5), (ex + tx * 10 - ox * 5, ey + ty * 10 - oy * 5), (ex + tx * 3 - ox * 5.5, ey + ty * 3 - oy * 5.5)]
        out.append((fin, [poly_cmds(tail)]))
        # pectoral fins
        for sgn, tt in ((1, 0.16), (-1, 0.22)):
            (px, py), (ptx, pty), (pox, poy) = pos(a0, tt)
            f = [(px + pox * sgn * 4, py + poy * sgn * 4), (px + pox * sgn * 9.5 - ptx * 1, py + poy * sgn * 9.5 - pty * 1),
                 (px + pox * sgn * 8 - ptx * 6, py + poy * sgn * 8 - pty * 6), (px + pox * sgn * 4 - ptx * 4, py + poy * sgn * 4 - pty * 4)]
            out.append((fin, [poly_cmds(f)]))
        for tt, r_ in ((0.34, 2.6), (0.56, 2.0)):
            (px, py), _, _ = pos(a0, tt); out.append((spot, [poly_cmds(circle_pts(px, py, r_, n=24))]))
        (ex2, ey2), (tx2, ty2), (ox2, oy2) = pos(a0, 0.0)
        out.append((tuple(int(os.environ.get("ICON_EYE", "14305A")[i:i + 2], 16) for i in (0, 2, 4)), [poly_cmds(circle_pts(hx + tx2 * 2.6 + ox2 * 3.0, hy + ty2 * 2.6 + oy2 * 3.0, 1.1, n=16)),
                                         poly_cmds(circle_pts(hx + tx2 * 2.6 - ox2 * 3.0, hy + ty2 * 2.6 - oy2 * 3.0, 1.1, n=16))]))
        return out
    def hexc(name, default):
        v = os.environ.get(name)
        return tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) if v else default
    orange, cream = hexc("ICON_A", (0xF0, 0x77, 0x3A)), hexc("ICON_B", (0xF6, 0xE6, 0xB4))
    global KOI_COLORS
    KOI_COLORS = (orange, cream)
    layers += fish(-15, orange, cream, hexc("ICON_A_FIN", (0xF5, 0x9A, 0x62)))
    layers += fish(165, cream, orange, hexc("ICON_B_FIN", (0xFF, 0xF3, 0xD2)))
    # Each koi's head passes over the other's tail: draw both tails first, then the bodies, heads and fins.
    fa, fb = layers[0:8], layers[8:16]
    layers = [fa[2], fb[2]] + [l for i, l in enumerate(fa) if i != 2] + [l for i, l in enumerate(fb) if i != 2]
    mid = tuple((a + b) // 2 for a, b in zip(orange, cream))     # the average of the two koi
    mi_font = os.environ.get("ICON_FONT", "/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc")
    mi_h = float(os.environ.get("ICON_MI_H", "17"))
    if os.environ.get("ICON_HALO"):
        layers.append(((0x14, 0x30, 0x5A), XorList([poly_cmds(circle_pts(54, 54, float(os.environ["ICON_HALO"]), n=96))])))
    if os.environ.get("ICON_MI_COLOR"):
        mid = tuple(int(os.environ["ICON_MI_COLOR"][i:i + 2], 16) for i in (0, 2, 4))
    layers.append((mid, glyph_contours("み", mi_h, 54 + float(os.environ.get("ICON_MI_DX", "1.0")), 54 + float(os.environ.get("ICON_MI_DY", "-1.0")), mi_font)))   # み, the first sound of Michiru, in the pond's centre
    return layers

KOI = _koi()

_design = os.environ.get("ICON_DESIGN", "koi")
BG = None
if _design == "koi":
    def _hx(name, default):
        v = os.environ.get(name)
        return tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) if v else default
    SKY_TOP, SKY_BOTTOM = _hx("ICON_BG_TOP", (0x14, 0x30, 0x5A)), _hx("ICON_BG_BOTTOM", (0x0E, 0x20, 0x40))
    BG = [(SKY_TOP, poly_cmds(circle_pts(54, 54, 0.01, n=8)))]
    FG = list(KOI)
    MONO = [c for col, c in KOI if col in KOI_COLORS]
elif _design == "bamboo":
    SKY_TOP, SKY_BOTTOM = (0x16, 0x47, 0x3A), (0x2E, 0x7D, 0x5B)
    BG = [((0xBF, 0xE8, 0xCF), poly_cmds(circle_pts(54, 46, 23, n=120)))]
    FG = list(BAMBOO)
    MONO = [[c for col, contours in BAMBOO[:0] for c in contours]] or []
    MONO = [contours for col, contours in BAMBOO if col == (0x6B, 0xBF, 0x8A)]
elif _design == "mi":
    STARS = MI_STARS
    FG = list(MI)
    MONO = [MI[2][1]]
elif _design == "phases":
    STARS = PHASE_STARS
    FG = [(c, [cmds]) for c, cmds in PHASES]
    MONO = [[cmds] for c, cmds in PHASES if c == MOON]
elif _design == "wax":
    STARS = WAX_STARS
    FG = [(c, [cmds]) for c, cmds in WAX]
    MONO = [[WAX[1][1]], [WAX[2][1]]]
else:
    FG = [(c, [cmds]) for c, cmds in [(HILL_BACK, HILL_B), (MOON, poly_cmds(MOON_SHAPE)), (HILL_FRONT, HILL_F)] + [(TORII_COLOR, t) for t in TORII]]
    MONO = [[t] for t in TORII]

BG = BG or [(STAR, star_cmds(*s)) for s in STARS]
background = [(c, path_data(cmds)) for c, cmds in BG]
foreground = [(c, " ".join(path_data(x) for x in contours)) for c, contours in FG]
monochrome = [((255, 255, 255), " ".join(path_data(x) for x in contours)) for contours in MONO]

def render(size, mask=None):
    S = 8; W = size * S; k = W / 108
    img = Image.new("RGB", (W, W))
    d = ImageDraw.Draw(img)
    for y in range(W):
        t = min(1, y / (60 * k))
        d.line([(0, y), (W, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(SKY_TOP, SKY_BOTTOM)))
    sc = lambda pts: [(x * k, y * k) for x, y in pts]
    for color, cmds in BG: d.polygon(sc(flatten(cmds)), fill=color)
    from PIL import ImageChops
    for color, contours in FG:
        mask = Image.new("1", (W, W), 0)
        combine = ImageChops.logical_xor if isinstance(contours, XorList) else ImageChops.logical_or
        for cmds in contours:
            m = Image.new("1", (W, W), 0)
            ImageDraw.Draw(m).polygon(sc(flatten(cmds)), fill=1)
            mask = combine(mask, m)
        img.paste(Image.new("RGB", (W, W), color), (0, 0), mask.convert("L"))
    img = img.resize((size, size), Image.LANCZOS)
    if mask:
        m = Image.new("L", (size * S, size * S), 0)
        md = ImageDraw.Draw(m)
        if mask == "circle": md.ellipse([0, 0, size * S - 1, size * S - 1], fill=255)
        else: md.rounded_rectangle([0, 0, size * S - 1, size * S - 1], radius=size * S * 0.22, fill=255)
        img = img.convert("RGBA"); img.putalpha(m.resize((size, size), Image.LANCZOS))
    return img

def legacy(size, mask):
    # Legacy icons show the 72/108 centre of the adaptive design.
    full = render(int(size * 108 / 72) + 1)
    off = (full.size[0] - size) // 2
    crop = full.crop((off, off, off + size, off + size))
    S = 4
    m = Image.new("L", (size * S, size * S), 0); md = ImageDraw.Draw(m)
    if mask == "circle": md.ellipse([0, 0, size * S - 1, size * S - 1], fill=255)
    else: md.rounded_rectangle([0, 0, size * S - 1, size * S - 1], radius=size * S * 0.18, fill=255)
    crop = crop.convert("RGBA"); crop.putalpha(m.resize((size, size), Image.LANCZOS))
    return crop

if __name__ == "__main__":
    res, preview = sys.argv[1], sys.argv[2]
    open(os.path.join(res, "drawable", "ic_launcher_background.xml"), "w").write(vector(background, gradient=True))
    open(os.path.join(res, "drawable", "ic_launcher_foreground.xml"), "w").write(vector(foreground))
    open(os.path.join(res, "drawable", "ic_launcher_monochrome.xml"), "w").write(vector(monochrome))
    for dens, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        d = os.path.join(res, f"mipmap-{dens}")
        legacy(px, "square").save(os.path.join(d, "ic_launcher.webp"), lossless=True)
        legacy(px, "circle").save(os.path.join(d, "ic_launcher_round.webp"), lossless=True)
        fg = os.path.join(d, "ic_launcher_foreground.webp")
        if os.path.exists(fg): os.remove(fg)
    sheet = Image.new("RGBA", (3 * 300 + 40, 340), (240, 240, 240, 255))
    sheet.paste(r := legacy(260, "square"), (10, 40), r)
    sheet.paste(r := legacy(260, "circle"), (320, 40), r)
    small = legacy(96, "circle")
    sheet.paste(small, (660, 120), small)
    sheet.save(os.path.join(preview, "icon_preview.png"))
    print("ok")
