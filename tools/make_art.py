"""Renders the cover art and waveform presets into assets/ (needs numpy, Pillow and espeak-ng)."""
import subprocess
import tempfile
import wave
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
def spoken(word):
    """Min/max outline of a synthesised voice saying the word."""
    with tempfile.TemporaryDirectory() as tmp:
        path = f"{tmp}/word.wav"
        subprocess.run(["espeak-ng", "-v", "en", "-s", "120", "-w", path, word], check=True)
        with wave.open(path) as w:
            x = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").astype(float)
    loud = np.flatnonzero(np.abs(x) > 0.02 * np.abs(x).max())
    x = x[loud[0]:loud[-1] + 1]
    points = np.array([v for part in np.array_split(x, N // 2) for v in (part.max(), part.min())])
    return points / np.abs(points).max()

traces = {}
for name, (bg, fg, exponent) in covers.items():
    traces[name] = noise(exponent)
    img = Image.new("RGB", (S * SS, S * SS), bg)
    xs = np.linspace(60, S - 60, N) * SS
    ys = (S / 2 + 170 * traces[name]) * SS
    ImageDraw.Draw(img).line(list(zip(xs, ys)), fill=fg, width=5 * SS, joint="curve")
    img.resize((S, S), Image.LANCZOS).save(OUT / f"{name}.png", optimize=True)

for name in covers:
    traces[f"spoken-{name}"] = spoken("noise" if name == "custom" else name)
(OUT / "traces.txt").write_text(
    "".join(f"{name} " + " ".join(f"{v:.3f}" for v in trace) + "\n" for name, trace in traces.items()))
