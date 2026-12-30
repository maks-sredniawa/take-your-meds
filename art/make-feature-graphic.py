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

The art is the Reminder itself, drawn as a card on mint, in the words the lock screen shows it with and
with its three answers. Those are read out of the app's `strings.xml`, so the graphic cannot promise a
button the app has renamed.

    python3 art/make-feature-graphic.py
"""

import re
import sys
from pathlib import Path
from xml.etree import ElementTree

from PIL import Image, ImageDraw, ImageFilter, ImageFont

import mark

ART = Path(__file__).parent

# The strings this graphic is *about*, keyed by listing-language tag (None is the default language).
# Edit them; everything else is layout. Translate from the English, per docs/translator-brief.md.
APP_NAME = "Take your meds"
COPY = {
    None: ("A reminder at each time you set", "No account  ·  No ads  ·  No internet access"),
    "pl": ("Przypomnienie o każdej ustawionej godzinie", "Bez konta  ·  Bez reklam  ·  Bez dostępu do internetu"),
}
# The card's age and Time, which the system and the phone's clock write rather than the app.
CARD = {None: ("now", "1:00 PM"), "pl": ("teraz", "13:00")}
CARD_KEYS = ("reminder_text_public", "reminder_action_taken", "reminder_action_snooze", "reminder_action_skip")
SNOOZE_MINUTES = 10
W, H = 1024, 500
S = 4  # supersample factor; everything below is in final pixels, scaled by S at draw time

# What Play's 16:9 card takes off each side, derived from the two aspect ratios rather than measured
# once and pasted. MARGIN is the gap from the *canvas* edge, sized to leave a real margin inside the
# crop as well; render() checks every line of text against it.
CROP = round(W * (1 - (16 / 9) / (W / H)) / 2)  # 68px lost from each side
VISIBLE_MARGIN = 40  # what a viewer of the cropped graphic should actually see
MARGIN = CROP + VISIBLE_MARGIN  # 108px from the canvas edge to any content, both sides

CARD_W, CARD_H, CARD_TOP, CARD_RADIUS = 560, 196, 150, 34
CARD_PAD = 30  # the card's text must stay this far from its right edge; render() checks it
CARD_TEXT_X = 92
ACTION_GAP = 34
BADGE_RADIUS = 22
BADGE_MARK = 28
WORDMARK_SIZE = 58
TAGLINE_SIZES = (28, 24)  # the size wanted, and the smallest a longer translation may shrink to
FEATURES_SIZES = (21, 19)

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
    """Colour roles read out of `theme/Color.kt`'s light scheme, as (r, g, b)."""
    path = color_kt()
    body = path.read_text().split("lightColorScheme(", 1)[-1]
    out = []
    for role in roles:
        found = re.search(rf"\b{role} = Color\(0x[0-9A-Fa-f]{{2}}([0-9A-Fa-f]{{6}})\)", body)
        if not found:
            raise SystemExit(f"{path}: no `{role}` in the light scheme — has it been renamed?")
        h = found.group(1)
        out.append(tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)))
    return out


MINT, SAGE, INK, CREAM, CARD_INK, MUTED = scheme(
    "primaryContainer", "primary", "onPrimaryContainer", "surface", "onSurface", "onSurfaceVariant",
)


def _mix(a, b, t):
    return tuple(round(s + (g - s) * t) for s, g in zip(a, b))


def app_strings(tag, *keys):
    folder = "values" if tag is None else f"values-{tag}"
    path = ART.parent / "app/src/main/res" / folder / "strings.xml"
    found = {e.get("name"): "".join(e.itertext()) for e in ElementTree.parse(path).getroot().iter("string")}
    missing = [key for key in keys if key not in found]
    if missing:
        raise SystemExit(f"{path}: no {', '.join(missing)} — has it been renamed?")
    return [found[key] for key in keys]


def ground():
    # Built small along the diagonal and resized: a per-pixel loop at full size is slow for nothing.
    top, end = _mix(MINT, CREAM, 0.25), _mix(MINT, SAGE, 0.22)
    small = Image.new("RGB", (W // 4, H // 4))
    px = small.load()
    for y in range(small.height):
        for x in range(small.width):
            px[x, y] = _mix(top, end, (x / small.width + y / small.height) / 2)
    return small.resize((W * S, H * S), Image.BICUBIC).convert("RGBA")


def draw_mark(d, cx, cy, size, fill, hole_fill):
    """`mark.py`'s capsule and its check, centred on (cx, cy) in final pixels."""
    x0, y0, x1, y1 = mark.bounds()
    k = size / max(x1 - x0, y1 - y0)

    def tf(p):
        return ((cx + (p[0] - (x0 + x1) / 2) * k) * S, (cy + (p[1] - (y0 + y1) / 2) * k) * S)

    body, hole = mark.PARTS
    d.polygon(mark.outline(body, tf), fill=fill)
    d.polygon(mark.outline(hole, tf), fill=hole_fill)


def out_path(tag):
    return ART / ("play-feature-graphic.png" if tag is None else f"play-feature-graphic-{tag}.png")


def font(path, size):
    return ImageFont.truetype(str(path), round(size * S))


def fitted(d, text, font_file, sizes, room):
    """The largest size from `sizes[0]` down to `sizes[1]` at which `text` fits `room`."""
    size, smallest = sizes
    while size > smallest and d.textlength(text, font=font(font_file, size)) / S > room:
        size -= 0.5
    return font(font_file, size)


def draw_card(base, tag):
    """The Reminder on its card. Returns the x its widest line reaches, and the x it must not pass."""
    age, time = CARD[tag]
    title, *actions = app_strings(tag, *CARD_KEYS)
    title = title.replace("%1$s", time)
    actions = [action.replace("%d", str(SNOOZE_MINUTES)) for action in actions]
    left = (W - CARD_W) / 2
    box = [left * S, CARD_TOP * S, (left + CARD_W) * S, (CARD_TOP + CARD_H) * S]

    shadow = Image.new("RGBA", base.size, (0, 0, 0, 0))
    lowered = [box[0], box[1] + 10 * S, box[2], box[3] + 10 * S]
    ImageDraw.Draw(shadow).rounded_rectangle(lowered, CARD_RADIUS * S, fill=INK + (70,))
    base.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(14 * S)))

    d = ImageDraw.Draw(base)
    d.rounded_rectangle(box, CARD_RADIUS * S, fill=CREAM)
    cx, cy = left + 52, CARD_TOP + 50
    d.ellipse([(cx - BADGE_RADIUS) * S, (cy - BADGE_RADIUS) * S, (cx + BADGE_RADIUS) * S, (cy + BADGE_RADIUS) * S], fill=SAGE)
    draw_mark(d, cx, cy, BADGE_MARK, CREAM, SAGE)

    x = left + CARD_TEXT_X
    right = x
    for text, size, file, fill, y in (
        (f"{APP_NAME}  ·  {age}", 20, FONT_REG, MUTED, 57),
        (title, 30, FONT_BOLD, CARD_INK, 104),
    ):
        d.text((x * S, (CARD_TOP + y) * S), text, font=font(file, size), fill=fill, anchor="ls")
        right = max(right, x + d.textlength(text, font=font(file, size)) / S)
    action_font = font(FONT_BOLD, 23)
    for label in actions:
        d.text((x * S, (CARD_TOP + 160) * S), label, font=action_font, fill=SAGE, anchor="ls")
        x += d.textlength(label, font=action_font) / S
        right = max(right, x)
        x += ACTION_GAP
    return right, left + CARD_W - CARD_PAD


def render(tag):
    tagline_text, features_text = COPY[tag]
    out_file = out_path(tag)
    base = ground()
    card_right, card_limit = draw_card(base, tag)

    d = ImageDraw.Draw(base)
    room = W - 2 * MARGIN
    lines = (
        (APP_NAME, font(FONT_BOLD, WORDMARK_SIZE), INK, 112),
        (tagline_text, fitted(d, tagline_text, FONT_REG, TAGLINE_SIZES, room), INK, 404),
        (features_text, fitted(d, features_text, FONT_REG, FEATURES_SIZES, room), _mix(INK, MINT, 0.30), 446),
    )
    for text, face, fill, y in lines:
        d.text((W / 2 * S, y * S), text, font=face, fill=fill, anchor="ms")

    out = base.resize((W, H), Image.LANCZOS).convert("RGB")  # RGB: Play rejects alpha
    out.save(out_file, "PNG", optimize=True)

    # Measured, not assumed.
    widest = max(d.textlength(text, font=face) / S for text, face, _, _ in lines)
    clipped = widest > room
    overflows = card_right > card_limit
    print(f"{out_file.name}: widest line {widest:.0f}px of {room}px — "
          f"{'CLIPPED by the 16:9 crop' if clipped else 'inside the crop'}")
    print(f"  card text ends at x {card_right:.0f} of {card_limit:.0f} — {'OVERFLOWS' if overflows else 'ok'}")
    print(f"  {out.size[0]}x{out.size[1]}  {out_file.stat().st_size / 1024:.0f} KiB  mode={out.mode}")
    if clipped or overflows:
        print(f"Shorten {out_file.name}'s copy; it was written, but do not upload it.", file=sys.stderr)
        return 1
    return 0


def main():
    print(f"crop takes {CROP}px per side -> Play shows x {CROP}..{W - CROP}")
    return max(render(tag) for tag in COPY)


if __name__ == "__main__":
    sys.exit(main())
