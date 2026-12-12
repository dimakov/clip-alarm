"""Makes the app's font files (app/src/main/res/font/*.ttf) from Google Fonts' variable fonts.

The design (docs/stitch/design-system.md) uses Fraunces for headings and alarm times and Plus
Jakarta Sans for the rest. Both are under the SIL Open Font License, with no reserved font
name; their licenses ship in the APK (app/src/main/assets/licenses).

The APK carries static fonts, cut down from the variable ones:
  - only the weights the app uses: Fraunces 600; Plus Jakarta Sans 400, 500 and 600;
  - Fraunces at optical size 28 (the design's headings are 24 to 32 px; Android does not set
    the optical size by itself), SOFT 0 and WONK 1, the defaults Google Fonts serves;
  - Latin, Latin-1, Latin Extended-A and punctuation only: other scripts fall back to the
    phone's fonts.

Sources (google/fonts on GitHub):
  https://raw.githubusercontent.com/google/fonts/main/ofl/fraunces/Fraunces%5BSOFT,WONK,opsz,wght%5D.ttf
  https://raw.githubusercontent.com/google/fonts/main/ofl/plusjakartasans/PlusJakartaSans%5Bwght%5D.ttf

Needs fontTools (pip install fonttools). Run:
  python build_fonts.py FRAUNCES_TTF PLUS_JAKARTA_SANS_TTF OUT_DIR
"""

import os
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

UNICODES = (
    list(range(0x20, 0x7F))  # Basic Latin
    + list(range(0xA0, 0x180))  # Latin-1 Supplement, Latin Extended-A
    + list(range(0x2000, 0x2070))  # general punctuation: – — ‘ ’ “ ” • …
    + [0x131, 0x2C6, 0x2DA, 0x2DC, 0x20AC, 0x2122, 0x2212, 0x2215, 0xFEFF, 0xFFFD]
)


def build(source, axes, dest):
    font = instancer.instantiateVariableFont(TTFont(source), axes)
    options = subset.Options()
    options.layout_features = ["*"]  # keep every feature, tabular figures among them
    options.name_IDs = ["*"]
    options.name_languages = ["*"]
    options.notdef_outline = True
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=UNICODES)
    subsetter.subset(font)
    font.recalcTimestamp = False  # the source's date, so the same sources give the same files
    font.save(dest)
    print(dest, os.path.getsize(dest))


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    fraunces, jakarta, out = sys.argv[1:]
    build(fraunces, {"wght": 600, "opsz": 28, "SOFT": 0, "WONK": 1},
          os.path.join(out, "fraunces_semibold.ttf"))
    for weight, name in ((400, "regular"), (500, "medium"), (600, "semibold")):
        build(jakarta, {"wght": weight}, os.path.join(out, f"plus_jakarta_sans_{name}.ttf"))


if __name__ == "__main__":
    main()
