#!/usr/bin/env python3
"""Текстура металлической перекладины 16x16: tools/gen_bar_art.py"""
import os, random
from PIL import Image
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources",
                   "assets", "parkour", "textures", "block", "swing_bar.png")
rng = random.Random(7)
img = Image.new("RGBA", (16, 16))
for y in range(16):
    for x in range(16):
        base = 150 + (22 if y < 4 else -26 if y > 11 else 0)   # блик сверху, тень снизу
        n = rng.randint(-8, 8)
        if (x * 5 + y * 3) % 23 == 0: n -= 26                    # ржавые пятна
        r, g, b = base + n + (8 if n < -20 else 0), base - 2 + n - (4 if n < -20 else 0), base + 6 + n - (14 if n < -20 else 0)
        img.putpixel((x, y), (max(0, r), max(0, g), max(0, b), 255))
img.save(out)
