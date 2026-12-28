"""Helpers for the detection probe report.

  python -I render.py mirage  frame.raw  mirage_out.txt  out.png      # draw Mirage boxes (0..1000 scale) on the rear crop
  python -I render.py dets    frame.raw  tfl_out.txt     out.png  [labels.txt]  # draw tfl_detect DET lines (crop pixels)
  python -I render.py night   frame.raw  out.raw                      # write a SYNTHETIC night version of a day frame (full 1760x720 BGR)
"""
import json, re, sys
import numpy as np
from PIL import Image, ImageDraw

W, H, X0 = 1760, 720, 706
COCO = None

def rear(path):
    b = np.fromfile(path, np.uint8)[:W * H * 3].reshape(H, W, 3)
    return Image.fromarray(np.ascontiguousarray(b[:, X0:, ::-1]))

def main():
    cmd = sys.argv[1]
    if cmd == 'night':
        sys.path.insert(0, __file__.rsplit('\\', 1)[0].rsplit('/', 1)[0])
        import lowlight as L
        b = np.fromfile(sys.argv[2], np.uint8)[:W * H * 3].reshape(H, W, 3)
        x = (b[:, :, ::-1].astype(np.float32) / 255).transpose(2, 0, 1)
        y = L.synthetic_night(x)
        out = (y.transpose(1, 2, 0)[:, :, ::-1] * 255 + 0.5).astype(np.uint8)
        out.tofile(sys.argv[3]); print('wrote', sys.argv[3]); return
    img = rear(sys.argv[2]); d = ImageDraw.Draw(img); cw, ch = img.size
    txt = open(sys.argv[3], encoding='utf-8', errors='replace').read()
    if cmd == 'mirage':
        outs = [l[4:] for l in txt.splitlines() if l.startswith('OUT ')]
        js = json.loads(outs[-1])
        for o in js.get('objects', []):
            x1, y1, x2, y2 = o['bbox']
            box = [x1 * cw / 1000, y1 * ch / 1000, x2 * cw / 1000, y2 * ch / 1000]
            d.rectangle(box, outline=(255, 0, 255), width=3)
            d.text((box[0] + 4, box[1] + 4), f"{o['name']} {o.get('score', 0):.2f}", fill=(255, 255, 0))
    else:
        labels = open(sys.argv[5]).read().splitlines() if len(sys.argv) > 5 else None
        for m in re.finditer(r'DET cls=(\d+) score=([\d.]+) box=(-?[\d.]+),(-?[\d.]+),(-?[\d.]+),(-?[\d.]+)', txt):
            c, s = int(m.group(1)), float(m.group(2)); box = [float(m.group(i)) for i in range(3, 7)]
            name = labels[c] if labels and c < len(labels) else str(c)
            col = (255, 60, 60) if name in ('person', 'dog', 'cat') else (0, 200, 255)
            d.rectangle(box, outline=col, width=3); d.text((box[0] + 4, box[1] + 4), f'{name} {s:.2f}', fill=(255, 255, 0))
    img.save(sys.argv[4]); print('wrote', sys.argv[4])

if __name__ == '__main__':
    main()
