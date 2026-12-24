#!/usr/bin/env python3
"""Cuts Instrument Sans and Barlow Condensed down to the Latin letters and signs the game shows: every raster size loads
its own copy of the file (see title_fonts.py), so their weight counts. Needs fontTools.

usage: tools/fonts/subset_fonts.py <InstrumentSans[wdth,wght].ttf> <BarlowCondensed-SemiBold.ttf>
       (from google/fonts ofl/instrumentsans and ofl/barlowcondensed; writes into src/main/resources/assets/arffornia/font/)
"""
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FONT_DIR = pathlib.Path("src/main/resources/assets/arffornia/font")
SIGNS = [*range(0x2009, 0x2015), 0x2018, 0x2019, 0x201A, 0x201C, 0x201D, 0x201E, 0x2022, 0x2026, 0x202F, 0x2039, 0x203A, 0x20AC,
         0x2122, *range(0x2190, 0x2194), 0x2212]
CHARACTERS = [*range(0x20, 0x7F), *range(0xA0, 0x180), *SIGNS]


def write(font: TTFont, name: str) -> None:
    options = subset.Options()
    options.layout_features = ["kern", "mark", "ccmp"]
    options.name_IDs = ["*"]
    options.notdef_outline = True
    options.hinting = False
    cut = subset.Subsetter(options)
    cut.populate(unicodes=CHARACTERS)
    cut.subset(font)
    font.save(FONT_DIR / name)


instrument_sans, barlow_condensed = sys.argv[1:]
for weight, name in ((500, "instrument_sans_medium.ttf"), (600, "instrument_sans_semibold.ttf")):
    write(instancer.instantiateVariableFont(TTFont(instrument_sans), {"wght": weight, "wdth": 100}), name)
write(TTFont(barlow_condensed), "barlow_condensed_semibold.ttf")
