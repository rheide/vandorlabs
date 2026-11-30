#!/usr/bin/env python3
"""Compare logical widget footprints from the two Minecraft framebuffers."""
import argparse
import os
import subprocess
import sys
from pathlib import Path
from PIL import Image, ImageChops

SIZE = (427, 240)
BACKGROUND = (25, 48, 73)
# Disjoint regions include a margin outside each widget to catch clipped or displaced edges.
REGIONS = {
    "idle tab": (2, 26, 94, 54), "selected tab": (94, 26, 182, 54),
    "Done": (240, 201, 426, 239), "wide button": (4, 56, 270, 90),
    "input": (4, 90, 153, 116), "slider": (4, 116, 181, 145),
    "activation selector": (199, 108, 325, 140),
    "header logo": (365, 0, 426, 27),
}

def logical(path):
    with Image.open(path) as src:
        scale, remainder = divmod(src.width, SIZE[0])
        if remainder or not scale or src.height != scale * SIZE[1]:
            raise ValueError(f"{path}: unexpected framebuffer {src.size}")
        result = src.convert("RGB").resize(SIZE, Image.Resampling.NEAREST)
        if result.getpixel((0, 0)) != BACKGROUND:
            raise ValueError(f"{path}: adapter fixture background is missing")
        return result

def footprint(image):
    # Subtle differences in alpha rounding between GL pipelines are below this threshold.
    diff = ImageChops.difference(image, Image.new("RGB", image.size, BACKGROUND))
    bands = diff.split()
    return ImageChops.lighter(ImageChops.lighter(bands[0], bands[1]), bands[2]).point(
        lambda value: 255 if value > 4 else 0)

def compare(forge, neo):
    for name, region in REGIONS.items():
        a, b = forge.crop(region), neo.crop(region)
        actual, expected = footprint(b), footprint(a)
        if expected.getbbox() is None or ImageChops.difference(actual, expected).getbbox():
            raise AssertionError(f"{name}: Forge bounds {expected.getbbox()}, NeoForge bounds {actual.getbbox()}, region {region}")
        if name == "activation selector":
            # Minecraft changed individual font glyphs. Compare the caption's position and
            # ink color, then compare the complete button surface outside the caption.
            ink = (224, 232, 236)
            def caption(im):
                mask = Image.new("RGB", im.size, ink)
                red, green, blue = ImageChops.difference(im, mask).split()
                return ImageChops.lighter(ImageChops.lighter(red, green), blue).point(
                    lambda v: 255 if v <= 4 else 0).getbbox()
            bounds = caption(a)
            if not bounds or bounds != caption(b):
                raise AssertionError(f"{name}: caption position or color differs")
            # Include the drop shadow one pixel to the right and below the ink.
            x, y, right, bottom = bounds
            for im in (a, b):
                im.paste(BACKGROUND, (x, y, right + 1, bottom + 1))
        if name in ("header logo", "idle tab", "selected tab", "Done", "activation selector"):
            error = max(high for _, high in ImageChops.difference(a,b).getextrema())
            if error > 4:
                raise AssertionError(f"{name}: color mismatch {error} at matched geometry")
    print(f"PASS {len(REGIONS)} rendered widget and logo footprints at {SIZE[0]}×{SIZE[1]} logical pixels")

def run_capture(command, root, env, marker):
    location = None
    with subprocess.Popen(command, cwd=root, env=env, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, text=True, errors="replace") as child:
        for line in child.stdout:
            print(line, end="", flush=True)
            if line.startswith(marker):
                location = root / line[len(marker):].strip()
        if child.wait():
            raise subprocess.CalledProcessError(child.returncode, command)
    if location is None:
        raise RuntimeError(f"Client completed without a capture location ({marker})")
    return location


def live():
    root = Path(__file__).resolve().parents[1]
    env = dict(os.environ, VANDOR_DIALOG_GALLERY="true", VANDOR_DIALOG_WIDGETS_ONLY="true")
    if os.name == "nt":
        forge = run_capture([sys.executable, "testclient/run_windows.py", "--focus", "utility26"],
                            root, env, "Live-client output:") / "dialog-gallery"
    else:
        forge = run_capture(["bash", "tools/focus.sh", "utility26", "--shots"], root, env, "dialog gallery:")
    command = [sys.executable, "platforms/neoforge-1.21.1/test_dialog_parity.py", "--widgets-only"]
    if sys.platform.startswith("linux") and not os.environ.get("DISPLAY"):
        command.append("--xvfb")
    neo = run_capture(command, root, env, "Dialog gallery:") / "gallery"
    return forge / "adapter.png", neo / "adapter.png"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--live", action="store_true", help="Run the two generic client fixtures sequentially")
    parser.add_argument("images", type=Path, nargs="*", metavar="PNG", help="Existing Forge and NeoForge captures")
    args = parser.parse_args()
    if args.live and not args.images:
        forge, neo = live()
    elif not args.live and len(args.images) == 2:
        forge, neo = args.images
    else:
        parser.error("supply --live or two captured PNGs in Forge, NeoForge order")
    compare(logical(forge), logical(neo))
