"""Generate MinuBank cat launcher icons (CI runs this; PNGs are not committed)."""
import os
from PIL import Image, ImageDraw

BASE = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")
DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

def draw(size):
    S = size / 64
    img = Image.new("RGBA", (size, size), (15, 118, 110, 255))
    d = ImageDraw.Draw(img, "RGBA")
    def P(pts): return [(x * S, y * S) for x, y in pts]
    cat, pink, dark = (255, 178, 107), (247, 168, 184), (51, 36, 26)
    d.polygon(P([(15, 26), (17, 9), (31, 18)]), fill=cat)
    d.polygon(P([(49, 26), (47, 9), (33, 18)]), fill=cat)
    d.polygon(P([(18.5, 22), (19.5, 14), (26, 18.5)]), fill=pink)
    d.polygon(P([(45.5, 22), (44.5, 14), (38, 18.5)]), fill=pink)
    d.ellipse([11 * S, 19 * S, 53 * S, 57 * S], fill=cat)
    for cx in (24.5, 39.5):
        d.ellipse([(cx - 2.7) * S, 34.3 * S, (cx + 2.7) * S, 39.7 * S], fill=dark)
        d.ellipse([(cx + 0.2) * S, 35.1 * S, (cx + 1.6) * S, 36.5 * S], fill=(255, 255, 255))
    d.polygon(P([(29.6, 43), (34.4, 43), (32, 46)]), fill=(229, 107, 140))
    for x1, y1, x2, y2 in [(8, 40, 17, 40), (9.5, 46, 18, 44.4), (56, 40, 47, 40), (54.5, 46, 46, 44.4)]:
        d.line([x1 * S, y1 * S, x2 * S, y2 * S], fill=(185, 138, 94), width=max(2, int(1.7 * S)))
    d.ellipse([34 * S, 34 * S, 62 * S, 62 * S], fill=(245, 166, 35), outline=(255, 255, 255), width=max(3, int(3 * S)))
    d.ellipse([41 * S, 41 * S, 55 * S, 55 * S], outline=(122, 77, 0), width=max(3, int(2.4 * S)))
    return img

for name, size in DENSITIES.items():
    folder = os.path.join(BASE, f"mipmap-{name}")
    os.makedirs(folder, exist_ok=True)
    icon = draw(size)
    icon.save(os.path.join(folder, "ic_launcher.png"))
    icon.save(os.path.join(folder, "ic_launcher_round.png"))
    draw(int(size * 1.59)).save(os.path.join(folder, "ic_launcher_foreground.png"))
print("icons generated")
