#!/usr/bin/env python3
"""Regenerates the bundled Inter fonts and their Minecraft font definitions.

Usage: build_hud_fonts.py <unzipped Inter 4.1 release dir>   (needs fonttools)

Minecraft's TTF provider can't switch on OpenType features, so tabular figures are baked
in by pointing the digits' code points at Inter's tabular glyphs.
"""
import json
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/minetuner"
UNICODES = "U+0020-024F,U+0370-03FF,U+0400-04FF,U+2000-206F,U+2190-2193,U+2212,U+2248,U+2264,U+2265"


def tabular_map(font):
    """glyph name -> tabular glyph name, read from the font's 'tnum' feature."""
    table = font["GSUB"].table
    mapping = {}
    for record in table.FeatureList.FeatureRecord:
        if record.FeatureTag != "tnum":
            continue
        for index in record.Feature.LookupListIndex:
            for sub in table.LookupList.Lookup[index].SubTable:
                sub = getattr(sub, "ExtSubTable", sub)
                mapping.update(getattr(sub, "mapping", {}))
    return mapping


def build(source, name):
    font = TTFont(source)
    mapping = tabular_map(font)
    for cmap in font["cmap"].tables:
        for code in range(ord("0"), ord("9") + 1):
            glyph = cmap.cmap.get(code)
            if glyph in mapping:
                cmap.cmap[code] = mapping[glyph]
    options = subset.Options()
    options.layout_features = []
    options.hinting = True
    subsetter = subset.Subsetter(options)
    ranges = subset.parse_unicodes(UNICODES)
    subsetter.populate(unicodes=ranges)
    subsetter.subset(font)
    font.save(ASSETS / "font" / f"{name}.ttf")


def main():
    release = pathlib.Path(sys.argv[1])
    build(release / "extras/ttf/Inter-Regular.ttf", "inter_regular")
    build(release / "extras/ttf/Inter-SemiBold.ttf", "inter_semibold")
    (ASSETS / "font/LICENSE-Inter.txt").write_bytes((release / "LICENSE.txt").read_bytes())
    # One definition per pixel size, so glyphs are rasterised 1:1 instead of being scaled.
    for name, sizes in (("inter_regular", (12, 16, 20, 24, 28, 32)),
                        ("inter_semibold", (17, 22, 28, 33, 39, 44))):
        if name == "inter_regular":
            sizes += tuple(range(9, 55, 9))  # menus: 9 px per GUI scale step
        for size in sizes:
            definition = {"providers": [
                {"type": "ttf", "file": f"minetuner:{name}.ttf", "size": size,
                 "oversample": 1, "shift": [0, 0]},
                {"type": "reference", "id": "minecraft:default"},
            ]}
            (ASSETS / "font" / f"{name}_{size}.json").write_text(json.dumps(definition) + "\n")


if __name__ == "__main__":
    main()
