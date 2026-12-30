# Identity assets

Source art for the launcher icon and the Play listing. **Everything in `app/src/main/res` that draws
the mark is generated from here** — edit `mark.py` and regenerate, never hand-edit the path data in
the `VectorDrawable`s.

| Asset | Source | State |
| --- | --- | --- |
| `mark.py`'s MARK and HOLE curves | constructed from the geometry under *Provenance* | final |
| `concept.png` | the concept the mark was chosen from, with its provenance below | committed |
| `drawable/ic_launcher_{background,foreground,monochrome}.xml`, `drawable/ic_notification.xml`, `mipmap-*`, `play-icon-512.png` | `mark.py` → `make-launcher-icon.py` | generated |
| `play-feature-graphic.png`, `play-feature-graphic-<tag>.png` (1024×500, one per translated listing; `COPY`) | `mark.py` + `theme/Color.kt` (+ `feature-background.png` if present) → `make-feature-graphic.py` | generated |
| `play-screenshots/<n>_<scene>-<tag>.png` | `scripts/screenshots.py --numbered`, seeded or `--build release` → `pad-screenshot.py`; see *The listing's screenshots* | captured 2026-12-30, English and Polish |

## The mark

`mark.py` is the single definition, as **two cubic subpaths** — the silhouette and a hole punched
out of it. Both generators import it, so the launcher icon, the notification icon and the feature
graphic cannot drift into being different marks.

What ships is a capsule tilted to the upper right with a check punched through it: a Dose answered
Taken, without a cross, an Rx or anything else that claims medical authority (ADR-0011).

- **Recolouring is two values in `mark.py` and a re-run**: `GROUND` (the icon's field) and
  `MARK_INK` (the mark on it). `make-launcher-icon.py` writes every drawable from them, the
  background included — it used to be hand-written, and a second copy of a colour in a file nobody
  regenerates is the drift the first app built from this template found the first time its palette
  moved.
- Take the colours from the app's generated scheme (`scripts/gen_scheme.py`) rather than picking
  them for the icon, so the identity and the app agree. **Judge the ground at 44dp on a real home
  screen, light and dark**: a dark tone of a warm hue is brown, and a gradient's middle is the same
  brown at launcher size. A flat mid-tone role (`surfaceVariant`) under `primary` is what survived.
- The feature graphic **reads its colours out of `theme/Color.kt`**, so a regenerated palette
  reaches the listing by re-running the script. Pasted inks stay the old hue on a ground that moved.
- **The hole must be a real hole in the path**, not a shape painted in the background colour. A
  themed launcher (API 33+) tints the whole monochrome layer one flat colour, and a painted hole
  simply vanishes.

## Where the art has to come from

**Use art you have the right to ship.** This is not a formality — it is the thing most likely to
block a first Play upload, and it is discovered late.

- An icon traced from an **emoji font** carries that font's licence. Noto Emoji is Apache-2.0 or
  OFL depending on the release, and both impose obligations on the *outlines* — which is what
  tracing copies.
- A **stock icon** is somebody's asset with somebody's terms, whatever the site's marketing says.
- **Art you drew, or art generated from your own prompt, is clean.** Keep a note of which, in this
  file, so the provenance survives you forgetting it.

Rendering *text* with a font is a different question from redistributing its *outlines*: the OFL
explicitly permits documents produced with a font. `make-feature-graphic.py` renders the wordmark
with Noto Sans on that basis and ships no glyph outlines.

## Replacing the mark

```bash
# 1. Draw or generate a concept image, and put it beside this file.
python3 art/trace-mark.py concept.png   # prints cubic path data
#    Set CROP and the concept's two tones at the top of trace-mark.py first — they describe the
#    *image being traced*, not the app. Paste MARK and HOLE into art/mark.py, with your colours.

# 2. Regenerate everything that derives from it.
python3 art/make-launcher-icon.py       # icons, mipmaps, the 512² Play asset
python3 art/make-feature-graphic.py     # the 1024×500 listing graphics
```

`make-launcher-icon.py` prints a **safe-radius check** and will tell you when the art is clipped by
a circular launcher mask. It is a real constraint rather than a formality: a launcher may mask the
icon to a 66dp circle, so anything outside a 33dp radius from the centre is cut off. Shrink
`ART_SIZE` until it says `inside`.

Two sizes worth knowing, both already handled:

- The **notification icon** is scaled up relative to the launcher icon. At the launcher's own art
  size the mark would be a speck in a 24dp slot.
- The **flat mipmaps** are cropped to the 72dp a launcher actually shows of the 108dp adaptive
  canvas, so they match what the adaptive icon looks like rather than appearing to shrink.

## The feature graphic and Play's crop

Play shows the 1024×500 graphic in a **16:9 box with `object-fit: cover`** on the search-results
card, so 68px of each side never reaches a viewer. It is correct in every local preview and in the
Console's uploader, and wrong only on the surface most people see. `make-feature-graphic.py` lays out
against the cropped frame, prints the spans it measured, and **exits 1** when the copy is clipped or
runs into the capsules. A longer translation's tagline shrinks to fit, down to a floor; past that,
shorten the tagline rather than moving the margin.

The art is three capsules of the mark's shape, a day's Doses: one Taken, one Due in the amber, one
still ahead. Play's asset guidance asks for an extension of the icon, not a second copy of it, and
warns against near-black and near-white grounds, which is why the ground is the icon's own sage.

A photographic ground is `art/feature-background.png` (cover-fitted, never stretched). Record where
it came from in the provenance table below, like the concept image.

## The listing's screenshots

Five, in upload order. The first two are meant to explain the app with nothing else beside them.

| # | Scene | Shows |
| --- | --- | --- |
| 1 | `today` | Today at 13:00: a Dose Taken, one Missed and one Due |
| 2 | `reminder` | the Reminder in the phone's notification shade, with Taken, Snooze and Skip |
| 3 | `medicine-edit` | a Medicine being edited: name, Amount and Note in the user's words, its Time |
| 4 | `first-run` | the first-run screen: what the app does, where the data is, not medical advice |
| 5 | `medicines` | the Medicines list, from the dark cell |

`--build release` shoots whatever is set up on an install from Play, and is still the route once
there is one. This set is seeded instead. `--seed listing` puts every scene on `SampleData.seedListing`:
a list a person could have, generic names only, in the app's language. `--clock 13:00` holds the
phone's clock there, because Today and the Reminder are derived from it.

Three things about the phone are not the script's to set, and all three show in a shot:

- **The app's label.** An expanded notification names its app, and a debug build is called
  *Take your meds debug*. The capture build carries the shipped label, as a change that is not committed.
- **The screen.** Play wants 9:16 at 1080×1920 or more for its larger formats. An emulator set to
  exactly that needs no padding, so `pad-screenshot.py` only drops the alpha channel. The Pixel 9
  skin also draws its rounded corners into a screenshot, as black wedges.
- **The system's language.** The shade's own words, its date and a 24-hour clock follow SystemUI's
  language and not the app's. SystemUI keeps the clock and date formats it had until the time zone
  changes, so the zone is moved and put back.

```bash
# An emulator of your own, API 36, named in ANDROID_SERIAL. Swipe its own notifications away first.
adb shell cmd overlay disable --user 0 com.android.internal.emulation.pixel_9
adb shell cmd overlay disable --user 0 com.android.systemui.emulation.pixel_9
adb shell wm size 1080x1920

sed -i 's/Take your meds debug/Take your meds/' app/src/debug/res/values/strings.xml
./gradlew assembleDebug -PreleaseShapedDebug
git checkout app/src/debug/res/values/strings.xml
adb install -r -t app/build/outputs/apk/debug/app-debug.apk

zone=$(adb shell getprop persist.sys.timezone)
for tag in en pl; do
    adb shell cmd locale set-app-locales com.android.systemui --locales "$([ $tag = pl ] && echo pl-PL)"
    adb shell cmd alarm set-timezone UTC && adb shell cmd alarm set-timezone "$zone"
    scripts/screenshots.py --out "$RAW/$tag" --locale $tag --numbered --seed listing --clock 13:00 \
        --scene today,reminder,medicine-edit,first-run,medicines
    for shot in "$RAW/$tag"/light/[1-4]_*.png "$RAW/$tag"/dark/5_*.png; do
        python3 art/pad-screenshot.py "$shot" "art/play-screenshots/$(basename "$shot")"
    done
done
adb shell cmd locale set-app-locales com.android.systemui --locales
```

## Provenance

| File | Where it came from | Licence / terms |
| --- | --- | --- |
| `concept.png` and `mark.py` | Drawn for this app as plain geometry: a 176×92 stadium rotated −45°, and a 13-wide round-capped check through (−24, 2), (−7, 19), (26, −16) punched out of it as one outline. No traced, stock or font art | the app's own, as `LICENSE` |
| `feature-background.png` | *(if used)* | |
