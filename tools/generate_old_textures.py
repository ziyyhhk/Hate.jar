#!/usr/bin/env python3
"""Generate Forgive's ORIGINAL old-style (pre-1.5-flavoured) 16x16 textures.

Every texture is procedurally drawn by this script (seeded pixel noise,
cells, planks, rings...). Nothing is copied from Mojang's assets.
Files land in src/main/resources/assets/minecraft/textures/... and override
the vanilla textures of the same path when the mod jar is loaded
(mod resources sit above the vanilla pack, below user resource packs).
Run: python tools/generate_old_textures.py
"""
import os
import random
import zlib

from PIL import Image, ImageDraw

BASE = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                    "assets", "minecraft", "textures")
BLOCK = os.path.join(BASE, "block")
ITEM = os.path.join(BASE, "item")
count = 0


def seed_of(name):
    return zlib.crc32(name.encode()) & 0xFFFFFFFF


def rng(name):
    return random.Random(seed_of(name))


def save(folder, name, img):
    global count
    os.makedirs(folder, exist_ok=True)
    img.save(os.path.join(folder, name + ".png"))
    count += 1


def noise(name, palette, weights=None, size=16, holes=0.0):
    r = rng(name)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            if holes and r.random() < holes:
                continue
            px[x, y] = r.choices(palette, weights=weights)[0] if weights else r.choice(palette)
    return img


def put(img, x, y, color):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), color)


def speckles(img, name, color, highlight, clusters=5):
    r = rng(name + "-spk")
    for _ in range(clusters):
        cx, cy = r.randrange(14), r.randrange(14)
        for dy in range(2):
            for dx in range(2):
                put(img, cx + dx, cy + dy, color)
        put(img, cx, cy, highlight)
    return img


def cells(name, palette, mortar, cell=4):
    r = rng(name)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    shades = {}
    for cy in range(16 // cell):
        for cx in range(16 // cell):
            shades[(cx, cy)] = r.choice(palette)
    for y in range(16):
        for x in range(16):
            if x % cell == 0 or y % cell == 0:
                px[x, y] = mortar
            else:
                c = list(shades[(x // cell, y // cell)])
                delta = r.randint(-14, 14)
                px[x, y] = tuple(max(0, min(255, v + delta)) for v in c)
    return img


def planks(name, base, dark, light):
    r = rng(name)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    board_shade = [r.randint(-18, 18) for _ in range(4)]
    for y in range(16):
        board = y // 4
        for x in range(16):
            if y % 4 == 3:
                px[x, y] = dark
            elif (x + board * 5) % 16 == 0 and y % 4 != 3:
                px[x, y] = dark
            else:
                c = list(base)
                grain = r.randint(-12, 12) + board_shade[board]
                px[x, y] = tuple(max(0, min(255, v + grain)) for v in c)
                if r.random() < 0.03:
                    px[x, y] = light
    return img


def log_side(name, base, dark, light):
    r = rng(name)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    col_shade = [r.randint(-20, 20) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            c = list(base)
            delta = col_shade[x] + r.randint(-8, 8)
            px[x, y] = tuple(max(0, min(255, v + delta)) for v in c)
            if r.random() < 0.04:
                px[x, y] = dark
            elif r.random() < 0.03:
                px[x, y] = light
    if r.random() < 1:
        for y in range(16):
            px[r.randrange(16), y] = dark
    return img


def log_top(name, bark, light, dark):
    r = rng(name)
    img = noise(name, [light, dark])
    px = img.load()
    for y in range(16):
        for x in range(16):
            ring = max(abs(x - 7.5), abs(y - 7.5))
            if ring > 6.5:
                px[x, y] = bark
            elif int(ring) % 2 == 0:
                px[x, y] = light if r.random() < 0.85 else dark
            else:
                px[x, y] = dark if r.random() < 0.85 else light
    return img


def bricks(name, brick, mortar, rows=4):
    r = rng(name)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    row_h = 16 // rows
    for y in range(16):
        row = y // row_h
        offset = 4 if row % 2 else 0
        for x in range(16):
            if y % row_h == row_h - 1 or (x + offset) % 8 == 0:
                px[x, y] = mortar
            else:
                c = list(brick)
                delta = r.randint(-16, 16)
                px[x, y] = tuple(max(0, min(255, v + delta)) for v in c)
    return img


def make(name, img=None):
    return img if img is not None else noise(name, [(128, 128, 128, 255)])


def main():
    grays = [(127, 127, 127, 255), (118, 118, 118, 255), (136, 136, 136, 255), (108, 108, 108, 255)]
    save(BLOCK, "stone", noise("stone", grays))
    save(BLOCK, "cobblestone", cells("cobble", grays, (72, 72, 72, 255)))
    dirt_pal = [(134, 96, 67, 255), (115, 80, 54, 255), (151, 109, 78, 255), (97, 67, 45, 255)]
    save(BLOCK, "dirt", noise("dirt", dirt_pal))
    grass_pal = [(121, 172, 66, 255), (106, 157, 55, 255), (136, 188, 78, 255), (95, 141, 49, 255)]
    save(BLOCK, "grass_block_top", noise("grass_top", grass_pal))
    save(BLOCK, "dirt_path", noise("dirt_path", [(150, 122, 75, 255), (135, 108, 64, 255), (164, 136, 90, 255)]))
    side = noise("grass_side", dirt_pal)
    r = rng("grass_side-top")
    for y in range(16):
        for x in range(16):
            if y < 3 or (y == 3 and r.random() < 0.6) or (y == 4 and r.random() < 0.25):
                side.putpixel((x, y), r.choice(grass_pal))
    save(BLOCK, "grass_block_side", side)
    overlay = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = rng("grass_overlay")
    for x in range(16):
        depth = r.choice([2, 3, 3, 4, 5])
        for y in range(depth):
            overlay.putpixel((x, y), r.choice(grass_pal))
    save(BLOCK, "grass_block_overlay", overlay)

    save(BLOCK, "sand", noise("sand", [(219, 207, 163, 255), (205, 192, 146, 255), (232, 222, 182, 255)]))
    save(BLOCK, "gravel", noise("gravel", [(130, 126, 124, 255), (110, 104, 100, 255), (150, 144, 138, 255), (120, 98, 80, 255)]))
    save(BLOCK, "clay", noise("clay", [(159, 164, 180, 255), (147, 152, 168, 255), (170, 175, 190, 255)]))
    save(BLOCK, "bedrock", noise("bedrock", [(85, 85, 85, 255), (55, 55, 55, 255), (110, 110, 110, 255), (35, 35, 35, 255)]))
    save(BLOCK, "obsidian", speckles(noise("obsidian", [(18, 12, 28, 255), (26, 18, 40, 255)]), "obsidian", (45, 30, 80, 255), (70, 50, 120, 255), 4))
    save(BLOCK, "deepslate", noise("deepslate", [(95, 95, 108, 255), (82, 82, 95, 255), (107, 107, 120, 255)]))
    save(BLOCK, "stone_bricks", bricks("stone_bricks", (122, 122, 122, 255), (92, 92, 92, 255)))
    save(BLOCK, "bricks", bricks("bricks", (150, 97, 83, 255), (188, 175, 169, 255)))
    save(BLOCK, "netherrack", noise("netherrack", [(111, 54, 50, 255), (97, 45, 42, 255), (125, 65, 58, 255)]))
    save(BLOCK, "soul_sand", noise("soul_sand", [(84, 64, 52, 255), (70, 52, 42, 255), (97, 76, 62, 255)]))
    save(BLOCK, "soul_soil", noise("soul_soil", [(74, 56, 48, 255), (62, 46, 40, 255), (86, 66, 56, 255)]))
    save(BLOCK, "snow", noise("snow", [(248, 252, 252, 255), (235, 244, 248, 255)]))
    save(BLOCK, "ice", noise("ice", [(167, 200, 237, 255), (150, 188, 230, 255), (182, 214, 244, 255)]))
    save(BLOCK, "packed_ice", noise("packed_ice", [(128, 161, 210, 255), (114, 148, 198, 255), (142, 175, 222, 255)]))
    save(BLOCK, "end_stone", noise("end_stone", [(219, 221, 160, 255), (204, 206, 143, 255), (232, 234, 178, 255)]))
    save(BLOCK, "purpur_block", noise("purpur", [(168, 125, 170, 255), (155, 113, 158, 255), (182, 139, 184, 255)]))
    save(BLOCK, "sponge", noise("sponge", [(198, 192, 81, 255), (184, 178, 71, 255), (212, 206, 95, 255)]))
    save(BLOCK, "quartz_block_side", noise("quartz_side", [(237, 231, 220, 255), (226, 219, 206, 255)]))
    save(BLOCK, "quartz_block_top", noise("quartz_top", [(237, 231, 220, 255), (226, 219, 206, 255)]))
    save(BLOCK, "prismarine", noise("prismarine", [(100, 176, 167, 255), (88, 162, 154, 255), (113, 189, 179, 255)]))
    save(BLOCK, "terracotta", noise("terracotta", [(155, 102, 78, 255), (143, 93, 71, 255), (167, 111, 86, 255)]))
    ancient = noise("ancient_debris", [(104, 57, 48, 255), (88, 47, 40, 255), (120, 68, 56, 255)])
    save(BLOCK, "ancient_debris_side", speckles(ancient.copy(), "ancient1", (70, 38, 32, 255), (150, 90, 70, 255), 6))
    save(BLOCK, "ancient_debris_top", speckles(ancient, "ancient2", (70, 38, 32, 255), (150, 90, 70, 255), 6))

    woods = {
        "oak": ((176, 144, 90), (128, 103, 62), (198, 166, 110)),
        "spruce": ((107, 86, 50), (76, 61, 35), (126, 102, 62)),
        "birch": ((216, 207, 163), (178, 168, 128), (232, 224, 182)),
        "jungle": ((166, 128, 76), (122, 92, 52), (186, 146, 92)),
        "acacia": ((174, 98, 66), (138, 76, 50), (194, 114, 80)),
        "dark_oak": ((84, 64, 38), (60, 45, 26), (102, 80, 50)),
        "mangrove": ((120, 66, 54), (90, 48, 40), (140, 80, 66)),
        "cherry": ((232, 178, 178), (206, 152, 152), (246, 196, 196)),
        "bamboo": ((196, 178, 106), (162, 146, 84), (212, 194, 122)),
        "crimson": ((140, 62, 84), (104, 44, 62), (160, 78, 100)),
        "warped": ((54, 126, 124), (38, 96, 95), (70, 146, 142)),
    }
    for wood, (base, dark, light) in woods.items():
        b = tuple(base) + (255,)
        d = tuple(dark) + (255,)
        l = tuple(light) + (255,)
        save(BLOCK, f"{wood}_planks", planks(wood + "_planks", b, d, l))
        save(BLOCK, f"{wood}_log", log_side(wood + "_log", d, tuple(max(0, v - 28) for v in dark) + (255,), b))
        save(BLOCK, f"{wood}_log_top", log_top(wood + "_logtop", d, l, b))
        save(BLOCK, f"stripped_{wood}_log", log_side("stripped" + wood, b, d, l))
        save(BLOCK, f"stripped_{wood}_wood", log_side("strippedwood" + wood, b, d, l))
        save(BLOCK, f"{wood}_wood", log_side(wood + "_wood", d, tuple(max(0, v - 28) for v in dark) + (255,), b))

    leaf_tints = {
        "oak": grass_pal, "spruce": [(62, 112, 52, 255), (52, 97, 44, 255), (74, 127, 62, 255)],
        "birch": [(112, 172, 66, 255), (98, 156, 56, 255)], "jungle": [(72, 140, 48, 255), (60, 124, 40, 255)],
        "acacia": [(96, 160, 62, 255), (82, 142, 52, 255)], "dark_oak": [(58, 102, 46, 255), (48, 88, 38, 255)],
        "mangrove": [(66, 126, 52, 255), (54, 108, 44, 255)],
        "cherry": [(238, 168, 188, 255), (226, 152, 176, 255)],
        "azalea": [(86, 140, 58, 255), (72, 122, 48, 255)],
        "flowering_azalea": [(86, 140, 58, 255), (238, 150, 190, 255), (72, 122, 48, 255)],
    }
    for name, pal in leaf_tints.items():
        save(BLOCK, f"{name}_leaves", noise(name + "_leaves", pal, holes=0.16))

    ore_colors = {
        "coal_ore": ((25, 25, 25, 255), (60, 60, 60, 255)),
        "iron_ore": ((216, 175, 147, 255), (236, 205, 183, 255)),
        "gold_ore": ((252, 220, 75, 255), (255, 240, 140, 255)),
        "copper_ore": ((220, 130, 84, 255), (245, 170, 120, 255)),
        "redstone_ore": ((255, 45, 35, 255), (255, 120, 110, 255)),
        "lapis_ore": ((58, 96, 205, 255), (110, 140, 230, 255)),
        "diamond_ore": ((110, 230, 225, 255), (170, 250, 245, 255)),
        "emerald_ore": ((40, 200, 80, 255), (110, 240, 150, 255)),
    }
    for ore, (c, h) in ore_colors.items():
        save(BLOCK, ore, speckles(noise(ore, grays), ore, c, h))
        save(BLOCK, "deepslate_" + ore,
             speckles(noise("deep" + ore, [(95, 95, 108, 255), (82, 82, 95, 255), (107, 107, 120, 255)]), "deep" + ore, c, h))

    # Bookshelf: plank frame with two rows of book spines.
    shelf = planks("bookshelf_planks", (176, 144, 90, 255), (128, 103, 62, 255), (198, 166, 110, 255))
    srng = rng("bookshelf")
    book_cols = [(150, 60, 50, 255), (60, 90, 160, 255), (70, 140, 70, 255), (200, 170, 60, 255), (120, 80, 160, 255)]
    for row_y in (2, 9):
        x = 1
        while x < 15:
            w = srng.choice([2, 2, 3])
            col = srng.choice(book_cols)
            for yy in range(row_y, row_y + 5):
                for xx in range(x, min(15, x + w)):
                    shelf.putpixel((xx, yy), col)
            x += w + 1
    save(BLOCK, "bookshelf", shelf)

    # TNT side/top
    tnt = noise("tnt", [(198, 84, 34, 255), (184, 74, 28, 255), (212, 96, 44, 255)])
    for y in range(6, 10):
        for x in range(16):
            tnt.putpixel((x, y), (30, 30, 30, 255))
    glyphs = {"T": ["111", "010", "010", "010", "010"], "N": ["101", "111", "111", "101", "101"]}
    gx = 2
    for ch in "TNT":
        g = glyphs[ch]
        for row in range(5):
            for col in range(3):
                if g[row][col] == "1":
                    tnt.putpixel((gx + col, 5 + row), (240, 240, 240, 255))
        gx += 4
    save(BLOCK, "tnt_side", tnt)
    tnt_top = noise("tnt_top", [(198, 84, 34, 255), (170, 70, 26, 255)])
    for y in range(6, 10):
        for x in range(6, 10):
            tnt_top.putpixel((x, y), (40, 40, 40, 255))
    save(BLOCK, "tnt_top", tnt_top)
    save(BLOCK, "tnt_bottom", tnt_top.copy())

    # Pumpkin / melon
    def ribbed(name, cols, top=False):
        img = noise(name, cols)
        for x in range(0, 16, 3):
            for y in range(16):
                img.putpixel((x, y), cols[-1])
        return img
    save(BLOCK, "pumpkin_side", ribbed("pumpkin_side", [(204, 150, 32, 255), (190, 138, 26, 255), (168, 118, 20, 255)]))
    pumpkin_top = ribbed("pumpkin_top", [(204, 150, 32, 255), (190, 138, 26, 255), (168, 118, 20, 255)])
    for y in range(7, 9):
        for x in range(7, 9):
            pumpkin_top.putpixel((x, y), (95, 120, 40, 255))
    save(BLOCK, "pumpkin_top", pumpkin_top)
    save(BLOCK, "melon_side", ribbed("melon_side", [(180, 190, 70, 255), (160, 172, 58, 255), (110, 130, 40, 255)]))
    save(BLOCK, "melon_top", ribbed("melon_top", [(180, 190, 70, 255), (160, 172, 58, 255), (110, 130, 40, 255)]))
    save(BLOCK, "hay_block_side", noise("hay_side", [(199, 172, 60, 255), (178, 152, 50, 255), (216, 190, 76, 255)]))
    save(BLOCK, "hay_block_top", noise("hay_top", [(199, 172, 60, 255), (178, 152, 50, 255)]))

    # Glass: transparent with a pale border and a diagonal streak.
    glass = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i in range(16):
        for p in [(i, 0), (i, 15), (0, i), (15, i)]:
            glass.putpixel(p, (205, 225, 230, 255))
    for k in range(6):
        put(glass, 3 + k, 10 - k, (220, 238, 242, 160))
        put(glass, 8 + k, 12 - k, (220, 238, 242, 120))
    save(BLOCK, "glass", glass)

    # Crafting table + furnace fronts (crude, old-flavoured).
    save(BLOCK, "crafting_table_top",
         planks("craft_top", (196, 164, 108, 255), (140, 112, 70, 255), (214, 182, 124, 255)))
    ct_side = planks("craft_side", (176, 144, 90, 255), (128, 103, 62, 255), (198, 166, 110, 255))
    d = ImageDraw.Draw(ct_side)
    d.rectangle([2, 2, 13, 11], outline=(90, 70, 40, 255))
    d.line([4, 9, 7, 4], fill=(120, 120, 120, 255), width=2)
    d.line([9, 9, 12, 5], fill=(140, 100, 60, 255), width=2)
    save(BLOCK, "crafting_table_side", ct_side)

    furnace = cells("furnace_front", grays, (72, 72, 72, 255))
    for y in range(6, 12):
        for x in range(4, 12):
            furnace.putpixel((x, y), (25, 25, 25, 255))
    save(BLOCK, "furnace_front", furnace)
    dispenser = cells("dispenser_front", grays, (72, 72, 72, 255))
    for y in range(5, 11):
        for x in range(5, 11):
            dispenser.putpixel((x, y), (30, 30, 30, 255))
    save(BLOCK, "dispenser_front", dispenser)

    # Cactus, sugar cane, plant sprites (transparent backgrounds).
    cactus = log_side("cactus", (62, 118, 52, 255), (44, 92, 36, 255), (96, 150, 80, 255))
    save(BLOCK, "cactus_side", cactus)
    save(BLOCK, "cactus_top", noise("cactus_top", [(62, 118, 52, 255), (84, 138, 66, 255)]))
    cane = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    cr = rng("cane")
    for x in (6, 7, 8, 9):
        for y in range(16):
            cane.putpixel((x, y), cr.choice([(110, 170, 90, 255), (96, 154, 78, 255)]))
            if y % 5 == 4:
                cane.putpixel((x, y), (80, 132, 64, 255))
    save(BLOCK, "sugar_cane", cane)

    def blades(name, pal, height):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        br = rng(name)
        for _ in range(46):
            x = br.randrange(16)
            h = br.randint(3, height)
            col = br.choice(pal)
            for y in range(16 - h, 16):
                img.putpixel((x, y), col)
        return img
    save(BLOCK, "grass", blades("short_grass", grass_pal, 7))
    save(BLOCK, "short_grass", blades("short_grass2", grass_pal, 7))
    save(BLOCK, "fern", blades("fern", [(70, 130, 60, 255), (58, 112, 50, 255)], 9))
    tall_top = blades("tall_top", grass_pal, 16)
    save(BLOCK, "tall_grass_top", tall_top)
    tall_bottom = blades("tall_bottom", grass_pal, 6)
    save(BLOCK, "tall_grass_bottom", tall_bottom)
    save(BLOCK, "large_fern_top", blades("large_fern_top", [(70, 130, 60, 255)], 16))
    save(BLOCK, "large_fern_bottom", tall_bottom.copy())

    # Animated fluids: 16x512 vertical strips of 16px frames.
    def fluid(name, pal, streaks=True):
        r = rng(name)
        frames = []
        base = [[r.choice(pal) for _ in range(16)] for _ in range(16)]
        for f in range(32):
            frame = []
            shift = f % 16
            for y in range(16):
                row = []
                for x in range(16):
                    c = base[(y + shift) % 16][x]
                    if streaks and r.random() < 0.06:
                        c = pal[-1]
                    row.append(c)
                frame.append(row)
            frames.append(frame)
        img = Image.new("RGBA", (16, 512))
        px = img.load()
        for fi, frame in enumerate(frames):
            for y in range(16):
                for x in range(16):
                    px[x, fi * 16 + y] = frame[y][x]
        return img
    save(BLOCK, "water_still", fluid("water_still", [(52, 95, 220, 255), (44, 84, 205, 255), (66, 112, 235, 255), (90, 135, 245, 255)]))
    save(BLOCK, "water_flow", fluid("water_flow", [(52, 95, 220, 200), (44, 84, 205, 200), (80, 125, 240, 200)], streaks=False))
    save(BLOCK, "lava_still", fluid("lava_still", [(230, 110, 20, 255), (215, 92, 14, 255), (245, 145, 35, 255), (255, 190, 60, 255)]))

    # Every bed texture is RED, whatever colour was crafted (see BedTweaks).
    bed_colors = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                  "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"]
    for color in bed_colors:
        bed_img = noise(color + "_bed", [(168, 38, 40, 255), (150, 32, 36, 255), (184, 48, 50, 255)])
        for y in range(3):
            for x in range(16):
                bed_img.putpixel((x, y), (235, 230, 220, 255))
        save(BLOCK, f"{color}_bed", bed_img)
        item_bed = noise(color + "_bed_item", [(168, 38, 40, 255), (150, 32, 36, 255)])
        for y in range(4):
            for x in range(16):
                item_bed.putpixel((x, y), (235, 230, 220, 255))
        try:
            save(os.path.join(ITEM, "bed"), color, item_bed)
        except Exception:
            save(ITEM, color + "_bed", item_bed)

    # Simple old-flavoured item icons.
    def ingot(name, col, hi):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(7, 12):
            inset = 3 if y in (7, 11) else 2
            for x in range(inset, 16 - inset):
                img.putpixel((x, y), hi if y == 7 else col)
        return img
    save(ITEM, "iron_ingot", ingot("iron_ingot", (216, 216, 216, 255), (240, 240, 240, 255)))
    save(ITEM, "gold_ingot", ingot("gold_ingot", (250, 210, 60, 255), (255, 232, 120, 255)))
    save(ITEM, "copper_ingot", ingot("copper_ingot", (220, 130, 84, 255), (240, 165, 120, 255)))
    save(ITEM, "netherite_ingot", ingot("netherite", (90, 70, 80, 255), (120, 95, 105, 255)))
    save(ITEM, "coal", speckles(noise("coal_item", [(20, 20, 20, 255), (35, 35, 35, 255)]), "coal_item", (18, 18, 18, 255), (70, 70, 70, 255), 2))
    # Raw metal lumps (old style) — mined metals no longer drop these, but keep the icons old anyway.
    save(ITEM, "raw_iron", speckles(noise("raw_iron", [(216, 175, 147, 255), (196, 155, 128, 255)]), "raw_iron", (216, 175, 147, 255), (236, 205, 183, 255), 3))
    save(ITEM, "raw_gold", speckles(noise("raw_gold", [(252, 220, 75, 255), (232, 198, 55, 255)]), "raw_gold", (252, 220, 75, 255), (255, 240, 140, 255), 3))
    save(ITEM, "raw_copper", speckles(noise("raw_copper", [(220, 130, 84, 255), (198, 112, 68, 255)]), "raw_copper", (220, 130, 84, 255), (245, 170, 120, 255), 3))
    save(ITEM, "diamond", noise("diamond_item", [(110, 230, 225, 255), (90, 210, 205, 255)]))
    save(ITEM, "emerald", noise("emerald_item", [(40, 200, 80, 255), (30, 175, 70, 255)]))
    save(ITEM, "stick", noise("stick_item", [(150, 110, 60, 255)]))
    apple = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(4, 13):
        for x in range(4, 12):
            if (x - 8) ** 2 + (y - 8) ** 2 <= 18:
                apple.putpixel((x, y), (205, 35, 35, 255))
    apple.putpixel((8, 3), (110, 80, 40, 255))
    apple.putpixel((9, 3), (80, 170, 60, 255))
    apple.putpixel((10, 2), (80, 170, 60, 255))
    save(ITEM, "apple", apple)
    bread = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(6, 11):
        for x in range(3, 13):
            bread.putpixel((x, y), (198, 150, 70, 255))
    for x, y in [(5, 7), (8, 7), (11, 7)]:
        bread.putpixel((x, y), (170, 124, 52, 255))
    save(ITEM, "bread", bread)

    tool_mats = {"wooden": (150, 110, 60), "stone": (128, 128, 128), "iron": (216, 216, 216),
                 "golden": (250, 210, 60), "diamond": (110, 230, 225), "netherite": (90, 70, 80)}

    def tool(name, matcol, kind):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        head = tuple(matcol) + (255,)
        handle = (150, 110, 60, 255)
        for i in range(9):  # diagonal handle, bottom-left to upper-right
            for dx in range(2):
                put(img, 3 + i, 12 - i, handle)
        if kind == "sword":
            for i in range(8):
                put(img, 8 + i, 7 - i, head)
                put(img, 9 + i, 7 - i, head)
            for i in range(4):
                put(img, 6 + i, 10 - i, head)
        elif kind == "pickaxe":
            for i in range(11):
                put(img, 4 + i, 2 + (1 if i in (5, 6) else 0) + (2 if i > 9 else 0), head)
            put(img, 11, 2, head)
            put(img, 12, 3, head)
        elif kind == "axe":
            for x in range(9, 15):
                for y in range(1, 6):
                    put(img, x, y, head)
            for x in range(12, 15):
                for y in range(0, 1):
                    put(img, x, y, head)
        elif kind == "shovel":
            for x in range(9, 14):
                for y in range(1, 5):
                    put(img, x, y, head)
        return img

    for mat, col in tool_mats.items():
        for kind in ["sword", "pickaxe", "axe", "shovel"]:
            save(ITEM, f"{mat}_{kind}", tool(f"{mat}_{kind}", col, kind))

    print(f"generated {count} textures under {BASE}")


if __name__ == "__main__":
    main()
