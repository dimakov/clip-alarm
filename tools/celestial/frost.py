"""Makes the blurred page tiles cards draw (app/src/main/res/drawable(-night)-nodpi/celestial_frost.webp).

The Stitch design (docs/stitch, "Dark Celestial") puts cards at 65 % of their color over the
page's pattern with a 2px backdrop blur. Android cannot blur what lies behind a view in its own
window, but the page is one tile repeated (drawable(-night)-xxhdpi/celestial_tile.webp), so a
blurred copy of the tile, drawn at each card's place, gives the same picture (Frost.java).

The tiles are 1024 px at xxhdpi, 3 px to a dp, so the blur's 2px (CSS pixels, dp here) is a
Gaussian with a standard deviation of 6 px. It wraps around the tile's edges, as the tile
repeats, and the result is stored at half size: it has no detail a full-size copy would keep.

Needs numpy and ffmpeg (with libwebp). Run from the repository's root:
  python tools/celestial/frost.py
"""

import subprocess

import numpy as np

RES = "app/src/main/res"
TILES = {
    f"{RES}/drawable-xxhdpi/celestial_tile.webp": f"{RES}/drawable-nodpi/celestial_frost.webp",
    f"{RES}/drawable-night-xxhdpi/celestial_tile.webp": f"{RES}/drawable-night-nodpi/celestial_frost.webp",
}
SIGMA_PX = 6
QUALITY = "85"


def size(path):
    out = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "stream=width,height", "-of", "csv=p=0", path],
        capture_output=True, text=True, check=True).stdout
    width, height = out.strip().split(",")
    return int(width), int(height)


def frost(src, dst):
    width, height = size(src)
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", src, "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
                         capture_output=True, check=True).stdout
    image = np.frombuffer(raw, np.uint8).reshape(height, width, 3).astype(np.float64)

    # A Gaussian by multiplying in frequency space: the convolution wraps around the edges.
    fy = np.fft.fftfreq(height)[:, None]
    fx = np.fft.fftfreq(width)[None, :]
    gauss = np.exp(-2 * np.pi ** 2 * SIGMA_PX ** 2 * (fx ** 2 + fy ** 2))
    blurred = np.real(np.fft.ifft2(np.fft.fft2(image, axes=(0, 1)) * gauss[:, :, None], axes=(0, 1)))

    half = blurred.reshape(height // 2, 2, width // 2, 2, 3).mean(axis=(1, 3))
    pixels = np.clip(np.rint(half), 0, 255).astype(np.uint8)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
                    "-s", f"{width // 2}x{height // 2}", "-i", "-", "-c:v", "libwebp",
                    "-quality", QUALITY, dst],
                   input=pixels.tobytes(), check=True)
    print(f"{dst}: {width // 2}x{height // 2}")


if __name__ == "__main__":
    for tile, out in TILES.items():
        frost(tile, out)
