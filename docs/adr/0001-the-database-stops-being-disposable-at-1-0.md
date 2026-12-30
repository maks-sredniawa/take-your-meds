# The database stops being disposable at 1.0, and a launch gate stands in front of Room

## Context

While a data model is still moving, carrying a hand-written migration for every field added to a
shape that will change again next week is pure cost. Room's `fallbackToDestructiveMigration` exists
for exactly that phase: bump the version, lose the data, move on.

The moment the app is installed from a store, that becomes unacceptable. Somebody's records are on
their phone and there is no other copy. Worse, the failure is *silent* — Room empties the database
and the app opens looking perfectly healthy, on a blank slate.

There is a second, less obvious hazard. The OS can start the process with no UI and nobody looking:
a `BOOT_COMPLETED` broadcast, a WorkManager job, a backup agent. Any of those touching a repository
forces the database open — so a destructive fallback can fire in the background, on a phone in
someone's pocket.

## Decision

**Before 1.0**, the debug build keeps the destructive fallback, and it is never silent: the file is
copied aside into `filesDir/preserved/` first, and a consent screen stands in front of the wipe.

**From 1.0**, every schema version that reaches a device carries a tested forward migration, and the
fallback is gone from the release build entirely.

**A launch gate reads the schema version before Room exists.** `user_version` lives in the file
header, but Room runs in WAL mode, so a recent version can sit only in `-wal` while the header still
says 0. `readUserVersion` therefore reads through a read-only SQLite connection whenever a `-wal`
holds anything, and straight from the header only when there is no log (no longer: see the
amendment); a file that is not a readable database counts as a mismatch, so it is copied aside rather
than opened.
`schemaGateDecision` turns that into one of three answers:

| | meaning |
| --- | --- |
| `Open` | this build can open the file — no mismatch, or one a registered migration can walk |
| `Consent` | a debug build with no migration to offer: show the screen, then wipe |
| `Refuse` | a release build that genuinely cannot read this file: a screen offering the copy (see the amendment) |

**The guard is structural, not procedural.** `MainApplication.container` sits behind a `lazy` that is
forced only after the gate passes. No Room object exists, so no collection of one can exist. Every
background entry point asks the same question first, through `schemaBlocksBackgroundWork()`.

## Alternatives

**Keep the container constructed and merely stop it from *collecting*.** Works today, and is one
eager `stateIn` away from silently breaking. A guard by absence-of-subscription is unwritten and
unenforceable, and it would be load-bearing for the only copy of data a user cannot retype.

**Ask "do the versions differ?" instead of asking the gate's question.** This is the shape the guard
took first, and it was wrong in a way that took a real release to find: it cannot tell *a version
this build must not open* from *a version this build has not opened yet*, and an ordinary upgrade is
the second one. Every user updating across a schema bump met the refusal screen, and the migration
that had been tested against real archives never ran.

**Trust the migration tests.** They open the database *directly* and so walk straight past the gate.
A completely green migration suite says nothing about whether a real upgrade is let through.

## Consequences

- A schema bump owes five things, listed in `docs/DOD.md`. Three are enforced mechanically by
  `scripts/schema-gate.py`; the other two are yours.
- The consent screen and the refusal screen are the same composable with a flag, and the flag decides
  whether the destructive button shows. Rendering one button that is sometimes destructive is how a
  release build ends up wiping someone's data. The button itself is `ui/wipe/SchemaMismatchContinue.kt`,
  one file per variant, so a release binary carries neither it nor its string; the flag is still
  needed because `-PreleaseShapedDebug` compiles the debug half without the destructive fallback.
- `preserved/` is never pruned. It is small and it is the last copy.

## Amendment, 2026-12-30

**The rule under *From 1.0* starts at the door, not at 1.0**: from the first closed release (Phase D),
every schema version that reaches a device carries a tested forward migration, because a tester's Dose
history is real. The app may still be on 0.x then.

**The gate reads the whole file, not only its version, and nothing deletes a corrupt one.** Reproduced
on Android 11: with a healthy header and damaged pages behind it the gate answered `Open`, and
Android's default corruption handler, which Room uses, deleted the file. A damaged schema threw
nothing at all, and the app carried on with an empty database and no copy. So:

- `readUserVersion` always opens the file through SQLite and runs `PRAGMA quick_check`. A damaged file
  is never opened: it is copied aside and refused, and background work stays away from it. The header
  shortcut described above is gone.
- It opens read-only, except beside a non-empty `-journal`: a process killed while the file was out of
  WAL mode leaves a half-written transaction that only a read-write connection can roll back. Refusing
  that file would refuse healthy data. A journal that still cannot be applied is copied aside with it.
- `schemaBlocksBackgroundWork()` reuses the gate's answer, `MainApplication.schemaMismatch`, and does
  not read the file again. Android creates the `Application` before any receiver or worker.
- Room opens through `keepCorruptOpenHelperFactory`, which keeps the file. Damage that appears while
  the app runs is an error then, and the gate's screen at the next launch.
- A backup run fails on a damaged database, so the last good backup is not replaced (ADR-0005).

The cost is one pass over the file at every process start, and a second one only when it is blocked. A
partly readable database is refused whole: reminders built from half a schedule would look right and
be wrong.

**A damaged database can be left behind from the screen, in any build.** The refusal was a dead end:
it named a copy nobody could reach, did not say that Reminders had stopped, and left clearing the app's
storage as the only way on, which deletes that copy. It now says what stopped, saves the copy as one
zip through Android's file picker, and opens a mail to the developer with nothing attached. A save
counts only once the archive has been read back and matches. For a **damaged** file it also offers an
empty app, only after a save has succeeded and a confirmation; `preserved/` stays. Two other files get
no such button:

- One from **another version**, in a release build: a later release may open it, and a gate that once
  refused every ordinary upgrade would have offered to delete data the next fix restored.
- One that **only failed to open**, in any build: a lock, a full disk or a read error says nothing about
  the data. Damaged means SQLite said so: a corruption error, a failed `quick_check` or a cut-off
  header. Anything else is copied aside and refused, and the screen offers another try.

`MainApplication.consentToWipe()` holds that line, not only the screen. It reads the file again just
before deleting, so a file that opens by then is kept and opened, and one that is no longer known to be
damaged stays refused.

**A copy that cannot be made is not a crash.** The copy used to throw in `Application.onCreate`, so a
full disk ended every launch, and every background start, before the screen could say anything. Now the
file is refused with no copy (`SchemaMismatch.preservedCopy` is null): background work stays blocked,
the screen says that no copy was made, and nothing offers an empty app, in any build. Each copy is
written under a temporary name and renamed only when whole, so a failed write cannot cost an earlier
good one, and an earlier copy of the same data is used as it is.

**Try again judges the file in the same process.** Back leaves the process alive, so opening the app
again could show the old answer. `MainApplication.tryAgain()` reads the file again, takes the copy if
it is still missing, and deletes nothing. The screen offers it where another try can help: a file that
only failed to open, or no copy.
