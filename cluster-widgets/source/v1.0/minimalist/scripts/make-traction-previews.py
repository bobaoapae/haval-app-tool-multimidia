"""Render the animated previews the settings dialog shows for the picture combos.

Output (animated WebP, looped) in src/assets/previews/:
  traction-{none,car,text,4x4}.webp   traction_icon_style
  regen-{none,static,dynamic}.webp    regen_icon_style
  rpm-{none,dynamic}.webp             rpm_icon_style
inline.js copies them next to theme.xml, which lists them in <optionImages>.

The drawings mirror powerFlowIcon.js (86x34 geometry), the bottom REGEN indicator
and the RPM ring in dashboardInfo.js, with the colours in night.style.css and the
theme's own Khand faces. Run it again
whenever the icon or its colours change:

    python scripts/make-traction-previews.py      (needs Pillow, fonttools, brotli)
"""
import base64
import io
import math
import os
import re

from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, 'src', 'assets', 'previews')

W, H = 240, 96        # output tile image
SS = 4                # supersampling
SCALE = 2.5           # icon units -> output px (86x34 -> 215x85)

ACTIVE = (242, 245, 248, 255)
REGEN = (62, 224, 138, 255)
IDLE = (111, 122, 133, 255)
OFF = (42, 49, 56, 255)
SHELL_FILL = (5, 7, 10, 255)

# Geometry from powerFlowIcon.js
VIEW_W, VIEW_H = 86, 34
MID_Y, TYRE_TOP_Y, TYRE_BOTTOM_Y, TYRE_HALF_W = 17, 6, 28, 5
FRONT_AXLE_X, REAR_AXLE_X = 22, 76
ENGINE_W, ENGINE_H = 11, 14
BATTERY_X, BATTERY_Y, BATTERY_W, BATTERY_H, BARS = 34, 7, 30, 20, 4


def khand(weight, size):
    css = open(os.path.join(ROOT, 'src', 'fonts', 'fonts.css'), encoding='utf-8').read()
    for block in re.findall(r'@font-face\s*\{(.*?)\}', css, re.S):
        if 'Khand' in block and 'font-weight: %d;' % weight in block:
            data = base64.b64decode(re.search(r"base64,([^')]+)", block).group(1))
            font = TTFont(io.BytesIO(data))
            font.flavor = None
            buf = io.BytesIO()
            font.save(buf)
            buf.seek(0)
            return ImageFont.truetype(buf, size)
    raise SystemExit('Khand %d not found in fonts.css' % weight)


def khand_bold(size):
    return khand(700, size)


def canvas():
    return Image.new('RGBA', (W * SS, H * SS), (0, 0, 0, 0))


def with_glow(img, colour_layers):
    """Composite each (layer, glow) pair: a blurred copy under the sharp one."""
    out = img
    for layer, glow in colour_layers:
        if glow:
            blurred = layer.filter(ImageFilter.GaussianBlur(3 * SS))
            out = Image.alpha_composite(out, blurred)
        out = Image.alpha_composite(out, layer)
    return out


def finish(img):
    return img.resize((W, H), Image.LANCZOS)


def car_frame(front, rear, engine, lit):
    """front/rear: 'consume' | 'regen' | ''. engine: '' | 'on' | 'regen'."""
    ox = (W - VIEW_W * SCALE) / 2 * SS
    oy = (H - VIEW_H * SCALE) / 2 * SS
    k = SCALE * SS

    def p(x, y):
        return (ox + x * k, oy + y * k)

    base = canvas()
    layers = []
    colour = {'consume': ACTIVE, 'regen': REGEN, '': IDLE}

    for name, axle_x, shaft_to in (('front', FRONT_AXLE_X, BATTERY_X),
                                   ('rear', REAR_AXLE_X, BATTERY_X + BATTERY_W)):
        state = front if name == 'front' else rear
        layer = canvas()
        d = ImageDraw.Draw(layer)
        c = colour[state]
        d.line([p(axle_x, MID_Y), p(shaft_to, MID_Y)], fill=c, width=round(1.8 * k))
        d.line([p(axle_x, TYRE_TOP_Y), p(axle_x, TYRE_BOTTOM_Y)], fill=c, width=round(2 * k))
        for y in (TYRE_TOP_Y, TYRE_BOTTOM_Y):
            d.line([p(axle_x - TYRE_HALF_W, y), p(axle_x + TYRE_HALF_W, y)], fill=c, width=round(3.4 * k))
            r = 1.7 * k  # round caps
            for x in (axle_x - TYRE_HALF_W, axle_x + TYRE_HALF_W):
                cx, cy = p(x, y)
                d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=c)
        layers.append((layer, state == 'regen'))

    eng = canvas()
    d = ImageDraw.Draw(eng)
    ex, ey = FRONT_AXLE_X - ENGINE_W / 2, MID_Y - ENGINE_H / 2
    ecol = {'': OFF, 'on': ACTIVE, 'regen': REGEN}[engine]
    d.rounded_rectangle([p(ex, ey), p(ex + ENGINE_W, ey + ENGINE_H)], radius=1.5 * k, fill=ecol)
    layers.append((eng, engine == 'regen'))

    bat = canvas()
    d = ImageDraw.Draw(bat)
    d.rounded_rectangle([p(BATTERY_X, BATTERY_Y), p(BATTERY_X + BATTERY_W, BATTERY_Y + BATTERY_H)],
                        radius=2 * k, fill=SHELL_FILL, outline=IDLE, width=round(1.4 * k))
    pad_x, pad_y, gap = 3.4, 3.6, 2
    bar_w = (BATTERY_W - pad_x * 2 - gap * (BARS - 1)) / BARS
    for i in range(BARS):
        x = BATTERY_X + pad_x + i * (bar_w + gap)
        d.rounded_rectangle([p(x, BATTERY_Y + pad_y), p(x + bar_w, BATTERY_Y + BATTERY_H - pad_y)],
                            radius=0.8 * k, fill=REGEN if i < lit else OFF)
    layers.append((bat, False))

    return finish(with_glow(base, layers))


def text_frame(text, colour, alpha=255):
    img = canvas()
    if text:
        layer = canvas()
        d = ImageDraw.Draw(layer)
        font = khand_bold(64 * SS)
        # letter-spacing 0.08em, as in the stylesheet
        spacing = 0.08 * 64 * SS
        widths = [d.textlength(ch, font=font) for ch in text]
        total = sum(widths) + spacing * (len(text) - 1)
        x = (W * SS - total) / 2
        top, bottom = font.getbbox('FWD4x')[1], font.getbbox('FWD4x')[3]
        y = (H * SS - (bottom - top)) / 2 - top
        fill = colour[:3] + (alpha,)
        for ch, w in zip(text, widths):
            d.text((x, y), ch, font=font, fill=fill)
            x += w + spacing
        img = with_glow(img, [(layer, colour == REGEN)])
    return finish(img)


def none_frame():
    img = canvas()
    d = ImageDraw.Draw(img)
    cx, cy, r = W * SS / 2, H * SS / 2, 30 * SS
    w = 6 * SS
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=IDLE, width=w)
    off = r * 0.7071
    d.line([(cx - off, cy + off), (cx + off, cy - off)], fill=IDLE, width=w)
    return finish(img)


def spaced_text(d, x, y, text, font, fill, spacing):
    for ch in text:
        d.text((x, y), ch, font=font, fill=fill)
        x += d.textlength(ch, font=font) + spacing


def spaced_width(d, text, font, spacing):
    return sum(d.textlength(ch, font=font) for ch in text) + spacing * (len(text) - 1)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(4))


WHITE = (255, 255, 255, 255)
BAR_IDLE = (255, 255, 255, 64)       # #ffffff40


def regen_frame(level, colour=WHITE):
    """The bottom REGEN indicator: Khand 700 17px label over three 16x8 bars."""
    k = 2.8 * SS
    img = canvas()
    d = ImageDraw.Draw(img)
    font = khand(700, round(17 * k))
    spacing = 0.1 * 17 * k
    label_w = spaced_width(d, 'REGEN', font, spacing)
    top, bottom = font.getbbox('REGEN')[1], font.getbbox('REGEN')[3]
    label_h = bottom - top
    bars_w, bar_h, gap = (16 * 3 + 4 * 2) * k, 8 * k, 3 * k
    total_h = label_h + gap + bar_h
    y0 = (H * SS - total_h) / 2
    spaced_text(d, (W * SS - label_w) / 2, y0 - top, 'REGEN', font, colour, spacing)
    bx, by = (W * SS - bars_w) / 2, y0 + label_h + gap
    for i in range(3):
        x = bx + i * 20 * k
        on = i < level
        d.rounded_rectangle([x, by, x + 16 * k, by + bar_h], radius=2 * k,
                            fill=colour if on else None,
                            outline=colour if on else BAR_IDLE, width=round(1.5 * k))
    return finish(img)


RPM_RED = (255, 59, 48, 255)
RPM_TRACK = (255, 255, 255, 31)      # rgba(255,255,255,.12)
RPM_GREY = (148, 163, 184, 255)      # #94a3b8


def rpm_frame(rpm):
    """The RPM badge: 270 deg ring of 7 segments (last 2 red) around the value."""
    k = 1.25 * SS                     # 72 px badge -> 90 px tile
    size = 72 * k
    ox, oy = (W * SS - size) / 2, (H * SS - size) / 2
    unit = size / 100                 # svg viewBox is 100x100
    cx, cy = ox + 50 * unit, oy + 50 * unit
    segs, sweep, start0, gapd = 7, 270, 225, 3.5
    seg = (sweep - gapd * segs) / segs

    def ring(layer, a0, a1, colour):
        dd = ImageDraw.Draw(layer)
        steps = max(2, int((a1 - a0) * 2))
        pts = []
        for r in (44, 40):
            arc = [a0 + (a1 - a0) * j / steps for j in range(steps + 1)]
            if r == 40:
                arc.reverse()
            for a in arc:
                rad = math.radians(a - 90)
                pts.append((cx + r * unit * math.cos(rad), cy + r * unit * math.sin(rad)))
        dd.polygon(pts, fill=colour)

    base = canvas()
    for i in range(segs):
        a0 = start0 + i * (seg + gapd)
        ring(base, a0, a0 + seg, RPM_TRACK)
    lit = canvas()
    rk = max(0.0, min(segs, rpm / 1000))
    for i in range(segs):
        amount = max(0.0, min(1.0, rk - i))
        if amount > 0.001:
            a0 = start0 + i * (seg + gapd)
            ring(lit, a0, a0 + seg * amount, RPM_RED if i >= 5 else WHITE)
    img = with_glow(base, [(lit, False)])

    d = ImageDraw.Draw(img)
    vf, kf, uf = khand(300, round(30 * k)), khand(300, round(15 * k)), khand(300, round(18 * k))
    value = '%.1f' % (rpm / 1000)
    vw, kw = d.textlength(value, font=vf), d.textlength('k', font=kf)
    asc_v = vf.getbbox('0')
    v_h = asc_v[3] - asc_v[1]
    u_box = uf.getbbox('RPM')
    u_h = u_box[3] - u_box[1]
    block_h = v_h + 4 * k + u_h
    ty = cy - block_h / 2
    x = cx - (vw + k + kw) / 2
    d.text((x, ty - asc_v[1]), value, font=vf, fill=WHITE)
    kb = kf.getbbox('k')
    d.text((x + vw + k, ty + v_h - kb[3]), 'k', font=kf, fill=RPM_GREY)
    uw = spaced_width(d, 'RPM', uf, 0.5 * k)
    spaced_text(d, cx - uw / 2, ty + v_h + 4 * k - u_box[1], 'RPM', uf, RPM_GREY, 0.5 * k)
    return finish(img)


def save(name, frames):
    """frames: list of (image, ms)."""
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, name)
    imgs = [f for f, _ in frames]
    imgs[0].save(path, save_all=True, append_images=imgs[1:], duration=[ms for _, ms in frames],
                 loop=0, lossless=True, method=6)
    print(path, os.path.getsize(path), 'bytes')


if __name__ == '__main__':
    save('traction-none.webp', [(none_frame(), 1000)])
    # Same states the car cycles through on a drive: front only, all-wheel,
    # rear motor only, recovering energy, idle.
    save('traction-car.webp', [
        (car_frame('consume', '', 'on', 3), 1100),
        (car_frame('consume', 'consume', 'on', 3), 1100),
        (car_frame('', 'consume', '', 3), 1100),
        (car_frame('regen', 'regen', '', 4), 1100),
        (car_frame('', '', '', 4), 800),
    ])
    save('traction-text.webp', [
        (text_frame('FWD', ACTIVE), 1100),
        (text_frame('AWD', ACTIVE), 1100),
        (text_frame('RWD', ACTIVE), 1100),
        (text_frame('REG', REGEN), 1100),
        (text_frame('', ACTIVE), 800),
    ])
    # Shown only while both axles drive; the faint frame stands in for "hidden"
    # so the preview button isn't simply blank half the time.
    save('traction-4x4.webp', [
        (text_frame('4x4', ACTIVE, alpha=40), 1200),
        (text_frame('4x4', ACTIVE), 1600),
    ])

    save('regen-none.webp', [(none_frame(), 1000)])
    save('regen-static.webp', [(regen_frame(2), 1000)])
    # Dinâmico: steady white, then the regen pulse white -> green -> white (1.4 s,
    # the stylesheet's period) a couple of times, as when lifting off the throttle.
    pulse = []
    for n in range(10):
        t = (1 - math.cos(2 * math.pi * n / 10)) / 2
        pulse.append((regen_frame(2, mix(WHITE, REGEN, t)), 140))
    save('regen-dynamic.webp', [(regen_frame(2), 900)] + pulse * 2)

    save('rpm-none.webp', [(none_frame(), 1000)])
    # Engine winds up to the red band and settles back to idle.
    sweep = [900, 1300, 1900, 2600, 3400, 4200, 5000, 5700, 6200, 5600, 4600, 3600, 2700, 2000, 1500, 1100]
    save('rpm-dynamic.webp', [(rpm_frame(r), 140) for r in sweep] + [(rpm_frame(900), 700)])
