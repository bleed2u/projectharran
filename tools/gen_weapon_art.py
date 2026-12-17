#!/usr/bin/env python3
"""
Генератор 3D-моделей оружия (мачете и бита): текстуры 32x32 и JSON-модели из кубоидов.

Оружие стоит вертикально (клинок вдоль +Y), плоскость клинка смотрит в ±Z, хват на высоте y = GRIP_Y.
В игре MeleeRenderer поворачивает его в руке; display-трансформы ниже нужны для инвентаря,
земли и вида от третьего лица. Запуск: python tools/gen_weapon_art.py
"""
import json
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "parkour")
TEX = os.path.join(RES, "textures", "item")
MOD = os.path.join(RES, "models", "item")
os.makedirs(TEX, exist_ok=True)
os.makedirs(MOD, exist_ok=True)

GRIP_Y = 3.2  # в единицах модели (16 = блок); MeleeRenderer.GRIP_SHIFT = (8 - GRIP_Y) / 16


def sh(c, d):
    return tuple(max(0, min(255, v + d)) for v in c)


def tile(img, col, row, base, rng, kind="flat"):
    """Плитка 8x8 на текстуре 32x32."""
    for y in range(8):
        for x in range(8):
            c = base
            n = rng.randint(-5, 5)
            if kind == "steel":      # продольные царапины и светлая кромка слева
                c = sh(base, 14 if x < 2 else (-10 if x > 5 else 0))
                if y % 4 == 1 and x % 3 == 0:
                    c = sh(c, 18)
            elif kind == "edge":     # режущая кромка: светлая, с зазубринами
                c = sh(base, 24 - 6 * abs(x - 3))
                if (y * 3 + x) % 7 == 0:
                    c = sh(c, -22)
            elif kind == "wrap":     # обмотка рукояти: косые полосы
                c = sh(base, 16 if (x + y) % 4 < 2 else -12)
            elif kind == "grain":    # дерево: вертикальные волокна
                c = sh(base, [0, 8, -6, 4, -10, 6, 0, -4][x])
                if y % 5 == 2 and x % 2 == 0:
                    c = sh(c, -8)
            elif kind == "gold":
                c = sh(base, 20 if y < 2 else (-24 if y > 5 else 0))
            img.putpixel((col * 8 + x, row * 8 + y), sh(c, n) + (255,))


def uv(t):
    c, r = t
    return [c * 8 / 2, r * 8 / 2, c * 8 / 2 + 4, r * 8 / 2 + 4]  # UV в JSON заданы в системе 16x16


FACES = ("north", "south", "east", "west", "up", "down")


def box(x0, y0, z0, x1, y1, z1, tiles, default=None):
    """tiles: {грань: (колонка, строка)}; default для остальных граней."""
    faces = {}
    for f in FACES:
        t = tiles.get(f, default)
        if t is None:
            continue
        faces[f] = {"uv": uv(t), "texture": "#0"}
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}


def display(grip_y=GRIP_Y):
    return {
        "gui": {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [1.15, 1.15, 1.15]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
        "fixed": {"rotation": [0, 90, -45], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
        "thirdperson_righthand": {"rotation": [0, -90, 35], "translation": [-2.3, 3.3, 0], "scale": [0.85, 0.85, 0.85]},
        "thirdperson_lefthand": {"rotation": [0, 90, -35], "translation": [2.3, 3.3, 0], "scale": [0.85, 0.85, 0.85]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.1, 2.0, 1.1], "scale": [0.7, 0.7, 0.7]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.1, 2.0, 1.1], "scale": [0.7, 0.7, 0.7]},
    }


def write(name, tex, elements):
    tex.save(os.path.join(TEX, name + ".png"))
    model = {
        "credit": "Сгенерировано tools/gen_weapon_art.py",
        "texture_size": [32, 32],
        "gui_light": "front",
        "textures": {"0": f"parkour:item/{name}", "particle": f"parkour:item/{name}"},
        "elements": elements,
        "display": display(),
    }
    with open(os.path.join(MOD, name + ".json"), "w", encoding="utf-8") as f:
        json.dump(model, f, ensure_ascii=False, indent=1)


def machete():
    rng = random.Random(1)
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    S, EDGE, SPINE, GOLD, WRAP, DARK = (0, 0), (1, 0), (2, 0), (3, 0), (0, 1), (1, 1)
    tile(img, *S, (118, 112, 134), rng, "steel")
    tile(img, *EDGE, (190, 186, 204), rng, "edge")
    tile(img, *SPINE, (66, 60, 80), rng)
    tile(img, *GOLD, (214, 170, 62), rng, "gold")
    tile(img, *WRAP, (82, 56, 40), rng, "wrap")
    tile(img, *DARK, (40, 32, 30), rng)
    all6 = lambda t: {f: t for f in FACES}
    el = [
        box(7, 0, 7.2, 9, 0.9, 8.8, all6(DARK)),                                   # навершие
        box(7.2, 0.9, 7.4, 8.8, 5.6, 8.6, all6(WRAP)),                              # рукоять
        box(6.2, 5.6, 7.2, 9.8, 6.6, 8.8, all6(GOLD)),                              # гарда
        box(7.0, 6.6, 7.5, 9.2, 11.6, 8.5, {"north": S, "south": S, "east": EDGE, "west": SPINE, "up": EDGE, "down": SPINE}),
        box(7.0, 11.6, 7.5, 9.8, 14.4, 8.5, {"north": S, "south": S, "east": EDGE, "west": SPINE, "up": EDGE, "down": SPINE}),
        box(7.4, 14.4, 7.6, 9.6, 15.5, 8.4, {"north": S, "south": S, "east": EDGE, "west": SPINE, "up": EDGE, "down": SPINE}),
        box(8.4, 15.5, 7.7, 9.4, 16.0, 8.3, {"north": S, "south": S, "east": EDGE, "west": SPINE, "up": EDGE, "down": SPINE}),
        box(6.8, 6.6, 7.3, 7.0, 14.4, 8.7, all6(SPINE)),                            # утолщённый обух
    ]
    write("machete", img, el)


def bat():
    rng = random.Random(2)
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    W, WD, TAPE, KNOB = (0, 0), (1, 0), (2, 0), (3, 0)
    tile(img, *W, (160, 110, 64), rng, "grain")
    tile(img, *WD, (112, 74, 44), rng, "grain")
    tile(img, *TAPE, (40, 34, 32), rng, "wrap")
    tile(img, *KNOB, (30, 26, 24), rng)
    all6 = lambda t: {f: t for f in FACES}
    el = [
        box(6.8, 0, 6.8, 9.2, 0.8, 9.2, all6(KNOB)),                                # набалдашник
        box(7.4, 0.8, 7.4, 8.6, 5.5, 8.6, all6(TAPE)),                              # обмотанная рукоять
        box(7.1, 5.5, 7.1, 8.9, 8.0, 8.9, {"up": W, "down": WD, "north": W, "south": WD, "east": WD, "west": W}),
        box(6.7, 8.0, 6.7, 9.3, 11.0, 9.3, {"up": W, "down": WD, "north": W, "south": WD, "east": WD, "west": W}),
        box(6.3, 11.0, 6.3, 9.7, 15.0, 9.7, {"up": W, "down": WD, "north": W, "south": WD, "east": WD, "west": W}),
        box(6.6, 15.0, 6.6, 9.4, 16.0, 9.4, {"up": W, "down": WD, "north": W, "south": WD, "east": WD, "west": W}),
    ]
    write("baseball_bat", img, el)


if __name__ == "__main__":
    machete()
    bat()
    print("готово:", os.path.abspath(RES))
