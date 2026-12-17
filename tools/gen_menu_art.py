#!/usr/bin/env python3
"""
Генератор слоёв фона главного меню Project Haran.

Рисует воксельный закатный город в стиле референса и складывает PNG-слои в
src/main/resources/assets/parkour/textures/gui/menu/.
Слои анимируются в игре (HaranBackdrop.java): параллакс, облака, туман, ветер,
птицы, мерцание окон. Хотите другой город - поменяйте числа ниже и запустите:

    pip install pillow numpy
    python tools/gen_menu_art.py
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "parkour", "textures", "gui", "menu")

W, H = 960, 540          # размер "сцены"
CW, PAD = 1024, 32       # слои города шире сцены, запас под параллакс
SUN = (610, 135)         # центр солнца в координатах сцены
SUN_TEX_X = SUN[0] + PAD

WARM = (255, 208, 140)
MOSS = [(78, 98, 44), (104, 120, 54), (134, 146, 66)]
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def shade(c, d):
    return tuple(max(0, min(255, c[i] + d)) for i in range(3))


def save(img, name):
    os.makedirs(OUT, exist_ok=True)
    if isinstance(img, np.ndarray):
        img = Image.fromarray(img, "RGBA")
    img.save(os.path.join(OUT, name + ".png"), optimize=True)
    print("  ", name, img.size)


def dither(arr, step=5):
    """Лёгкий ordered-dither, чтобы небо выглядело пиксельным, без плавного градиента."""
    h, w = arr.shape[:2]
    b = np.kron(BAYER, np.ones((2, 2)))
    b = np.tile(b, (h // 8 + 1, w // 8 + 1))[:h, :w, None]
    out = np.floor((arr + b * step) / step) * step
    return np.clip(out, 0, 255)


# --------------------------------------------------------------------------- небо
def make_sky():
    stops = [(0, (44, 56, 82)), (150, (78, 92, 120)), (270, (128, 134, 148)),
             (345, (196, 176, 140)), (420, (150, 154, 164)), (540, (98, 110, 126))]
    ys = np.arange(H)
    col = np.zeros((H, 3))
    for c in range(3):
        col[:, c] = np.interp(ys, [s[0] for s in stops], [s[1][c] for s in stops])
    img = np.repeat(col[:, None, :], W, axis=1)
    yy, xx = np.mgrid[0:H, 0:W]
    d = np.sqrt(((xx - SUN[0]) / 1.35) ** 2 + (yy - SUN[1]) ** 2)
    glow = np.exp(-(d / 135.0) ** 1.4)[..., None]
    img = img * (1 - glow * 0.8) + np.array([255, 212, 140]) * glow * 0.8
    band = np.exp(-((yy - 330) / 60.0) ** 2)[..., None] * np.exp(-((xx - SUN[0]) / 360.0) ** 2)[..., None]
    img = img * (1 - band * 0.3) + np.array([255, 200, 135]) * band * 0.3
    img = dither(img, 5).astype(np.uint8)
    out = np.dstack([img, np.full((H, W), 255, np.uint8)])
    save(out, "sky")


def make_sun_glow():
    n = 512
    yy, xx = np.mgrid[0:n, 0:n]
    d = np.sqrt((xx - n / 2) ** 2 + (yy - n / 2) ** 2)
    a = np.exp(-(d / 105.0) ** 1.25) * np.clip(1 - (d / (n / 2)) ** 2, 0, 1) ** 1.5   # мягко гаснет к краю текстуры
    out = np.zeros((n, n, 4), np.uint8)
    out[..., 0], out[..., 1], out[..., 2] = 255, 224, 158
    out[..., 3] = np.clip(a * 255 * 0.85, 0, 255).astype(np.uint8)
    save(out, "sun_glow")


# ------------------------------------------------------------------------- облака
def make_clouds(name, seed, y0, y1, count, big, tone):
    """Воксельные облака, бесшовно по горизонтали. Клетка 8 px."""
    rng = random.Random(seed)
    cell, th = 8, 264
    gw, gh = W // cell, th // cell
    grid = {}
    palette = [mix((252, 238, 208), tone[0], 0.0), (232, 224, 210), (196, 200, 212), (154, 163, 184)]
    palette = [mix(c, tone[1], 0.25) for c in palette]
    for _ in range(count):
        cw = rng.randint(big[0], big[1])
        cx = rng.randrange(gw)
        cy = rng.randint(y0 // cell, y1 // cell)
        rows = rng.choice([2, 3, 3, 4])
        widest = rng.randrange(rows)
        for r in range(rows):
            ln = int(cw * (1.0 if r == widest else rng.uniform(0.45, 0.8)))
            st = cx + rng.randint(0, max(0, cw - ln))
            for i in range(ln):
                grid[((st + i) % gw, cy + r)] = (r, rows)
        for _ in range(rng.randint(1, 3)):  # бугорки сверху
            bl = rng.randint(2, max(3, cw // 4))
            bs = cx + rng.randint(1, max(1, cw - bl - 1))
            for i in range(bl):
                grid.setdefault(((bs + i) % gw, cy - 1), (0, rows))
    img = Image.new("RGBA", (W, th), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    nr = random.Random(seed + 1)
    for (gx, gy), (r, rows) in grid.items():
        if not (0 <= gy < gh):
            continue
        # свет сверху: верхняя клетка светлая, низ - холодный
        top_free = (gx, gy - 1) not in grid
        bot_free = (gx, gy + 1) not in grid
        k = 0 if top_free else (3 if bot_free else (1 if r == 0 else 2))
        if bot_free and not top_free:
            k = 3
        c = shade(palette[k], nr.randint(-6, 6))
        d.rectangle([gx * cell, gy * cell, gx * cell + cell - 1, gy * cell + cell - 1], fill=c + (tone[2],))
        if top_free:  # тёплый ободок от солнца
            d.rectangle([gx * cell, gy * cell, gx * cell + cell - 1, gy * cell + 1], fill=(255, 238, 196, tone[2]))
    save(img, name)


def make_fog():
    """Туман: полосы с блочными краями, бесшовно по горизонтали."""
    th = 200
    cell = 8
    rng = random.Random(11)
    ph = [rng.uniform(0, 6.28) for _ in range(6)]
    xs = np.arange(W // cell)
    ys = np.arange(th // cell)
    img = np.zeros((th, W, 4), np.uint8)
    for gy in ys:
        prof = math.exp(-(((gy * cell + cell / 2) - 100) / 42.0) ** 2)
        for gx in xs:
            u = 2 * math.pi * gx / (W // cell)
            n = sum(math.sin(u * (k + 1) + ph[k] + gy * 0.35 * (k % 3)) / (k + 1) for k in range(6))
            v = max(0.0, 0.5 + 0.35 * n) * prof
            a = int(min(1.0, v) * 150)
            c = mix((206, 196, 178), (184, 190, 200), 0.4 + 0.3 * math.sin(gx * 0.2 + gy))
            img[gy * cell:(gy + 1) * cell, gx * cell:(gx + 1) * cell] = c + (a,)
    save(img, "fog")


# -------------------------------------------------------------------------- город
class Layer:
    def __init__(self, seed, color, haze, ground, rim, w=(16, 40), h=(40, 120), gap=(-8, 8),
                 windows=False, lit=0.0, moss=0.0, scaff=0.0, detail=0.0, ruins=0):
        self.rng = random.Random(seed)
        self.color, self.haze, self.ground, self.rim = color, haze, ground, rim
        self.w, self.h, self.gap = w, h, gap
        self.windows, self.lit, self.moss, self.scaff, self.detail, self.ruins = windows, lit, moss, scaff, detail, ruins
        self.img = Image.new("RGBA", (CW, H), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)
        self.win = {k: Image.new("RGBA", (CW, H), (0, 0, 0, 0)) for k in "AB"}
        self.wd = {k: ImageDraw.Draw(v) for k, v in self.win.items()}

    # --- мелочи
    def lattice(self, x0, y0, x1, y1, cell, col, diag=True):
        d = self.d
        x0, y0, x1, y1 = int(x0), int(y0), int(x1), int(y1)
        for x in range(x0, x1 + 1, cell):
            d.rectangle([x, y0, x + 1, y1], fill=col + (255,))
        for y in range(y0, y1 + 1, cell):
            d.rectangle([x0, y, x1, y + 1], fill=col + (255,))
        if diag:
            i = 0
            for y in range(y0, y1 - cell + 1, cell):
                for x in range(x0, x1 - cell + 1, cell):
                    if (i + (x // cell)) % 3 == 0:
                        if (x // cell + y // cell) % 2:
                            d.line([x, y, x + cell, y + cell], fill=col + (255,), width=1)
                        else:
                            d.line([x + cell, y, x, y + cell], fill=col + (255,), width=1)
                i += 1

    def mast(self, x, y, hgt, col):
        d = self.d
        d.rectangle([x, y - hgt, x + 1, y], fill=col + (255,))
        for yy in range(y - hgt + 6, y, 10):
            d.rectangle([x - 3, yy, x + 4, yy], fill=col + (255,))

    def moss_edge(self, x0, x1, y, rng):
        for x in range(int(x0), int(x1), 4):
            if rng.random() < self.moss:
                c = rng.choice(MOSS)
                hh = rng.choice([2, 2, 4])
                self.d.rectangle([x, y - hh, x + 3, y - 1], fill=c + (255,))
                if rng.random() < 0.25:  # свисающие лианы
                    ln = rng.randrange(8, 28, 2)
                    self.d.rectangle([x + 1, y, x + 2, y + ln], fill=shade(c, -18) + (255,))

    # --- башня
    def tower(self, x, w, top, setbacks=None, scaffold=None, mast=None, side_lattice=False):
        rng, d = self.rng, self.d
        C = self.color
        facing_left = (x + w / 2) > SUN_TEX_X          # солнце слева от башни -> подсвечена левая грань
        warm = mix(C, WARM, self.rim)
        dark = shade(C, -12)
        secs = [(x, w, top)]
        if setbacks is None:
            setbacks = rng.choice([0, 1, 1, 2])
        cx, cw, ct = x, w, top
        for _ in range(setbacks):
            nw = max(12, int(cw * rng.choice([0.5, 0.62, 0.74])) // 4 * 4)
            nx = cx + (cw - nw) // 8 * 4 + rng.choice([-4, 0, 4])
            ct -= rng.randrange(16, 60, 4)
            secs.append((nx, nw, ct))
            cx, cw = nx, nw
        for i, (sx, sw, st) in enumerate(secs):
            bot = H if i == 0 else secs[i - 1][2] + 2
            d.rectangle([sx, st, sx + sw - 1, bot], fill=C + (255,))
            e = 4 if sw >= 20 else 2
            lx, rx = (sx, sx + sw - e) if facing_left else (sx + sw - e, sx)
            d.rectangle([lx if facing_left else rx, st, (lx if facing_left else rx) + e - 1, bot], fill=warm + (255,))
            d.rectangle([(rx if facing_left else lx), st, (rx if facing_left else lx) + e - 1, bot], fill=dark + (255,))
            d.rectangle([sx, st, sx + sw - 1, st + 1], fill=shade(warm, 6) + (255,))     # кромка крыши
            if self.windows or self.detail:
                self.facade(sx, sw, st, bot, rng)
            if self.moss:
                self.moss_edge(sx, sx + sw, st, rng)
            for _ in range(self.ruins):
                if rng.random() < 0.55 and sw > 24:
                    hx = sx + rng.randrange(4, sw - 16, 4)
                    hy = st + rng.randrange(4, 40, 4)
                    hw, hh = rng.randrange(8, 20, 4), rng.randrange(8, 20, 4)
                    d.rectangle([hx, hy, hx + hw, hy + hh], fill=shade(C, -26) + (255,))
        # антенна, леса
        sx, sw, st = secs[-1]
        if mast:
            self.mast(sx + sw // 2, st, mast, shade(C, -16))
        if scaffold:
            self.lattice(sx + 2, st - scaffold, sx + sw - 3, st, 10, shade(C, -16))
        if side_lattice:
            lx = x + w - 2 if not facing_left else x - 14
            self.lattice(lx, top + 10, lx + 14, min(H, top + 190), 10, shade(C, -14), diag=True)

    def facade(self, sx, sw, st, bot, rng):
        C = self.color
        rec = shade(C, -16)
        for wy in range(st + 8, bot - 6, 12):
            for wx in range(sx + 8, sx + sw - 10, 8):
                if rng.random() < 0.14:
                    continue
                if self.windows:
                    self.d.rectangle([wx, wy, wx + 3, wy + 5], fill=rec + (255,))
                if self.lit and rng.random() < self.lit and wy < self.ground - 30:
                    g = rng.choice("AB")
                    c = rng.choice([(255, 196, 96), (244, 168, 70), (255, 214, 130)])
                    self.wd[g].rectangle([wx, wy, wx + 3, wy + 5], fill=c + (255,))
        for fy in range(st + 20, bot, 24):
            self.d.rectangle([sx, fy, sx + sw - 1, fy + 1], fill=shade(C, 5) + (255,))

    def finish(self, name):
        a = np.array(self.img).astype(np.float32)
        ys = np.arange(H)[:, None]
        t = np.clip((ys - (self.ground - 110)) / 150.0, 0, 1) * 0.62
        for c in range(3):
            a[..., c] = a[..., c] * (1 - t) + self.haze[c] * t
        save(a.astype(np.uint8), name)
        if self.lit:
            for k in "AB":
                save(self.win[k], f"{name}_win{k.lower()}")


def make_city():
    # Дальние слои: просто лес башен, подсвеченных закатом.
    l0 = Layer(100, (150, 158, 172), (214, 200, 176), 335, 0.55, w=(16, 40), h=(30, 110), gap=(-6, 6), detail=0)
    x = -10
    while x < CW:
        w = l0.rng.randrange(l0.w[0], l0.w[1] + 1, 4)
        l0.tower(x, w, 335 - l0.rng.randint(*l0.h), setbacks=l0.rng.choice([0, 1]),
                 mast=l0.rng.choice([0, 0, 0, 26, 40]))
        x += w + l0.rng.randint(*l0.gap)
    l0.finish("city0")

    l1 = Layer(200, (118, 128, 146), (196, 186, 170), 372, 0.45, w=(20, 52), h=(50, 160), gap=(-8, 4),
               windows=True, ruins=1)
    x = -20
    while x < CW:
        w = l1.rng.randrange(l1.w[0], l1.w[1] + 1, 4)
        l1.tower(x, w, 372 - l1.rng.randint(*l1.h), mast=l1.rng.choice([0, 0, 30, 50]),
                 scaffold=l1.rng.choice([0, 0, 0, 24]))
        x += w + l1.rng.randint(*l1.gap)
    l1.finish("city1")

    l2 = Layer(300, (78, 88, 106), (164, 160, 152), 415, 0.32, w=(24, 68), h=(60, 230), gap=(-8, 8),
               windows=True, lit=0.04, moss=0.18, ruins=2)
    x = -20
    while x < CW:
        w = l2.rng.randrange(l2.w[0], l2.w[1] + 1, 4)
        l2.tower(x, w, 415 - l2.rng.randint(*l2.h), mast=l2.rng.choice([0, 0, 36, 56]),
                 scaffold=l2.rng.choice([0, 0, 30, 44]), side_lattice=l2.rng.random() < 0.25)
        x += w + l2.rng.randint(*l2.gap)
    l2.finish("city2")

    l3 = Layer(400, (38, 45, 56), (112, 114, 120), 480, 0.2, w=(28, 60), h=(30, 90), gap=(20, 90),
               windows=True, lit=0.035, moss=0.3, ruins=2)
    x = 0
    while x < CW:                           # низкая мелочь у земли
        w = l3.rng.randrange(l3.w[0], l3.w[1] + 1, 4)
        l3.tower(x, w, 480 - l3.rng.randint(*l3.h), setbacks=l3.rng.choice([0, 1]))
        x += w + l3.rng.randint(*l3.gap)
    big = [  # (центр в сцене, ширина, верх, настройки) - композиция как на референсе
        (300, 176, 292, dict(setbacks=2, scaffold=0)),
        (415, 56, 360, dict(setbacks=1, mast=30)),
        (468, 64, 326, dict(setbacks=1, scaffold=20, side_lattice=True)),
        (585, 52, 150, dict(setbacks=2, mast=58, scaffold=26)),
        (700, 108, 166, dict(setbacks=2, scaffold=46, mast=30, side_lattice=True)),
        (836, 68, 236, dict(setbacks=1, scaffold=30, side_lattice=True)),
        (936, 96, 206, dict(setbacks=2, mast=44, scaffold=22)),
    ]
    for cx, w, top, kw in big:
        l3.tower(cx + PAD - w // 2, w, top, **kw)
    l3.finish("city3")


# ------------------------------------------------------------------- левая башня
def blocky(d, x0, y0, x1, y1, base, rng, bs=16, var=5, hi=8, lo=8):
    """Стена из блоков 16x16 с подсвеченным верхом-левым краем: даёт воксельную фактуру."""
    for by in range(y0, y1, bs):
        off = (bs // 2) if ((by - y0) // bs) % 2 else 0
        for bx in range(x0 - off, x1, bs):
            c = shade(base, rng.randint(-var, var))
            xa, ya, xb, yb = max(bx, x0), by, min(bx + bs - 1, x1 - 1), min(by + bs - 1, y1 - 1)
            if xa > xb:
                continue
            d.rectangle([xa, ya, xb, yb], fill=c + (255,))
            d.rectangle([xa, ya, xb, ya], fill=shade(c, hi) + (255,))
            d.rectangle([xa, ya, xa, yb], fill=shade(c, hi // 2) + (255,))
            d.rectangle([xa, yb, xb, yb], fill=shade(c, -lo) + (255,))


def make_tower_left():
    tw = 224
    img = Image.new("RGBA", (tw, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rng = random.Random(7)
    base = (26, 31, 39)
    blocky(d, 0, 0, 104, H, base, rng, var=4)
    # окна-проёмы
    for y in range(24, H - 20, 48):
        for x in range(10, 96, 28):
            if rng.random() < 0.75:
                d.rectangle([x, y, x + 11, y + 19], fill=(13, 16, 22, 255))
                d.rectangle([x, y + 19, x + 11, y + 19], fill=(40, 46, 56, 255))
    # тёплая кромка от заката справа
    d.rectangle([101, 0, 103, H], fill=(70, 58, 50, 255))
    # балконы со мхом
    for y in (96, 232, 372, 456):
        ln = rng.choice([128, 134, 126])
        d.rectangle([0, y, ln, y + 9], fill=(48, 42, 38, 255))
        d.rectangle([0, y, ln, y], fill=(78, 68, 58, 255))
        d.rectangle([0, y + 9, ln, y + 9], fill=(20, 18, 18, 255))
        for x in range(0, ln, 4):
            if rng.random() < 0.5:
                c = rng.choice(MOSS)
                d.rectangle([x, y - rng.choice([2, 4]), x + 3, y - 1], fill=c + (255,))
            if rng.random() < 0.18:
                d.rectangle([x + 1, y + 10, x + 2, y + 10 + rng.randrange(10, 36, 2)], fill=shade(rng.choice(MOSS), -20) + (255,))
    # мох по стене
    for _ in range(46):
        x, y = rng.randrange(0, 100, 4), rng.randrange(0, H, 4)
        d.rectangle([x, y, x + 3, y + rng.choice([4, 8])], fill=rng.choice(MOSS) + (200,))
    # колонна-лестница с лесами
    pylon = (16, 19, 25)
    d.rectangle([112, 0, 115, H], fill=pylon + (255,))
    d.rectangle([142, 0, 145, H], fill=pylon + (255,))
    for y in range(4, H, 11):
        d.rectangle([115, y, 142, y + 1], fill=shade(pylon, 6) + (255,))
    for y in range(40, H, 112):
        d.rectangle([104, y, 150, y + 3], fill=(44, 38, 34, 255))      # настил
        d.rectangle([104, y, 150, y], fill=(72, 62, 52, 255))
        d.rectangle([104, y - 34, 106, y], fill=(36, 32, 30, 255))     # стойка + перила
        d.rectangle([148, y - 34, 150, y], fill=(36, 32, 30, 255))
        d.rectangle([104, y - 34, 150, y - 32], fill=(52, 46, 40, 255))
    save(img, "tower_left")


# ----------------------------------------------------------------------- крыша
def make_roof():
    rw, rh = 640, 120
    img = Image.new("RGBA", (rw, rh), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rng = random.Random(21)
    top0, top1 = 46, 66
    # ограждение (позади)
    wood, wood_hi = (76, 60, 46), (112, 92, 68)
    for x in range(100, 620, 64):
        d.rectangle([x, 8, x + 5, top0 + 4], fill=wood + (255,))
        d.rectangle([x, 8, x + 5, 9], fill=wood_hi + (255,))
        d.rectangle([x - 1, 6, x + 6, 7], fill=shade(wood, 14) + (255,))
    for (y0, y1) in ((14, 19), (30, 34)):
        for x in range(100, 620, 64):
            if rng.random() < 0.12:
                continue
            d.rectangle([x + 6, y0, x + 63, y1], fill=wood + (255,))
            d.rectangle([x + 6, y0, x + 63, y0], fill=wood_hi + (255,))
    # верхняя грань
    blocky(d, 64, top0, rw, top1, (92, 92, 98), rng, bs=16, var=6, hi=14, lo=10)
    # передняя грань, уступами влево
    edges = [48, 32, 16]
    y, i = top1, 0
    while y < rh:
        blocky(d, edges[min(i, 2)], y, rw, min(y + 16, rh), (58, 60, 68), rng, bs=16, var=5, hi=8, lo=10)
        y += 16
        i += 1
    for _ in range(9):  # выщербины
        x, yy = rng.randrange(40, rw - 16, 16), rng.randrange(top1 + 16, rh - 8, 16)
        d.rectangle([x, yy, x + 15, yy + 15], fill=(30, 32, 38, 255))
        d.rectangle([x, yy, x + 15, yy], fill=(70, 72, 80, 255))
    for x in range(64, rw, 4):  # мох на верхней кромке и лианы
        if rng.random() < 0.3:
            c = rng.choice(MOSS)
            d.rectangle([x, top0 - rng.choice([2, 4]), x + 3, top0 + 2], fill=c + (255,))
        if rng.random() < 0.28:
            d.rectangle([x, top1, x + 3, top1 + rng.choice([3, 5])], fill=rng.choice(MOSS) + (255,))
        if rng.random() < 0.06:
            d.rectangle([x + 1, top1 + 5, x + 2, top1 + rng.randrange(12, 40, 2)], fill=shade(rng.choice(MOSS), -22) + (255,))
    # подсветка от заката по верхней кромке
    d.rectangle([64, top0, rw, top0], fill=(128, 118, 104, 255))
    save(img, "roof")


def make_shade():
    n = 160
    out = np.zeros((4, n, 4), np.uint8)
    x = np.arange(n)
    a = (1 - x / n) ** 1.6 * 0.62
    out[..., 0], out[..., 1], out[..., 2] = 6, 8, 14
    out[..., 3] = (a * 255).astype(np.uint8)[None, :]
    save(out, "shade_left")


# ------------------------------------------------------------------------ логотип
GLYPH_BIG = {   # 7x7, широкие жирные буквы
    "H": ["XX...XX", "XX...XX", "XX...XX", "XXXXXXX", "XX...XX", "XX...XX", "XX...XX"],
    "A": [".XXXXX.", "XX...XX", "XX...XX", "XXXXXXX", "XX...XX", "XX...XX", "XX...XX"],
    "R": ["XXXXXX.", "XX...XX", "XX...XX", "XXXXXX.", "XX.XX..", "XX..XX.", "XX...XX"],
    "N": ["XX...XX", "XXX..XX", "XXXX.XX", "XX.XXXX", "XX..XXX", "XX...XX", "XX...XX"],
}
GLYPH_SMALL = {  # 5x7, тонкий моноширинный
    "P": ["XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."],
    "R": ["XXXX.", "X...X", "X...X", "XXXX.", "X.X..", "X..X.", "X...X"],
    "O": [".XXX.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."],
    "J": ["..XXX", "...X.", "...X.", "...X.", "...X.", "X..X.", ".XX.."],
    "E": ["XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"],
    "C": [".XXXX", "X....", "X....", "X....", "X....", "X....", ".XXXX"],
    "T": ["XXXXX", "..X..", "..X..", "..X..", "..X..", "..X..", "..X.."],
}


def make_logo():
    """PROJECT / HARRAN как на референсе: белые наклонные блочные буквы, серый низ, линия под ними."""
    from PIL import ImageFilter
    rng = random.Random(5)
    cell, gap = 7, 7                       # размер клетки большой буквы, зазор между буквами
    word = "HARRAN"
    bw = len(word) * (7 * cell + gap) - gap
    bh = 7 * cell
    slant = 0.24
    pad = 14
    big = Image.new("L", (bw + int(bh * slant) + 2, bh), 0)
    bd = ImageDraw.Draw(big)
    for i, ch in enumerate(word):
        for r, row in enumerate(GLYPH_BIG[ch]):
            for c, v in enumerate(row):
                if v == "X":
                    x0 = i * (7 * cell + gap) + c * cell
                    bd.rectangle([x0, r * cell, x0 + cell - 1, r * cell + cell - 1], fill=255)
    # наклон: каждая строка пикселей сдвигается вправо тем сильнее, чем она выше
    sheared = Image.new("L", big.size, 0)
    for y in range(bh):
        shift = int(round((bh - 1 - y) * slant))
        sheared.paste(big.crop((0, y, big.width, y + 1)), (shift, y))
    big = sheared
    # раскраска: светлый верх, серый низ + лёгкая блочная фактура
    col = Image.new("RGB", big.size)
    cd = ImageDraw.Draw(col)
    for y in range(bh):
        t = y / (bh - 1)
        v = 255 - int(60 * max(0.0, (t - 0.42) / 0.58) ** 1.2)
        cd.line([(0, y), (big.width, y)], fill=(v, v, min(255, v + 3)))
    arr = np.array(col).astype(np.int16)
    noise = np.kron(np.array([[rng.randint(-7, 7) for _ in range(big.width // cell + 2)] for _ in range(bh // cell + 1)]),
                    np.ones((cell, cell), dtype=np.int16))[:bh, :big.width]
    arr = np.clip(arr + noise[..., None], 0, 255).astype(np.uint8)
    big_rgba = Image.fromarray(arr, "RGB").convert("RGBA")
    big_rgba.putalpha(big)

    # мелкое PROJECT с большим разрядом
    sc, sp = 3, 16
    word2 = "PROJECT"
    sw = len(word2) * (5 * sc + sp) - sp
    small = Image.new("RGBA", (sw, 7 * sc), (0, 0, 0, 0))
    sd = ImageDraw.Draw(small)
    for i, ch in enumerate(word2):
        for r, row in enumerate(GLYPH_SMALL[ch]):
            for c, v in enumerate(row):
                if v == "X":
                    x0 = i * (5 * sc + sp) + c * sc
                    sd.rectangle([x0, r * sc, x0 + sc - 1, r * sc + sc - 1], fill=(248, 248, 250, 255))

    top_gap, line_gap = 12, 15
    W_ = pad * 2 + big.width
    H_ = pad + small.height + top_gap + bh + line_gap + 6 + pad
    img = Image.new("RGBA", (W_, H_), (0, 0, 0, 0))
    ys = pad + small.height + top_gap
    # тень: мягкая тёмная подложка + жёсткая тень-смещение
    mask = Image.new("L", img.size, 0)
    mask.paste(big.point(lambda v: min(255, v)), (pad, ys))
    mask.paste(small.getchannel("A"), (pad + 6, pad), small.getchannel("A"))
    glow = mask.filter(ImageFilter.GaussianBlur(9)).point(lambda v: int(v * 0.55))
    hard = Image.new("L", img.size, 0)
    hard.paste(mask, (4, 4))
    sh = Image.new("RGBA", img.size, (8, 10, 16, 0))
    sh.putalpha(Image.eval(glow, lambda v: v).point(lambda v: v))
    img.alpha_composite(sh)
    sh2 = Image.new("RGBA", img.size, (6, 8, 14, 0))
    sh2.putalpha(hard.point(lambda v: int(v * 0.55)))
    img.alpha_composite(sh2)
    img.alpha_composite(big_rgba, (pad, ys))
    img.alpha_composite(small, (pad + 6, pad))
    # линия под словом: длинная тонкая + яркий отрезок
    ly = ys + bh + line_gap
    ld = ImageDraw.Draw(img)
    ld.rectangle([pad, ly, pad + int(big.width * 0.96), ly + 1], fill=(240, 240, 244, 255))
    ld.rectangle([pad + int(big.width * 0.10), ly + 2, pad + int(big.width * 0.80), ly + 3], fill=(255, 255, 255, 120))
    save(img, "logo")
    print("   logo size:", img.size)


if __name__ == "__main__":
    print("Рисую слои в", os.path.abspath(OUT))
    make_sky()
    make_sun_glow()
    make_clouds("clouds_far", 5, 16, 150, 9, (8, 18), ((250, 232, 200), (200, 196, 200), 200))
    make_clouds("clouds_near", 9, 40, 190, 7, (14, 30), ((255, 238, 204), (214, 208, 206), 235))
    make_fog()
    make_city()
    make_tower_left()
    make_roof()
    make_shade()
    make_logo()
