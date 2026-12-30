# Definition of done — what is still open

The **live checklist**. Keep it short: when an item closes, tick it, write the *result* into whatever
long-form record you keep, and delete the detail from here. A session should be able to pick up the
work by reading this file alone.

## The standing schema gate — never ticked, checked at every bump

**An update must migrate an existing install without losing anything** (ADR-0001). This item does not
close. Whenever `APP_SCHEMA_VERSION` changes, all five hold before the release goes out:

1. `MIGRATION_x_y` written **and registered in** `APP_MIGRATIONS` for every step. A migration Room
   never runs is not a migration, and nothing about the build complains.
2. The exported `app/schemas/*/N.json` committed — every later migration is transcribed from it,
   never from the entity classes.
3. `SchemaGateTest` extended, so the **launch gate** is proven to let the upgrade through. Every
   migration test opens the database directly and walks past that gate; this assertion is the only
   thing standing in front of it.
4. A migration test proving the **rows survive** — read values back, do not merely assert nothing
   threw. `runMigrationsAndValidate` compares *shapes* and is blind to a table emptied by a cascading
   `DROP`.
5. **An actual upgrade watched on a phone**: install the previous build, put real data in it, install
   the new one over the top, confirm the app opens and the data is there.
   `./gradlew assembleDebug -PreleaseShapedDebug` is how to do this without touching a Play install —
   it is minified *and* `BuildConfig.DEBUG == false`, so migrations are registered rather than the
   destructive fallback. ⚠️ **Both halves are load-bearing**: a plain debug build takes the fallback
   and proves the opposite of what you wanted.

`scripts/schema-gate.py` enforces 1–3 mechanically in CI. Items 4 and 5 are yours.

## Owed from phase 1, on a real phone

Every reading an emulator can show is taken (`phase-1.md`, *Readings*). This one it cannot:

- [ ] **Schema 2's upgrade, from Play.** The Play install of 0.2.0 (schema 1) updated to 0.3.0 from
      the internal track, opened, its Medicines still there: the standing gate's item 5 for this bump.
      The emulator read the same upgrade with `-PreleaseShapedDebug` builds of both (R3b).

## Owed from phase 2, on a real phone

- [ ] **A night on a Xiaomi without autostart** (`phase-2.md`, R8): a Reminder the next morning, off the
      charger, in natural Doze. Before the first closed release. R8's other readings with autostart off
      passed, 2026-12-30. Autostart on was not read: off is the harder case and every Reminder came, so on
      could only be easier. If the night fails, it is repeated with autostart on.

## Before the first upload

- [x] **Delete what the app does not need.** The photo pipeline and the manual backup, 2026-11-12,
      per [`optional-modules.md`](optional-modules.md); Room, reminders, the tip and `AppBackupAgent`
      (for the database alone) stay. Phase 0, §1.
- [x] **Decide `minSdk` deliberately, before launch.** Raised from 26 to 30, 2026-12-29: the lowest API
      level read that lands an exact alarm on its minute in deep Doze. CI's floor legs moved with it.
      `phase-2.md` §1.
- [x] **Replace the placeholder mark.** A capsule with a check punched through it, 2026-11-12;
      provenance in `art/README.md`.
- [ ] **Read the themed launcher icon.** Unthemed is read (API 33 emulator, 2026-11-12); themed is
      not, as the emulator's launcher tints no icon: it needs Pixel Launcher or a real phone.
      Phase 0, R5.
- [x] **Replace the placeholder domain.** Items became Medicines with an Amount and a Note,
      2026-11-12; schema 1 redefined, not migrated. Phase 0, §2.
- [x] **Rewrite `scripts/edge-to-edge.py`'s SCENES.** They walk the Medicines list, detail and
      editor, 2026-11-12, and `screenshots.py` imports them. Phase 0, R4.
- [ ] **Make the artifact allowlists yours.** `aab-permissions.py`'s EXPECTED, FORBIDDEN and
      EXPECTED_ORIENTATION describe the template. Run all four `aab-*.py` scripts against a local
      `bundleRelease` **before the first tag** — the first app built from it found its stale table in the publish
      workflow, after the tag, with the version already spent.
- [x] **Choose the palette.** Sage, with an amber tertiary for the caution states, 2026-11-12; seeds in
      `scripts/gen_scheme.py`, contrast report all ok.
- [ ] **Make the support address work both ways.** `bootstrap.py` compiled in
      `<repo>.support@maksforge.com` (or `--support`) and wrote it into the site, the privacy policy
      and the Play docs. Mail to it arrives through the domain's catch-all; replying from it needs the
      receiving Gmail's *Send mail as* entry, confirmed. Send *Report a problem* from a non-Gmail
      account and check it lands outside Spam. One address everywhere — the listing's contact field
      and IARC's rating contact too; `ui/support/SupportConfig.kt` says why it lives on our own domain.
- [ ] **Write the listing.** `docs/store-listing.md` — every heading in it is parsed by a script.
      The Console's *Review* step then asks for the AI-generated assets declaration: the owner's to make.
- [x] **Capture the screenshots** with `scripts/screenshots.py` from a release-shaped build, in every
      listing language, into `art/play-screenshots/`. Play wants at least two before the first review.
      Five each in English and Polish, 2026-12-30, on an API 36 emulator; `art/README.md`, *The
      listing's screenshots*, has the scenes and the commands.
- [x] **Put the app on maksforge.com.** Under In development with its icon, and in the profile README,
      2026-11-12.
- [ ] **Write the privacy policy** and confirm `maksforge.com/<repo>/privacy-policy`
      serves it. Play requires a *hosted* URL, and an offline app has no server of its own.
- [ ] **Answer the Console's App content pages and write [`play-app-content.md`](play-app-content.md)
      in the same sitting** — the reasons are in front of you then and gone a week later. It moves in
      the same commit as the privacy policy, every time. Re-read *Target audience* after the content
      rating is submitted. All of it entered and sent for review 2026-12-30,
      rejected twice the same day: a health app needs an organization account. An appeal is open, and
      uploads to internal testing fail until it is settled.
- [ ] **`LICENSE` and `README.md`.** Bootstrap wrote a source-available notice and a *Contributing*
      that refuses pull requests, or with `--licence reserved` a notice that grants nothing and a
      placeholder. Keep both or replace both; they must agree.
- [x] **Create the upload keystore, outside the repo**, and put its four values in
      `local.properties`. Back it up somewhere that is not this machine: losing it means never being
      able to update the app on Play again. Fill in *The upload key* table in `RELEASING.md` the same
      day — the fingerprint is what Play asks you to compare. Created and the table filled in,
      2026-11-12; `KEYS-2026-11-12.zip` confirmed in NordPass, 2026-11-13.
- [x] **Set up the GitHub repository** — `python3 scripts/repo-setup.py` does the ruleset and the
      merge setting; the release-please PAT is the one step it cannot do, and without it no
      release PR is ever opened. *Setting up a new repository* in [`RELEASING.md`](RELEASING.md).
      **None of this is inherited from the template** — GitHub copies files, never settings — and
      the build stays green while it is all still undone. **Write the PAT's expiry date into this
      item** the day you create it: when it lapses the release PR simply stops appearing.
      Ruleset 2026-11-11. `RELEASE_PLEASE_TOKEN` is a fine-grained PAT, replaced 2026-12-30 after
      GitHub began to refuse the previous one, **expires 2027-12-29**.
- [x] **Set the five Play secrets and create the service account** (`docs/RELEASING.md`) — the
      service account is the one step CI cannot do for itself. No account permissions; two app
      permissions, on this app only; no expiry date. 2026-11-12:
      `take-your-meds-play-ci@take-your-meds-play.iam.gserviceaccount.com`, and the API reads the
      internal track with it.
- [ ] **Plan the closed test.** A new personal developer account reaches production only after a
      closed test — at the time of writing 12 testers opted in for 14 continuous days, then an access
      application. Recruit the testers before the build is ready, not after; `publish-play-closed.yml`
      moves each build to them. A tester-swap community, where developers test each other's closed
      tests, filled the apps built from this template within days. Testers: internal is the email
      list `only-me-Tester`, every closed test the group `testers-community@googlegroups.com` —
      never a per-app group or list. **The first closed release of a never-published app is made in
      the Console**; the workflow takes over after its approval ([`RELEASING.md`](RELEASING.md)).
- [x] **Decide the `applicationId` deliberately.** It is fixed the moment the Play entry is created —
      not renameable, not transferable without losing every install and review. A new MaksForge app
      is `com.maksforge.<app>`. `com.maksforge.takeyourmeds`, fixed by the Play entry, 2026-11-12.

## The tip — open until a real purchase is consumed

ADR-0007. The code is in; these are the parts only Play and a phone can prove. The steps are
*Selling the tip* in [`RELEASING.md`](RELEASING.md).

- [ ] **Keep it or delete it, before the first upload.** Deleting is in
      [`optional-modules.md`](optional-modules.md); keeping it costs Brazil's rating (14+).
- [ ] **A build with billing on internal testing**, then the four products created and active.
- [ ] **One purchase from a licence tester** on the internal install, ending in the thank-you line,
      and the *same* tip bought again — the second purchase is the proof that the first was consumed.
- [ ] **The debug build shows no tip section and no card.** Play has never heard of the `.debug`
      package, so absent is the correct reading, not a failure.
- [ ] **Content rating re-submitted** with *digital purchases* Yes, before production.

## Before the next upload

Re-declarations a change owes Play, written down the day the change merges and ticked when the
Console matches. A new permission, foreground service or data type is a Console change that waits in
*Publishing overview* for *Send for review* with the upload that needs it. Empty most of the time.

## After the closed test

- [ ] **Turn on the weekly CI run once the app is live on Play.** Add the line
      `schedule: [{cron: '47 1 * * 0'}]` under `on:` in `.github/workflows/ci.yml`; until then
      edge-to-edge runs only from the Run workflow button. GitHub's schedule is best-effort, so a
      week with no run is not a green week.
- [ ] **The production-access application is in, with its answers recorded verbatim** in
      [`play-app-content.md`](play-app-content.md). Until it is granted the production track does not
      exist. The app this template was extracted from waited one day; that is one datapoint, not a
      promise. **If it comes back rejected, read the reason before changing any artifact.** Changing
      the build first leaves you arguing the reason against a different build.
- [ ] **Add the production countries in the Console** — *Test and release → Production → Countries /
      regions*. A new app's production track targets none, the API cannot add them, and a dry run
      does not catch it ([`RELEASING.md`](RELEASING.md)).
- [ ] **Decide the first production number.** release-please never jumps to `1.0.0` by itself (with
      the major at 0 even `feat!:` bumps the minor), so it takes a `Release-As: 1.0.0` footer
      ([`RELEASING.md`](RELEASING.md)), or a deliberate decision to stay on 0.x. In order: production
      access granted, *then* that version's release notes in every locale on an ordinary branch (never
      on release-please's own, which it force-pushes), *then* the AAB and the listing go up together.

## Standing checks that never close

- [ ] **Every release: run the artifact checks on the built AAB**, not on the source.
      `aab-permissions.py` is the one that finds what a *dependency* merged into your manifest —
      a permission you never declared, or a `uses-feature` that quietly filters the app off devices.
- [ ] **Every release: read the release notes gate's output** rather than trusting it passed.
- [ ] **Every Play declaration: confirm Data safety still holds** against
      [`play-app-content.md`](play-app-content.md), and write the date of the re-read here.
- [ ] **Every dependency bump: re-run `licensee`.** The build fails on an unallowed licence, which is
      the point — but the fix is two things, the allowlist *and* the bundled text.
- [ ] **Test the release-shaped build on a device.** A missing R8 keep rule does not crash; it makes
      a feature silently stop working.
