"""Draws the resource pack: python3 tools/icons.py (needs Pillow). Add an icon with one line below.

Shapes, separated by ';': r = box, e = ellipse, p = polygon, l = line (last number is the width).
Outline and shading are added by themselves. The name is what Text.look() asks for.
"""
import json, os, sys
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(__file__), "../src/main/resources/resourcepacks/skyblock_icons")
C = dict(gold="f2b632", y="ffe880", red="d94343", green="4fa84a", lime="8ee04e", blue="3f7fe0", sky="6cc8f0", purple="8c4fe0",
         pink="ee86cc", white="f4f4f4", gray="9aa0ac", dark="4c5060", black="20222c", brown="8a5a32", tan="c99a5e", orange="f0802e",
         cyan="3fd0c8", bone="e8dfc4", night="33244f")
STAR = "p 7.5 1 9.5 5.5 14 6 10.5 9 12 14 7.5 11 3 14 4.5 9 1 6 5.5 5.5 {0}"
KEY = "e 1 1 8 8 {0}; e 3 3 6 6 -; l 7 7 13 13 {0} 2; l 11 11 13 9 {0} 2; l 9 9 11 7 {0} 1"
CRATE = "r 1 3 14 13 {0}; r 1 7 14 7 black; r 3 3 3 13 {1}; r 12 3 12 13 {1}; r 6 5 9 10 gold; r 7 7 8 8 black"
GATE = "r 1 1 14 14 dark; e 3 2 12 16 {0}; e 5 4 10 14 {1}; e 7 7 8 11 white"
CHIP = "r 2 2 13 13 {0}; r 4 4 11 11 black; r 1 4 1 4 gold; r 1 7 1 8 gold; r 1 11 1 11 gold; r 14 4 14 4 gold; r 14 7 14 8 gold; r 14 11 14 11 gold; "
BOT = "r 7 1 8 3 {0}; r 2 4 13 12 {0}; r 3 6 12 9 black; r 4 7 5 8 {1}; r 10 7 11 8 {1}; r 5 11 10 11 dark; r 4 13 11 14 gray"
SWORD = "l 6 9 13 2 {0} 2; l 3 7 8 12 {1} 2; l 2 13 5 10 brown 2"
PICK = "l 3 13 10 6 brown 2; p 4 2 9 1 14 6 13 11 11 7 8 4 {0}"
BOLT = "p 9 1 3 8 7 8 5 14 12 6 8 6 {0}"
HEART = "e 1 2 8 8 {0}; e 7 2 14 8 {0}; p 1 6 14 6 7.5 14 {0}; r 4 4 5 5 white"
CLOVER = "e 3 1 7 5 {0}; e 8 1 12 5 {0}; e 2 5 7 10 {0}; e 8 5 13 10 {0}; l 8 8 10 14 green 1"
BOOK = "r 2 2 12 13 {0}; r 4 11 13 12 bone; r 5 4 10 8 {1}"
FLASK = "r 6 1 9 2 brown; r 6 3 9 5 white; e 2 5 13 14 {0}; r 4 7 5 9 white"
COIN = "e 2 2 13 13 gold; e 4 4 11 11 y; r 7 5 8 10 gold"
ICONS = {
    # Menu buttons
    "shop": "r 2 7 13 13 tan; r 1 2 14 6 red; r 4 2 5 6 white; r 9 2 10 6 white; r 3 9 6 13 brown; r 8 9 12 11 sky",
    "crates": CRATE.format("purple", "pink"), "upgrades": "p 7.5 1 14 8 1 8 lime; r 5 8 10 13 lime",
    "quests": "r 3 1 12 14 bone; r 1 1 3 3 tan; r 12 12 14 14 tan; r 5 4 10 4 brown; r 5 7 10 7 brown; r 5 10 8 10 brown",
    "sell": "e 1 5 9 13 gold; e 3 7 7 11 y; r 10 2 13 7 lime; r 8 4 14 5 lime", "wallet": COIN, "coins": COIN,
    "daily": "r 2 7 13 13 red; r 1 4 14 7 red; r 7 4 8 13 gold; e 3 1 7 4 gold; e 8 1 12 4 gold",
    "island": "p 2 9 13 9 8 14 brown; e 1 6 14 10 green; r 10 4 10 7 brown; e 7 1 13 5 lime",
    "robots": BOT.format("gray", "sky"), "level": STAR.format("sky"), "dungeon": GATE.format("purple", "pink"),
    "sidebar": "r 1 2 14 13 black; r 3 4 12 5 sky; r 3 7 9 7 white; r 3 9 11 9 gold; r 3 11 7 11 lime",
    "settings": "r 7 1 8 14 gray; r 1 7 14 8 gray; l 3 3 12 12 gray 2; l 12 3 3 12 gray 2; e 3 3 12 12 gray; e 6 6 9 9 black",
    "controls": "r 1 3 14 13 gray; r 3 4 12 10 white; l 6 5 6 9 black 1; l 9 5 7 7 black 1; l 7 7 9 9 black 1",
    "home": "p 7.5 1 14 7 1 7 red; r 3 7 12 13 tan; r 6 9 9 13 brown", "sethome": "r 3 1 4 14 brown; p 5 2 13 5 5 8 red",
    "measure": "r 1 5 14 11 y; r 3 5 3 8 brown; r 6 5 6 7 brown; r 9 5 9 8 brown; r 12 5 12 7 brown",
    "back": "p 1 7.5 7 2 7 13 red; r 7 6 14 9 red", "left": "p 2 7.5 11 1 11 14 gold", "right": "p 13 7.5 4 1 4 14 gold",
    "minus": "r 2 6 13 9 red", "plus": "r 6 2 9 13 lime; r 2 6 13 9 lime", "done": "l 2 8 6 12 lime 3; l 6 12 13 4 lime 3",
    "locked": "e 4 1 11 9 gray; e 6 3 9 9 -; r 3 7 12 14 gold; r 7 9 8 12 black",
    "reset": "r 2 4 13 13 red; r 2 7 13 10 white; l 8 4 11 1 brown 1; r 12 1 12 1 gold", "key": KEY.format("gold"),
    "chest": "r 1 3 14 13 tan; r 1 7 14 7 brown; r 7 6 8 9 gray", "take": "p 7.5 10 13 5 2 5 sky; r 6 1 9 5 sky; r 1 12 14 14 gray",
    "pickup": "p 7.5 1 13 6 2 6 orange; r 6 6 9 10 orange; r 1 12 14 14 gray", "range": "e 1 1 14 14 red; e 3 3 12 12 white; e 5 5 10 10 red; r 7 7 8 8 white",
    "pointer": "p 7.5 13 13 5 2 5 gold", "pointer_up": "p 7.5 2 13 10 2 10 gold", "booster": FLASK.format("pink"),
    "spawner": "r 1 1 14 14 dark; r 3 3 6 6 black; r 9 3 12 6 black; r 3 9 6 12 black; r 9 9 12 12 black; e 5 5 10 10 orange; r 7 7 8 8 y",
    "hub": "r 1 11 14 14 gray; r 3 5 4 10 tan; r 11 5 12 10 tan; p 7.5 1 14 5 1 5 red; r 6 7 9 10 sky", "ranks": "r 2 5 13 11 tan; e 3 7 5 9 black; r 7 7 11 7 brown; r 7 9 10 9 brown",
    "rank_member": "e 5 1 10 6 gray; e 2 8 13 18 gray", **{"rank_" + n: f"p 1 4 4 8 7.5 2 11 8 14 4 12 13 3 13 {c}; r 3 12 12 13 {c}; e 6 8 9 11 white" for n, c in (("vip", "lime"), ("mvp", "sky"), ("elite", "pink"), ("legend", "gold"))},
    "profiles": "e 1 2 5 6 gray; e 0 7 6 14 gray; e 10 2 14 6 gray; e 9 7 15 14 gray; e 5 1 10 6 y; e 3 7 12 16 sky",
    "team": "e 2 3 6 7 sky; e 0 8 8 18 sky; e 9 3 13 7 pink; e 7 8 15 18 pink", "visit": "e 1 1 10 10 brown; e 3 3 8 8 sky; l 9 9 13 13 brown 2",
    "gems": "p 7.5 1 13 5 11 13 7.5 15 4 13 2 5 purple; p 7.5 3 10 6 7.5 12 5 6 pink; r 6 5 7 6 white", "types": "p 1 6 7 6 4 9 brown; e 1 3 7 6 green; p 8 8 14 8 11 11 orange; e 8 5 14 8 y; p 2 13 8 13 5 15 gray; e 2 10 8 13 white",
    "pshop": "r 2 7 13 13 tan; r 1 2 14 6 lime; r 4 2 5 6 white; r 9 2 10 6 white; e 5 7 10 12 gold; e 7 9 8 10 y", "gshop": "r 2 7 13 13 tan; r 1 2 14 6 purple; r 4 2 5 6 white; r 9 2 10 6 white; p 7.5 7 10 9 7.5 13 5 9 pink",
    "trade": "r 2 4 9 6 lime; p 9 1 14 5 9 9 lime; r 6 10 13 12 sky; p 6 7 1 11 6 15 sky", "coinflip": "e 1 5 9 13 gold; e 3 7 7 11 y; l 10 9 13 5 white 1; l 9 3 12 2 white 1; e 11 9 14 12 orange",
    "lottery": "r 1 4 14 11 y; r 4 4 4 11 orange; r 7 6 12 6 brown; r 7 9 11 9 brown", "admin": "r 6 1 9 9 red; r 3 4 12 6 red; r 7 2 8 5 gold; p 2 10 13 10 11 14 4 14 dark; r 6 11 9 12 gold",
    # Quest trees
    "tree_mining": PICK.format("sky"), "tree_nature": "r 6 9 9 14 brown; e 1 4 14 11 green; e 4 1 11 7 lime",
    "tree_combat": SWORD.format("white", "gold"), "tree_hunter": GATE.format("blue", "sky"), "tree_machines": BOT.format("orange", "y"),
    "tree_wealth": "e 1 7 8 14 gold; e 7 7 14 14 gold; e 4 1 11 8 gold; e 6 3 9 6 y", "tree_more": "e 1 6 4 9 white; e 6 6 9 9 white; e 11 6 14 9 white",
    # Shop pages
    "cat_blocks": "r 1 1 14 14 brown; r 1 1 14 5 green; r 3 6 4 6 green; r 9 6 11 6 green; r 4 9 5 10 tan; r 10 11 11 12 tan",
    "cat_farming": "l 7 14 7 5 tan 1; l 4 14 3 6 tan 1; l 10 14 12 6 tan 1; e 5 1 9 8 gold; e 1 3 4 9 gold; e 10 3 13 9 gold",
    "cat_mobs": "e 2 1 13 11 bone; r 5 10 10 14 bone; r 4 5 6 7 black; r 9 5 11 7 black; r 7 9 8 9 black",
    "cat_ores": "p 4 2 11 2 14 6 7.5 14 1 6 sky; p 5 3 8 3 6 6 3 6 white", "cat_food": "l 9 9 13 13 bone 2; e 1 1 11 10 orange; e 3 3 6 5 y",
    "cat_redstone": "r 7 7 8 14 brown; e 4 1 11 8 red; e 6 3 8 5 pink", "cat_useful": "l 3 13 9 7 brown 2; r 6 2 13 6 gray; r 10 6 13 8 gray",
    "cat_decoration": "l 7 14 7 8 green 1; e 5 1 10 5 pink; e 2 4 7 9 pink; e 8 4 13 9 pink; e 6 5 9 8 gold",
    "cat_spawners": "r 1 1 14 14 dark; r 3 3 12 12 black; e 4 5 11 13 orange; e 6 8 9 12 y; r 7 1 8 14 dark",
    "cat_robots": BOT.format("cyan", "y"), "cat_addons": CHIP.format("cyan") + "r 6 6 9 9 sky", "cat_enchants": BOOK.format("purple", "pink"),
    "cat_relics": "p 7.5 1 13 7.5 7.5 14 2 7.5 orange; p 7.5 4 10 7.5 7.5 11 5 7.5 y",
    # Upgrades, stats and jobs
    "up_generator": "r 1 1 14 14 gray; r 3 3 5 5 sky; r 9 4 11 6 gold; r 5 9 7 11 red; r 11 10 12 12 lime", "up_spawner_speed": "e 1 1 14 14 white; l 7 7 7 3 black 1; l 7 7 11 9 red 1",
    "up_reaper": "l 3 14 11 3 brown 2; p 11 1 4 1 1 7 6 4 12 5 gray", "up_sell_bonus": "e 1 4 10 13 gold; e 3 6 8 11 y; r 11 1 12 6 lime; r 9 3 14 4 lime",
    "up_crops": "l 7 14 7 6 green 2; e 1 3 7 7 lime; e 8 1 14 6 lime", "up_key_luck": CRATE.format("green", "lime"),
    "stat_strength": SWORD.format("red", "gold"), "stat_vitality": HEART.format("red"), "stat_agility": "r 4 1 8 9 sky; r 4 9 13 12 sky; r 4 13 13 14 white; p 4 2 1 1 1 6 4 7 white",
    "stat_intelligence": "e 2 1 13 12 blue; e 4 3 8 6 sky; r 4 12 11 14 gold", "stat_fortune": CLOVER.format("lime"),
    "job_miner": PICK.format("gray"), "job_farmer": "l 4 14 11 3 brown 2; p 11 1 3 2 4 5 12 5 gray", "job_lumberjack": "l 4 14 10 4 brown 2; p 8 1 14 3 13 9 9 6 6 5 gray",
    "job_slayer": "l 2 2 12 12 white 2; l 13 2 3 12 white 2; l 9 13 13 9 gold 1; l 6 13 2 9 gold 1", "job_fisher": "e 1 4 10 11 orange; p 9 7.5 14 3 14 12 orange; r 3 6 4 7 black",
    # Items
    "relic_feather": "l 2 14 6 10 gray 1; p 5 11 4 7 9 1 14 1 13 6 8 11 white; l 6 10 12 3 sky 1", "relic_home": "e 1 1 14 14 gray; p 7.5 3 12 7 3 7 red; r 5 7 10 11 tan; r 7 9 8 11 brown",
    "relic_heart": HEART.format("pink"), "relic_dagger": "l 6 9 13 2 purple 3; l 8 8 13 2 pink 1; l 4 8 7 11 dark 2; l 2 13 5 10 brown 2",
    "relic_staff": "l 2 14 9 6 brown 2; e 7 1 14 8 y; e 9 3 12 6 white", "relic_whistle": "r 1 5 9 7 dark; e 6 4 14 12 night; e 9 7 11 9 purple; r 3 3 4 4 dark",
    "relic_blade": "l 5 10 13 2 gold 4; l 6 10 13 3 y 1; l 3 7 8 12 black 2; l 1 14 5 10 red 2",
    "use_mystery_book": BOOK.format("purple", "gold"), "use_scroll": "r 3 2 12 13 bone; r 2 1 13 3 orange; r 2 12 13 14 orange; p 7.5 5 10 8 7.5 11 5 8 purple",
    "use_repair_kit": "r 5 1 10 3 dark; r 1 4 14 13 red; r 7 6 8 11 white; r 5 8 10 9 white", "use_elixir": FLASK.format("cyan"),
    "wand_sell": "l 2 14 10 6 brown 2; e 8 1 14 7 gold; e 10 3 12 5 y",
}
for name, a, b in (("speed", "y", BOLT.format("y")), ("amount", "lime", "r 7 5 8 10 lime; r 5 7 10 8 lime"), ("drops", "green", "p 7.5 4 10 8 7.5 11 5 8 cyan"),
                   ("xp", "blue", "e 5 5 10 10 lime"), ("range", "red", "e 5 5 10 10 red; r 7 7 8 8 white"), ("still", "gray", "r 5 5 6 10 white; r 9 5 10 10 white"),
                   ("unbound", "purple", "p 7.5 4 8.5 6.5 11 7.5 8.5 8.5 7.5 11 6.5 8.5 4 7.5 6.5 6.5 pink")):
    ICONS["addon_" + name] = CHIP.format(a) + b
for name, a, b in (("common", "green", "lime"), ("rare", "blue", "sky"), ("epic", "purple", "pink"), ("legendary", "orange", "y"), ("spawner", "pink", "white"), ("gadget", "cyan", "white"), ("dungeon", "dark", "cyan")):
    ICONS["crate_" + name], ICONS["key_" + name] = CRATE.format(a, b), KEY.format(b if b not in ("white", "pink") else a)
for name, a, b in (("e", "green", "lime"), ("d", "cyan", "sky"), ("c", "blue", "sky"), ("b", "purple", "pink"), ("a", "red", "orange"), ("s", "gold", "y")):
    ICONS["gate_" + name] = GATE.format(a, b)
for name, a, b in (("farmer", "lime", "black"), ("miner", "orange", "y"), ("lumberjack", "tan", "lime"), ("hunter", "red", "y")):
    ICONS["robot_" + name] = BOT.format(a, b if b != "black" else "sky")

# Dungeons: themes, modes, forge, blessings and weapons (gear_KIND_THEME)
THEMES = (("crypt", "gray", "lime", "bone"), ("frost", "sky", "white", "blue"), ("overgrown", "green", "lime", "brown"),
          ("inferno", "red", "y", "orange"), ("void", "purple", "pink", "night"))
WEAPONS = {"blade": "l 6 9 13 2 {0} 3; l 7 8 13 2 {1} 1; l 3 7 8 12 {2} 2; l 2 13 5 10 dark 2",
           "greataxe": "l 3 14 10 5 {2} 2; p 7 1 14 1 14 8 11 8 7 4 {0}; p 6 3 3 6 6 9 9 6 {0}; l 11 2 13 5 {1} 1",
           "dagger": "p 6 8 11 2 13 2 13 4 8 10 {0}; l 8 8 12 3 {1} 1; l 4 8 7 11 {2} 2; l 3 12 5 10 dark 2",
           "scythe": "l 3 14 10 3 {2} 2; p 11 1 5 1 1 6 1 8 5 5 12 5 {0}; l 3 5 9 2 {1} 1",
           "staff": "l 2 14 10 6 {2} 2; e 7 1 14 8 {0}; e 9 3 12 6 {1}; r 6 7 7 8 dark"}
for name, a, b, c in THEMES:
    ICONS["theme_" + name] = GATE.format(a, b)
    ICONS["core_" + name] = f"p 7.5 1 13 5 13 10 7.5 14 2 10 2 5 {a}; p 7.5 4 10 7.5 7.5 11 5 7.5 {b}"
    for w, text in WEAPONS.items(): ICONS[f"gear_{w}_{name}"] = text.format(a, b, c)
ICONS.update({
    "mode_raid": "r 2 3 13 14 dark; r 5 6 10 14 purple; r 2 1 4 3 dark; r 6 1 9 3 dark; r 11 1 13 3 dark", "mode_waves": "l 1 5 14 5 red 2; l 1 9 14 9 orange 2; l 1 13 14 13 y 2; p 7.5 0 11 4 4 4 red",
    "mode_rush": "e 2 1 13 11 bone; r 5 10 10 14 bone; r 4 5 6 7 red; r 9 5 11 7 red; p 1 1 4 1 3 5 gold; p 14 1 11 1 12 5 gold",
    "forge": "r 2 4 13 7 dark; r 5 8 10 10 dark; r 3 11 12 13 dark; r 6 1 9 3 orange", "forge_upgrade": "r 1 9 8 12 dark; r 3 13 6 14 dark; l 6 8 12 2 gray 3; p 12 8 15 12 9 12 lime",
    "forge_reroll": "e 1 1 14 14 purple; e 4 4 11 11 -; p 11 0 15 5 9 6 purple; e 6 6 9 9 y", "forge_tier": "p 7.5 1 14 7 1 7 gold; p 7.5 7 14 13 1 13 orange",
    "forge_salvage": "l 2 2 12 12 gray 2; r 7 1 14 5 red; r 1 10 5 14 sky; r 10 11 13 14 sky", "essence": "p 7.5 1 12 8 11 13 4 13 3 8 cyan; e 6 8 9 11 white",
    "stat_precision": "e 1 1 14 14 red; e 4 4 11 11 -; r 7 0 8 5 red; r 7 10 8 15 red; r 0 7 5 8 red; r 10 7 15 8 red; r 7 7 8 8 y",
    "stat_ferocity": "l 3 1 6 14 red 2; l 7 1 10 14 red 2; l 11 1 14 14 red 2", "stat_toughness": "p 2 1 13 1 13 8 7.5 14 2 8 gray; p 7.5 3 11 3 11 8 7.5 12 sky",
    "stat_recovery": "r 5 1 10 14 lime; r 1 5 14 10 lime; r 6 3 7 4 white",
    "buff_leech": HEART.format("purple"), "buff_executioner": "l 4 14 9 5 brown 2; p 6 1 14 2 13 10 8 6 red", "buff_shield": "p 2 1 13 1 13 8 7.5 14 2 8 gold; r 7 3 8 10 y; r 5 5 10 6 y",
    "buff_wisdom": "e 2 1 13 12 blue; e 4 3 8 6 sky; r 4 12 11 14 gold", "cat_dungeon": "r 1 1 14 14 purple; r 1 5 14 5 black; r 1 10 14 10 black; r 5 1 5 5 black; r 10 5 10 10 black; r 5 10 5 14 black",
})
for name, stat in (("might", "strength"), ("vigor", "vitality"), ("haste", "agility"), ("focus", "precision"), ("fury", "ferocity"), ("ward", "toughness")):
    ICONS["buff_" + name] = ICONS["stat_" + stat]


def rgb(c, by=1.0):
    v = [int(C[c][i:i + 2], 16) for i in (0, 2, 4)]
    return tuple(int(x + (255 - x) * (by - 1) if by > 1 else x * by) for x in v) + (255,)


def draw(text):
    names, flat = [None] * 256, Image.new("L", (16, 16), 0)
    d, used = ImageDraw.Draw(flat), 0
    for part in text.split(";"):
        w = part.split()
        if not w: continue
        width = int(w.pop()) if w[0] == "l" else 1
        color, n = w[-1], [float(x) for x in w[1:-1]]
        used += 1
        names[used] = color
        fill = 0 if color == "-" else used
        {"r": lambda: d.rectangle(n, fill=fill), "e": lambda: d.ellipse(n, fill=fill),
         "p": lambda: d.polygon(n, fill=fill), "l": lambda: d.line(n, fill=fill, width=width)}[w[0]]()
    px, img = flat.load(), Image.new("RGBA", (16, 16))
    at = lambda x, y: px[x, y] if 0 <= x < 16 and 0 <= y < 16 else 0
    for y in range(16):
        for x in range(16):
            me = at(x, y)
            if me:
                light = at(x - 1, y) != me or at(x, y - 1) != me
                shade = at(x + 1, y) != me or at(x, y + 1) != me
                img.putpixel((x, y), rgb(names[me], 1.3 if light and not shade else 0.75 if shade and not light else 1))
            elif at(x - 1, y) or at(x + 1, y) or at(x, y - 1) or at(x, y + 1):
                img.putpixel((x, y), (22, 18, 34, 255))
    return img


def save(path, img):
    path = os.path.join(OUT, "assets/soloskyblock", path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def write(path, value):
    path = os.path.join(OUT, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f: json.dump(value, f)


def frame(name, size, edge, inner, fill, glow=None):
    img = Image.new("RGBA", (size, size), fill)
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, size - 1, size - 1), outline=edge)
    d.rectangle((1, 1, size - 2, size - 2), outline=inner)
    for x in (0, size - 1):
        for y in (0, size - 1): img.putpixel((x, y), (0, 0, 0, 0))
    if glow:
        for x in range(2, 6):
            for a, b in ((x, 2), (2, x), (size - 1 - x, size - 3), (size - 3, size - 1 - x)): img.putpixel((a, b), glow)
    save(f"textures/gui/sprites/{name}.png", img)
    write(f"assets/soloskyblock/textures/gui/sprites/{name}.png.mcmeta",
          {"gui": {"scaling": {"type": "nine_slice", "width": size, "height": size, "border": 6 if glow else 3}}})


icons = {k: draw(v) for k, v in sorted(ICONS.items())}
for name, img in icons.items():
    save(f"textures/item/{name}.png", img)
    held = name.startswith(("relic_dagger", "relic_blade", "relic_staff", "wand", "gear_"))
    write(f"assets/soloskyblock/models/item/{name}.json",
          {"parent": "minecraft:item/" + ("handheld" if held else "generated"), "textures": {"layer0": "soloskyblock:item/" + name}})
frame("panel", 32, (60, 170, 235, 255), (18, 60, 110, 255), (12, 18, 36, 244), (150, 225, 255, 255))
frame("tab", 16, (30, 52, 88, 255), (20, 32, 58, 255), (20, 32, 58, 255))
frame("tab_on", 16, (90, 200, 250, 255), (30, 90, 150, 255), (28, 74, 124, 255))
frame("cell", 16, (38, 62, 104, 255), (24, 38, 68, 255), (22, 34, 62, 255))
frame("cell_hover", 16, (150, 225, 255, 255), (50, 110, 170, 255), (36, 70, 116, 255))
frame("node_open", 16, (110, 130, 170, 255), (60, 76, 110, 255), (34, 46, 76, 255))
frame("node_ready", 16, (255, 214, 90, 255), (190, 130, 30, 255), (92, 66, 24, 255))
frame("node_on", 16, (255, 214, 90, 255), (190, 130, 30, 255), (92, 66, 24, 255))
frame("node_done", 16, (110, 220, 100, 255), (40, 130, 60, 255), (22, 66, 40, 255))
frame("node_locked", 16, (50, 52, 66, 255), (34, 36, 48, 255), (24, 26, 36, 255))
write("pack.mcmeta", {"pack": {"pack_format": 34, "description": "Icons and menus for Solo Skyblock"}})
pack = Image.new("RGBA", (64, 64), (12, 18, 36, 255))
for i, k in enumerate(("relic_blade", "crate_epic", "gate_s", "robot_miner")): pack.alpha_composite(icons[k].resize((32, 32), 0), (i % 2 * 32, i // 2 * 32))
pack.save(os.path.join(OUT, "pack.png"))
if len(sys.argv) > 1:
    sheet = Image.new("RGBA", (14 * 60, (len(icons) + 13) // 14 * 60), (28, 42, 74, 255))
    for i, img in enumerate(icons.values()): sheet.alpha_composite(img.resize((48, 48), 0), (i % 14 * 60 + 6, i // 14 * 60 + 6))
    sheet.save(sys.argv[1])
print(len(icons), "icons")
print(" ".join(icons))
