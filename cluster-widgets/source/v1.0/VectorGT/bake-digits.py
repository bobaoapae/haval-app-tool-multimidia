"""Original VectorGT speed numerals. Regenerate with fonttools and brotli."""
from pathlib import Path
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.svgLib.path import parse_path

# 720 cap height, 84 stroke, clipped shoulders and a narrower leading one.
zero = "M164 720H386Q530 720 530 576V144Q530 0 386 0H164Q20 0 20 144V576Q20 720 164 720Z M175 640Q104 640 104 569V151Q104 80 175 80H375Q446 80 446 151V569Q446 640 375 640Z"
six = "M510 720L455 640H189Q104 640 104 555V400Q128 428 188 428H386Q530 428 530 284V144Q530 0 386 0H164Q20 0 20 144V552Q20 720 188 720Z M175 348Q104 348 104 277V151Q104 80 175 80H375Q446 80 446 151V277Q446 348 375 348Z"
paths = [
    zero,
    "M20 555L199 720H270V0H184V598L68 495Z",
    "M25 640L84 720H381Q525 720 525 576V477Q525 387 429 341L153 198Q108 175 108 121V80H530V0H24V126Q24 222 114 267L397 413Q441 435 441 483V568Q441 640 369 640Z",
    "M23 640L80 720H369Q515 720 515 574V482Q515 402 449 369Q530 345 530 249V146Q530 0 384 0H24V80H372Q446 80 446 154V252Q446 328 370 328H145V408H360Q431 408 431 479V568Q431 640 359 640Z",
    "M20 252L329 720H428L119 253H378V443H462V253H546V173H462V0H378V173H20Z",
    "M52 720H527L471 640H132L113 434H380Q530 434 530 284V149Q530 0 381 0H21V80H370Q446 80 446 156V279Q446 354 371 354H23Z",
    six,
    "M18 720H534V640L229 0H133L440 640H18Z",
    "M174 720H376Q518 720 518 578V484Q518 402 455 370Q530 339 530 252V144Q530 0 386 0H164Q20 0 20 144V252Q20 339 95 370Q32 402 32 484V578Q32 720 174 720Z M186 640Q116 640 116 570V478Q116 408 186 408H364Q434 408 434 478V570Q434 640 364 640Z M175 328Q104 328 104 257V151Q104 80 175 80H375Q446 80 446 151V257Q446 328 375 328Z",
    six,
]
fb = FontBuilder(1000, isTTF=True)
names = [".notdef"] + list("0123456789")
fb.setupGlyphOrder(names)
fb.setupCharacterMap({ord(n): n for n in names[1:]})
glyphs = {}
for name, path in zip(names, [""] + paths):
    pen = TTGlyphPen(None)
    if name == "9":
        from fontTools.pens.transformPen import TransformPen
        parse_path(path, TransformPen(pen, (-1, 0, 0, -1, 550, 720)))
    else:
        parse_path(path, pen)
    glyphs[name] = pen.glyph()
fb.setupGlyf(glyphs)
fb.setupHorizontalMetrics({n: (370 if n == "1" else 607, 50) for n in names})
fb.setupHorizontalHeader(ascent=860, descent=-140)
fb.setupNameTable({"familyName": "VectorGT Display", "styleName": "Regular"})
fb.setupOS2(sTypoAscender=860, sTypoDescender=-140, usWinAscent=860, usWinDescent=140)
fb.setupPost()
fb.font.flavor = "woff2"
fb.save(Path(__file__).parent / "src/vector-digits.woff2")
