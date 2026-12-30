#!/usr/bin/env python3
"""Render the 1024x500 Play feature graphics, one per listing language in `COPY`.

The default language's is `art/play-feature-graphic.png`; every other is
`art/play-feature-graphic-<tag>.png`, tagged like the screenshots, and `scripts/play-metadata.py`
carries each into its own listing language. A language with no graphic of its own shows the
default's, so add one only where the copy is translated.

Original art only: the mark comes from `mark.py`, the same declaration the launcher icon is
generated from, so the two assets cannot drift into being different marks. Text is *rendered* with
Noto Sans, which the OFL explicitly permits without any notice — what it restricts is redistributing
glyph outlines as art.

**Play crops this graphic.** The asset is 2.048:1 and Play drops it into a 16:9 box with
`object-fit: cover` on the search-results card, so a slice of each side never reaches a viewer. It
does not look like a bug: the graphic is correct in every local preview and in the Console's own
uploader, and wrong only on the surface most people see it on. The app this template came from met
it on a live listing, and the first app built from the template reproduced it almost exactly. So the
layout is declared against the *cropped* frame — see CROP — and render() measures what it produced and
exits non-zero rather than trusting that the constants still hold.

**The colours are read out of `theme/Color.kt`**, never pasted: the palette is regenerated from seeds
by `scripts/gen_scheme.py`, and pasted inks stay the old hue on a ground that has moved — which is
exactly what happened the first time an app built from this template changed its palette.

The ground is `feature-background.png` beside this file when there is one (cover-fitted; record its
provenance in art/README.md), and otherwise a gradient from the icon's own field into deeper sage.

The art is a day's Doses as three capsules of the mark's shape: one Taken, with the check; one Due,
in the tertiary amber; one still ahead, an outline. Play's asset guidance asks for an extension of
the icon rather than a second copy of it, and for no near-black or near-white ground.

    python3 art/make-feature-graphic.py
"""

import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

import mark

ART = Path(__file__).parent

# The strings this graphic is *about*, keyed by listing-language tag (None is the default language).
# Edit them; everything else is layout. Translate from the English, per docs/translator-brief.md.
APP_NAME = "Take your meds"
COPY = {
    None: ("A reminder at each time you set", "No account  ·  No ads  ·  No internet access"),
    "pl": ("Przypomnienie o każdej ustawionej godzinie", "Bez konta  ·  Bez reklam  ·  Bez dostępu do internetu"),
}
BACKGROUND = ART / "feature-background.png"
W, H = 1024, 500
S = 4  # supersample factor; everything below is in final pixels, scaled by S at draw time

# What Play's 16:9 card takes off each side, derived from the two aspect ratios rather than measured
# once and pasted. MARGIN is the gap from the *canvas* edge, sized to leave a real margin inside the
# crop as well, and everything is positioned against it — including the capsules, which are
# right-aligned to it rather than placed by eye, so they cannot drift back over the line when the mark
# is redrawn.
CROP = round(W * (1 - (16 / 9) / (W / H)) / 2)  # 68px lost from each side
VISIBLE_MARGIN = 40  # what a viewer of the cropped graphic should actually see
MARGIN = CROP + VISIBLE_MARGIN  # 108px from the canvas edge to any content, both sides

CAPSULE_SIZE = 140
CAPSULE_STEP = (38, 99)  # from one capsule's centre to the next, which leaves 12px between their sides
CAPSULES_CY = 250
OUTLINE_WIDTH = 6
MIN_GAP = 24  # the copy must clear the capsules by this much; render() checks it
WORDMARK_MAX = 104  # a longer app name shrinks below this to clear the capsules
TAGLINE_SIZES = (31, 24)  # the size wanted, and the smallest a longer translation may shrink to
FEATURES_SIZES = (23, 19)

FONT_DIR = Path("/usr/share/fonts/truetype/noto")
FONT_BOLD = FONT_DIR / "NotoSans-Bold.ttf"
FONT_REG = FONT_DIR / "NotoSans-Regular.ttf"


def color_kt():
    """The generated `theme/Color.kt`, found rather than spelled out so a namespace rename cannot break it."""
    found = sorted((ART.parent / "app/src/main/java").rglob("theme/Color.kt"))
    if not found:
        raise SystemExit("no app/src/main/java/**/theme/Color.kt — run scripts/gen_scheme.py first")
    return found[0]


def scheme(*roles):
    """Colour roles read out of `theme/Color.kt`'s dark scheme, as (r, g, b)."""
    path = color_kt()
    body = path.read_text().split("darkColorScheme(", 1)[-1]
    out = []
    for role in roles:
        found = re.search(rf"\b{role} = Color\(0x[0-9A-Fa-f]{{2}}([0-9A-Fa-f]{{6}})\)", body)
        if not found:
            raise SystemExit(f"{path}: no `{role}` in the dark scheme — has it been renamed?")
        h = found.group(1)
        out.append(tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)))
    return out


DEEP, DEEPEST, AMBER, MINT = scheme("primaryContainer", "onPrimary", "tertiary", "primary")
INK = mark.MARK_INK


def _mix(a, b, t):
    return tuple(round(s + (g - s) * t) for s, g in zip(a, b))


def _step(t):
    """INK mixed `t` of the way towards DEEP, componentwise.

    Two steps down from the wordmark towards the ground, so the three text weights read as one
    family. Tinted rather than grey — a neutral grey on a coloured ground looks like a mistake — and
    computed rather than pasted, for the reason in the module docstring.
    """
    return _mix(INK, DEEP, t)


GROUND_TOP = _mix(mark.GROUND, DEEP, 0.10)
GROUND_END = _mix(DEEP, DEEPEST, 0.30)
TAGLINE_INK = _step(0.10)
SUBTLE = _step(0.34)
AHEAD = _mix(MINT, DEEP, 0.30)


def ground(size):
    """`feature-background.png` cover-fitted to the canvas, or a diagonal gradient in its absence.

    Cover rather than a plain resize: a straight `resize()` would silently stretch a replacement that
    is not 2.048:1, and a stretched photograph is the kind of wrong that only looks slightly odd.
    """
    w, h = size
    if BACKGROUND.exists():
        img = Image.open(BACKGROUND).convert("RGB")
        k = max(w / img.width, h / img.height)
        scaled = img.resize((round(img.width * k), round(img.height * k)), Image.LANCZOS)
        left, top = (scaled.width - w) // 2, (scaled.height - h) // 2
        return scaled.crop((left, top, left + w, top + h))

    # Built small along the diagonal and resized: a per-pixel loop at full size is slow for nothing.
    small = Image.new("RGB", (w // 4, h // 4))
    px = small.load()
    for y in range(small.height):
        for x in range(small.width):
            t = (x / small.width + y / small.height) / 2
            px[x, y] = _mix(GROUND_TOP, GROUND_END, t)
    return small.resize((w, h), Image.BICUBIC)


def draw_capsule(base, cx, cy, fill=None, check=False):
    """One capsule from `mark.py`, centred on (cx, cy) in final pixels: filled, or an outline without `fill`.

    Painted onto its own layer so the check can be punched to full transparency rather than filled
    with a guess at the ground colour — the ground here is a gradient or a photograph, so a painted
    hole would match it at one height at best. The launcher icon gets the same hole from the same
    declaration, by winding rather than by alpha.
    """
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    x0, y0, x1, y1 = mark.bounds()
    k = CAPSULE_SIZE / max(x1 - x0, y1 - y0)

    def tf(p):
        return ((cx + (p[0] - (x0 + x1) / 2) * k) * S, (cy + (p[1] - (y0 + y1) / 2) * k) * S)

    body, hole = mark.PARTS
    edge = mark.outline(body, tf)
    if fill is None:
        # Stroked inside the silhouette, so an outlined capsule is the same size as a filled one.
        inset = 1 - OUTLINE_WIDTH / CAPSULE_SIZE
        inner = [((x - cx * S) * inset + cx * S, (y - cy * S) * inset + cy * S) for x, y in edge]
        d.line(inner + inner[:2], fill=AHEAD + (255,), width=OUTLINE_WIDTH * S, joint="curve")
    else:
        d.polygon(edge, fill=fill + (255,))
    if check:
        d.polygon(mark.outline(hole, tf), fill=(0, 0, 0, 0))
    base.alpha_composite(layer)


def out_path(tag):
    return ART / ("play-feature-graphic.png" if tag is None else f"play-feature-graphic-{tag}.png")


def fitted(d, text, font_file, sizes, room):
    """The largest size from `sizes[0]` down to `sizes[1]` at which `text` fits `room`, and whether one did."""
    wanted, smallest = sizes
    size = wanted
    while size > smallest and d.textlength(text, font=ImageFont.truetype(str(font_file), round(size * S))) / S > room:
        size -= 0.5
    font = ImageFont.truetype(str(font_file), round(size * S))
    return font, size, d.textlength(text, font=font) / S <= room


def render(out_file, tagline_text, features_text):
    base = ground((W, H)).convert("RGBA").resize((W * S, H * S), Image.BICUBIC)

    dx, dy = CAPSULE_STEP
    last_cx = W - MARGIN - CAPSULE_SIZE / 2
    art_left = last_cx - 2 * dx - CAPSULE_SIZE / 2
    draw_capsule(base, last_cx - 2 * dx, CAPSULES_CY - dy, fill=INK, check=True)
    draw_capsule(base, last_cx - dx, CAPSULES_CY, fill=AMBER)
    draw_capsule(base, last_cx, CAPSULES_CY + dy)

    d = ImageDraw.Draw(base)
    room = art_left - MIN_GAP - MARGIN
    full = ImageFont.truetype(str(FONT_BOLD), WORDMARK_MAX * S)
    wordmark_size = min(WORDMARK_MAX, int(WORDMARK_MAX * room * S / d.textlength(APP_NAME, font=full)))
    wordmark = ImageFont.truetype(str(FONT_BOLD), wordmark_size * S)
    tagline, tagline_size, tagline_fits = fitted(d, tagline_text, FONT_REG, TAGLINE_SIZES, room)
    features, features_size, features_fit = fitted(d, features_text, FONT_REG, FEATURES_SIZES, room)

    x = MARGIN * S
    d.text((x, 226 * S), APP_NAME, font=wordmark, fill=INK, anchor="ls")
    d.text((x, 280 * S), tagline_text, font=tagline, fill=TAGLINE_INK, anchor="ls")
    d.text((x, 346 * S), features_text, font=features, fill=SUBTLE, anchor="ls")

    out = base.resize((W, H), Image.LANCZOS).convert("RGB")  # RGB: Play rejects alpha
    out.save(out_file, "PNG", optimize=True)

    # Measured, not assumed. Both of these have been wrong in a graphic generated from this file.
    widest = max(d.textlength(t, font=f) / S for t, f in
                 ((APP_NAME, wordmark), (tagline_text, tagline), (features_text, features)))
    right = MARGIN + widest
    gap = art_left - right
    clipped = right > W - MARGIN
    collides = gap < MIN_GAP - 0.5 or not (tagline_fits and features_fit)
    print(f"{out_file.name}: copy spans x {MARGIN}..{right:.0f}, capsules x {art_left:.0f}..{W - MARGIN}"
          f" — {'CLIPPED by the 16:9 crop' if clipped else 'inside the crop'}")
    print(f"  copy-to-capsules gap {gap:.0f}px vs {MIN_GAP}px minimum — {'COLLIDES' if collides else 'ok'}")
    print(f"  wordmark {wordmark_size}px, tagline {tagline_size:g}px, features {features_size:g}px")
    print(f"  {out.size[0]}x{out.size[1]}  {out_file.stat().st_size / 1024:.0f} KiB  mode={out.mode}")
    if clipped or collides:
        print(f"Shorten {out_file.name}'s copy or shrink CAPSULE_SIZE; it was written, but do not upload it.",
              file=sys.stderr)
        return 1
    return 0


def main():
    print(f"crop takes {CROP}px per side -> Play shows x {CROP}..{W - CROP}")
    return max(render(out_path(tag), *copy) for tag, copy in COPY.items())


if __name__ == "__main__":
    sys.exit(main())
