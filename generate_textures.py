#!/usr/bin/env python3
"""Draw Cobble Band's textures and its mod menu icon.

The discs are vanilla's music disc 13 with its label repainted: grey for a blank disc, half
amethyst for an unfinished song, amethyst for a signed one, the colours cut from the vanilla
amethyst shard. The band stand's sheet music is drawn here, five staff lines and a few notes on
paper the colour of vanilla's paper. The icon is the signed disc at seven screen pixels to a
texture pixel, with vanilla's note particle above it, gold, at six, and a dark rim so it holds
at 32px.

Pure stdlib PNG reader and writer (zlib + struct), so it runs without Pillow. Deterministic:
re-running produces identical bytes. Source pixels are read straight out of the vanilla jar.

Usage: python3 generate_textures.py [path/to/minecraft.jar]
"""

import glob
import math
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))

_JAR = None
def minecraft_version():
    """The version this mod targets, so the icon is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                row.append((out[i], out[i + 1], out[i + 2], 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))



ASSETS = os.path.join(HERE, "src/main/resources/assets/cobble-band-justfatlard")
GOLD = (255, 216, 0)
WHITE = (255, 255, 255)


def blank(width, height):
    return [[(0, 0, 0, 0) for _ in range(width)] for _ in range(height)]


def amethyst():
    """The shard's darkest and lightest purples: the label's two colours."""
    shard = [px for row in vanilla("item/amethyst_shard.png") for px in row if px[3] == 255]
    shard.sort(key=lambda px: px[0] + px[1] + px[2])
    return shard[len(shard) // 4][:3], shard[-2][:3]


def disc(primary, secondary, half=False):
    """Music disc 13 with its gold label pixels painted primary and its white ones secondary.
    Half: only the label's left half takes the colour, the rest left grey, a song half made."""
    pixels = vanilla("item/music_disc_13.png")
    out = []
    for y, row in enumerate(pixels):
        line = []
        for x, px in enumerate(row):
            rgb = px[:3]
            if px[3] and rgb == GOLD:
                rgb = primary if not half or x < 7 else (150, 150, 150)
            elif px[3] and rgb == WHITE:
                rgb = secondary if not half or x < 8 else (205, 205, 205)
            line.append(rgb + (px[3],))
        out.append(line)
    return out


def sheet():
    """Sheet music on paper: five staff lines, notes on them, a darker edge."""
    paper = (236, 226, 196, 255)
    edge = (205, 192, 160, 255)
    ink = (58, 48, 40, 255)
    out = [[paper for _ in range(16)] for _ in range(16)]
    for i in range(16):
        out[0][i] = out[15][i] = out[i][0] = out[i][15] = edge
    for line in (4, 6, 8, 10, 12):
        for x in range(1, 15):
            out[line][x] = (120, 108, 92, 255)
    # Note heads, two pixels wide, with stems up
    for x, y in ((2, 11), (5, 9), (8, 7), (11, 9)):
        for dx in (0, 1):
            out[y][x + dx] = ink
            out[y + 1][x + dx] = ink
        for sy in range(y - 4, y):
            out[sy][x + 1] = ink
    out[3][9] = out[3][10] = ink
    return out


def scaled(src, scale):
    return [[px for px in row for _ in range(scale)] for row in src for _ in range(scale)]


def paste(dst, src, ox, oy):
    for y, row in enumerate(src):
        for x, px in enumerate(row):
            if px[3] and 0 <= oy + y < len(dst) and 0 <= ox + x < len(dst[0]):
                dst[oy + y][ox + x] = px


def tinted(src, tint):
    return [[(px[0] * tint[0] // 255, px[1] * tint[1] // 255, px[2] * tint[2] // 255, px[3]) for px in row] for row in src]


def rimmed(image, width, colour):
    """A dark rim round every opaque pixel, so the silhouette holds against any background."""
    h, w = len(image), len(image[0])
    out = [row[:] for row in image]
    for y in range(h):
        for x in range(w):
            if image[y][x][3]:
                continue
            near = any(image[ny][nx][3]
                       for ny in range(max(0, y - width), min(h, y + width + 1))
                       for nx in range(max(0, x - width), min(w, x + width + 1)))
            if near:
                out[y][x] = colour + (255,)
    return out


def main():
    dark, light = amethyst()
    blank_disc = disc((150, 150, 150), (205, 205, 205))
    unfinished = disc(dark, light, half=True)
    song = disc(dark, light)
    write_png(os.path.join(ASSETS, "textures/item/blank_disc.png"), blank_disc)
    write_png(os.path.join(ASSETS, "textures/item/unfinished_song.png"), unfinished)
    write_png(os.path.join(ASSETS, "textures/item/song_disc.png"), song)
    write_png(os.path.join(ASSETS, "textures/block/band_stand_sheet.png"), sheet())
    write_png(os.path.join(ASSETS, "textures/block/band_stand_disc.png"), song)

    icon = blank(128, 128)
    # The disc's pixels sit in rows 3 to 12 and columns 0 to 14: seven to a pixel is 105 by 70
    paste(icon, scaled(song, 7), 6, 30)
    paste(icon, scaled(tinted(vanilla("particle/note.png"), GOLD), 6), 66, 2)
    write_png(os.path.join(ASSETS, "icon.png"), rimmed(icon, 3, (28, 18, 40)))


if __name__ == "__main__":
    main()
