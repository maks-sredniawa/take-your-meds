# Changelog

## [0.6.1](https://github.com/maks-sredniawa/take-your-meds/compare/v0.6.0...v0.6.1) (2026-12-31)


### Bug Fixes

* do not take an earlier copy for the same data when its log cannot be read ([496d806](https://github.com/maks-sredniawa/take-your-meds/commit/496d8060683d6a28b410e39f7ad5ef5b6f99c931))
* show the refusal screen when no copy can be made, and offer another try ([e79fefa](https://github.com/maks-sredniawa/take-your-meds/commit/e79fefacbe2db8b436c2f54a0461be2c3df87695))

## [0.6.0](https://github.com/maks-sredniawa/take-your-meds/compare/v0.5.2...v0.6.0) (2026-12-30)


### Features

* say that reminders have stopped when the data cannot be read, and offer ways on ([faed066](https://github.com/maks-sredniawa/take-your-meds/commit/faed0663136345b69b60feedebd1fe0ab54762d5))


### Bug Fixes

* count an unread pointer-map page as a failed read, not as damage ([038dc90](https://github.com/maks-sredniawa/take-your-meds/commit/038dc90a8a6c97352bb29efa9e4e09e60b170efe))
* delete only a database that is still damaged, and check a saved copy ([3ddb3c9](https://github.com/maks-sredniawa/take-your-meds/commit/3ddb3c987632e583b929e0987f67bf2b1c818924))

## [0.5.2](https://github.com/maks-sredniawa/take-your-meds/compare/v0.5.1...v0.5.2) (2026-12-30)


### Bug Fixes

* clear a leftover rollback journal when a backup is restored ([7500327](https://github.com/maks-sredniawa/take-your-meds/commit/750032733f8141637b0e07568e00cb4ec11a53bb))
* keep a damaged database instead of letting Android delete it ([effe0a6](https://github.com/maks-sredniawa/take-your-meds/commit/effe0a6626551c6dd2f76ba04550c1a7ae635fc6))
* recover a database a killed process left mid-transaction ([97e26af](https://github.com/maks-sredniawa/take-your-meds/commit/97e26aff74dbaa26f29be4d4f2e480f886738965))
* scan the database only in the launch gate ([5b47249](https://github.com/maks-sredniawa/take-your-meds/commit/5b47249ef75a2da64f2d9e4d6749dfa9b2557434))

## [0.5.1](https://github.com/maks-sredniawa/take-your-meds/compare/v0.5.0...v0.5.1) (2026-12-30)


### Bug Fixes

* draw the Reminder's icon in the app's green ([2126c26](https://github.com/maks-sredniawa/take-your-meds/commit/2126c267406a456be632a5f016593b2cfc995288))
* say a Xiaomi without autostart may hold a reminder back, not that it will ([8052c95](https://github.com/maks-sredniawa/take-your-meds/commit/8052c95c8c7e80db0f94639617852fe9742f693a))

## [0.5.0](https://github.com/maks-sredniawa/take-your-meds/compare/v0.4.1...v0.5.0) (2026-12-30)


### Features

* ask before a Medicine is deleted ([90f12d2](https://github.com/maks-sredniawa/take-your-meds/commit/90f12d20cba217052e3d9aa9acd17dbe930f1661))
* name the phone settings that can hold reminders back, and say when Android restricts the app ([1a481e2](https://github.com/maks-sredniawa/take-your-meds/commit/1a481e2644dde47523fd7d6632dab2f4d530e435))
* remind once more of an unanswered dose, then call it missed ([5fad5b5](https://github.com/maks-sredniawa/take-your-meds/commit/5fad5b578e6eb12270f41339e232f7881a0df8ba))
* say what the app does and where the data stays, on one screen before Today ([664eaf4](https://github.com/maks-sredniawa/take-your-meds/commit/664eaf4f4eda35915815baf5a6d2585d33bd98d1))
* say what the battery row opens when the app is restricted, and add the setup screen to the 0.5.0 notes ([62994c7](https://github.com/maks-sredniawa/take-your-meds/commit/62994c770b7a1f44d358d5d902e7cead424f5b41))
* skip a dose from its reminder or from Today, and undo either answer ([420ee19](https://github.com/maks-sredniawa/take-your-meds/commit/420ee1916b8b59ae7b5c801cdbdf8bcabb88bf5e))


### Bug Fixes

* keep the data-from-another-version screen clear of the system bars and the cutout ([7045614](https://github.com/maks-sredniawa/take-your-meds/commit/7045614339e0c4e1a69cafef13ed483e51f13ef4))
* keep the Polish word for skipping a dose out of the battery text ([c9128b9](https://github.com/maks-sredniawa/take-your-meds/commit/c9128b97c22af5e4b8e81de8873ddd208c2bee15))
* keep what was typed in the Medicine editor when Android closes the app in the background ([ebc4849](https://github.com/maks-sredniawa/take-your-meds/commit/ebc48493c3cf5f96413cf2f2212b73f168f36da4))
* offer removing the times on delete only when the Medicine has Times ([45984af](https://github.com/maks-sredniawa/take-your-meds/commit/45984afb4833f6f8717a614661a037a69951861e))
* open the app's own battery page from the setup screen, restricted or not ([ff7c660](https://github.com/maks-sredniawa/take-your-meds/commit/ff7c6608ddf222ebc46bb00486da543667277a90))
* remind of a snooze that ended while its dose was answered, once the answer is undone ([0c7879d](https://github.com/maks-sredniawa/take-your-meds/commit/0c7879dc5b768ec7a5fd6a4edc175994a9f3094b))
* say a dose is snoozed until a time only when its reminder will come then ([6085f59](https://github.com/maks-sredniawa/take-your-meds/commit/6085f590f7bf7f359a842900f79ffa4746621a4b))

## [0.4.1](https://github.com/maks-sredniawa/take-your-meds/compare/v0.4.0...v0.4.1) (2026-11-17)


### Bug Fixes

* say a reminder without exact alarms can arrive an hour late ([6c81f06](https://github.com/maks-sredniawa/take-your-meds/commit/6c81f06e6de209b66d584945479aafe0907c2570))

## [0.4.0](https://github.com/maks-sredniawa/take-your-meds/compare/v0.3.0...v0.4.0) (2026-11-13)


### Features

* snooze a Reminder for ten minutes ([4278191](https://github.com/maks-sredniawa/take-your-meds/commit/427819112d457e5a9bc8df2c35c4c2f3b6261c54))


### Bug Fixes

* arm the alarm before the Snooze cleanup, and let no cleanup failure stop a re-plan ([4b1d930](https://github.com/maks-sredniawa/take-your-meds/commit/4b1d930ab871bcb672e78b00b246adbe5273f885))
* delete a Medicine under the planner's lock ([72804b6](https://github.com/maks-sredniawa/take-your-meds/commit/72804b66be15dd99784269603033d0904cd465bf))
* post an overdue Reminder once when a queued firing follows a re-plan ([cc24fc2](https://github.com/maks-sredniawa/take-your-meds/commit/cc24fc207bc75815713f04bfc72961fa8ad1e836))
* say the next dose is tomorrow when Times exist but none falls today ([df6a897](https://github.com/maks-sredniawa/take-your-meds/commit/df6a897f1cd6e868dab557c23a9d800b1c379a96))
* show Snoozed until on Today only while that time is ahead ([5af0df5](https://github.com/maks-sredniawa/take-your-meds/commit/5af0df5382fa12f80c6455ee7a803537a4d8944c))

## [0.3.0](https://github.com/maks-sredniawa/take-your-meds/compare/v0.2.0...v0.3.0) (2026-11-13)


### Features

* add schema 2 with Schedules, Dose records and Snoozes ([41c244d](https://github.com/maks-sredniawa/take-your-meds/commit/41c244d320558156cd45ab72c36c1f6121b97a0f))
* add Today as the home tab and a Medicine's Times in the editor ([162265d](https://github.com/maks-sredniawa/take-your-meds/commit/162265da48b9c9d7d2b77fc045538da6695757dd))
* ask for notifications and exact alarms at the first Schedule's save, and say on Today when either is refused ([bb1dc64](https://github.com/maks-sredniawa/take-your-meds/commit/bb1dc646ce1e35c350c164a11212385c8aa8efd0))
* derive Doses, Reminder times and re-posts from the Schedules ([b0c4552](https://github.com/maks-sredniawa/take-your-meds/commit/b0c4552db6cd45a95712d3497faf413e7d050a36))
* remind each Dose at its Time through one exact alarm ([81bb9db](https://github.com/maks-sredniawa/take-your-meds/commit/81bb9dbd29c1ad670d08d6b6e760c2377aa0dedd))
* **support:** adopt the shared Help and feedback from android-starter ([7a29ce1](https://github.com/maks-sredniawa/take-your-meds/commit/7a29ce18038288845130b9bb9f9e6413caa254d5))
* **support:** link licence terms and show licence names on Credits ([305a4c5](https://github.com/maks-sredniawa/take-your-meds/commit/305a4c561820a6b8b6467fb675fae23800c79bad))
* **support:** open Credits with the people who made the app ([fbb563a](https://github.com/maks-sredniawa/take-your-meds/commit/fbb563a1a986bb1499ccb78cb4891b05b7d09524))
* **support:** re-sync Help and feedback with android-starter's address row and copy ([deb07ac](https://github.com/maks-sredniawa/take-your-meds/commit/deb07ace12c958b19c8c491d2bcb03e17768af14))


### Bug Fixes

* draw the banner's action in the banner's own on-colour ([f446c82](https://github.com/maks-sredniawa/take-your-meds/commit/f446c826bb69b7a35bd2e8367696814f72e4b16f))
* fail the backup run when the WAL checkpoint cannot complete ([3ed9d32](https://github.com/maks-sredniawa/take-your-meds/commit/3ed9d32b850021d984fb68ccb631bd359f852c7c))
* give the unreadable-database screen its own title ([00d05f4](https://github.com/maks-sredniawa/take-your-meds/commit/00d05f40a3af0bf86dcb7cc029c7d605fd7c1077))
* keep a database the backup checkpoint cannot open ([7e70fc0](https://github.com/maks-sredniawa/take-your-meds/commit/7e70fc0ea38d6b11f45a803bb3822a73d3c84310))
* keep the backup agent in restricted mode so failing a run cannot end the app ([492fe2d](https://github.com/maks-sredniawa/take-your-meds/commit/492fe2da6841cfbd232c251dd958784ea3848c7d))
* keep the plain debug seed and put Today's Schedules in a today variant ([eb97ee3](https://github.com/maks-sredniawa/take-your-meds/commit/eb97ee3f3a2c3529234d0997a0e45d3b58777544))
* offer Undo once per answer and read Today's clock once ([7e85c8d](https://github.com/maks-sredniawa/take-your-meds/commit/7e85c8d576caeb7c83bdce3b8551bf7e27d8f136))
* post an overdue armed alarm's Reminders on any re-plan and answer under the planner's lock ([3a1df3f](https://github.com/maks-sredniawa/take-your-meds/commit/3a1df3fd2c90ba0cdcf2570e46acc574b8dbf4f5))
* read the schema version through the WAL before Room opens ([c791d80](https://github.com/maks-sredniawa/take-your-meds/commit/c791d805f11f1e4f3ec219b39095cf483cf350c7))
* **support:** say when the language report finds no mail app, and keep the licence screen safe ([c8c4524](https://github.com/maks-sredniawa/take-your-meds/commit/c8c4524c493d6af101831806e8e18724b920d8e1))
* tell TalkBack that tapping a Time changes it ([4f65f25](https://github.com/maks-sredniawa/take-your-meds/commit/4f65f257cce03d84a4aa92bdf7716b4e7f5cf160))
* tell the user an unreadable database could not be read, not its version ([dfa3c70](https://github.com/maks-sredniawa/take-your-meds/commit/dfa3c705e0e5abf73f5736483b63f5b9299e246f))

## [0.2.0](https://github.com/maks-sredniawa/take-your-meds/compare/v0.1.0...v0.2.0) (2026-11-12)


### Features

* capsule-with-check mark on a sage palette ([3862255](https://github.com/maks-sredniawa/take-your-meds/commit/386225596758d16ef048866162b3a6f76c9264f8))
* Items become Medicines with an Amount and a Note ([4a82c41](https://github.com/maks-sredniawa/take-your-meds/commit/4a82c41394a864280bbc5d8281f42e5ddcd353ea))
* raise the reminders channel to high importance ([b848a5a](https://github.com/maks-sredniawa/take-your-meds/commit/b848a5a37682c1a49d59170c1cb3ee7bc03b9f47))

## Changelog

Nothing released yet.
