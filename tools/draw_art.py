import math, random, os, sys
import cairocffi as cairo
import numpy as np
from PIL import Image, ImageFilter

W, H = 1080, 2400
OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
os.makedirs(OUT, exist_ok=True)


def hexc(h, a=1.0):
    h = h.lstrip('#')
    return (int(h[0:2], 16) / 255, int(h[2:4], 16) / 255, int(h[4:6], 16) / 255, a)


def surface(w=W, h=H):
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    return s, cairo.Context(s)


def to_pil(s):
    w, h = s.get_width(), s.get_height()
    buf = np.frombuffer(s.get_data(), np.uint8).reshape(h, s.get_stride() // 4, 4)[:, :w]
    rgba = buf[:, :, [2, 1, 0, 3]].copy()
    return Image.fromarray(rgba, 'RGBA')


def from_pil(img):
    img = img.convert('RGBA')
    arr = np.array(img)
    bgra = arr[:, :, [2, 1, 0, 3]].copy()
    # premultiply
    a = bgra[:, :, 3:4].astype(np.uint16)
    bgra[:, :, :3] = (bgra[:, :, :3].astype(np.uint16) * a // 255).astype(np.uint8)
    h, w = arr.shape[:2]
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    stride = s.get_stride()
    data = np.zeros((h, stride // 4, 4), np.uint8)
    data[:, :w] = bgra
    s.get_data()[:] = data.tobytes()
    s.mark_dirty()
    return s


def vgrad(ctx, stops, x0=0, y0=0, x1=0, y1=H, w=W, h=H):
    g = cairo.LinearGradient(x0, y0, x1, y1)
    for o, c in stops:
        g.add_color_stop_rgba(o, *c)
    ctx.set_source(g)
    ctx.rectangle(0, 0, w, h)
    ctx.fill()


def glow_layer(draw_fn, radius=18, w=W, h=H, strength=1.0):
    """draw at quarter size, blur, return PIL image at full size"""
    q = 4
    s, c = surface(w // q, h // q)
    c.scale(1 / q, 1 / q)
    draw_fn(c)
    img = to_pil(s).filter(ImageFilter.GaussianBlur(radius / q))
    img = img.resize((w, h), Image.BILINEAR)
    if strength != 1.0:
        a = np.array(img).astype(np.float32)
        a[:, :, 3] = np.clip(a[:, :, 3] * strength, 0, 255)
        img = Image.fromarray(a.astype(np.uint8), 'RGBA')
    return img


def composite(base_surface, overlay_img):
    base = to_pil(base_surface)
    base.alpha_composite(overlay_img)
    return base


# ---------------------------------------------------------------- 1 VINTAGE
def vintage():
    random.seed(1)
    s, c = surface()
    # paper
    g = cairo.RadialGradient(W / 2, H * 0.45, 200, W / 2, H / 2, 1500)
    g.add_color_stop_rgba(0, *hexc('#F3E5C4'))
    g.add_color_stop_rgba(0.6, *hexc('#E2CB98'))
    g.add_color_stop_rgba(1, *hexc('#A67B45'))
    c.set_source(g); c.paint()
    # map contour lines
    c.set_line_width(2)
    for k in range(14):
        cx, cy = random.uniform(0, W), random.uniform(0, H)
        for r in range(40, 400, 34):
            c.set_source_rgba(*hexc('#8B5A2B', 0.10))
            c.new_path()
            for i in range(0, 361, 6):
                a = math.radians(i)
                rr = r * (1 + 0.18 * math.sin(3 * a + k) + 0.1 * math.cos(5 * a + k * 2))
                x, y = cx + rr * math.cos(a), cy + rr * math.sin(a) * 0.8
                c.line_to(x, y)
            c.close_path(); c.stroke()
    # grid lines (old map)
    c.set_source_rgba(*hexc('#7A4E24', 0.12))
    c.set_line_width(1.5)
    for x in range(0, W, 135):
        c.move_to(x, 0); c.line_to(x, H)
    for y in range(0, H, 135):
        c.move_to(0, y); c.line_to(W, y)
    c.stroke()
    # coffee stains
    for _ in range(5):
        x, y, r = random.uniform(100, W - 100), random.uniform(200, H - 200), random.uniform(70, 160)
        c.set_source_rgba(*hexc('#7B4A1E', 0.10))
        c.set_line_width(random.uniform(5, 12))
        c.arc(x, y, r, 0, 2 * math.pi); c.stroke()
        c.set_source_rgba(*hexc('#7B4A1E', 0.04))
        c.arc(x, y, r, 0, 2 * math.pi); c.fill()
    # compass rose
    def compass(cx, cy, R):
        c.save(); c.translate(cx, cy)
        c.set_line_width(4); c.set_source_rgba(*hexc('#5C3A17', 0.75))
        for rr in (R, R * 0.93, R * 0.55):
            c.arc(0, 0, rr, 0, 2 * math.pi); c.stroke()
        for i in range(72):
            a = math.radians(i * 5)
            l = 22 if i % 2 == 0 else 10
            c.move_to(R * 0.93 * math.cos(a), R * 0.93 * math.sin(a))
            c.line_to((R * 0.93 - l) * math.cos(a), (R * 0.93 - l) * math.sin(a))
        c.set_line_width(2.5); c.stroke()
        for i, (ln, wd) in enumerate([(R * 0.9, R * 0.13)] * 4 + [(R * 0.62, R * 0.09)] * 4):
            a = math.radians(i * 90 if i < 4 else 45 + (i - 4) * 90)
            for side in (1, -1):
                c.new_path()
                c.move_to(0, 0)
                c.line_to(ln * math.cos(a), ln * math.sin(a))
                c.line_to(wd * math.cos(a + side * math.pi / 2), wd * math.sin(a + side * math.pi / 2))
                c.close_path()
                c.set_source_rgba(*hexc('#5C3A17' if side == 1 else '#C9A46A', 0.9))
                c.fill_preserve()
                c.set_source_rgba(*hexc('#4A2C10', 0.9)); c.set_line_width(2); c.stroke()
        c.arc(0, 0, R * 0.06, 0, 2 * math.pi); c.set_source_rgba(*hexc('#8A2B1A')); c.fill()
        c.restore()
    compass(W / 2, H * 0.66, 330)
    # sailing ship silhouette-ish & dotted route
    c.set_source_rgba(*hexc('#8A2B1A', 0.6)); c.set_line_width(5); c.set_dash([14, 14])
    c.move_to(140, 1180); c.curve_to(400, 1000, 700, 1320, 940, 1120); c.stroke(); c.set_dash([])
    c.arc(940, 1120, 14, 0, 2 * math.pi); c.fill()
    c.move_to(925, 1105); c.line_to(955, 1135); c.move_to(955, 1105); c.line_to(925, 1135)
    c.set_line_width(5); c.stroke()
    # ornate frame
    for inset, lw, a in ((40, 6, 0.8), (58, 2, 0.7)):
        c.set_source_rgba(*hexc('#5C3A17', a)); c.set_line_width(lw)
        c.rectangle(inset, inset, W - 2 * inset, H - 2 * inset); c.stroke()
    for (x, y) in ((49, 49), (W - 49, 49), (49, H - 49), (W - 49, H - 49)):
        c.save(); c.translate(x, y)
        c.set_source_rgba(*hexc('#5C3A17', 0.85))
        for i in range(4):
            c.rotate(math.pi / 2)
            c.move_to(0, 0); c.curve_to(30, -10, 40, 20, 20, 30); c.set_line_width(3); c.stroke()
        c.arc(0, 0, 10, 0, 2 * math.pi); c.fill()
        c.restore()
    img = to_pil(s)
    # grain
    arr = np.array(img).astype(np.int16)
    rng = np.random.default_rng(3)
    n = rng.normal(0, 9, (H, W, 1)).astype(np.int16)
    arr[:, :, :3] = np.clip(arr[:, :, :3] + n, 0, 255)
    return Image.fromarray(arr.astype(np.uint8), 'RGBA')


# ---------------------------------------------------------------- 2 FUTURE
def future():
    random.seed(2)
    s, c = surface()
    vgrad(c, [(0, hexc('#05010F')), (0.45, hexc('#1E0838')), (0.62, hexc('#4A0F5C')), (1, hexc('#0A0218'))])
    horizon = H * 0.6
    # stars
    for _ in range(260):
        x, y = random.uniform(0, W), random.uniform(0, horizon - 50)
        c.set_source_rgba(1, 1, 1, random.uniform(0.2, 0.9))
        c.arc(x, y, random.uniform(0.8, 2.6), 0, 2 * math.pi); c.fill()
    # sun
    sx, sy, sr = W / 2, horizon - 210, 300
    g = cairo.LinearGradient(0, sy - sr, 0, sy + sr)
    g.add_color_stop_rgba(0, *hexc('#FFE14D')); g.add_color_stop_rgba(0.5, *hexc('#FF6A3D')); g.add_color_stop_rgba(1, *hexc('#FF1F8E'))
    c.save()
    c.arc(sx, sy, sr, 0, 2 * math.pi); c.clip()
    c.set_source(g); c.paint()
    c.set_operator(cairo.OPERATOR_CLEAR)
    for i in range(9):
        y = sy + 20 + i * 32
        c.rectangle(0, y, W, 4 + i * 2.2); c.fill()
    c.restore()
    # wireframe mountains
    pts = [(0, horizon)]
    x = 0
    while x < W:
        x += random.uniform(60, 140)
        pts.append((x, horizon - random.uniform(40, 260) * (0.4 if abs(x - W / 2) < 260 else 1)))
    pts.append((W, horizon))
    c.new_path()
    for p in pts: c.line_to(*p)
    c.close_path()
    c.set_source_rgba(*hexc('#12042A')); c.fill_preserve()
    c.set_source_rgba(*hexc('#B14DFF', 0.9)); c.set_line_width(3); c.stroke()
    # floor
    c.rectangle(0, horizon, W, H - horizon)
    g = cairo.LinearGradient(0, horizon, 0, H)
    g.add_color_stop_rgba(0, *hexc('#2A0645')); g.add_color_stop_rgba(1, *hexc('#05010F'))
    c.set_source(g); c.fill()

    def grid(cc, lw=3):
        cc.set_line_width(lw)
        cc.set_source_rgba(*hexc('#21F3FF'))
        vx = W / 2
        for i in range(-24, 25):
            cc.move_to(vx + i * 12, horizon)
            cc.line_to(vx + i * 260, H)
        cc.stroke()
        t = 0
        y = horizon
        k = 6
        while y < H:
            cc.move_to(0, y); cc.line_to(W, y)
            k *= 1.28
            y += k
        cc.stroke()
        # horizon line
        cc.set_source_rgba(*hexc('#FF2FD5')); cc.set_line_width(lw + 2)
        cc.move_to(0, horizon); cc.line_to(W, horizon); cc.stroke()

    grid(c)
    # HUD rings
    c.set_source_rgba(*hexc('#21F3FF', 0.5)); c.set_line_width(3)
    for r, a0, a1 in ((120, 0.2, 2.4), (140, 3.0, 5.2), (160, 1.2, 1.9)):
        c.arc(W - 200, 330, r, a0, a1); c.stroke()
    c.set_source_rgba(*hexc('#FF2FD5', 0.5))
    c.arc(W - 200, 330, 6, 0, 7); c.fill()
    for i in range(6):
        c.rectangle(80, 260 + i * 28, 40 + (i * 53) % 140, 10); c.fill()
    glow = glow_layer(lambda cc: grid(cc, 9), radius=26, strength=1.4)
    sunglow = glow_layer(lambda cc: (cc.arc(sx, sy, sr + 40, 0, 7), cc.set_source_rgba(*hexc('#FF3D9A', 0.8)), cc.fill()), radius=90)
    img = to_pil(s)
    img = Image.alpha_composite(img, sunglow)
    img = Image.alpha_composite(img, glow)
    # redraw crisp grid on top
    s2, c2 = surface(); grid(c2)
    img = Image.alpha_composite(img, to_pil(s2))
    return img


# ---------------------------------------------------------------- 3 DUCK
def draw_duck(c, x, y, sz, flip=False, helmet=False, color='#FFD43B', angry=False):
    c.save(); c.translate(x, y)
    if flip: c.scale(-1, 1)
    c.scale(sz / 100, sz / 100)
    out = hexc('#3B2A12')
    c.set_line_width(5)
    # body
    c.new_path()
    c.move_to(-75, 10)
    c.curve_to(-80, 70, 60, 85, 80, 20)
    c.curve_to(90, -10, 60, -20, 40, -5)
    c.curve_to(20, 5, -40, -30, -75, 10)
    c.close_path()
    c.set_source_rgba(*hexc(color)); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
    # tail
    c.move_to(-75, 10); c.line_to(-100, -15); c.line_to(-68, -2); c.close_path()
    c.set_source_rgba(*hexc(color)); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
    # wing
    c.move_to(-30, 20); c.curve_to(-10, 50, 30, 45, 35, 25); c.curve_to(10, 30, -10, 25, -30, 20)
    c.set_source_rgba(*hexc('#F2B705')); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
    # head
    c.arc(45, -50, 40, 0, 2 * math.pi)
    c.set_source_rgba(*hexc(color)); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
    # beak
    c.move_to(78, -48); c.curve_to(110, -55, 125, -40, 110, -30); c.curve_to(100, -25, 85, -28, 78, -35); c.close_path()
    c.set_source_rgba(*hexc('#FF8A1F')); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
    # eye
    c.arc(58, -58, 11, 0, 2 * math.pi); c.set_source_rgba(1, 1, 1); c.fill_preserve(); c.set_source_rgba(*out); c.set_line_width(3); c.stroke()
    c.arc(61, -57, 6, 0, 2 * math.pi); c.set_source_rgba(*out); c.fill()
    c.arc(63, -60, 2, 0, 2 * math.pi); c.set_source_rgba(1, 1, 1); c.fill()
    if angry:
        c.set_line_width(6); c.set_source_rgba(*out)
        c.move_to(45, -78); c.line_to(72, -68); c.stroke()
    # cheek
    c.arc(50, -35, 8, 0, 2 * math.pi); c.set_source_rgba(*hexc('#FF7A7A', 0.5)); c.fill()
    if helmet:
        c.set_line_width(5)
        c.arc(42, -62, 44, math.pi * 1.05, math.pi * 1.95)
        c.close_path()
        c.set_source_rgba(*hexc('#5E7A3A')); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
        c.rectangle(-8, -66, 102, 10); c.set_source_rgba(*hexc('#4B632D')); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
        c.arc(42, -88, 7, 0, 7); c.set_source_rgba(*hexc('#FFD43B')); c.fill()
    else:
        # hair tuft
        c.set_line_width(5); c.set_source_rgba(*out)
        c.move_to(40, -88); c.curve_to(35, -110, 55, -110, 48, -95); c.stroke()
        c.move_to(46, -89); c.curve_to(55, -108, 70, -100, 58, -92); c.stroke()
    c.restore()


def cloud(c, x, y, s, a=1):
    c.set_source_rgba(1, 1, 1, a)
    for dx, dy, r in ((0, 0, 60), (60, -25, 70), (130, 0, 55), (65, 20, 60)):
        c.arc(x + dx * s, y + dy * s, r * s, 0, 2 * math.pi); c.fill()


def duck():
    random.seed(3)
    s, c = surface()
    vgrad(c, [(0, hexc('#4FC3F7')), (0.55, hexc('#B3E5FC')), (0.56, hexc('#4DB6E8')), (1, hexc('#1E88C7'))])
    # sun
    c.arc(880, 330, 120, 0, 7); c.set_source_rgba(*hexc('#FFF176')); c.fill()
    for i in range(12):
        a = i * math.pi / 6
        c.move_to(880 + 150 * math.cos(a), 330 + 150 * math.sin(a)); c.line_to(880 + 200 * math.cos(a), 330 + 200 * math.sin(a))
    c.set_line_width(14); c.set_line_cap(cairo.LINE_CAP_ROUND); c.set_source_rgba(*hexc('#FFF176')); c.stroke()
    for (x, y, sc) in ((80, 260, 1.0), (420, 520, 0.8), (90, 820, 0.7), (650, 900, 0.9)):
        cloud(c, x, y, sc, 0.95)
    # far bank with grass & reeds
    c.move_to(0, H * 0.55)
    for x in range(0, W + 60, 60):
        c.line_to(x, H * 0.55 - 30 - 25 * math.sin(x / 120))
    c.line_to(W, H * 0.56); c.line_to(0, H * 0.56); c.close_path()
    c.set_source_rgba(*hexc('#66BB6A')); c.fill()
    c.set_line_width(6)
    for _ in range(40):
        x = random.uniform(0, W)
        c.set_source_rgba(*hexc('#388E3C'))
        c.move_to(x, H * 0.555); c.curve_to(x + 5, H * 0.53, x - 5, H * 0.51, x + random.uniform(-15, 15), H * 0.49); c.stroke()
    # water ripples
    c.set_line_width(5)
    for _ in range(60):
        x, y = random.uniform(0, W), random.uniform(H * 0.58, H)
        w = random.uniform(40, 120)
        c.set_source_rgba(1, 1, 1, 0.35)
        c.move_to(x, y); c.curve_to(x + w * 0.3, y - 8, x + w * 0.7, y - 8, x + w, y); c.stroke()
    # lily pads
    for (x, y, r) in ((150, 1600, 70), (900, 1850, 80), (300, 2250, 90), (820, 1450, 50)):
        c.move_to(x, y); c.arc(x, y, r, 0.3, 2 * math.pi - 0.1); c.close_path()
        c.set_source_rgba(*hexc('#43A047')); c.fill()
        c.arc(x + r * 0.2, y - r * 0.2, r * 0.25, 0, 7); c.set_source_rgba(*hexc('#F48FB1')); c.fill()
    # ducks with ripple rings under
    def ripple(x, y, w):
        c.set_source_rgba(1, 1, 1, 0.45); c.set_line_width(5)
        c.save(); c.translate(x, y); c.scale(1, 0.25)
        c.arc(0, 0, w, 0, 7); c.restore(); c.stroke()
    ducks = [(540, 1650, 260, False, True, True), (240, 1960, 150, False, False, False), (400, 2080, 95, False, False, False),
             (530, 2160, 80, False, False, False), (640, 2220, 70, False, False, False), (850, 1320, 120, True, False, False)]
    for (x, y, sz, fl, hm, ang) in ducks:
        ripple(x, y + sz * 0.6, sz * 1.05)
        draw_duck(c, x, y, sz, fl, hm, angry=ang)
    # feathers floating
    for (x, y) in ((200, 1300), (950, 2100)):
        c.save(); c.translate(x, y); c.rotate(0.5)
        c.scale(1, 0.35); c.arc(0, 0, 30, 0, 7); c.restore()
        c.set_source_rgba(1, 1, 1, 0.9); c.fill()
    return to_pil(s)


# ---------------------------------------------------------------- 4 FLOWERS
def flower(c, x, y, r, petals, col, center, rot=0, petal_shape=0.55):
    c.save(); c.translate(x, y); c.rotate(rot)
    for i in range(petals):
        c.save(); c.rotate(i * 2 * math.pi / petals)
        c.move_to(0, 0)
        c.curve_to(r * petal_shape, -r * 0.35, r * 0.9, -r * 0.45, r, 0)
        c.curve_to(r * 0.9, r * 0.45, r * petal_shape, r * 0.35, 0, 0)
        g = cairo.LinearGradient(0, 0, r, 0)
        g.add_color_stop_rgba(0, *hexc(center, 1)); g.add_color_stop_rgba(0.35, *hexc(col)); g.add_color_stop_rgba(1, *hexc(col))
        c.set_source(g); c.fill()
        c.restore()
    c.arc(0, 0, r * 0.18, 0, 7); c.set_source_rgba(*hexc('#FFC93C')); c.fill()
    for i in range(8):
        a = i * math.pi / 4
        c.arc(r * 0.26 * math.cos(a), r * 0.26 * math.sin(a), r * 0.04, 0, 7)
    c.set_source_rgba(*hexc('#E08E0B')); c.fill()
    c.restore()


def leaf(c, x, y, l, rot, col='#7CB87A'):
    c.save(); c.translate(x, y); c.rotate(rot)
    c.move_to(0, 0); c.curve_to(l * 0.3, -l * 0.3, l * 0.7, -l * 0.3, l, 0); c.curve_to(l * 0.7, l * 0.3, l * 0.3, l * 0.3, 0, 0)
    c.set_source_rgba(*hexc(col)); c.fill()
    c.move_to(0, 0); c.line_to(l * 0.9, 0); c.set_source_rgba(1, 1, 1, 0.35); c.set_line_width(3); c.stroke()
    c.restore()


def flowers():
    random.seed(4)
    s, c = surface()
    vgrad(c, [(0, hexc('#FFE3EC')), (0.5, hexc('#FCEFF5')), (1, hexc('#F8D2E4'))])
    # bokeh
    for _ in range(40):
        c.arc(random.uniform(0, W), random.uniform(0, H), random.uniform(20, 90), 0, 7)
        c.set_source_rgba(1, 1, 1, random.uniform(0.15, 0.4)); c.fill()
    palette = [('#FF8FB1', '#FFF0F5'), ('#F06292', '#FFD6E4'), ('#BA68C8', '#F3E5F5'), ('#FFFFFF', '#FFF59D'), ('#FFB74D', '#FFF3E0')]

    def cluster(cx, cy, n, spread, rmin, rmax):
        items = []
        for _ in range(n):
            a = random.uniform(0, 2 * math.pi); d = random.uniform(0, spread)
            items.append((cx + d * math.cos(a), cy + d * math.sin(a) * 0.8, random.uniform(rmin, rmax)))
        for (x, y, r) in items:
            for k in range(2):
                leaf(c, x, y, r * 1.6, random.uniform(0, 2 * math.pi))
        items.sort(key=lambda t: t[2])
        for (x, y, r) in items:
            col, cen = random.choice(palette)
            flower(c, x, y, r, random.choice([5, 5, 6, 8]), col, cen, random.uniform(0, 1))
    cluster(120, 160, 14, 300, 50, 120)
    cluster(W - 60, 520, 6, 160, 40, 90)
    cluster(W - 150, H - 220, 16, 330, 55, 130)
    cluster(60, H - 700, 6, 150, 40, 80)
    # scattered petals
    for _ in range(40):
        x, y = random.uniform(0, W), random.uniform(0, H)
        c.save(); c.translate(x, y); c.rotate(random.uniform(0, 6.3))
        c.scale(1, 0.55); c.arc(0, 0, random.uniform(10, 20), 0, 7); c.restore()
        c.set_source_rgba(*hexc(random.choice(['#FF8FB1', '#F8BBD0', '#E1BEE7']), 0.8)); c.fill()
    return to_pil(s)


# ---------------------------------------------------------------- 5 MOUNTAIN
def ridge(c, base, amp, seed, col, rough=1.0, top_col=None):
    rng = random.Random(seed)
    phases = [rng.uniform(0, 6.3) for _ in range(5)]
    freqs = [1.3, 2.9, 6.1, 13.0, 27.0]
    amps = [1.0, 0.5, 0.22 * rough, 0.1 * rough, 0.05 * rough]
    c.new_path(); c.move_to(0, H)
    for x in range(0, W + 5, 5):
        t = x / W
        y = base - amp * sum(a * (0.5 + 0.5 * math.sin(f * t * 2 * math.pi + p)) for a, f, p in zip(amps, freqs, phases)) / 1.9
        c.line_to(x, y)
    c.line_to(W, H); c.close_path()
    if top_col:
        g = cairo.LinearGradient(0, base - amp, 0, base + 300)
        g.add_color_stop_rgba(0, *hexc(top_col)); g.add_color_stop_rgba(1, *hexc(col))
        c.set_source(g)
    else:
        c.set_source_rgba(*hexc(col))
    c.fill()


def mist(y, h, a):
    def f(cc):
        g = cairo.LinearGradient(0, y - h, 0, y + h)
        g.add_color_stop_rgba(0, 1, 0.92, 0.85, 0); g.add_color_stop_rgba(0.5, 1, 0.92, 0.85, a); g.add_color_stop_rgba(1, 1, 0.92, 0.85, 0)
        cc.set_source(g); cc.rectangle(0, y - h, W, 2 * h); cc.fill()
    return f


def pine(c, x, y, h, col):
    c.set_source_rgba(*hexc(col))
    c.rectangle(x - h * 0.03, y - h * 0.15, h * 0.06, h * 0.15); c.fill()
    for i in range(5):
        w = h * (0.32 - i * 0.05); yy = y - h * 0.12 - i * h * 0.17
        c.move_to(x - w, yy); c.line_to(x, yy - h * 0.3); c.line_to(x + w, yy); c.close_path(); c.fill()


def mountain():
    random.seed(5)
    s, c = surface()
    vgrad(c, [(0, hexc('#1B2A57')), (0.28, hexc('#5C5C9E')), (0.45, hexc('#E99A8B')), (0.56, hexc('#FFD39A')), (1, hexc('#FFE7C2'))])
    # stars at top
    for _ in range(80):
        c.arc(random.uniform(0, W), random.uniform(0, 500), random.uniform(0.8, 2.2), 0, 7)
        c.set_source_rgba(1, 1, 1, random.uniform(0.3, 0.8)); c.fill()
    # sun
    img = to_pil(s)
    img = Image.alpha_composite(img, glow_layer(lambda cc: (cc.arc(W * 0.62, 1240, 200, 0, 7), cc.set_source_rgba(1, 0.85, 0.55, 0.9), cc.fill()), 120))
    s = from_pil(img); c = cairo.Context(s)
    c.arc(W * 0.62, 1240, 110, 0, 7); c.set_source_rgba(*hexc('#FFF4D6')); c.fill()
    layers = [(1300, 520, 11, '#A97C9E', 1.4, '#F4D7D7'), (1480, 450, 12, '#7F5F8E', 1.2, None), (1680, 420, 13, '#5A4677', 1.0, None),
              (1900, 380, 14, '#3C2F5C', 0.9, None), (2140, 360, 15, '#231B3D', 0.8, None)]
    for i, (b, a, sd, col, r, top) in enumerate(layers):
        ridge(c, b, a, sd, col, r, top)
        if i < 4:
            img = to_pil(s); img = Image.alpha_composite(img, glow_layer(mist(b + 40, 90, 0.35 - i * 0.05), 40)); s = from_pil(img); c = cairo.Context(s)
    # snow caps on first ridge: subtle
    # birds
    c.set_source_rgba(*hexc('#2B2140', 0.8)); c.set_line_width(5); c.set_line_cap(cairo.LINE_CAP_ROUND)
    for (x, y, sz) in ((300, 900, 30), (360, 860, 22), (410, 930, 18), (250, 960, 16)):
        c.move_to(x - sz, y); c.curve_to(x - sz / 2, y - sz / 2, x, y - sz / 3, x, y); c.curve_to(x, y - sz / 3, x + sz / 2, y - sz / 2, x + sz, y); c.stroke()
    # foreground pines
    for x in list(range(-20, 260, 55)) + list(range(820, 1120, 60)):
        pine(c, x, H - random.uniform(0, 40), random.uniform(380, 560), '#120E22')
    c.rectangle(0, H - 50, W, 50); c.set_source_rgba(*hexc('#120E22')); c.fill()
    return to_pil(s)


# ---------------------------------------------------------------- 6 SEA
def palm(c, x, y, h, lean, col):
    c.set_source_rgba(*hexc(col))
    c.set_line_width(26); c.set_line_cap(cairo.LINE_CAP_ROUND)
    tx, ty = x + lean, y - h
    c.move_to(x, y); c.curve_to(x + lean * 0.1, y - h * 0.5, x + lean * 0.6, y - h * 0.8, tx, ty); c.stroke()
    for ang in (-2.8, -2.2, -1.6, -1.0, -0.4, 0.2, 0.7):
        l = 260
        ex, ey = tx + l * math.cos(ang), ty + l * math.sin(ang) + 120
        c.move_to(tx, ty)
        c.curve_to(tx + l * 0.4 * math.cos(ang), ty + l * 0.6 * math.sin(ang) - 40, ex - 20 * math.cos(ang), ey - 60, ex, ey)
        c.curve_to(ex - 30 * math.cos(ang), ey - 40, tx + l * 0.4 * math.cos(ang), ty + l * 0.6 * math.sin(ang) - 10, tx, ty)
        c.fill()
    for dx in (-18, 12):
        c.arc(tx + dx, ty + 18, 16, 0, 7); c.fill()


def sea():
    random.seed(6)
    s, c = surface()
    horizon = 1330
    vgrad(c, [(0, hexc('#2C1E5A')), (0.25, hexc('#7B3F8C')), (0.42, hexc('#F2766B')), (0.55, hexc('#FFC371'))], y1=horizon, h=horizon)
    g = cairo.LinearGradient(0, horizon, 0, H)
    g.add_color_stop_rgba(0, *hexc('#E8836E')); g.add_color_stop_rgba(0.35, *hexc('#6A3D8A')); g.add_color_stop_rgba(1, *hexc('#1E1B4B'))
    c.set_source(g); c.rectangle(0, horizon, W, H - horizon); c.fill()
    img = to_pil(s)
    img = Image.alpha_composite(img, glow_layer(lambda cc: (cc.arc(W / 2, horizon - 60, 260, 0, 7), cc.set_source_rgba(1, 0.75, 0.45, 0.9), cc.fill()), 130))
    s = from_pil(img); c = cairo.Context(s)
    c.save(); c.rectangle(0, 0, W, horizon); c.clip()
    c.arc(W / 2, horizon - 40, 150, 0, 7); c.set_source_rgba(*hexc('#FFE9B0')); c.fill(); c.restore()
    # clouds streaks
    for (y, x0, w) in ((620, 60, 520), (700, 520, 460), (900, 120, 380), (980, 600, 420)):
        c.set_source_rgba(*hexc('#FFB59A', 0.45))
        c.save(); c.translate(x0 + w / 2, y); c.scale(w / 2, 22); c.arc(0, 0, 1, 0, 7); c.restore(); c.fill()
    # islands
    c.set_source_rgba(*hexc('#3A2251'))
    c.move_to(0, horizon); c.curve_to(80, horizon - 90, 200, horizon - 120, 330, horizon); c.fill()
    c.move_to(760, horizon); c.curve_to(860, horizon - 60, 960, horizon - 70, 1080, horizon - 20); c.line_to(1080, horizon); c.fill()
    # sun reflection
    for i in range(70):
        y = horizon + 10 + i * 14 + random.uniform(-4, 4)
        w = 260 - i * 2.2 + random.uniform(-40, 40)
        if w < 20: break
        c.set_source_rgba(*hexc('#FFE0A0', max(0.1, 0.8 - i * 0.012)))
        c.rectangle(W / 2 - w / 2 + random.uniform(-30, 30), y, w, 5); c.fill()
    # wave lines
    for _ in range(120):
        x, y = random.uniform(0, W), random.uniform(horizon + 20, H - 500)
        c.set_source_rgba(1, 0.85, 0.8, 0.18); c.rectangle(x, y, random.uniform(20, 90), 3); c.fill()
    # beach
    c.move_to(0, H - 420); c.curve_to(300, H - 470, 700, H - 380, W, H - 330); c.line_to(W, H); c.line_to(0, H); c.close_path()
    g = cairo.LinearGradient(0, H - 470, 0, H)
    g.add_color_stop_rgba(0, *hexc('#C98A6B')); g.add_color_stop_rgba(1, *hexc('#5B3550'))
    c.set_source(g); c.fill()
    c.move_to(0, H - 420); c.curve_to(300, H - 470, 700, H - 380, W, H - 330)
    c.set_source_rgba(1, 1, 1, 0.5); c.set_line_width(6); c.stroke()
    palm(c, 170, H - 380, 900, 170, '#1B1030')
    palm(c, 960, H - 300, 620, -110, '#24163C')
    # seagulls
    c.set_source_rgba(*hexc('#2C1E5A', 0.8)); c.set_line_width(5); c.set_line_cap(cairo.LINE_CAP_ROUND)
    for (x, y, sz) in ((700, 800, 26), (760, 760, 18)):
        c.move_to(x - sz, y); c.curve_to(x - sz / 2, y - sz / 2, x, y - sz / 3, x, y); c.curve_to(x, y - sz / 3, x + sz / 2, y - sz / 2, x + sz, y); c.stroke()
    return to_pil(s)


# ---------------------------------------------------------------- motifs
def motif(name):
    S = 256
    s, c = surface(S, S)
    c.translate(S / 2, S / 2)
    if name == 'vintage':
        c.set_source_rgba(*hexc('#6B4320')); c.set_line_width(6)
        c.arc(0, 0, 110, 0, 7); c.stroke(); c.set_line_width(3); c.arc(0, 0, 96, 0, 7); c.stroke()
        for i in range(8):
            a = i * math.pi / 4; ln = 100 if i % 2 == 0 else 60; wd = 16 if i % 2 == 0 else 10
            for side in (1, -1):
                c.move_to(0, 0); c.line_to(ln * math.cos(a), ln * math.sin(a))
                c.line_to(wd * math.cos(a + side * 1.57), wd * math.sin(a + side * 1.57)); c.close_path()
                c.set_source_rgba(*hexc('#6B4320' if side == 1 else '#C79A5B')); c.fill()
        c.arc(0, 0, 8, 0, 7); c.set_source_rgba(*hexc('#8A2B1A')); c.fill()
    elif name == 'future':
        c.set_line_width(8)
        for r, col in ((105, '#21F3FF'), (70, '#FF2FD5')):
            c.new_path()
            for i in range(7):
                a = i * math.pi / 3 + math.pi / 6
                c.line_to(r * math.cos(a), r * math.sin(a))
            c.close_path(); c.set_source_rgba(*hexc(col)); c.stroke()
        c.arc(0, 0, 18, 0, 7); c.set_source_rgba(*hexc('#21F3FF')); c.fill()
    elif name == 'duck':
        draw_duck(c, 0, 40, 92)
    elif name == 'flowers':
        for (x, y, r, col) in ((-40, 30, 70, '#F06292'), (50, -40, 60, '#FF8FB1'), (55, 60, 40, '#BA68C8')):
            flower(c, x, y, r, 5, col, '#FFF0F5', 0.3)
    elif name == 'mountain':
        c.arc(30, -20, 45, 0, 7); c.set_source_rgba(*hexc('#FFD39A')); c.fill()
        c.move_to(-120, 90); c.line_to(-40, -40); c.line_to(20, 30); c.line_to(60, -10); c.line_to(120, 90); c.close_path()
        c.set_source_rgba(*hexc('#5A4677')); c.fill()
        c.move_to(-40, -40); c.line_to(-60, -8); c.line_to(-40, -18); c.line_to(-22, -12); c.close_path(); c.set_source_rgba(1, 1, 1, 0.9); c.fill()
    elif name == 'sea':
        c.arc(0, -10, 60, math.pi, 0); c.set_source_rgba(*hexc('#FFC371')); c.fill()
        c.set_line_width(10); c.set_line_cap(cairo.LINE_CAP_ROUND)
        for i, col in enumerate(('#F2766B', '#7B3F8C', '#2C1E5A')):
            y = 15 + i * 28
            c.move_to(-110, y)
            for k in range(4):
                c.rel_curve_to(14, -14, 41, -14, 55, 0)
            c.set_source_rgba(*hexc(col)); c.stroke()
    return to_pil(s)


# ---------------------------------------------------------------- app icon foreground
def app_icon():
    S = 432
    s, c = surface(S, S)
    c.translate(S / 2, S / 2 + 10)
    out = hexc('#2B1B4A')
    c.set_line_join(cairo.LINE_JOIN_ROUND)
    # roof
    c.move_to(-120, -20); c.line_to(0, -125); c.line_to(120, -20); c.close_path()
    c.set_source_rgba(*hexc('#FF5C8A')); c.fill_preserve(); c.set_source_rgba(*out); c.set_line_width(10); c.stroke()
    # body
    c.rectangle(-95, -25, 190, 140)
    c.set_source_rgba(*hexc('#FFF6E5')); c.fill_preserve(); c.set_source_rgba(*out); c.stroke()
    cols = ['#C9A46A', '#21C8FF', '#FFD43B', '#F06292', '#FFB37A', '#7B3F8C']
    for i, col in enumerate(cols):
        x = -75 + (i % 3) * 52; y = -8 + (i // 3) * 58
        c.rectangle(x, y, 42, 46); c.set_source_rgba(*hexc(col)); c.fill_preserve(); c.set_source_rgba(*out); c.set_line_width(5); c.stroke()
    # chimney heart
    c.save(); c.translate(70, -95); c.scale(0.6, 0.6)
    c.move_to(0, 15); c.curve_to(-40, -15, -20, -45, 0, -25); c.curve_to(20, -45, 40, -15, 0, 15)
    c.set_source_rgba(*hexc('#FFD43B')); c.fill_preserve(); c.set_source_rgba(*out); c.set_line_width(8); c.stroke(); c.restore()
    return to_pil(s)


if __name__ == '__main__':
    which = sys.argv[2:] or ['vintage', 'future', 'duck', 'flowers', 'mountain', 'sea', 'motifs', 'icon']
    fns = dict(vintage=vintage, future=future, duck=duck, flowers=flowers, mountain=mountain, sea=sea)
    for k in which:
        if k in fns:
            img = fns[k]().convert('RGB')
            img.save(f'{OUT}/wall_{k}.webp', quality=88)
            img.resize((360, 800), Image.LANCZOS).save(f'{OUT}/thumb_{k}.webp', quality=85)
            # banner crop for 4x2 widget
            bh = {'vintage': 1300, 'future': 1050, 'duck': 1500, 'flowers': 2000, 'mountain': 1450, 'sea': 1250}[k]
            img.crop((0, bh - 270, W, bh + 270)).resize((800, 400), Image.LANCZOS).save(f'{OUT}/banner_{k}.webp', quality=85)
            print('done', k)
        elif k == 'motifs':
            for m in fns:
                motif(m).save(f'{OUT}/motif_{m}.png')
        elif k == 'icon':
            app_icon().save(f'{OUT}/ic_launcher_fg.png')
