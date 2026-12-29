#!/usr/bin/env python3
"""Builds the start animation and the launcher icon from the intro video `art/intro/eagle-intro.mp4`.

The video (640 x 360, 10 fps) is cleaned up frame by frame:
- two colours only (DLRG yellow and red), which removes the compression noise and gives crisp, upscaled lines;
- the pale corners outside the opening circle become transparent;
- a square crop follows the eagle from the head (first frame, also the launcher icon) to the whole bird;
- lines fade out where the video or the crop cuts them off, in the icon also towards a circle (launcher masks).

Writes (commit them):
- `app/src/main/res/raw/intro.webp` - the animation, played once by the intro screen;
- `app/src/main/res/drawable-nodpi/ic_launcher_foreground.webp` and `ic_launcher_monochrome.webp` - the icon layers.

Needs Pillow and GStreamer (`gst-launch-1.0` with an H.264 decoder) to read the video.
Run: `python3 scripts/build_intro.py`
"""

import glob
import subprocess
import tempfile
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
VIDEO = ROOT / "art/intro/eagle-intro.mp4"
RES = ROOT / "app/src/main/res"

YELLOW = (0xFF, 0xED, 0x00)  # tertiaryContainer and the icon background
RED = (0xE3, 0x06, 0x13)  # the former icon's red
OUT = 720  # animation size in px
# Crop centre x, y and side in the first frame; its right edge crosses the wing instead of running along a stroke.
HEAD = (290, 175, 410)
BODY = (390, 185, 450)  # crop once the whole eagle is visible (reaches beyond the frame, padded)
PAN = (10, 22)  # frames during which the crop moves from HEAD to BODY
# Display time per frame in ms: the zoom runs a little faster than the video, the wink (frames 25, 26) slower.
DURATIONS = [90] * 22 + [120] * 3 + [220] * 2 + [130] * 3
ROUND_FADE = (0.76, 0.92)  # icon lines fade between these radii (fractions of half the visible side): gone within
# the 66 dp safe zone, which some launchers zoom to
ICON = 432  # adaptive icon layer at xxxhdpi (108 dp); the visible part is the middle 72 dp


def smooth(t):
    return t * t * (3 - 2 * t)


def contrast(lo, hi):
    """Lookup table that sharpens upscaled line edges."""
    return [round(255 * smooth(min(1, max(0, (v / 255 - lo) / (hi - lo))))) for v in range(256)]


def edge_fade(size, border):
    """White in the middle, fading to black within `border` px of each side."""
    mask = Image.new("L", size, 255)
    draw = ImageDraw.Draw(mask)
    for k in range(border):
        draw.rectangle((k, k, size[0] - 1 - k, size[1] - 1 - k), outline=round(255 * k / border))
    return mask


def round_fade(size, inner, outer):
    """White inside a centred circle of radius `inner`, fading to black at `outer` (fractions of half the side)."""
    half = size / 2
    ramp = [round(255 * smooth(min(1, max(0, (outer - d / 100) / (outer - inner))))) for d in range(142)]
    mask = Image.new("L", (size, size))
    mask.putdata([ramp[min(141, round(100 * ((x + 0.5 - half) ** 2 + (y + 0.5 - half) ** 2) ** 0.5 / half))]
                  for y in range(size) for x in range(size)])
    return mask


def crop_box(index):
    a, b = PAN
    t = smooth(min(1, max(0, (index - a) / (b - a))))
    x, y, side = (h + (e - h) * t for h, e in zip(HEAD, BODY))
    return tuple(round(v) for v in (x - side / 2, y - side / 2, x + side / 2, y + side / 2))


def layers(frame, index, crop_fade):
    """Line intensity and opacity of one frame, both OUT x OUT."""
    _, green, blue = frame.convert("RGB").split()
    # Yellow has much green, the red lines have none. Lines fade out at the frame border, where the video cuts them.
    ink = green.point(lambda v: max(0, min(255, round((215 - v) * 255 / 180))))
    ink = ImageChops.multiply(ink, edge_fade(green.size, 36))
    # The pale corners outside the opening circle have much blue and green; compression noise on lines does not.
    pale = ImageChops.multiply(blue.point(lambda v: 255 if v > 80 else 0), green.point(lambda v: 255 if v > 225 else 0))
    box = crop_box(index)  # outside the frame: no ink, opaque
    ink = ink.crop(box).resize((OUT, OUT), Image.LANCZOS).point(contrast(0.3, 0.7))
    ink = ImageChops.multiply(ink, crop_fade)
    opacity = ImageChops.invert(pale.crop(box).filter(ImageFilter.MaxFilter(3)).resize((OUT, OUT), Image.LANCZOS))
    return ink, opacity


def colour(ink, opacity):
    size = ink.size
    image = Image.composite(Image.new("RGB", size, RED), Image.new("RGB", size, YELLOW), ink)
    image.putalpha(opacity)
    return image


def icon_layer(content):
    """`content` in the visible middle two thirds of a transparent adaptive icon layer."""
    layer = Image.new(content.mode, (ICON, ICON), (0, 0, 0, 0) if content.mode == "RGBA" else 0)
    visible = ICON * 2 // 3
    layer.paste(content.resize((visible, visible), Image.LANCZOS), ((ICON - visible) // 2,) * 2)
    return layer


def read_frames(directory):
    subprocess.run(
        ["gst-launch-1.0", "-q", "filesrc", f"location={VIDEO}", "!", "decodebin", "!", "videoconvert", "!",
         "pngenc", "!", "multifilesink", f"location={directory}/f%04d.png"],
        check=True,
    )
    return [Image.open(f) for f in sorted(glob.glob(f"{directory}/f*.png"))]


def main():
    with tempfile.TemporaryDirectory() as directory:
        frames = read_frames(directory)
        if len(frames) != len(DURATIONS):
            raise SystemExit(f"expected {len(DURATIONS)} frames, got {len(frames)}")
        crop_fade = edge_fade((OUT, OUT), 50)
        cleaned = [layers(frame, i, crop_fade) for i, frame in enumerate(frames)]
    images = [colour(ink, opacity) for ink, opacity in cleaned]
    (RES / "raw").mkdir(exist_ok=True)
    images[0].save(RES / "raw/intro.webp", save_all=True, append_images=images[1:], duration=DURATIONS, loop=0,
                   quality=90, method=6)

    first_ink, _ = cleaned[0]
    # Launchers mask the icon with a circle, squircle or rounded square, the splash screen with a circle: lines must
    # fade out within the circle, or a mask's corner cuts them off hard (the wing at the lower right).
    first_ink = ImageChops.multiply(first_ink, round_fade(OUT, ROUND_FADE[0], ROUND_FADE[1]))
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(exist_ok=True)
    # The yellow comes from the icon background, so the foreground carries only the red lines.
    lines = Image.new("RGBA", (OUT, OUT), RED)
    lines.putalpha(first_ink)
    icon_layer(lines).save(nodpi / "ic_launcher_foreground.webp", lossless=True)
    white = Image.new("RGBA", (OUT, OUT), (255, 255, 255))
    white.putalpha(first_ink)
    icon_layer(white).save(nodpi / "ic_launcher_monochrome.webp", lossless=True)


if __name__ == "__main__":
    main()
