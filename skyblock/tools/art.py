"""Draws the dungeon blocks, monsters and armor: python3 tools/art.py [sheet.png] (needs Pillow).

These belong to the mod itself, not to the icon pack, so they show with the pack off too.
The monsters' box positions must match DungeonModels.java. To add a theme, add a line to THEMES.
"""
import json, math, os, random, sys
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "../src/main/resources")
A = os.path.join(OUT, "assets/soloskyblock")
#        main stone, dark stone, glow, cloth, bone/skin
THEMES = {
    "crypt": ("5d5870", "35313f", "8ff0a8", "3c3a52", "d8d0b4"),
    "frost": ("86aeca", "4d7598", "d8fbff", "3f6fa8", "b8dcee"),
    "overgrown": ("5f6b48", "38422b", "b4f04a", "3f5a2a", "7c9a52"),
    "inferno": ("4e2c2a", "2a1718", "ff8c2a", "6e241c", "33272a"),
    "void": ("33284e", "1c1530", "d070ff", "281a48", "4a3a78"),
}


def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def mul(c, f): return tuple(max(0, min(255, int(v * f))) for v in c) + (255,)
def new(w, h): return Image.new("RGBA", (w, h))


def save(path, img):
    path = os.path.join(A, "textures", path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def write(path, value):
    path = os.path.join(OUT, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f: json.dump(value, f)


# ---- Blocks ----
def bricks(name, t):
    main, dark, glow = (rgb(c) for c in t[:3])
    r, img = random.Random(name), new(16, 16)
    rows = {"frost": 8, "inferno": 5}.get(name, 4)
    for y in range(16):
        shift = (y // rows % 2) * 4
        for x in range(16):
            joint = y % rows == rows - 1 or (x + shift) % 8 == 7
            top = y % rows == 0 or (x + shift) % 8 == 0
            c = mul(dark, 0.9 + r.random() * 0.15) if joint else mul(main, (1.16 if top else 0.98) + r.random() * 0.12 - 0.06)
            img.putpixel((x, y), c)
    # A crack, frost, moss, embers or stars, depending on the theme.
    x, y = r.randrange(3, 13), 0
    if name in ("inferno", "crypt", "void"):
        while y < 16:
            if name != "crypt": img.putpixel((x % 16, y), mul(glow, 0.8 + r.random() * 0.3))
            else: img.putpixel((x % 16, y), mul(dark, 0.7))
            x += r.choice((-1, 0, 0, 1)); y += 1 if r.random() < 0.8 or name != "void" else 3
    else:
        for x in range(16):
            for y in range(r.randrange(1, 5)): img.putpixel((x, y), mul(glow if name == "frost" else rgb("5e9a34"), 0.8 + r.random() * 0.25))
    return img


def lamp(name, t):
    main, dark, glow = (rgb(c) for c in t[:3])
    img = new(16, 16)
    for y in range(16):
        for x in range(16):
            edge, d = min(x, y, 15 - x, 15 - y), abs(x - 7.5) + abs(y - 7.5)
            c = mul(dark, 1.1) if edge == 0 else mul(main, 1.1) if edge == 1 else mul(dark, 0.8) if edge == 2 or d > 8.5 else mul(glow, 1.25 - d * 0.06)
            img.putpixel((x, y), c)
    return img


def cube(name, texture, **more):
    write(f"assets/soloskyblock/blockstates/{name}.json", {"variants": {"": {"model": "soloskyblock:block/" + name}}})
    write(f"assets/soloskyblock/models/block/{name}.json", {"parent": "block/cube_all", "textures": {"all": "soloskyblock:block/" + texture}, **more})


def turned(name):
    """The same block in four directions, picked by where it stands, so that a big area doesn't show a pattern."""
    return [{"model": "soloskyblock:block/" + name, "y": y} for y in (0, 90, 180, 270)]


def box(a, b, texture="#all"):
    return {"from": a, "to": b, "faces": {f: {"texture": texture} for f in ("north", "south", "east", "west", "up", "down")}}


def rock(name, t):
    """Rough stone in the theme's colours: soft lumps with shallow cracks between them."""
    main = rgb(t[0])
    r, img = random.Random(name + "rock"), new(16, 16)
    lumps = [(r.randrange(16), r.randrange(16), 0.85 + r.random() * 0.4) for _ in range(9)]
    for y in range(16):
        for x in range(16):
            near = sorted((min(abs(x - a), 16 - abs(x - a)) ** 2 + min(abs(y - b), 16 - abs(y - b)) ** 2, a, b, f) for a, b, f in lumps)
            d, a, b, f = near[0]
            edge = near[1][0] - d < 4
            light = 1.14 if y < b else 0.92
            c = mul(main, 0.62 + r.random() * 0.06) if edge else mul(main, 0.8 * light + (f - 1) * 0.35 + r.random() * 0.06)
            img.putpixel((x, y), c)
    return img


sheet = []
names = []
for name, t in THEMES.items():
    for kind, draw in (("rock", rock), ("bricks", bricks), ("lamp", lamp)):
        n, img = f"{name}_{kind}", draw(name, t)
        save(f"block/{n}.png", img)
        sheet.append(img)
        names.append("soloskyblock:" + n)
        cube(n, n)
        write(f"assets/soloskyblock/models/item/{n}.json", {"parent": "soloskyblock:block/" + n})
        write(f"data/soloskyblock/loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
            {"type": "minecraft:item", "name": "soloskyblock:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


# ---- The hub: weathered blue stone and glowing plants ----
def decor(name):
    r, img = random.Random(name), new(16, 16)
    stone, moss, glow = rgb("8a9aae"), rgb("6f9a4c"), rgb("9ff0ff")
    if name in ("sky_stone", "mossy_sky_stone"):
        # Quiet, so that a whole cliff of it doesn't show a pattern. Close to Minecraft's own stone, which stands beside it.
        waves = [(r.randrange(1, 4), r.randrange(-3, 4), r.random() * 6.3) for _ in range(6)]
        for y in range(16):
            for x in range(16):
                v = sum(math.sin((x * a + y * b) * math.pi / 8 + c) for a, b, c in waves) / 6
                c = mul(rgb("7e8690"), (1.07 if v > 0.22 else 0.88 if v < -0.28 else 0.98) + r.random() * 0.07)
                if name[0] == "m" and v + r.random() * 0.25 > 0.02: c = mul(rgb("66803f"), 0.85 + v * 0.3 + r.random() * 0.2)
                img.putpixel((x, y), c)
    elif name in ("sky_bricks", "rune_stone"):
        for y in range(16):
            for x in range(16):
                joint = y % 8 == 7 or (x + y // 8 * 8) % 16 == 15
                img.putpixel((x, y), mul(rgb("565c64") if joint else rgb("808791"), 0.94 + r.random() * 0.1 + (0.1 if y % 8 == 0 and not joint else 0)))
        if name == "rune_stone":
            for y in range(16):
                for x in range(16):
                    edge = min(x, y, 15 - x, 15 - y)
                    img.putpixel((x, y), mul(rgb("565c64" if edge == 2 else "808791"), 0.94 + r.random() * 0.1 + (0.1 if edge == 0 else 0)))
            for x, y in ((7, 4), (8, 4), (6, 5), (9, 5), (5, 6), (10, 6), (5, 7), (10, 7), (6, 8), (9, 8), (7, 9), (8, 9), (7, 10), (8, 10), (7, 11), (8, 11), (7, 6), (8, 7)): img.putpixel((x, y), mul(rgb("8fd8e4"), 0.95 + r.random() * 0.1))
    elif name == "sky_path":
        # Big flat stones that fit together, close in colour to the bricks around them.
        lumps = [(2, 3, 1.0), (9, 1, 0.95), (14, 7, 1.03), (6, 9, 0.97), (12, 13, 1.0), (2, 13, 1.04)]
        for y in range(16):
            for x in range(16):
                near = sorted((math.hypot(min(abs(x - a), 16 - abs(x - a)), min(abs(y - b), 16 - abs(y - b))), f) for a, b, f in lumps)
                gap = near[1][0] - near[0][0] < 0.9
                img.putpixel((x, y), mul(rgb("6b6a64") if gap else rgb("8a8b8a"), near[0][1] * (0.96 + r.random() * 0.07)))
    elif name == "star_lantern":
        for y in range(16):
            for x in range(16):
                edge, d = min(x, y, 15 - x, 15 - y), abs(x - 7.5) * abs(y - 7.5) + max(abs(x - 7.5), abs(y - 7.5)) * 0.6
                img.putpixel((x, y), mul(rgb("6b4a2c"), 1.15 - y * 0.02) if edge == 0 or edge == 1 and (x in (1, 14)) == (y in (1, 14)) else mul(rgb("fff6c8"), 1) if d < 5 else mul(rgb("f4b860"), 1.2 - d * 0.014))
    elif name == "market_crate":
        for y in range(16):
            for x in range(16):
                edge = min(x, y, 15 - x, 15 - y)
                c = rgb("a87a48") if edge < 2 else rgb("8f6438") if y % 4 != 1 else rgb("5a3c20")
                img.putpixel((x, y), mul(c, 0.92 + r.random() * 0.14 - (0.25 if edge == 2 else 0)))
        for x in range(3, 13): img.putpixel((x, x), mul(rgb("a87a48"), 1.05)); img.putpixel((x + 1, x), mul(rgb("6e4a28"), 1))
    elif name == "sky_leaves":
        for y in range(16):
            for x in range(16):
                # Single small leaves: light on top, dark below, gaps between them.
                v = r.random()
                img.putpixel((x, y), mul(rgb("3f7f7c"), 0.8 + v * 0.25) if v > 0.3 else (0, 0, 0, 0))
        for _ in range(34):
            x, y, f = r.randrange(16), r.randrange(16), 0.85 + r.random() * 0.3
            for dx, dy, c in ((0, 0, "86c8b4"), (1, 0, "6fb5a5"), (0, 1, "579c92"), (1, 1, "478680")): img.putpixel(((x + dx) % 16, (y + dy) % 16), mul(rgb(c), f))
    else:
        rows = {"sky_bloom": ["................", "................", ".....oo.........", "....oooo..oo....", "...oowwoo.oooo..", "....oooo.oowoo..", ".....oo...ooo...", "......g....g....", ".oo...g...gg....", "oowo..gg..g.....", ".oo....g.gg.....", "..g..g.g.g..g...", "..gg.gg.gg.gg...", "...g..ggg.gg....", "...gg.ggggg.....", "....ggggg......."],
                "star_grass": ["................", "................", "..........t.....", "...t......t.....", "...t..t...g...t.", "...g..t..g...t..", "t...g..g.g...g..", ".t..g..g.g..g..t", ".g...g.g.g..g.t.", "..g..g.gg..g.g..", "..g..g.gg..g.g..", "...g.ggg..gg.g..", "...g..gg.gg.g...", "....g.gggg.gg...", "....gggggggg....", ".....gggggg....."],
                "glowcap": ["................", "................", "......oooo......", "....oowooooo....", "...ooooowoooo...", "...owoooooowo...", "...pppppppppp...", "......bbbb......", "......bbb...ooo.", "..oo...bb..owoo.", ".oooo..bb..pppp.", ".pppp..bbb..bb..", "..bb...bbb..bb..", "..bb..bbbb.bb...", "..bbb.bbbbbbb...", "...bbbbbbbb....."],
                "sky_crystal": ["................", ".......w........", "......wco.......", "......wco...w...", "......wcoo.wco..", "..w..wccoo.wco..", ".wco.wccoo.wco..", ".wco.wccoo.wcoo.", ".wccowccoowccoo.", ".wccowccoowccoo.", "..wcowccoowcoo..", "..wccwccoowcoo..", "...wcwccoowco...", "...wcwccoowoo...", "....wwccoooo....", ".....wccooo....."],
                "glow_vine": ["..g..gg...g..g..", "..g...g...g..g..", "..gg..g..gg..o..", "...g..gg.g..oyo.", "...g...g.g...o..", "..gg...g.gg..g..", "..o....g..g..g..", ".oyo..gg..g.....", "..o...g..gg.....", "..g...g..o......", "..g..gg.oyo.....", ".....g...o......", "....o....g......", "...oyo..........", "....o...........", "................"]}[name]
        tones = {"sky_bloom": {"o": "6fb2ff", "w": "fff2a8", "g": "3f8a5c"}, "star_grass": {"t": "c4ecc4", "g": "5d9660"}, "glowcap": {"o": "49c8d8", "w": "e8ffff", "p": "2a7f98", "b": "e4dcc4"},
                 "sky_crystal": {"w": "f0feff", "c": "9fe8ff", "o": "5aa8e8"}, "glow_vine": {"g": "3f8a5c", "o": "ffc860", "y": "fff6c8"}}[name]
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch != ".": img.putpixel((x, y), mul(rgb(tones[ch]), 0.93 + r.random() * 0.14))
    return img


for n in ("sky_stone", "mossy_sky_stone", "sky_bricks", "rune_stone", "sky_path", "star_lantern", "market_crate", "sky_leaves", "sky_bloom", "star_grass", "glowcap", "sky_crystal", "glow_vine"):
    img, plant = decor(n), n in ("sky_bloom", "star_grass", "glowcap", "sky_crystal", "glow_vine")
    save(f"block/{n}.png", img)
    sheet.append(img)
    cube(n, n)
    if plant: write(f"assets/soloskyblock/models/block/{n}.json", {"parent": "block/cross", "textures": {"cross": "soloskyblock:block/" + n}})
    if n in ("sky_stone", "mossy_sky_stone", "sky_path"): write(f"assets/soloskyblock/blockstates/{n}.json", {"variants": {"": turned(n)}})
    if n == "star_lantern": write(f"assets/soloskyblock/models/block/{n}.json", {"parent": "block/block", "textures": {"all": "soloskyblock:block/" + n, "particle": "#all"}, "elements": [
        {"from": [4, 0, 4], "to": [12, 9, 12], "faces": {f: {"texture": "#all", "uv": [0, 0, 16, 16]} for f in ("north", "south", "east", "west", "up", "down")}}, {"from": [3, 9, 3], "to": [13, 11, 13], "faces": {f: {"texture": "#all", "uv": [0, 0, 16, 1]} for f in ("north", "south", "east", "west", "up", "down")}},
        {"from": [7, 11, 7], "to": [9, 16, 9], "faces": {f: {"texture": "#all", "uv": [0, 0, 1, 5]} for f in ("north", "south", "east", "west")}}]})
    write(f"assets/soloskyblock/models/item/{n}.json", {"parent": "item/generated", "textures": {"layer0": "soloskyblock:block/" + n}} if plant else {"parent": "soloskyblock:block/" + n})
    write(f"data/soloskyblock/loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "soloskyblock:" + n}]}]})
write("data/minecraft/tags/block/mineable/pickaxe.json", {"values": names})

seal, spikes, pot, altar = new(16, 16), new(16, 16), new(16, 16), new(16, 16)
for y in range(16):
    for x in range(16):
        d = max(abs(x - 7.5), abs(y - 7.5))
        line = int(d) % 3 == 0
        seal.putpixel((x, y), (190, 110, 255, 215) if line else (90, 40, 170, 130))
        i, tip = x % 5, abs(x % 5 - 2)
        if x < 15 and y >= 2 + tip * 5: spikes.putpixel((x, y), mul(rgb("aeb4c4"), 1.2 - y * 0.045 - tip * 0.12))
        pot.putpixel((x, y), mul(rgb("b0683c"), 1.15 - y * 0.03) if y not in (4, 5, 11) else mul(rgb("f0c870"), 1) if (x + y) % 3 else mul(rgb("6e3a20"), 1))
        rune = d < 5.5 and (int(abs(x - 7.5) + abs(y - 7.5)) in (3, 6))
        altar.putpixel((x, y), mul(rgb("ffd860"), 1.1) if rune else mul(rgb("4a4668"), 1.25 if d > 7 else 0.95 + (x * 7 + y * 5) % 4 * 0.05))
for n, img in (("dungeon_seal", seal), ("dungeon_spikes", spikes), ("dungeon_pot", pot), ("blessing_altar", altar)):
    save(f"block/{n}.png", img)
    sheet.append(img)
    cube(n, n)
M = "assets/soloskyblock/models/block/"
write(M + "dungeon_spikes.json", {"parent": "block/block", "ambientocclusion": False, "textures": {"all": "soloskyblock:block/dungeon_spikes", "particle": "#all"}, "elements": [
    {"from": [0.5, 0, z], "to": [15.5, 9, z], "faces": {f: {"texture": "#all", "uv": [0, 2, 15, 16]} for f in ("north", "south")}} for z in (2, 6, 10, 14)]
    + [{"from": [x, 0, 0.5], "to": [x, 9, 15.5], "faces": {f: {"texture": "#all", "uv": [0, 2, 15, 16]} for f in ("east", "west")}} for x in (4, 12)]})
write(M + "dungeon_pot.json", {"parent": "block/block", "textures": {"all": "soloskyblock:block/dungeon_pot", "particle": "#all"}, "elements": [
    box([4, 0, 4], [12, 1, 12]), box([3, 1, 3], [13, 9, 13]), box([5, 9, 5], [11, 11, 11]), box([4, 11, 4], [12, 13, 12])]})
write(M + "blessing_altar.json", {"parent": "block/block", "textures": {"all": "soloskyblock:block/blessing_altar", "side": "soloskyblock:block/crypt_bricks", "particle": "#all"}, "elements": [
    box([1, 0, 1], [15, 3, 15], "#side"), box([4, 3, 4], [12, 10, 12], "#side"), box([1, 10, 1], [15, 13, 15])]})


# ---- Monsters ----
class Skin:
    def __init__(self, seed, h):
        self.img, self.eyes, self.r = new(64, h), new(64, h), random.Random(seed)

    def faces(self, u, v, w, h, d):
        return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
                "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}

    def box(self, uv, size, color, trim=None, cracks=0, glow=None):
        faces = self.faces(*uv, *size)
        for name, (fx, fy, w, h) in faces.items():
            for y in range(h):
                for x in range(w):
                    f = {"top": 1.2, "bottom": 0.6, "back": 0.9}.get(name, 1) * (1.08 - 0.3 * y / h) * (0.93 + self.r.random() * 0.14)
                    c = color
                    if trim and (y == h - 1 or y == 0): c, f = trim, f * 1.1
                    elif x in (0, w - 1) and w > 3: f *= 0.85
                    self.img.putpixel((fx + x, fy + y), mul(c, f))
            for _ in range(cracks if min(w, h) > 3 else 0):
                x, y = self.r.randrange(w), self.r.randrange(h // 2 + 1)
                for _ in range(self.r.randrange(3, 6)):
                    if 0 <= x < w and y < h: self.glow(fx + x, fy + y, glow)
                    x += self.r.choice((-1, 0, 1)); y += 1
        return faces

    def glow(self, x, y, c):
        self.img.putpixel((x, y), c + (255,))
        self.eyes.putpixel((x, y), c + (255,))

    def face(self, faces, rows, glow, dark):
        """Rows from the middle of the front: o glows, # is dark."""
        fx, fy, w, h = faces["front"]
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                at = (fx + (w - len(row)) // 2 + x, fy + h - len(rows) - 1 + y)
                if ch == "o": self.glow(*at, glow)
                elif ch == "#": self.img.putpixel(at, mul(dark, 0.5))

    def done(self, name):
        save(f"entity/{name}.png", self.img)
        save(f"entity/{name}_eyes.png", self.eyes)
        sheet.append(self.img)


FACES = {"crypt": ["##.  .##".replace(" ", "."), "#o....o#", "...##...", "........", ".#.##.#."], "frost": ["oo....oo", "#o....o#", "........", "..####.."],
         "overgrown": ["........", ".oo.oo..", ".oo.oo..", "...o....", ".######."], "inferno": ["o......o", "oo....oo", "........", "o.oooo.o", ".oooooo."],
         "void": ["...oo...", "..oooo..", "...oo...", "o......o", "........"]}
for name, t in THEMES.items():
    main, dark, glow, cloth, skin = (rgb(c) for c in t)
    gold = rgb("e8b848")
    for boss in (False, True):
        s = Skin(name + str(boss), 96 if boss else 64)
        cracks = 1 if name in ("inferno", "void", "frost") else 0
        body, trim = (cloth, gold) if boss else (cloth if name in ("crypt", "overgrown") else main, None)
        s.face(s.box((0, 0), (8, 8, 8), skin, glow=glow), FACES[name], glow, dark)
        chest = s.box((0, 16), (12, 12, 7), body, trim, cracks + boss, glow)
        if name == "crypt" and not boss:
            fx, fy, w, h = chest["front"]
            for y in (2, 4, 6, 8):
                for x in range(2, w - 2): s.img.putpixel((fx + x, fy + y), mul(skin, 0.9))
        s.box((38, 16), (5, 14, 5), skin if not boss else main, trim, cracks, glow)
        s.box((0, 36), (5, 10, 5), dark, trim, 0, glow)
        if name in ("inferno", "frost") or boss and name != "crypt": s.box((32, 0), (2, 5, 2), glow if name == "frost" else skin)
        if boss or name in ("frost", "inferno"): s.box((20, 36), (6, 3, 6), main if not boss else gold)
        s.box((44, 36), (3, 14, 3), dark if name != "crypt" else skin, None, 1, glow)
        if boss:
            crown = s.box((0, 64), (8, 3, 8), gold)
            for fx, fy, w, h in (crown[f] for f in ("front", "back", "left", "right")):
                for x in range(0, w): s.img.putpixel((fx + x, fy), gold + (255,) if x % 3 == 0 else (0, 0, 0, 0))
                s.glow(fx + 3, fy + 1, glow)
            for f in ("top", "bottom"):
                fx, fy, w, h = crown[f]
                for y in range(h):
                    for x in range(w): s.img.putpixel((fx + x, fy + y), (0, 0, 0, 0))
            cape = s.box((32, 64), (12, 16, 1), cloth, gold)
        s.done(("boss_" if boss else "brute_") + name)
    s = Skin("c" + name, 64)
    s.box((0, 0), (8, 6, 12), main, None, 1 + (name != "crypt"), glow)
    s.face(s.box((0, 18), (6, 5, 6), dark, glow=glow), ["o.oo.o", "......", "#.##.#"], glow, skin)
    s.box((24, 18), (2, 8, 2), skin)
    s.box((0, 30), (2, 2, 10), dark)
    s.box((32, 18), (1, 4, 10), glow if name in ("frost", "void") else skin)
    s.done("crawler_" + name)
    s = Skin("w" + name, 64)
    s.face(s.box((0, 0), (8, 8, 8), dark, None, 1, glow), ["o......o", "oo....oo", "........", "...oo..."], glow, dark)
    s.box((32, 0), (2, 6, 2), glow if name != "crypt" else skin)
    robe = s.box((0, 16), (6, 9, 6), cloth, None, 0, glow)
    for fx, fy, w, h in (robe[f] for f in ("front", "back", "left", "right")):
        for x in range(w):
            for y in range(h - s.r.randrange(1, 4), h): s.img.putpixel((fx + x, fy + y), (0, 0, 0, 0))
    s.done("wisp_" + name)


# ---- Armor: worn textures and item icons ----
ITEMS = {"helmet": ["................", "................", "................", "....mmmmmmmm....", "...mmmmggmmmm...", "...mmmmggmmmm...", "...mmddddddmm...", "...mmd....dmm...", "...mmd....dmm...", "...mm......mm...", "...mm......mm..."],
         "chestplate": ["................", "................", "..mmm......mmm..", ".mmmmm....mmmmm.", ".mmmmmmmmmmmmmm.", ".mm.mmmggmmm.mm.", ".mm.mmgggmmm.mm.", "....mmmggmmm....", "....mddddddm....", "....mmmmmmmm....", "....mmmmmmmm....", "....mddddddm....", "....mmmmmmmm...."],
         "leggings": ["................", "................", "....mmmmmmmm....", "....mddggddm....", "....mmmmmmmm....", "....mmm..mmm....", "....mmm..mmm....", "....mgm..mgm....", "....mmm..mmm....", "....mdm..mdm....", "....mmm..mmm....", "....mmm..mmm....", "....mmm..mmm...."],
         "boots": ["................", "................", "................", "................", "................", "...mmm....mmm...", "...mgm....mgm...", "...mmm....mmm...", "...mdm....mdm...", "..mmmm....mmmm..", ".mmmmm....mmmmm.", ".ddddd....ddddd."]}
tags = {}
for name, t in THEMES.items():
    main, dark, glow, cloth, skin = (rgb(c) for c in t)
    main = tuple(min(255, int(v * 1.25)) for v in main)
    for piece, rows in ITEMS.items():
        img = new(16, 16)
        at = lambda x, y: rows[y][x] if 0 <= x < 16 and 0 <= y < len(rows) else "."
        for y in range(16):
            for x in range(16):
                c = at(x, y)
                if c != ".":
                    f = 1.25 if at(x, y - 1) == "." or at(x - 1, y) == "." else 0.8 if at(x, y + 1) == "." or at(x + 1, y) == "." else 1
                    img.putpixel((x, y), mul({"m": main, "g": glow, "d": dark}[c], f))
                elif any(at(x + a, y + b) != "." for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))): img.putpixel((x, y), (22, 18, 34, 255))
        save(f"item/{name}_{piece}.png", img)
        sheet.append(img)
        write(f"assets/soloskyblock/models/item/{name}_{piece}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"soloskyblock:item/{name}_{piece}"}})
        tags.setdefault({"helmet": "head", "chestplate": "chest", "leggings": "leg", "boots": "foot"}[piece] + "_armor", []).append(f"soloskyblock:{name}_{piece}")
    for layer in (1, 2):
        s = Skin(name + str(layer), 32)
        if layer == 1:
            head = s.box((0, 0), (8, 8, 8), main, dark, 0, glow)
            fx, fy, w, h = head["front"]
            for y in range(3, 8):
                for x in range(1 if y < 6 else 2, 7 if y < 6 else 6): s.img.putpixel((fx + x, fy + y), (0, 0, 0, 0))
            for y in range(0, 3): s.glow(fx + 3, fy + y, glow); s.glow(fx + 4, fy + y, glow)
            x0, y0, w, h = head["bottom"]
            for y in range(h):
                for x in range(w): s.img.putpixel((x0 + x, y0 + y), (0, 0, 0, 0))
            chest = s.box((16, 16), (8, 12, 4), main, dark, 0, glow)
            fx, fy, w, h = chest["front"]
            for x, y in ((3, 3), (4, 3), (2, 4), (5, 4), (3, 5), (4, 5), (3, 4), (4, 4)): s.glow(fx + x, fy + y, glow)
            s.box((40, 16), (4, 12, 4), main, dark, 0, glow)
            for y in range(24, 32):
                for x in range(40, 56): s.img.putpixel((x, y), (0, 0, 0, 0))
            s.box((0, 16), (4, 12, 4), main, dark, 0, glow)
            for y in range(20, 26):
                for x in range(16): s.img.putpixel((x, y), (0, 0, 0, 0))
        else:
            s.box((16, 16), (8, 12, 4), dark, main, 0, glow)
            for y in range(20, 27):
                for x in range(16, 40): s.img.putpixel((x, y), (0, 0, 0, 0))
            s.box((0, 16), (4, 12, 4), main, dark, 0, glow)
            for y in range(28, 32):
                for x in range(16): s.img.putpixel((x, y), (0, 0, 0, 0))
        save(f"models/armor/{name}_layer_{layer}.png", s.img)
        sheet.append(s.img)
for tag, values in tags.items(): write(f"data/minecraft/tags/item/{tag}.json", {"values": values})

if len(sys.argv) > 1:
    out, x, y, row = Image.new("RGBA", (1500, 1700), (90, 110, 140, 255)), 0, 0, 0
    for img in sheet:
        k = 4 if img.width == 16 else 3
        big = img.resize((img.width * k, img.height * k), 0)
        if x + big.width > 1500: x, y, row = 0, y + row + 6, 0
        out.alpha_composite(big, (x, y)); x += big.width + 6; row = max(row, big.height)
    out.crop((0, 0, 1500, y + row)).save(sys.argv[1])
print(len(sheet), "pictures")
