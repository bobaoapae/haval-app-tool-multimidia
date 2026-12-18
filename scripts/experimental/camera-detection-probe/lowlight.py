"""Low-light comparison on real qcarcam frames: plain tone-curve LUT vs Zero-DCE++.

No PyTorch needed: the official Zero-DCE++ checkpoint (Epoch99.pth, Li-Chongyi/Zero-DCE_extension)
is read with a restricted unpickler and the network runs in numpy.

usage:
  python -I lowlight.py export  Epoch99.pth  weights.bin            # flat float32 weights for zdce_bench.c
  python -I lowlight.py compare Epoch99.pth  frame.raw  out.png  [--synthetic-night] [--scale 12] [--x0 706]
     frame.raw = 1760x720 BGR888 dump. --synthetic-night darkens a DAY frame (linear-light x0.06 + sensor noise);
     the output is labelled as such.
"""
import io, pickle, struct, sys, time, zipfile
import numpy as np
from PIL import Image, ImageDraw

W, H = 1760, 720

# ---------- checkpoint ----------
class _Storage:
    def __init__(self, dtype): self.dtype = dtype

def load_pth(path):
    z = zipfile.ZipFile(path)
    pkl = [n for n in z.namelist() if n.endswith('data.pkl')][0]
    root = pkl[:-len('data.pkl')]
    dtypes = {'FloatStorage': np.float32}

    class U(pickle.Unpickler):
        def find_class(self, mod, name):
            if mod == 'collections' and name == 'OrderedDict':
                import collections; return collections.OrderedDict
            if mod == 'torch._utils' and name == '_rebuild_tensor_v2':
                def rebuild(storage, offset, size, stride, *a):
                    arr = storage
                    return np.lib.stride_tricks.as_strided(arr[offset:], shape=size,
                                                           strides=[s * arr.itemsize for s in stride]).copy()
                return rebuild
            if mod == 'torch' and name in dtypes:
                return _Storage(dtypes[name])
            raise pickle.UnpicklingError(f'blocked global {mod}.{name}')

        def persistent_load(self, pid):
            _, st, key, _loc, _n = pid
            raw = z.read(root + 'data/' + key)
            return np.frombuffer(raw, dtype=st.dtype)

    return U(io.BytesIO(z.read(pkl))).load()

ORDER = [f'e_conv{i}.{p}.{t}' for i in range(1, 8) for p in ('depth_conv', 'point_conv') for t in ('weight', 'bias')]

# ---------- Zero-DCE++ in numpy ----------
def dw3(x, w, b):  # x [C,H,W], w [C,1,3,3]
    C, h, wd = x.shape
    p = np.pad(x, ((0, 0), (1, 1), (1, 1)))
    o = np.zeros_like(x)
    for dy in range(3):
        for dx in range(3):
            o += p[:, dy:dy + h, dx:dx + wd] * w[:, 0, dy, dx][:, None, None]
    return o + b[:, None, None]

def pw(x, w, b):  # w [O,C,1,1]
    return np.einsum('oc,chw->ohw', w[:, :, 0, 0], x, optimize=True) + b[:, None, None]

def csdn(x, sd, i):
    p = f'e_conv{i}.'
    return pw(dw3(x, sd[p + 'depth_conv.weight'], sd[p + 'depth_conv.bias']), sd[p + 'point_conv.weight'], sd[p + 'point_conv.bias'])

def resize(img, h, w):  # [C,H,W] bilinear, half-pixel centres
    C, H0, W0 = img.shape
    ys = np.clip((np.arange(h) + 0.5) * H0 / h - 0.5, 0, H0 - 1); xs = np.clip((np.arange(w) + 0.5) * W0 / w - 0.5, 0, W0 - 1)
    y0 = np.floor(ys).astype(int); x0 = np.floor(xs).astype(int); y1 = np.minimum(y0 + 1, H0 - 1); x1 = np.minimum(x0 + 1, W0 - 1)
    fy = (ys - y0)[None, :, None]; fx = (xs - x0)[None, None, :]
    a = img[:, y0][:, :, x0]; b = img[:, y0][:, :, x1]; c = img[:, y1][:, :, x0]; d = img[:, y1][:, :, x1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy

def zero_dce_curves(x, sd, scale):
    """x [3,H,W] in 0..1 -> curve map x_r [3,H,W] (computed at H/scale, W/scale, upsampled)."""
    C, h, w = x.shape
    xd = resize(x, h // scale, w // scale)
    r = lambda v: np.maximum(v, 0)
    x1 = r(csdn(xd, sd, 1)); x2 = r(csdn(x1, sd, 2)); x3 = r(csdn(x2, sd, 3)); x4 = r(csdn(x3, sd, 4))
    x5 = r(csdn(np.concatenate([x3, x4]), sd, 5)); x6 = r(csdn(np.concatenate([x2, x5]), sd, 6))
    xr = np.tanh(csdn(np.concatenate([x1, x6]), sd, 7))
    return resize(xr, h, w), xd.shape

def zero_dce_apply(x, xr):
    for _ in range(8):
        x = x + xr * (x * x - x)
    return np.clip(x, 0, 1)

# ---------- plain curve / LUT ----------
def lut_curve(x, target=0.42, max_gain=6.0, eq_mix=0.35):
    """Global tone curve from a tiny luma histogram: adaptive gamma + partial histogram equalisation.
    Applied to luma, colour kept by scaling RGB with the luma gain (capped). One 256-entry LUT per frame."""
    Y = 0.299 * x[0] + 0.587 * x[1] + 0.114 * x[2]
    small = Y[::8, ::8]
    mean = float(np.clip(small.mean(), 1e-3, 0.99))
    g = np.clip(np.log(target) / np.log(mean), 0.30, 1.0)
    v = np.linspace(0, 1, 256)
    gamma = v ** g
    hist, _ = np.histogram(small, bins=256, range=(0, 1))
    hist = np.minimum(hist, hist.mean() * 4)            # clip limit (no huge spikes)
    cdf = np.cumsum(hist); cdf = cdf / cdf[-1]
    lut = (1 - eq_mix) * gamma + eq_mix * cdf
    lut = np.minimum(lut, v * max_gain)                # cap gain so noise in black isn't blown up
    lut = np.maximum.accumulate(lut)                   # monotonic
    idx = np.clip((Y * 255).astype(int), 0, 255)
    Yn = lut[idx]
    gain = np.where(Y > 1e-4, Yn / np.maximum(Y, 1e-4), 1.0)
    gain = np.minimum(gain, max_gain)
    return np.clip(x * gain[None], 0, 1), lut, g

# ---------- synthetic night ----------
def synthetic_night(x, k=0.06, seed=1):
    rng = np.random.default_rng(seed)
    lin = x ** 2.2 * k                                   # less light, in linear space
    photons = 1500.0                                     # full-well-ish scale for shot noise
    lin = rng.poisson(lin * photons) / photons + rng.normal(0, 0.0015, lin.shape)
    return np.clip(np.clip(lin, 0, 1) ** (1 / 2.2), 0, 1)

# ---------- io ----------
def read_rear(path, x0=706, w=W, h=H):
    b = np.fromfile(path, np.uint8)[:w * h * 3].reshape(h, w, 3)
    rgb = b[:, x0:, ::-1].astype(np.float32) / 255.0
    return rgb.transpose(2, 0, 1)

def to_img(x):
    return Image.fromarray((np.clip(x, 0, 1).transpose(1, 2, 0) * 255 + 0.5).astype(np.uint8))

def label(img, text):
    d = ImageDraw.Draw(img); d.rectangle([0, 0, 10 + 7 * len(text), 22], fill=(0, 0, 0)); d.text((5, 5), text, fill=(255, 255, 0))
    return img

def main():
    cmd = sys.argv[1]
    sd = {k: np.asarray(v, np.float32) for k, v in load_pth(sys.argv[2]).items()}
    if cmd == 'export':
        with open(sys.argv[3], 'wb') as f:
            for k in ORDER:
                f.write(sd[k].astype('<f4').tobytes())
        print('wrote', sys.argv[3], sum(sd[k].size for k in ORDER), 'floats')
        return
    raw, out = sys.argv[3], sys.argv[4]
    args = sys.argv[5:]
    scale = int(args[args.index('--scale') + 1]) if '--scale' in args else 12
    x0 = int(args[args.index('--x0') + 1]) if '--x0' in args else 706
    if '--wh' in args:  # e.g. a cluster screenshot crop: --wh 1000x570 --x0 0
        fw, fh = map(int, args[args.index('--wh') + 1].split('x'))
        x = read_rear(raw, x0, fw, fh)
    else:
        x = read_rear(raw, x0)
    tag = args[args.index('--tag') + 1] if '--tag' in args else 'real frame'
    if '--synthetic-night' in args:
        x = synthetic_night(x); tag = 'SYNTHETIC night (day frame darkened)'
    t = time.perf_counter(); y_lut, lut, g = lut_curve(x); t_lut = time.perf_counter() - t
    t = time.perf_counter(); xr, dshape = zero_dce_curves(x, sd, scale); t_cnn = time.perf_counter() - t
    y_dce = zero_dce_apply(x, xr)
    ims = [label(to_img(x), f'input: {tag}'), label(to_img(y_lut), f'LUT curve (gamma {g:.2f} + 35% eq)'),
           label(to_img(y_dce), f'Zero-DCE++ (curves at {dshape[2]}x{dshape[1]})')]
    w, h = ims[0].size
    sheet = Image.new('RGB', (w, h * 3))
    for i, im in enumerate(ims): sheet.paste(im, (0, h * i))
    sheet = sheet.resize((w // 2, h * 3 // 2), Image.LANCZOS)
    sheet.save(out)
    def stats(a):
        Y = 0.299 * a[0] + 0.587 * a[1] + 0.114 * a[2]
        return f'meanY={Y.mean():.3f} p1={np.percentile(Y,1):.3f} p99={np.percentile(Y,99):.3f}'
    print(f'{out}: {tag}; input {stats(x)} | LUT {stats(y_lut)} | ZeroDCE++ {stats(y_dce)} | '
          f'PC numpy times: lut {t_lut*1e3:.0f} ms, dce-cnn {t_cnn*1e3:.0f} ms')

if __name__ == '__main__':
    main()
