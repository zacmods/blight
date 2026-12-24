"""Draws the Starshard textures (16x16, original art). Run: python3 tools/textures/starshard.py [palette]
To try another colour, add a palette and run it with that name. No Minecraft textures are used."""
import os, random, sys
from PIL import Image

# outline, deep, mid, light, core (white-hot)
PALETTES = {
    "gold":  ["#6b3205", "#d9820f", "#ffb81f", "#ffe36b", "#fffbe0"],
    "lime":  ["#1c4a08", "#3f9c10", "#7fe01f", "#c4ff5a", "#f6ffdc"],
    "azure": ["#07265e", "#0f5fd0", "#2b9dff", "#86d3ff", "#eefaff"],
}
OUT = os.path.join(os.path.dirname(__file__), "../../src/main/resources/assets/lightvsblight/textures/block")

def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)

def spike(im, pal, x, base, dx, h, w):
    """One crystal shard from (x, base) to a sharp tip dx across and h up: a bright left facet, a dark right one."""
    n = (dx * dx + h * h) ** 0.5
    ux, uy = dx / n, -h / n           # along the shard
    vx, vy = -uy, ux                  # across it, to the right
    for py in range(16):
        for px in range(16):
            rx, ry = px + 0.5 - x, py + 0.5 - base
            t, c = (rx * ux + ry * uy) / n, rx * vx + ry * vy
            if t < -0.05 or t > 1: continue
            half = w / 2 * (0.75 + 0.25 * min(1, t / 0.45) if t < 0.45 else (1 - t) / 0.55)
            if abs(c) > max(0.45, half): continue
            f = c / max(0.6, half)
            shade = 4 if t > 0.86 else 3 if f < -0.25 else 4 if f < 0.05 and t > 0.3 else 2 if f < 0.45 else 1
            if f > 0.7 and half > 1.2: shade = 0
            if t < 0.18: shade = max(0, shade - 1)
            im.putpixel((px, py), pal[shade])

def plant(pal, spikes):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for s in spikes: spike(im, pal, *s)
    return im

def block(pal):
    """Solid Starshard: big angular facets."""
    rng = random.Random(5)
    pts = [(rng.random() * 16, rng.random() * 16, rng.choice([1, 2, 2, 3, 3])) for _ in range(9)]
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            d = sorted((min(abs(x - a), 16 - abs(x - a)) + min(abs(y - b), 16 - abs(y - b)) * 0.8, c) for a, b, c in pts)
            c = d[0][1]
            if d[1][0] - d[0][0] < 0.7: c = min(4, c + 1)
            im.putpixel((x, y), pal[c])
    return im

def core(pal):
    """The Meteor Core: burnt rock with glowing cracks."""
    rng = random.Random(11)
    rock = [rgb(c) for c in ("#17151a", "#221f26", "#2e2a33", "#3a3540")]
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16): im.putpixel((x, y), rock[rng.choice([0, 1, 1, 2, 2, 3])])
    for x, y, dx in ((3, 0, 1), (12, 0, -1), (7, 6, 1)):
        for i in range(11):
            im.putpixel((x % 16, (y + i) % 16), pal[3 if i % 4 == 1 else 2])
            if i % 3 == 0: im.putpixel(((x + 1) % 16, (y + i) % 16), pal[1])
            x += rng.choice([0, dx, dx, 0, -dx])
    return im

def draw(name):
    pal = [rgb(c) for c in PALETTES[name]]
    return {
        "starshard_small": plant(pal, [(6, 16, -2, 4, 2.4), (9.5, 16, 2, 5, 2.8)]),
        "starshard_medium": plant(pal, [(6, 16, -4, 6, 2.8), (10, 16, 4, 5, 2.8), (8, 16, 0.5, 8.5, 3.6)]),
        "starshard_large": plant(pal, [(6, 16, -5, 7, 3.2), (10.5, 16, 5, 7, 3.2), (9.5, 16, 2, 10, 3.4), (7.2, 16, -1.2, 12, 4.2)]),
        "starshard_cluster": plant(pal, [(5.5, 16, -5.2, 6, 3.4), (11, 16, 4.8, 6, 3.4), (6, 16, -3.6, 11.5, 3.8), (10.3, 16, 3.4, 11, 4), (8, 16, 0.3, 16, 5.4)]),
        "starshard_block": block(pal),
        "meteor_core": core(pal),
    }

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for n, im in draw(sys.argv[1] if len(sys.argv) > 1 else "gold").items(): im.save(os.path.join(OUT, n + ".png"))
