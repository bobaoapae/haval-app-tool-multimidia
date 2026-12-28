"""Draws the theme's three typefaces from strokes. Needs fonttools, brotli and shapely.

RR Slim: the speed. RR Scale: numbers on the wings. RR Wide: clock, gears, titles, levels.
Everything is drawn here, so there is no font licence to carry. A character missing here falls back to Khand.
"""
import base64
import io
import math
from pathlib import Path

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from shapely.geometry import LineString, Point
from shapely.geometry.polygon import orient
from shapely.ops import unary_union

CAP = 700
# Strokes on a unit square, y up. A path that ends where it starts is closed.
O = [(.5, 1), (1, 1), (1, 0), (0, 0), (0, 1), (.5, 1)]
DIGITS = {
    "0": [O], "1": [[(.16, .82), (.56, 1), (.56, 0)]], "2": [[(0, .78), (0, 1), (1, 1), (1, .56), (0, .16), (0, 0), (1, 0)]],
    "3": [[(0, .84), (0, 1), (1, 1), (1, .52), (.32, .52)], [(.6, .52), (1, .52), (1, 0), (0, 0), (0, .16)]],
    "4": [[(.3, 1), (0, .26), (1, .26)], [(.74, .56), (.74, 0)]],
    "5": [[(.9, 1), (0, 1)], [(0, 1), (0, .57)], [(0, .57), (1, .57), (1, 0), (0, 0), (0, .12)]],
    "6": [[(.9, 1), (0, 1), (0, 0), (1, 0), (1, .56), (0, .56)]],
    "7": [[(0, .84), (0, 1), (1, 1), (.3, 0)]],
    "8": [[(.5, 1), (.95, 1), (.95, .53), (.05, .53), (.05, 1), (.5, 1)], [(.5, .53), (1, .53), (1, 0), (0, 0), (0, .53), (.5, .53)]],
    "9": [[(.1, 0), (1, 0), (1, 1), (0, 1), (0, .44), (1, .44)]],
    "-": [[(.15, .48), (.85, .48)]],
}
LETTERS = {
    "A": [[(0, 0), (0, 1), (1, 1), (1, 0)], [(0, .42), (1, .42)]], "B": [[(.5, 0), (0, 0), (0, 1), (.92, 1), (.92, .53), (0, .53)], [(.5, .53), (1, .53), (1, 0), (.5, 0)]],
    "C": [[(1, 1), (0, 1), (0, 0), (1, 0)]], "D": [[(0, 0), (1, 0), (1, 1), (0, 1)], [(0, 0), (0, 1)]],
    "E": [[(1, 1), (0, 1), (0, 0), (1, 0)], [(0, .52), (.88, .52)]], "F": [[(1, 1), (0, 1), (0, 0)], [(0, .5), (.88, .5)]],
    "G": [[(1, 1), (0, 1), (0, 0), (1, 0), (1, .48), (.55, .48)]], "H": [[(0, 0), (0, 1)], [(1, 0), (1, 1)], [(0, .52), (1, .52)]],
    "I": [[(.5, 0), (.5, 1)]], "J": [[(1, 1), (1, 0), (0, 0), (0, .25)]], "K": [[(0, 0), (0, 1)], [(0, .52), (.35, .52), (1, 1)], [(.35, .52), (1, 0)]],
    "L": [[(0, 1), (0, 0), (1, 0)]], "M": [[(0, 0), (0, 1), (1.2, 1), (1.2, 0)], [(.6, 1), (.6, 0)]], "N": [[(0, 0), (0, 1), (1, 1), (1, 0)]],
    "O": [O], "P": [[(0, 0), (0, 1), (1, 1), (1, .42), (0, .42)]], "Q": [O, [(.65, .2), (1.05, -.08)]],
    "R": [[(0, 0), (0, 1), (1, 1), (1, .42), (0, .42)], [(.5, .42), (1, 0)]],
    "S": [[(1, 1), (0, 1), (0, .52), (1, .52), (1, 0), (0, 0)]], "T": [[(0, 1), (1, 1)], [(.5, 1), (.5, 0)]],
    "U": [[(0, 1), (0, 0), (1, 0), (1, 1)]], "V": [[(0, 1), (.5, 0), (1, 1)]], "W": [[(0, 1), (0, 0), (1.2, 0), (1.2, 1)], [(.6, 0), (.6, 1)]],
    "X": [[(0, 0), (1, 1)], [(0, 1), (1, 0)]], "Y": [[(0, 1), (0, .5), (1, .5)], [(1, 1), (1, 0), (.1, 0)]], "Z": [[(0, 1), (1, 1), (0, 0), (1, 0)]],
    "/": [[(.15, 0), (.85, 1)]],
}
ACCENTS = {"Á": ("A", "'"), "Ê": ("E", "^"), "É": ("E", "'"), "Í": ("I", "'"), "Ã": ("A", "~"), "Ó": ("O", "'"), "Ç": ("C", ",")}


def rounded(path, radius):
    closed, out = path[0] == path[-1], []
    for i, (px, py) in enumerate(path):
        if (i in (0, len(path) - 1)):
            out.append((px, py))
            continue
        ax, ay = path[i - 1]
        bx, by = path[i + 1]
        la, lb = math.dist((px, py), (ax, ay)), math.dist((px, py), (bx, by))
        cut = min(radius, la * .5, lb * .5)
        a = (px + (ax - px) * cut / la, py + (ay - py) * cut / la)
        b = (px + (bx - px) * cut / lb, py + (by - py) * cut / lb)
        k = .9          # nearly a circular arc
        c1 = (a[0] + (px - a[0]) * .55 * k / .9, a[1] + (py - a[1]) * .55)
        c2 = (b[0] + (px - b[0]) * .55, b[1] + (py - b[1]) * .55)
        for n in range(9):
            t = n / 8
            out.append(tuple((1 - t) ** 3 * a[j] + 3 * (1 - t) ** 2 * t * c1[j] + 3 * (1 - t) * t * t * c2[j] + t ** 3 * b[j] for j in (0, 1)))
    return out


def build(family, width, stroke, radius, gap, letters):
    half = stroke / 2
    inner_w, inner_h = width - stroke, CAP - stroke
    shapes, advance = {}, {}

    def draw(paths, cap):
        parts = []
        for path in paths:
            points = [(half + x * inner_w, half + y * inner_h) for x, y in path]
            parts.append(LineString(rounded(points, radius)).buffer(half, cap_style=cap, join_style=1, quad_segs=6))
        return unary_union(parts)

    for char, paths in {**DIGITS, **(LETTERS if letters else {})}.items():
        shapes[char] = draw(paths, 3 if char in "5D" else 2)     # square corners, or they read as S and O
        advance[char] = width + gap + (int(.2 * inner_w) if char in "MW" else 0)
    dot = lambda x, y: Point(x, y).buffer(half * 1.25, quad_segs=4)
    middle = half * 1.25
    ring = lambda x, y, r: Point(x, y).buffer(r, quad_segs=8).difference(Point(x, y).buffer(r - stroke * .85, quad_segs=8))
    shapes["."], advance["."] = dot(middle, middle), int(2.5 * half + gap)
    shapes[","], advance[","] = LineString([(middle + 20, stroke), (middle - 20, -90)]).buffer(half, cap_style=2), int(2.5 * half + gap)
    wide = width if letters else width * 1.25
    small = wide * .195 if letters else wide * .26
    shapes["%"] = unary_union([ring(small, CAP - small, small), ring(wide - small, small, small), LineString([(wide * .16, 0), (wide * .84, CAP)]).buffer(half * .9, cap_style=2)])
    advance["%"] = int(wide + gap)
    size = 130 if letters else max(76, stroke * 1.3)
    shapes["°"], advance["°"] = ring(size, CAP - size, size), int(2 * size + gap)
    if letters:
        # A narrow character takes a narrow place.
        for char in "I":
            shapes[char] = LineString([(half, 0), (half, CAP)]).buffer(half, cap_style=2)
            advance[char] = stroke + gap
        shapes[":"], advance[":"] = unary_union([dot(middle, 180), dot(middle, 500)]), int(2.5 * half + gap)
        for char, (base, mark) in ACCENTS.items():
            box = shapes[base].bounds
            cx, y = (box[0] + box[2]) / 2, CAP + 90
            lines = {"'": [(cx - 40, y), (cx + 70, y + 130)], "^": [(cx - 120, y), (cx, y + 110), (cx + 120, y)],
                     "~": [(cx - 140, y + 20), (cx - 50, y + 80), (cx + 50, y + 20), (cx + 140, y + 80)], ",": [(cx, 0), (cx - 40, -150)]}[mark]
            shapes[char] = unary_union([shapes[base], LineString(lines).buffer(half * .9, cap_style=2)])
            advance[char] = advance[base]

    names = {char: f"u{ord(char):04X}" for char in shapes}
    order = [".notdef", "space"] + list(names.values())
    glyphs = {".notdef": TTGlyphPen(None).glyph(), "space": TTGlyphPen(None).glyph()}
    metrics = {".notdef": (width + gap, 0), "space": (int((width + gap) * .5), 0)}
    for char, shape in shapes.items():
        pen = TTGlyphPen(None)
        for polygon in getattr(shape, "geoms", [shape]):
            polygon = orient(polygon.simplify(.8), -1)
            for ring_ in [polygon.exterior, *polygon.interiors]:
                points = [(round(x + gap / 2), round(y)) for x, y in ring_.coords[:-1]]
                pen.moveTo(points[0])
                for point in points[1:]:
                    pen.lineTo(point)
                pen.closePath()
        glyphs[names[char]] = pen.glyph()
        metrics[names[char]] = (int(advance[char]), round(shape.bounds[0] + gap / 2))
    font = FontBuilder(1000, isTTF=True)
    font.setupGlyphOrder(order)
    cmap = {ord(char): name for char, name in names.items()}
    cmap[32] = "space"
    font.setupCharacterMap(cmap)
    font.setupGlyf(glyphs)
    font.setupHorizontalMetrics(metrics)
    font.setupHorizontalHeader(ascent=850, descent=-150)
    font.setupNameTable({"familyName": family, "styleName": "Regular"})
    font.setupOS2(sTypoAscender=850, sTypoDescender=-150, usWinAscent=950, usWinDescent=250, sCapHeight=CAP)
    font.setupPost()
    font.font["head"].created = font.font["head"].modified = 0
    font.font.recalcTimestamp = False
    font.font.flavor = "woff2"
    data = io.BytesIO()
    font.save(data)
    text = base64.b64encode(data.getvalue()).decode()
    return f"@font-face{{font-family:'{family}';font-display:block;src:url('data:font/woff2;base64,{text}') format('woff2')}}\n"


css = build("RR Slim", 232, 41, 100, 60, False)
css += build("RR Scale", 392, 88, 130, 74, False)
css += build("RR Wide", 720, 78, 170, 130, True)
target = Path(__file__).resolve().parents[1] / "assets/fonts.css"
target.write_text(css, "utf8", newline="\n")
print(target.stat().st_size, "bytes")
