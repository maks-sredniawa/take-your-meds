---
layout: default
title: Privacy Policy
---

# Privacy Policy

_Last updated: 30 December 2026_

Take your meds is an Android app that shows a reminder at the times you take your medicines. A list of
someone's medicines is health information, so this policy says where it is kept and who can see it. It
is short because the app does very little.

## The app collects nothing

Take your meds has no account, no sign-in, and no server. Nothing you enter is transmitted anywhere.

What it keeps is what you enter and what you answer: each medicine's name, its amount, your note and
its times; the earlier times you changed or removed, with the dates they applied, until you delete the
medicine; each dose you mark as taken or skipped, with the time you did; and a snooze while it lasts.
It also keeps your settings and a few notes to itself, such as which reminder comes next. All of it is
stored **only in the app's private storage on your own phone**, where other apps cannot read it. The
app does not check, compare or judge any of it.

There is no analytics, no crash reporting, no advertising, and no third-party SDK that phones home.
The Google Play Billing library, which handles tips, carries usage logging of its own; without the
`INTERNET` permission it has no way to send it.

## What the app can access, and why

- **Notifications**, to show a reminder at each time you set. Asked for when you first give a
  medicine a time, never before. A reminder shows the medicine's name and amount. If your phone is set
  to hide sensitive content on the lock screen, it shows only that a dose is due. Another app or a
  watch that you have allowed to read your notifications can read this one too.
- **Alarms and reminders**, so a reminder arrives on its minute. Asked for right after
  notifications, as a switch in Android's settings; without it, a reminder can arrive late.
- **Starting after a restart**, so that reminders continue once the phone is switched on again. Android
  grants this without asking.
- **Whether the phone is connected.** Two parts the app is built from, Android's scheduler for
  background work and Google Play Billing, can check this. Neither can open a connection.
- **Whether Android limits the app in the background.** The app reads this about itself only, to tell
  you when a reminder can be held back, and opens the phone's battery settings if you ask it to.
- **The autostart screen, on Xiaomi phones only.** The app checks whether the phone has Xiaomi's
  autostart screen and can open it for you. It cannot see whether autostart is on.
- **Google Play billing.** Lets the app ask the Google Play app for the price of a tip and open its
  payment sheet. It gives the app nothing about you.

## When you write to the developer

**Help and feedback** has a row to report a problem and one to suggest a feature, and the Language
section of Settings has **Something read wrong?**. Each opens **your own email app** with a draft
addressed to the developer. The draft carries the app's version, your Android version, your phone's
make and model, and the language you are reading the app in. It carries nothing you have recorded: no
medicine, no dose. You see every line, can change or delete any of it, and nothing is sent unless you
send it yourself.

A mail you send is used to answer you and to fix the app. It stays in the developer's mailbox, with
your email address, until you ask for it to be deleted.

The other rows send nothing. Rating the app opens Google Play, and the app's web page, this policy and
More MaksForge apps open in your web browser. All of these are outside the app.

## The two things that happen outside the app

These are done by the operating system or by Google, not by Take your meds, but they are the honest
answer to "where could my data be":

1. **Android's automatic backup.** If it is enabled on your phone, Android backs up what you
   recorded in the app, your medicines and your answers included, to your own Google Drive, in a
   space that does not count against your storage quota and that Google states apps cannot read. The
   same records go straight to a new phone when you use Android's own phone-to-phone transfer. The
   app's settings are left out of both. The developer has no access to either. You can turn backup
   off in your phone's settings.
2. **Google Play.** Installing and updating an app is a transaction between your phone and Google,
   with its own privacy policy. About installs, the developer of this app receives aggregate,
   anonymous statistics — install counts, crash rates, country-level breakdowns — and no information
   about individuals.

   **A tip, if you leave one, is paid to Google Play.** The app asks the Play app on your phone for
   the prices and opens Play's own payment sheet; your payment details go to Google and never to the
   app. Tips unlock nothing, so the app keeps no record of one. The developer receives the payment
   and Google's order reports, which show for each tip the product, the price, your country, state
   and postcode, and the model of your phone — and your city, in the few countries where the developer
   rather than Google is the seller — but not your name or payment details. The developer uses them
   only for accounting.

## Children

The app is not directed at children and collects nothing from anyone.

## Deleting your data

Deleting a medicine in the app removes it with its note and all its times, the earlier ones included.
The doses you marked as taken or skipped stay on the phone, each with the medicine's name and amount.
To remove everything, uninstall the app, or clear its storage in Android's settings. The app deletes
nothing on a schedule of its own apart from snoozes that have ended.

If the app ever finds saved data it cannot open, because the data is damaged, a different version of
the app saved it or the phone could not open it just then, it tells you and, if it can, keeps
a copy of that data in its private storage, and only uninstalling the app or clearing its storage
removes the copy. That screen can also save the copy as a file in a place you choose; from then on
that file is yours to keep or delete. If the data is damaged, you can then start with an empty app,
which deletes the damaged data and keeps the copy.

A copy can be in two other places:

- **Android's backup in your Google Drive**, if backup is on. It can outlive an uninstall, which is how
  a reinstall gets your records back. Manage or delete it in your phone's backup settings or in Google
  Drive, under Backups.
- **A mail you sent the developer.** Write to the address below and it will be deleted.

## Changes

If this policy changes, the date at the top changes with it, and the history of this file is public
in the repository.

## Contact

**take-your-meds.support@maksforge.com**
