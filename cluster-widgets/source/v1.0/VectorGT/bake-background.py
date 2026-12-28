"""Generate the VectorGT wallpaper once, off the cluster. Requires NumPy and Pillow."""
from pathlib import Path
import numpy as np
from PIL import Image

# Bake the triangle lattice into the shared D1 and WebView artwork so it
# keeps its registration when switching from content to the OEM apertures.
y, x = np.ogrid[:720, :1920]
u = abs(x - 959.5)
light = np.exp(-((y - 556) / 173) ** 2 - (u / 1020) ** 2)
mesh_fade = np.exp(-((y - 366) / 246) ** 2 - (u / 690) ** 4)
def mesh_line(phase, width):
    return np.exp(-((np.remainder(phase + .5, 1) - .5) / width) ** 2)

mesh = np.maximum.reduce([
    np.broadcast_to(mesh_line(x / 76, .012), light.shape),
    mesh_line(x / 76 + y / 44, .016),
    mesh_line(x / 76 - y / 44, .016),
])
light += .20 * mesh * mesh_fade * (1 - .43 * light)
for t in (np.clip((720 - y) / 70, 0, 1), np.clip((960 - u) / 150, 0, 1)):
    light *= t * t * (3 - 2 * t)
light = np.clip(light, 0, 1)
# A single colour ramp keeps the embedded PNG small.
image = Image.fromarray(np.rint(255 * light).astype("uint8"))
ramp = np.linspace([0, 0, 0], [28, 73, 118], 256)
image.putpalette(np.rint(ramp).astype("uint8").tobytes())
image.save(Path(__file__).with_name("car-bg.png"), optimize=True)
