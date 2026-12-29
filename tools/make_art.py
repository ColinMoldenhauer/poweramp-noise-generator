"""Renders the cover art into assets/ (needs numpy and Pillow)."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "assets"
S, SS, N = 600, 3, 220          # output size, supersampling, points per trace
rng = np.random.default_rng(7)

def noise(exponent):
    """Noise with a power spectrum of 1/f**exponent, scaled to [-1, 1]."""
    f = np.fft.rfftfreq(N)
    f[0] = f[1]
    spec = (rng.normal(size=f.size) + 1j * rng.normal(size=f.size)) * f ** (-exponent / 2)
    spec[0] = 0
    x = np.fft.irfft(spec, N)
    return x / np.abs(x).max()

covers = {                      # background, trace, spectral exponent
    "white": ((236, 239, 244), (35, 41, 54), 0),
    "pink": ((232, 121, 156), (255, 245, 248), 1),
    "brown": ((111, 78, 55), (244, 226, 203), 2),
    "blue": ((66, 114, 196), (238, 244, 255), -1),
    "violet": ((122, 88, 168), (245, 238, 255), -2),
    "grey": ((128, 134, 143), (248, 249, 251), 0.5),
    "green": ((76, 140, 102), (236, 250, 241), 1.5),
    "custom": ((35, 41, 54), (255, 255, 255), 1.2),
}
for name, (bg, fg, exponent) in covers.items():
    img = Image.new("RGB", (S * SS, S * SS), bg)
    xs = np.linspace(60, S - 60, N) * SS
    ys = (S / 2 + 170 * noise(exponent)) * SS
    ImageDraw.Draw(img).line(list(zip(xs, ys)), fill=fg, width=5 * SS, joint="curve")
    img.resize((S, S), Image.LANCZOS).save(OUT / f"{name}.png", optimize=True)
