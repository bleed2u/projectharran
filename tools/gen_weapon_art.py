#!/usr/bin/env python3
"""Рисует текстуры оружия 16x16 (мачете и бита). Рукоять в левом нижнем углу, остриё справа вверху.
Хват в коде рассчитан на пиксель (2.5, 13.5): MeleeRenderer.GRIP. Запуск: python tools/gen_weapon_art.py"""
import os
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources",
                   "assets", "parkour", "textures", "item")
os.makedirs(OUT, exist_ok=True)


def px(img, pts, c):
    for x, y in pts:
        if 0 <= x < 16 and 0 <= y < 16:
            img.putpixel((x, y), c + (255,))


def machete():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    steel, hi, lo, edge = (112, 106, 128), (176, 170, 192), (70, 64, 86), (214, 210, 224)
    # клинок: диагональ от (5,10) до (14,1), толщина 2-3 пикселя, остриё сужается
    for i in range(10):
        x, y = 5 + i, 10 - i
        px(im, [(x, y)], steel)
        px(im, [(x, y - 1)], hi)          # режущая кромка сверху-слева
        if i < 8:
            px(im, [(x + 1, y)], lo)      # обух
        if i < 3:
            px(im, [(x - 1, y + 1)], lo)
    px(im, [(14, 1)], edge)
    px(im, [(13, 2), (12, 3)], edge)
    px(im, [(14, 0), (15, 1)], hi)
    # гарда
    gold, gold_lo = (222, 178, 66), (150, 112, 36)
    px(im, [(3, 10), (4, 11), (5, 12)], gold)
    px(im, [(4, 10), (5, 11)], gold_lo)
    # рукоять с обмоткой
    wood, wrap = (86, 58, 40), (52, 36, 28)
    px(im, [(3, 12), (2, 13), (1, 14)], wood)
    px(im, [(2, 12), (3, 13), (2, 14)], wrap)
    px(im, [(4, 12), (1, 13)], wrap)
    px(im, [(0, 15)], (44, 32, 26))
    im.save(os.path.join(OUT, "machete.png"))


def bat():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    wood, hi, lo, dark = (152, 104, 60), (196, 146, 88), (106, 70, 42), (44, 36, 32)
    # рукоять в изоляции: тонкая, потом расширение к бойку
    px(im, [(1, 14), (2, 13)], dark)
    px(im, [(0, 15), (3, 12)], (30, 24, 22))
    px(im, [(4, 11), (5, 10)], wood)
    px(im, [(4, 12), (5, 11)], lo)
    px(im, [(6, 9), (7, 8), (8, 7)], wood)
    px(im, [(5, 9), (6, 8), (7, 7), (9, 7)], lo)
    px(im, [(6, 10), (7, 9)], lo)
    px(im, [(9, 6), (10, 5), (11, 4), (12, 3), (13, 2)], wood)
    px(im, [(8, 6), (9, 5), (10, 4), (11, 3), (12, 2)], hi)
    px(im, [(10, 6), (11, 5), (12, 4), (13, 3), (14, 2)], lo)
    px(im, [(10, 7), (11, 6), (12, 5), (13, 4), (14, 3)], lo)
    px(im, [(13, 1), (14, 1)], hi)
    px(im, [(14, 1), (15, 2)], lo)
    px(im, [(13, 1)], hi)
    px(im, [(8, 8), (9, 8)], lo)
    im.save(os.path.join(OUT, "baseball_bat.png"))


if __name__ == "__main__":
    machete()
    bat()
    print("готово:", os.path.abspath(OUT))
