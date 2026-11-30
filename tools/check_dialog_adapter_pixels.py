#!/usr/bin/env python3
"""Compare logical widget footprints from the two Minecraft framebuffers."""
import argparse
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

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("forge", type=Path)
    parser.add_argument("neo", type=Path)
    args = parser.parse_args()
    compare(logical(args.forge), logical(args.neo))
