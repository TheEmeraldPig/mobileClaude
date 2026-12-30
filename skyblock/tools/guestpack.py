"""Makes what the server's resource pack for players without the mod needs on top of the mod's own pictures:
python3 tools/guestpack.py (needs Pillow and a built project, for Minecraft's own item models). tools/guestpack.sh zips it.
Run it after tools/art.py, tools/icons.py or a change to DungeonModels. The monsters' boxes must match DungeonModels.java.
"""
import glob, json, math, os, shutil, zipfile
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "guestpack")
RES = os.path.join(HERE, "../src/main/resources")
ICONS = os.path.join(RES, "resourcepacks/skyblock_icons/assets/soloskyblock/textures/item")
THEMES = ("crypt", "frost", "overgrown", "inferno", "void")
PIECES = ("helmet", "chestplate", "leggings", "boots")
# Items that stay what they are, so that cooldowns and swings look right. All other icons are shown on paper.
HELD = ("diamond_sword", "netherite_sword", "iron_sword", "golden_sword", "iron_axe", "iron_hoe", "breeze_rod", "blaze_rod", "lightning_rod",
        "feather", "recovery_compass", "ghast_tear", "echo_shard")
LINES = [f"line_{m}" for m in range(32)]
vanilla = zipfile.ZipFile(glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar"))[0])
shutil.rmtree(OUT, ignore_errors=True)


def write(path, value, root=OUT):
    path = os.path.join(root, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f: json.dump(value, f)


# ---- Monsters: every moving part is an item model ----
def cuboid(uv, at, size, h, grow=0, mirror=False, turn=None):
    """A box as DungeonModels has it. Item models count from a corner, with the pivot at 8, 8, 8."""
    (u, v), (x, y, z), (w, hh, d) = uv, at, size
    f = lambda a, b, c, e: [a / 4, b * 16 / h, c / 4, e * 16 / h]
    right, left = f(u, v + d, u + d, v + d + hh), f(u + d + w, v + d, u + 2 * d + w, v + d + hh)
    front, back = f(u + d, v + d, u + d + w, v + d + hh), f(u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + hh)
    top, bottom = f(u + d + w, v + d, u + d, v), f(u + d + 2 * w, v, u + d + w, v + d)
    if mirror:
        right, left = left, right
        right, left, front, back, top, bottom = ([b[2], b[1], b[0], b[3]] for b in (right, left, front, back, top, bottom))
    e = {"from": [8 - x - w - grow, 8 - y - hh - grow, 8 + z - grow], "to": [8 - x + grow, 8 - y + grow, 8 + z + d + grow],
         "faces": {k: {"uv": b, "texture": "#0", "tintindex": 0} for k, b in
                   (("north", front), ("south", back), ("east", right), ("west", left), ("up", top), ("down", bottom))}}
    if turn:
        axis, angle, origin = turn
        e["rotation"] = {"origin": [8 - origin[0], 8 - origin[1], 8 + origin[2]], "axis": axis, "angle": angle}
    return e


def shifted(at, by): return tuple(a + b for a, b in zip(at, by))


def walker(h, boss):
    b = lambda *a, **k: cuboid(*a[:3], h, **k)
    head = [b((0, 0), (-4, -8, -4), (8, 8, 8)),
            b((32, 0), (-4.5, -11, -1), (2, 5, 2), turn=("z", -22.5, (-3.5, -6, 0))), b((32, 0), (2.5, -11, -1), (2, 5, 2), mirror=True, turn=("z", 22.5, (3.5, -6, 0)))]
    # The club points forward, a little upwards.
    club = cuboid((44, 36), (-4, 9.5, -15), (3, 3, 14), h, turn=("x", 0, (0, 0, 0)))
    u, v = 44, 36
    side = [u / 4, (v + 3) * 16 / h, (u + 3) / 4, (v + 17) * 16 / h]
    for name, face in club["faces"].items():
        if name in ("north", "south"): face["uv"] = [(u + 3) / 4, v * 16 / h, (u + 6) / 4, (v + 3) * 16 / h]
        else: face.update(uv=side, rotation=90 if name in ("east", "west") else 0)
    del club["rotation"]
    parts = {"head": head, "body": [b((0, 16), (-6, 0, -3.5), (12, 12, 7))],
             "right_arm": [b((38, 16), (-5, -2, -2.5), (5, 14, 5)), b((20, 36), (-5.5, -3, -3), (6, 3, 6)), club],
             "left_arm": [b((38, 16), (0, -2, -2.5), (5, 14, 5), mirror=True), b((20, 36), (-0.5, -3, -3), (6, 3, 6))],
             "right_leg": [b((0, 36), (-2.5, 0, -2.5), (5, 10, 5))], "left_leg": [b((0, 36), (-2.5, 0, -2.5), (5, 10, 5), mirror=True)]}
    if boss:
        head.append(b((0, 64), (-4, -10, -4), (8, 3, 8), grow=0.6))
        parts["cape"] = [b((32, 64), (-6, 0, 0), (12, 16, 1))]
    return parts


def crawler(h):
    b = lambda *a, **k: cuboid(*a[:3], h, **k)
    leg = lambda i: b((24, 18), ((2.5 if i % 2 == 0 else -4.5), 1, (i // 2 - 1) * 4 - 1), (2, 8, 2), turn=("z", 22.5 if i % 2 else -22.5, (3.5 if i % 2 == 0 else -3.5, 1, 0)))
    return {"body": [b((0, 0), (-4, -3, -6), (8, 6, 12)), b((32, 18), (-0.5, -7, -5), (1, 4, 10)), b((0, 30), (-1, -2, 5), (2, 2, 10), turn=("x", 22.5, (0, -1, 5)))],
            "head": [b((0, 18), (-3, -2.5, -6), (6, 5, 6))], "legs_a": [leg(i) for i in (0, 3, 4)], "legs_b": [leg(i) for i in (1, 2, 5)]}


def wisp(h):
    b = lambda *a, **k: cuboid(*a[:3], h, **k)
    return {"head": [b((0, 0), (-4, -8, -4), (8, 8, 8))], "robe": [b((0, 16), (-3, 0, -3), (6, 9, 6))],
            "ring": [b((32, 0), at, (2, 6, 2)) for at in ((-1, -3, -8), (-1, -3, 6), (-8, -3, -1), (6, -3, -1))]}


numbers, armor, parts, sprites = {}, {}, {}, []
number = lambda name: numbers.setdefault(name, len(numbers) + 1)
for kind, make, h in (("brute", lambda h: walker(h, False), 64), ("boss", lambda h: walker(h, True), 96), ("crawler", crawler, 64), ("wisp", wisp, 64)):
    for theme in THEMES:
        texture = f"soloskyblock:entity/{kind}_{theme}"
        sprites.append(texture)
        for part, elements in make(h).items():
            name = f"{kind}_{theme}_{part}"
            write(f"assets/soloskyblock/models/item/mob/{name}.json", {"textures": {"0": texture, "particle": texture}, "elements": elements})
            parts[name] = number("mob/" + name)
write("assets/minecraft/atlases/blocks.json", {"sources": [{"type": "single", "resource": s} for s in sprites]})

# ---- Items ----
icons = sorted(f[:-4] for f in os.listdir(ICONS) if f.endswith(".png"))
CUBES = ["sky_stone", "mossy_sky_stone", "sky_bricks", "rune_stone", "sky_path", "market_crate"]
PLANTS = ["sky_bloom", "star_grass", "glowcap", "sky_crystal", "glow_vine"]
blocks = [f"{t}_{k}" for t in THEMES for k in ("bricks", "rock", "lamp")] + CUBES + PLANTS + ["sky_leaves", "star_lantern"]
for i in icons + blocks + ["filler"] + LINES: number(i)
write("assets/soloskyblock/models/item/filler.json", {"textures": {}, "elements": []})
for m in range(32):
    # The lines between quests. The numbers are Quests' mask: which sides it goes to, and whether it is lit.
    img = Image.new("RGBA", (18, 18))
    c = (95, 235, 130, 255) if m & 16 else (90, 110, 150, 255)
    ImageDraw.Draw(img).rectangle((8, 8, 9, 9), fill=c)
    for bit, area in ((1, (0, 8, 8, 9)), (2, (9, 8, 17, 9)), (4, (8, 0, 9, 8)), (8, (8, 9, 9, 17))):
        if m & bit: ImageDraw.Draw(img).rectangle(area, fill=c)
    os.makedirs(f"{OUT}/assets/soloskyblock/textures/item", exist_ok=True)
    img.save(f"{OUT}/assets/soloskyblock/textures/item/line_{m}.png")
    write(f"assets/soloskyblock/models/item/line_{m}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"soloskyblock:item/line_{m}"},
        "display": {"gui": {"scale": [1.125, 1.125, 1.125]}}})


def models(item, names):
    base = json.loads(vanilla.read(f"assets/minecraft/models/item/{item}.json"))
    base.setdefault("overrides", []).extend({"predicate": {"custom_model_data": numbers[n]}, "model": "soloskyblock:item/" + n} for n in sorted(names, key=numbers.get))
    write(f"assets/minecraft/models/item/{item}.json", base)


models("paper", icons + blocks + ["filler"] + LINES)
models("leather_horse_armor", ["mob/" + p for p in parts])
for i in HELD: models(i, [n for n in icons if n.startswith(("relic_", "gear_", "wand_"))])
for p in PIECES:
    for t in THEMES: number(f"{t}_{p}")
    models("netherite_" + p, [f"{t}_{p}" for t in THEMES])

# ---- Worn armor: an armor trim that covers everything ----
trims = []
for t in THEMES:
    write(f"data/soloskyblock/trim_pattern/{t}.json", {"asset_id": "soloskyblock:" + t, "decal": False, "description": {"text": t}, "template_item": "minecraft:paper"}, RES)
    for layer, name in ((1, t), (2, t + "_leggings")):
        path = f"trims/models/armor/{name}_dungeon"
        os.makedirs(f"{OUT}/assets/soloskyblock/textures/trims/models/armor", exist_ok=True)
        img = Image.open(f"{RES}/assets/soloskyblock/textures/models/armor/{t}_layer_{layer}.png").convert("RGBA")
        # The netherite armor below is a bit bigger: cover what would stick out with the colour of the nearest pixel.
        below = Image.open(vanilla.open(f"assets/minecraft/textures/models/armor/netherite_layer_{layer}.png")).convert("RGBA")
        filled = [(x, y) for y in range(32) for x in range(64) if img.getpixel((x, y))[3]]
        full = img.copy()
        for y in range(32):
            for x in range(64):
                if below.getpixel((x, y))[3] and not img.getpixel((x, y))[3]:
                    c = img.getpixel(min(filled, key=lambda f: abs(f[0] - x) * 3 + abs(f[1] - y)))
                    full.putpixel((x, y), tuple(int(v * 0.85) for v in c[:3]) + (255,))
        full.save(f"{OUT}/assets/soloskyblock/textures/{path}.png")
        trims.append({"type": "single", "resource": "soloskyblock:" + path})
write("data/soloskyblock/trim_material/dungeon.json", {"asset_name": "dungeon", "description": {"text": "Dungeon"}, "ingredient": "minecraft:paper", "item_model_index": 0}, RES)
write("assets/minecraft/atlases/armor_trims.json", {"sources": trims})

# ---- Blocks: states that Minecraft never uses, or that look like another one ----
note = [f"{t}_{k}" for t in THEMES for k in ("bricks", "rock", "lamp")] + CUBES
write("assets/minecraft/blockstates/note_block.json", {"multipart": [
    {"when": {"OR": [{"instrument": "|".join(("harp", "basedrum", "snare", "hat", "bass", "flute", "bell", "guitar", "chime", "xylophone", "iron_xylophone", "cow_bell",
        "didgeridoo", "bit", "banjo", "pling", "zombie", "skeleton", "creeper", "dragon", "wither_skeleton", "piglin"))},
        {"powered": "false"}, {"note": "|".join(str(i) for i in range(len(note), 25))}]}, "apply": {"model": "minecraft:block/note_block"}}]
    + [{"when": {"instrument": "custom_head", "powered": "true", "note": str(i)}, "apply": [{"model": "soloskyblock:block/" + n, "y": y} for y in ((0, 90, 180, 270) if n in ("sky_stone", "mossy_sky_stone", "sky_path") else (0,))]} for i, n in enumerate(note)]})
ours = {1: "dungeon_seal", 2: "dungeon_pot", 3: "blessing_altar", 4: "sky_leaves", 5: "star_lantern"}
write("assets/minecraft/blockstates/azalea_leaves.json", {"variants": {f"distance={d},persistent={p}": {"model": f"soloskyblock:block/{ours[d]}" if d in ours and p == "false" else "minecraft:block/azalea_leaves"}
    for d in range(1, 8) for p in ("true", "false")}})
write("assets/minecraft/blockstates/sugar_cane.json", {"variants": {f"age={a}": {"model": "soloskyblock:block/dungeon_spikes" if a == 15 else "soloskyblock:block/" + PLANTS[14 - a] if a > 14 - len(PLANTS) else "minecraft:block/sugar_cane"} for a in range(16)}})

# ---- The menu window: a letter of a font as big as the chest window ----
panel = Image.new("RGBA", (176, 222), (12, 18, 36, 255))
d = ImageDraw.Draw(panel)
d.rectangle((0, 0, 175, 221), outline=(60, 170, 235, 255))
d.rectangle((1, 1, 174, 220), outline=(18, 60, 110, 255))
d.line((8, 16, 167, 16), fill=(60, 100, 150, 255))
for y in [18 + 18 * r for r in range(6)] + [140, 158, 176, 198]:
    for c in range(9):
        x = 8 + 18 * c
        d.rectangle((x - 1, y - 1, x + 16, y + 16), fill=(22, 34, 62, 255), outline=(38, 62, 104, 255))
d.rectangle((7, 127, 168, 137), fill=(120, 150, 190, 255))
os.makedirs(f"{OUT}/assets/soloskyblock/textures/font", exist_ok=True)
panel.save(f"{OUT}/assets/soloskyblock/textures/font/menu.png")
write("assets/soloskyblock/font/menu.json", {"providers": [
    {"type": "bitmap", "file": "soloskyblock:font/menu.png", "ascent": 13, "height": 222, "chars": ["\ue000"]},
    {"type": "space", "advances": {"\ue001": -8, "\ue002": -169}}]})
write("pack.mcmeta", {"pack": {"pack_format": 34, "description": "Solo Skyblock for players without the mod"}})
write("guest_pack.json", {"numbers": numbers, "held": ["minecraft:" + i for i in HELD], "note": note, "cane": PLANTS}, RES)
print(len(numbers), "models")
