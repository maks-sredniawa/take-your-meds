# Phase 2 — An unanswered Dose is asked about once more, then called Missed, and a stranger can use the app

Sequence lives in [`PLAN.md`](PLAN.md); the live worklist lives in [`DOD.md`](DOD.md). Relies on
ADR-0009 (Due and Missed are computed, Taken and Skipped stored), ADR-0010 (the Follow-up is one more
Reminder time on the one alarm), ADR-0003 (what autostart costs) and ADR-0011 (the app never
advises). Amends ADR-0001, ADR-0008, ADR-0009 and ADR-0010 (*Documents this phase amends*).
[`CONTEXT.md`](../CONTEXT.md) already names every term used here; it is owed the numbers behind
*Follow-up* and *Missed*, *Reminder* losing its "(later)" before Skip, and *Today* gaining yesterday's
late Doses.

**What closing this phase means.** Today a Dose nobody answers stays Due until midnight and then
vanishes, one tap deletes a Medicine for good, and nothing in the app says that a phone may stop it
from running. After this phase an unanswered Dose is reminded once more, then reads Missed and stays
answerable; a Dose can be Skipped; deleting asks first; the phone settings that silence Reminders are
named with what they cost; and a first run says what the app is and is not. What a device can be
asked: does the Follow-up arrive and sound while the first Reminder is still in the tray, in deep
Doze, after a reboot and across midnight (*Readings*).

`PLAN.md`'s entry for this phase is wrong in three places, found while planning:

1. **Editing a Schedule without rewriting past Doses shipped in phase 1** (`ScheduleDao.saveTimes`,
   `phase-1.md` §2), and so did keeping a deleted Medicine's answered Doses (`dose_records` has no
   foreign key). What is left of both is the confirmation (§4).
2. **There is no History to keep them in.** History is phase 3, so the confirmation may not promise
   a place the user can look.
3. **The door cannot open at the end of this phase.** Play reviews the first closed release together
   with the listing, the App content answers and the health declaration, and `PLAN.md` puts all of
   those in Phase N, the last phase. They move to a phase of their own, **Phase D — The door**,
   straight after this one. They are Console and copy work with a different cost from this phase's
   code (`PLAN.md` rule 2).

---

## 0. What this phase inherits

| Piece | Today | After phase 2 |
| --- | --- | --- |
| `data/Doses.kt`, `DoseState` | Upcoming, Due, Taken | plus Skipped and Missed |
| `data/Doses.kt`, `isCurrent` | private; bounds what a re-plan posts | the one definition of "not yet Missed", read by the planner and by Today |
| `DoseAnswer` | `Taken` | plus `Skipped`: stored by name, so no migration |
| `work/ReminderNotification.kt` | Taken, Snooze; `setOnlyAlertOnce(true)` | plus Skip; the Follow-up alerts again (§2) |
| `work/BatteryExemption.kt`, `Autostart.kt` | hand-offs with no caller | called by the setup screen (§5) |
| `AppPreferences.onboardingDone` | a key nothing in the app reads or writes | the first run's flag (§6) |
| `MedicineDetailScreen` | the bin deletes at once | the bin asks first (§4) |

**The schema does not change.** Skipped is a new enum name, Missed and the Follow-up are derived, and
the two new flags are preferences. Schema 2 is what goes through the door.

**The asymmetry that shapes the phase: battery state can be read back and autostart cannot.** One may
have a row that clears itself; the other may only say what a refusal costs (`PLAN.md` rule 4).

## What is in, and what is deliberately not

**In:** Skip, on the Reminder and on Today; the Follow-up; Missed, on Today, still answerable;
yesterday's late Doses on Today until they are Missed; a confirmation before a Medicine is deleted;
the setup screen, its card and its Settings row; the first run; `minSdk` decided on a reading.

**Not in, and each with a reason rather than a phase:**

- **Yesterday's Missed Doses.** Showing them needs a screen for days other than today, and that
  screen is History. A list of past failures on the home screen is also what `CONTEXT.md` refuses.
- **Changing an answer after its Undo has gone.** It needs a row that opens, which is History's.
- **A chosen Follow-up time.** One more setting to get wrong, about a default nobody has tried yet.
- **More than one Follow-up.** `CONTEXT.md` defines it as *the one extra Reminder*.
- **The listing, screenshots and App content.** Phase D, above.

**The tempting one: remove a Reminder from the tray when its Dose becomes Missed.**
`setTimeoutAfter` would do it with no alarm. The owner decided on 2026-11-13 that only an answer
clears a Reminder, and it holds here: the Reminder names its Time, its Taken is a legitimate late
answer, and the next Dose of the same Medicine already removes it. Clearing it early would leave
somebody who looks at the phone at noon with no sign of the 9:00 Dose.

---

## Checkpoints

Each leaves the app working and ships its copy in English and Polish.

| | Checkpoint | Merges | Depends on |
| --- | --- | --- | --- |
| **A** | **The gate** — which Android versions can be promised a Reminder on its minute? | `minSdk`, `build:` | — |
| **B** | **Skip** — the answer, the third action, Today, Undo for both answers | `feat:` | — |
| **C** | **The Follow-up and Missed** — the derivation, the planner, Today, yesterday's late Doses | `feat:` | B |
| **D** | **The delete confirmation** | `feat:` | B, C |
| **E** | **Keep reminders coming** — the card, the screen, the Settings row | `feat:` | A |
| **F** | **The first run** | `feat:` | — |
| **G** | **The readings**, and the documents | `docs:` | all |

**C is one checkpoint although it is the largest.** Missed without the Follow-up would call a Dose
Missed after a single Reminder, which is not what the word means. **B goes first** because C's Missed
card carries both answers. **D follows both**, because its text names skipped and missed Doses. **F is
small and independent**, and can run beside B and C.

No release needs holding: there is no schema change, and no checkpoint leaves half a promise.

---

## 1. The gate: which Android versions can be promised a Reminder on its minute?

Phase 1 owed this to a real Android 8–11 phone, because the one old emulator it tried (API 26) never
idles AlarmManager. It did not try the API 30 and API 33 images. Both idle it, but only after Doze is
stepped through one maintenance window (*Readings*, G1).

### The question, in the form that can be measured

On an emulator whose `dumpsys alarm` shows AlarmManager idling, with the debug build killed and the
device in deep Doze: does the planner's exact alarm post its Reminder within 60 s, three times out of
three (G1), and does a second alarm, armed from inside the first firing for five minutes later, do the
same (G2)? An image that does not idle AlarmManager gives **no reading**, whatever its lateness says.

### The verdicts, decided now rather than argued about later

*Written before API 26 and API 30 were read; API 33 was already in.* `minSdk` becomes **the lowest API
level that idles AlarmManager and passes G1 three times out of three**:

1. **API 26 passes** → `minSdk` stays 26.
2. **API 26 is unread or fails, and API 30 passes** → `minSdk` rises to 30.
3. **Neither passes** → `minSdk` rises to 33, which has passed.

G2's second alarm, if over 60 s late on a version that stays, goes to *Known gaps* with its number and
does not raise `minSdk`: the second Reminder arrives late, it is not lost (`phase-1.md` §1, verdict 2).

Raising is the safe direction **now and only now**. The only installs are the owner's own, from
internal testing; after the door a raise strands testers on their last build, while lowering stays
free.

### The verdict, taken *(2026-12-29)*

> **Verdict 2, confirmed by the owner: `minSdk` rises from 26 to 30.** API 30 passes G1 three times out of three, within 0.6 s.
> API 26 stays unread: its image never idles AlarmManager, whatever the stepping.

- **G2 fails on API 30, and the platform is why.** The second of two Reminders five minutes apart
  landed 4 min 00 s late in both runs. Android there allows an app one allow-while-idle alarm per nine
  minutes, and `dumpsys alarm` showed the alarm moved to exactly that moment. API 33 has a quota of 72
  an hour instead and landed both on time. The Reminder is late, not lost (*Known gaps*).
- **The Snooze (10 minutes) and the Follow-up (30) both clear nine minutes**, which is one more reason
  not to shorten either.
- **API 27–29 were not read**: no image of them is installed here. `minSdk` can come down to whichever
  passes G1 later, at no cost to anyone.

## 2. The Follow-up (C)

**A Dose gets one Follow-up, `FOLLOW_UP_AFTER` after its Reminder time.** **Decided by the owner, 2026-12-29: 30 minutes.** Long
enough that finishing breakfast is not nagged, short enough to leave 90 minutes in which to act on it
before the Dose is Missed. A Snooze moves the Reminder time, so the Follow-up moves with it: 30
minutes after the Snooze's end. A Snooze tapped on the Follow-up earns another Follow-up for the same
reason: it sets a new Reminder time.

It is derived, never stored, beside `Dose.reminderAt`:

| Function | Change |
| --- | --- |
| `nextReminderTime` | the earliest of every unanswered Dose's Reminder time **and Follow-up time** after `now`, without the Follow-ups the first two rules below leave out |
| `dosesToPost(armedFor, now)` | a Dose whose Reminder time **or Follow-up time** is in the window, still under `isCurrent` |
| `dosesToRepost` | unchanged: a boot posts each current Dose once |

- **A Follow-up at or after the same Medicine's next Dose is neither posted nor armed.** `isCurrent`
  already says so for posting, and `nextReminderTime` asks it at the Follow-up's own time. A wake-up
  that posts nothing would spend Android 11's nine-minute allowance (§1) and make another Medicine's
  Reminder late.
- **A Dose gets no Follow-up once its Time is no longer in the Medicine's Schedule in force.** Removing
  or moving 9:00 at 9:10 cancels the 9:30 Follow-up, for posting and arming alike; adding 21:00 at 9:10
  does not. The Dose itself stays Due and answerable (ADR-0009). A pending Snooze is kept, because the
  user asked for it.
- **A firing that covers both times posts once**, as the plain Reminder.
- **`reminderPostedThrough` needs no change**: it is a time, and a Follow-up's time is later than its
  Reminder's.
- **A Reminder swiped away comes back as the Follow-up.** That is what it is for.

**The Follow-up has to sound, and today it would not.** It is posted under the same Dose's tag, so it
replaces the first Reminder, and `setOnlyAlertOnce(true)` makes an update to a visible notification
silent. The case it exists for, a Reminder nobody noticed and still in the tray, is exactly the silent
one. So the plan says which posted Doses are Follow-ups, and those are built with
`setOnlyAlertOnce(false)`. No test can hear this; R1 reads it.

## 3. Missed and Skip (B, C)

**A Dose is Missed when it is unanswered and no longer current**: `DUE_REPOST_LIMIT` (2 hours) past
its Reminder time, or the same Medicine's next Dose has reached its Time. This is the owner's decision
of 2026-11-13 (`phase-1.md` §5) and introduces no second number.

| At | A 9:00 Dose, unanswered | Tray |
| --- | --- | --- |
| 8:59 | Upcoming | — |
| 9:00 | Due | the Reminder |
| 9:30 | Due | the Follow-up, in its place |
| 11:00 | Missed, still answerable | unchanged |
| any time, on *Snooze* | Due again, Snoozed until | withdrawn, back at the Snooze's end |

`stateAt` gains the day's Doses as an argument, because the next-Dose rule compares a Dose with its
neighbours. Today reads yesterday, today and tomorrow for the same reason: 23:30 can be ended by
00:10. Tomorrow is read because its first Dose can end a Snooze that runs past midnight; it is not
shown.

**A Missed Dose can be answered from Today**, Taken or Skipped, with the real answer time (ADR-0009:
a late answer is allowed).

**Yesterday's late Doses stay on Today while they are current.** A 23:30 Dose has its Follow-up at
00:00 and is Missed at 01:30; without this the Follow-up opens a Today that does not contain the Dose
it names. An answered one stays until `DUE_REPOST_LIMIT` after the later of its Time and its answer, so
answering does not make its row vanish under the finger. The answer's time is what counts, because the
answer deletes the Snooze the bound was measured from.

**Skip** is the Reminder's third action and an answer on Today. It writes a `DoseRecord` with
`Skipped` under the planner's lock, removes the Reminder, deletes any Snooze and re-plans: Taken's own
path, so `DoseRepository.markTaken` and `ReminderPlanner.markTaken` take the answer as an argument
rather than gaining a twin. Undo follows either answer. It also puts back the Snooze the answer deleted,
so the Dose returns to exactly the state it had; the answer hands that Snooze back with the record.
The tip's count stays Taken only (ADR-0007).

**Layout, decided by the owner, 2026-12-29, from a design pass (Fable), with those of §4–§6.** A filled `Card` on Today means a Due Dose and nothing
else; an icon on a Dose means an answer is recorded.

| State | Container | State line | Buttons |
| --- | --- | --- | --- |
| Upcoming | `OutlinedCard` | none | none |
| Due | `Card` | *Due* | *Skip* (text), *Mark as taken* (tonal) |
| Missed | `OutlinedCard` | *Missed*, `labelLarge`, `onSurface`, no icon | *Skip* and *Mark as taken*, both text |
| Taken | `OutlinedCard` | check icon, *Taken at HH:MM* | none |
| Skipped | `OutlinedCard` | a dash in a circle (`ic_dose_skipped`, new), *Skipped*, no time | none |

- **On a Missed Dose neither answer is favoured.** A tonal *Mark as taken* hours later reads as a
  prompt to take it now, which is advice (ADR-0011) and the double dose the next-Dose rule exists for.
- **The buttons are an end-aligned `FlowRow`, *Mark as taken* always last**, so in Polish or at 200%
  Skip wraps above it. TalkBack should reach *Mark as taken* first (`traversalIndex`: check on the
  emulator). Name, Amount and state line merge into one node.
- **Yesterday's Doses come first, their header reading *Yesterday, 23:30*.** `groupsOf` groups by Time
  alone and keys the header `time-23:30`; a daily 23:30 Medicine has yesterday's and today's Dose on
  screen at 00:20, which would merge them or crash the list on a duplicate key. Both gain the date.
- **The Undo snackbar's text follows the answer**, and Undo returns the Dose to Due or Missed.
- **`TipAskCard` becomes an `OutlinedCard`**, so the filled one keeps its meaning.

| Key | English |
| --- | --- |
| `dose_skip` | Skip |
| `dose_skipped` | Skipped |
| `dose_missed` | Missed |
| `dose_marked_skipped` | Marked as skipped |
| `today_header_yesterday` | Yesterday, %1$s |
| `reminder_action_skip` | Skip |
| `reminder_text_followup` | Not answered yet · %1$s · your %2$s dose |
| `reminder_text_followup_public` | A dose from %1$s is not answered yet |

*Not answered yet* comes first because a collapsed notification cuts the end of the line. It does not
say *due*, because the Follow-up stays in the tray after its Dose is Missed. In Polish leaflets
*pominięcie dawki* means a **missed** dose, while *Pomiń* is the natural word for Skip: the translator
brief fixes the two apart before anything is translated.

## 4. Deleting a Medicine asks first (D)

The bin on the Medicine's screen opens a dialog instead of deleting. It says what goes, that it cannot
be undone, and, when the Medicine has Times, that removing them stops the Reminders without deleting
anything. It does not mention History (correction 2, above).

An `AlertDialog` shaped like *Restore default settings*': the body, then the hint in
`onSurfaceVariant`, inside a scrolling column, since at 200% in landscape the text is taller than the
dialog. *Cancel*, then *Delete* in `error`. The title does not name the Medicine: Polish would have to
inflect a word the user typed, and the top bar already shows it.

| Key | English |
| --- | --- |
| `medicine_delete_confirm_title` | Delete this medicine? |
| `medicine_delete_confirm_body` | This deletes the medicine, its times and its missed doses, and its reminders stop. Doses marked as taken or skipped stay saved on this phone. This cannot be undone. |
| `medicine_delete_confirm_hint` | To stop the reminders and keep the medicine, remove its times instead. |

Phase 3 revises the body once, when History exists.

## 5. Keep reminders coming (E)

**The moment** is `PLAN.md` rule 4's: after the first Reminder has been posted, once. The planner sets
`reminderSeen` the first time it posts at least one; a card on Today leads to the setup screen, and
opening or declining it sets `setupAnswered`. Both are preferences in `Keys.KEPT`. The screen stays
reachable from Settings. The card and the tip card never show together; the setup card wins.

| Row | Shown when | Can be re-read | Hand-off |
| --- | --- | --- | --- |
| Battery | see below | yes, on every resume | `openAppBatterySettings()` |
| Autostart | `hasAutostartSettings()` | **never** | `openAutostartSettings()` |

A phone that needs neither row sees no card and no Settings row.

**The battery row is for a phone that restricts the app, not for everyone.** Read on API 33
(2026-12-29, *Readings*, G3): without the exemption and in the default battery setting, every Reminder
in deep Doze landed within 0.6 s. With the app set to *Restricted*, the alarm was held under *Pending
user blocked background alarms* and nothing came until the app was opened; with the exemption added,
the Reminder came on its minute although still Restricted. So asking everybody for the exemption would
ask for something the readings say they do not need.

- **Restricted** (`ActivityManager.isBackgroundRestricted()`, API 28+) → a banner on Today, beside the
  two phase 1 has and, like them, only while a Schedule exists: the app can read the state, knows what
  it costs, and the banner clears itself on resume (`PLAN.md` rule 4).
- **The battery row** shows on the setup screen when the app is Restricted, or on a phone with the
  autostart screen, whose vendor battery saver no emulator can read (R8).
- **The card** therefore appears only on a phone with the autostart screen.

**One page for both limits.** The banner and the battery row open the app's own battery page, whether
the app is Restricted or only without the exemption. Android's exemption list
(`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`) is not used: it names every app and on API 30 and 33
opens filtered to the exempt ones, so this app is not on it until the filter is changed. Read on
emulators, lifting *Restricted* on 2026-12-29 and giving the exemption on 2026-12-30:

| API | Action | What lifts *Restricted* there | What gives the exemption there |
| --- | --- | --- | --- |
| 30 | `android.settings.APP_BATTERY_SETTINGS` | *Background restriction*, then *Remove* | *Battery optimization*, then in the list it opens *All apps*, this app, *Don't optimize* |
| 33 | `android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL` | *Optimised* or *Unrestricted* | *Unrestricted* |
| 36 | the same | *Allow background usage* | the *Allow background usage* row, not its switch, then *Unrestricted* |

Lifting *Restricted* cleared the banner on resume. After the exemption `dumpsys deviceidle whitelist`
named the app and the state line read `setup_battery_state_off` on return, on all three levels. API 30
still passes through the filtered list, because its page has no exemption control of its own. A phone
with neither action gets the app's *App info* page. The Xiaomi reading is R8.

**When a resume finds that neither row is needed, the setup screen closes**: a stock phone that has just
lifted Restricted would otherwise be left with an introduction to nothing.

| Key | English |
| --- | --- |
| `today_restricted_title` | Reminders may not arrive |
| `today_restricted_body` | Android is set to restrict this app in the background, so a reminder can be held back until you open the app. |
| `today_restricted_action` | Open battery settings |

**The card** is an `OutlinedCard` in the tip card's shape, below the banners and above the first Time,
held back while the blocked banner shows. **The screen** is a `DetailScaffold` with no progress count,
because a count would claim to know the autostart state. Autostart comes first, being the one that
may keep the app from starting (ADR-0003), and never carries a tick or a state line. The battery
section's state line is re-read on resume and announced (`liveRegion`). **The Settings row** opens a
new first section, *Reminders*. `SectionHeader` gains `heading()`.

| Key | English |
| --- | --- |
| `setup_title` | Keep reminders coming |
| `today_setup_body` | Some phones stop apps in the background, and a stopped app cannot show a reminder. See which settings prevent that on this phone. They are also in Settings. |
| `today_setup_action` | Show the settings |
| `setup_intro` | To save battery, a phone can stop apps that are not on screen. A stopped app cannot show a reminder. The settings below tell this phone not to stop Take your meds. |
| `setup_autostart_title` | Autostart |
| `setup_autostart_body` | With autostart off, this phone may not start Take your meds when a reminder is due. Reminders can then arrive hours late, or not at all. |
| `setup_autostart_unknown` | This phone does not let an app read this setting, so Take your meds cannot show whether it is on. |
| `setup_autostart_action` | Open autostart settings |
| `setup_autostart_action_hint` | Opens this phone's own settings. Switch on Take your meds in the list. |
| `setup_battery_title` | Battery |
| `setup_battery_state_off` | Android is set not to limit this app |
| `setup_battery_state_on` | Android is set to limit this app when saving battery |
| `setup_battery_body` | When Android limits an app, it can hold a reminder back or leave it out, most often after the phone has been unused for a long time. |
| `setup_battery_action` | Open battery settings |
| `setup_battery_action_hint` | Opens Take your meds in Android's settings. Choose the battery option that does not limit it. |
| `setup_open_failed` | This phone did not open that screen. Look for it in the phone's Settings, under Apps. |
| `settings_reminders` | Reminders |
| `settings_setup_hint` | Phone settings that can hold reminders back |

The card's dismiss reuses `ask_not_now`.

## 6. The first run (F)

One screen before Today, shown until `onboardingDone` is set: what the app does, that the data stays
on the phone, and ADR-0011's line. It asks for nothing: every ask waits for its feature (`PLAN.md`
rule 4). An existing install sees it once after the update. A restored phone sees it again, because
the backup leaves preferences out (ADR-0005).

`MainNavigation` draws nothing until the flag has been read, so Today does not flash behind it.

The shape of the asks' screen: a headline, three titled groups, one full-width button inside the
scroll, so the medical line is passed before the button is reached. Back leaves the app, and the
screen returns until the button is tapped.

| Key | English |
| --- | --- |
| `first_run_title` | A reminder for your medicines |
| `first_run_what_title` | What it does |
| `first_run_what_body` | List your medicines and the times you take them. Take your meds shows a reminder at each time, and Today shows each dose and whether it was marked as taken. |
| `first_run_data_title` | Where your data is |
| `first_run_data_body` | The app sends nothing anywhere: it has no account and no access to the internet. What you enter is kept on this phone, and in Android's own backup if you have that switched on. |
| `first_run_medical_title` | Not medical advice |
| `first_run_medical_body` | Take your meds is a reminder. It is not medical advice and not a medical device. Ask a doctor or pharmacist about your medicines. |
| `first_run_action` | Continue |

The data line names the backup because *stays on this phone* alone would be false (ADR-0005, ADR-0008).

**F also updates `scripts/edge-to-edge.py`, in the same PR.** It runs `pm clear` and then taps the tab
bar, which the first run now covers. `wipe()` taps *Continue*, because the `empty` scenes start there
as well as the seeded ones; a new scene stops before it to show the first run. The label joins
`scene_needles()`, so a Polish run finds it. `scripts/screenshots.py` imports the same walk and scenes.

---

## Tests

`PLAN.md` rule 3. JVM tests over pure functions, clock and zone injected.

| Test | Proves | Fails in the direction of |
| --- | --- | --- |
| `MissedTest` (`stateAt`) | Due just inside the bound and Missed at it; Missed once the next Dose of the same Medicine is reached, across midnight too, and not for another Medicine's; measured from a Snooze's end; an answer outranks both | a Dose called Missed while its Reminder is still coming, or Due beside the next one, which invites a second dose |
| `FollowUpTest` (`nextReminderTime`, `dosesToPost`) | armed after the Reminder has fired; none for an answered Dose, nor at or past the next Dose; not armed there either; none once its Time is removed or moved, still one when another Time is added, and a pending Snooze kept; moved by a Snooze; a window covering both times posts once; past midnight | a Follow-up for a Dose already Taken, which invites a second dose, or one for a Time the user removed |
| `ReminderPlanTest`, extended | a Follow-up is marked as one, a first Reminder and a re-post are not; a queued firing does not post it twice | a silent Follow-up, or two |
| `DoseRecordDaoTest`, extended | a Skipped record reads back; Taken after Skipped keeps the first; the Taken count ignores Skipped | an answer rewritten |
| `TodayViewModelTest`, extended | yesterday's 23:30 shows at 00:20 and is gone at 01:30; snoozed to 00:15 and Taken at 01:40, it still shows at 01:41 and is gone at 03:40; Undo of a Skip restores Due; Undo of an answer to a snoozed Dose restores the Snooze: 9:00 snoozed to 11:00, answered and undone at 11:10, is Due | a Follow-up that opens onto nothing, or a Dose called Missed by a mistaken tap |

Whether the Follow-up makes a sound is a reading.

## Documents this phase amends

- **ADR-0001**: the rule that every schema version carries a tested migration starts at the door, not
  at 1.0, because a tester's Dose history is real.
- **ADR-0008**: it says the app names Android's backup *once, in Settings*, and Settings never has. The
  first run does (§6).
- **ADR-0009**: Missed's definition; Skipped is stored; Undo puts back the Snooze an answer deleted.
- **ADR-0010**: the Follow-up's time, and that it alerts again; the gate on API 26–30 answered; *Today
  is not bound by it*, said of the two-hour bound, which now decides Missed and yesterday's Doses there.
- **`CONTEXT.md`**: *Follow-up* and *Missed* gain their numbers; *Reminder* carries Skip now; *Today*
  also shows yesterday's late Doses.
- **`PLAN.md`**: the three corrections above, and Phase D.
- **`docs/play-app-content.md`**: its template answer *No to all three* under *Government, financial
  and health features* is wrong for a medication reminder. Phase D answers it; this phase marks it.
- **`docs/privacy-policy.md`**: the battery and autostart hand-offs, if E changes what it says.
- **`scripts/edge-to-edge.py`**: passes the first run after `pm clear`, and gains the new screens'
  scenes; F's part is in F's PR (§6).
- **`docs/translator-brief.md`**: the Polish for Skip, Skipped, Missed and Follow-up, fixed once.
- **`DOD.md`**: the `minSdk` item ticked with A's reading.

## Known gaps, deliberately

- **On Android 11, a Reminder due within nine minutes of the app's last one waits for the ninth
  minute** while the phone is in deep Doze (§1). Read at five minutes apart: 4 min late. By the same
  limit the worst case is about 8 min, for Times one minute apart. API 31 and 32 were not read.
- **With exact alarms refused, a Dose may get one Reminder instead of two.** The first can land an
  hour late (`phase-1.md`, R4), past the Follow-up's time, and one firing posts a Dose once. Today's
  banner already offers the grant.
- **A phone switched on after the Follow-up's time gets one Reminder for that Dose**, the re-post.
- **On a spring-forward day, a Medicine with both 02:30 and 03:00 goes straight to Missed for 02:30**,
  with no Reminder: the clock skips 02:30, so it falls at 03:30, after the 03:00 Dose.
- **On the night the clocks go back, a Time added during the repeated hour, for a minute that has
  already passed once, is Due with no first Reminder that night.** A Dose in that hour is reminded at
  the first of its two instants (`phase-1.md` §3). Added less than 30 minutes after that instant, it
  still gets its Follow-up, 30 minutes after it: a 02:50 Time added at the second 02:05 gets it at the
  second 02:20. Older than this phase; the Follow-up is this phase's.
- **A first Reminder or a re-post landing at 9:29 is followed by the Follow-up at 9:30.** The
  Follow-up's time comes from the Dose, not from when the first one landed.
- **A Skip or a Taken tapped by mistake on a Reminder cannot be undone.** Undo is on Today only;
  changing an answer is History's.
- **A Missed Dose leaves Today at midnight, or at its bound if later,** and cannot be answered until
  phase 3.
- **Autostart cannot be confirmed by the app**, so the row says what a refusal costs and nothing about
  whether it was granted.

## Readings

Device state and commands are `phase-1.md`'s, *Readings*. On emulators unless the row says otherwise.

| # | Reading | How | Result |
| --- | --- | --- | --- |
| G1, G2 | §1's gate | `phase-1.md` R1's recipe, but after `force-idle deep` run `dumpsys deviceidle step deep` twice (`IDLE_MAINTENANCE`, then `IDLE`) and confirm *Idling until* in `dumpsys alarm` | **API 30**, 2026-12-29, `small-api30`, 0.4.1 debug: G1 `lateMs=200`, `524`, `559`, **pass**; G2 `81` then **`240004`**, `409` then **`240002`**, the nine-minute limit. **API 26**, `urgent-api26`: **unread**, no *Idling until* after 21 deep steps in three sequences, `mAllowWhileIdleMinTime=+5s0ms` throughout. **API 33**, 2026-12-29, `urgent-api33`, 0.4.1 debug, no exemption: G1 `lateMs=571`, `285`, `370`; G2 `348` then `447`, `342` then `321`. **Pass.** Without the two steps this image shows API 26's symptom (`mMotionSensor=null`, no *Idling until*) and reads nothing |
| G3 | The exemption: is it needed, and what does Restricted do? | G1 on API 33 with `appops set <pkg> RUN_ANY_IN_BACKGROUND ignore`, then again with `dumpsys deviceidle whitelist +<pkg>` | 2026-12-29, one run each. Restricted: not delivered 5 min 12 s after its time, posted when the app was opened. Restricted and exempt: `lateMs=319`. Longer waits and the Settings screen's own switch were not read |
| R1 | The Follow-up in deep Doze, process killed, **sounds** with the first Reminder still in the tray | `logcat -s Reminders`; `logcat -b events` (`notification_alert`) for the alert | 2026-12-29, API 33, real time: killed 21:55:26, a new process at 22:24:00.0 with `followUps=1`, and an alert with a beep. **Pass.** On API 30, 2026-12-30, real time, not forced into Doze: it alerted at 13:30 for 13:00, and at 13:41 for a Snooze ending 13:11 |
| R2 | A reboot between the Reminder and the Follow-up keeps the Follow-up | `adb reboot` | 2026-12-29, API 33, real time: on its minute, with sound. **Pass** |
| R3 | An answered Dose gets no Follow-up: Taken, and Skipped from the lock screen with the process dead | the database with its `-wal` | 2026-12-29, clock moved: API 36, none after Taken, and after Skip on a PIN-locked screen with the process dead the next alarm is the next day's Dose; API 37, one `Skipped` record from a PIN-locked screen. **Pass** |
| R4 | A 23:30 Dose: Follow-up at 00:00, on Today under yesterday, gone at 01:30 | a time zone that puts midnight minutes away, or the clock moved | 2026-12-29, clock moved: all three as written. **Pass** |
| R5 | Today shows Missed at the bound, and answering it records the real time | screenshots, then the database | 2026-12-29, API 36, clock moved: Missed at two hours, and Taken and Skip record the real time. **Pass** |
| R6 | First run: once on a fresh install, once after an update, never again | install over a build of `main` with data | 2026-12-29, API 30 and 36, and 2026-12-30, API 33: once after a fresh install and once after an update, not again after a force-stop or a reboot; every row kept. **Pass** |
| R7 | The card appears after the first Reminder, not before, and once | fresh install, *Pretend this phone has an autostart screen* on in the debug settings | 2026-12-30, API 33 and 36: absent before the first real Reminder, there after it; *Not now* or opening the screen ends it, also after a restart. **Pass**, with the autostart screen pretended: a real one is R8 |
| R8 | **A real Xiaomi**, with and without autostart: does the Reminder come? | `scripts/device-gate.py`, then R1's recipe | 2026-12-30, Redmi Note 14 Pro+ 5G, HyperOS 3, Android 16, debug build, **autostart off** (its row read off, 11 other apps on), no battery exemption, one run each. Process killed, awake: `lateMs=537`. Killed, deep Doze forced: `487`. Swiped out of recents, deep Doze forced again after the swipe: `597`, with `deviceidle get deep` reading `IDLE` 15 s after the Reminder fired. After a reboot and unlock `BootReceiver` ran and re-armed. Doze was forced with the screen on. Both rows of the setup screen opened the right pages: HyperOS's *Background autostart* and this app's *App battery usage*. **Autostart on was not read**: off is the harder case and every Reminder came, so on could only be easier. **Open: a night in natural Doze**, autostart off, which is where ADR-0003's 03:00 alarm landed at 06:50; if it fails, the night is repeated with autostart on |
| R9 | The merged permission set is still the eight | `scripts/aab-permissions.py` on `bundleRelease` | 2026-12-29, the setup screen's build: the same eight. **Pass** |
| R10 | Every new screen edge to edge, English and Polish, light and dark | `scripts/edge-to-edge.py` | 2026-12-30, CI run 52787186858, `571b435`: API 30, 32 and 36, portrait and landscape, gesture and three-button, nothing drawn under a system bar in any of the 12 cells. That run is English and light. 2026-12-30, API 33 emulator, in dark, all four configurations, in Polish and again in English: Today and its late, Missed, restricted and setup states, Settings' *Reminders*, the setup screen, the delete dialog and the first run, nothing drawn under a system bar. **Pass.** Polish in light was run for the first run (PR 34) and the delete dialog (PR 37) only; the theme changes colours, not layout |
