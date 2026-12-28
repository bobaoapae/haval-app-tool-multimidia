"""Draws src/vector-back.woff2: the wheel's Back sign as the single character U+21A9. Needs fonttools and brotli."""
import os
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.ttGlyphPen import TTGlyphPen

UNIT, FOOT, LEFT = 46, 18.8, .5          # font units per drawing unit; the drawing is 24 x 24, y down
STROKE, RADIUS, KAPPA = 1.6, 5.25, .5523


def at(x, y):
    return round((x - LEFT) * UNIT), round((FOOT - y) * UNIT)


def sign():
    glyph = TTGlyphPen(None)
    pen = Cu2QuPen(glyph, 1)
    outer, inner, cx, cy = RADIUS + STROKE / 2, RADIUS - STROKE / 2, 15.5, 12.75
    pen.moveTo(at(7, cy - outer))
    pen.lineTo(at(cx, cy - outer))
    pen.curveTo(at(cx + KAPPA * outer, cy - outer), at(cx + outer, cy - KAPPA * outer), at(cx + outer, cy))
    pen.curveTo(at(cx + outer, cy + KAPPA * outer), at(cx + KAPPA * outer, cy + outer), at(cx, cy + outer))
    pen.lineTo(at(4, cy + outer))
    pen.lineTo(at(4, cy + inner))
    pen.lineTo(at(cx, cy + inner))
    pen.curveTo(at(cx + KAPPA * inner, cy + inner), at(cx + inner, cy + KAPPA * inner), at(cx + inner, cy))
    pen.curveTo(at(cx + inner, cy - KAPPA * inner), at(cx + KAPPA * inner, cy - inner), at(cx, cy - inner))
    pen.lineTo(at(7, cy - inner))
    pen.closePath()
    pen.moveTo(at(1.5, 7.5))
    pen.lineTo(at(8, 3))
    pen.lineTo(at(8, 12))
    pen.closePath()
    return glyph.glyph()


font = FontBuilder(1000, isTTF=True)
font.setupGlyphOrder([".notdef", "back"])
font.setupCharacterMap({0x21A9: "back"})
font.setupGlyf({".notdef": TTGlyphPen(None).glyph(), "back": sign()})
font.setupHorizontalMetrics({".notdef": (500, 0), "back": (1030, at(1.5, 0)[0])})
font.setupHorizontalHeader(ascent=800, descent=-200)
font.setupNameTable({"familyName": "VectorBack", "styleName": "Regular"})
font.setupOS2(sTypoAscender=800, sTypoDescender=-200, usWinAscent=800, usWinDescent=200)
font.setupPost()
font.font.flavor = "woff2"
font.save(os.path.join(os.path.dirname(os.path.abspath(__file__)), "src", "vector-back.woff2"))
