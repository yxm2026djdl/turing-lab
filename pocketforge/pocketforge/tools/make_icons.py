"""Generates the default launcher icons bundled with the IDE (used by new projects)."""
from PIL import Image, ImageDraw
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "templates")
SIZE = 192
S = 4  # supersampling


def rounded_icon(bg_top, bg_bottom, glyph_color, accent):
    w = SIZE * S
    img = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    # vertical gradient
    grad = Image.new("RGBA", (1, w))
    for y in range(w):
        t = y / (w - 1)
        grad.putpixel((0, y), (
            int(bg_top[0] + (bg_bottom[0] - bg_top[0]) * t),
            int(bg_top[1] + (bg_bottom[1] - bg_top[1]) * t),
            int(bg_top[2] + (bg_bottom[2] - bg_top[2]) * t),
            255,
        ))
    grad = grad.resize((w, w))
    mask = Image.new("L", (w, w), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, w - 1], radius=int(w * 0.22), fill=255)
    img.paste(grad, (0, 0), mask)

    d = ImageDraw.Draw(img)
    # "</>" glyph made of strokes
    lw = int(w * 0.062)
    d.line([(w * 0.40, w * 0.34), (w * 0.26, w * 0.50), (w * 0.40, w * 0.66)],
           fill=glyph_color, width=lw, joint="curve")
    d.line([(w * 0.60, w * 0.34), (w * 0.74, w * 0.50), (w * 0.60, w * 0.66)],
           fill=glyph_color, width=lw, joint="curve")
    # slash
    d.line([(w * 0.545, w * 0.30), (w * 0.455, w * 0.70)], fill=accent, width=int(lw * 0.85))
    # accent dot
    r = w * 0.055
    d.ellipse([w * 0.28 - r, w * 0.70 - r, w * 0.28 + r, w * 0.70 + r], fill=accent)

    return img.resize((SIZE, SIZE), Image.LANCZOS)


VARIANTS = [
    ((0x23, 0x3B, 0x57), (0x0D, 0x14, 0x1F), (0xFF, 0xFF, 0xFF), (0xFF, 0x6B, 0x35)),  # 深蓝 + 橙
    ((0x2B, 0x2A, 0x55), (0x12, 0x10, 0x28), (0xFF, 0xFF, 0xFF), (0x4D, 0xA3, 0xFF)),  # 紫 + 蓝
    ((0x0E, 0x3B, 0x2E), (0x06, 0x18, 0x13), (0xFF, 0xFF, 0xFF), (0x3F, 0xB9, 0x50)),  # 墨绿 + 绿
    ((0x3A, 0x22, 0x2E), (0x17, 0x0C, 0x12), (0xFF, 0xFF, 0xFF), (0xE3, 0xB3, 0x41)),  # 酒红 + 金
]

os.makedirs(OUT, exist_ok=True)
for i, v in enumerate(VARIANTS, start=1):
    img = rounded_icon(*v)
    path = os.path.join(OUT, "icon%d.png" % i)
    img.save(path, "PNG", optimize=True)
    print(path, img.size, os.path.getsize(path), "bytes")
