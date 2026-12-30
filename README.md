# Hatchery for Android

Hatchery is a daily task app where the day's work turns into stars, stars into eggs, and
eggs into pets. This is the Android app: native Kotlin and Jetpack Compose, with the same
screens, the same rules and the same accounts as the iOS app
([dh4618/Hatchery-iOS](https://github.com/dh4618/Hatchery-iOS)). Sign in on an Android phone
and an iPhone with the same Google or Apple account, or the same email address, and both
show the same tasks and the same pets.

| | What | State |
|---|---|---|
| 1 | The rules, ported from the iOS app, held to the same parity fixtures | **done** — `core/`, 114 tests |
| 2 | Every screen: the day, the task form, goals, Settings, Progress, the store, the pet room, themes and Chinese | **done** — `app/` |
| 3 | Accounts and sync: Google, Apple or email, the same Firestore data as the iOS app | **done** in code — needs the Android app added to your Firebase project, below |
| 4 | Google Play: signing key, store listing, privacy details | next |

## What's in the app

Everything the iOS app has:

- **Day** — goal filters with their counts, the date (tap it for a month calendar), the week
  strip with a progress ring per day, the day's progress, streak and stars, and the tasks in
  sections: timed first, then a group per goal, then the rest. Each task has a menu: edit,
  and skip today or stop repeating for a repeat, or delete. The + adds a task.
- **The task form** — its name, **When** (today, a day you pick, Repeat, or Someday) and its
  **Category**: one tree of categories with their missions under them, so a task goes in exactly
  one place, and a new category can be made right there. **Advanced settings** fold away the
  rest — time, start and end dates, deadline, carry over until done, save to Quick add — and
  their row says what is set. Quick add from a category's saved tasks.
- **A first launch** asks for a task and nothing else: the first task brings a blind box,
  as a gift, always with a Common egg in it; a card on Day points to the Pet tab to open it,
  then says to tick a task for a star, then points back, where one star hatches it. Category chips on Day appear once there are two categories;
  an empty Plans tab offers New mission and New category; Someday appears once it holds
  something; a new mission opens on its page, asking for its first task.
- **Plans** — Someday first, then each category as a card holding its missions, with what
  repeats in it and what is ready to add, and a *+ Mission* to start one in it; missions with
  no category after, on their own. The + makes a mission or a category. A category's page
  has its missions, its repeats, its presets with one-tap *add to today*, and its whole
  history; Edit changes its name, colour and icon, or deletes it. A category is only ever a
  category: a mission sits under one, or under none. The task and mission forms can make a
  new category on the spot.
- **Settings** (the gear) — language; **Preferences** — Light or Dark, or switch with the
  time of day (light 7:00–19:00); **Notifications** — the streak reminder; and the account:
  sign in with Google, Apple, or an email address and password to sync — or make an account with
  your email, or have a reset link emailed if you've forgotten the password — sign out, or
  delete the account. Last, **Your data** — backup: export as text or a file, restore from
  either.
- **Progress** — a pet in the middle of the week's seven days, each filling as that day is done
  (for a month, one ring), with how much you finished, your streak and stars, and a card for a
  mission done or a longest streak. Under it the week has the Day tab's circles, one per task per
  day: done, missed, still open today, or not due. The month says how much of each was done.
- **Store** — your stars, the egg blind box, rooms and furniture.
- **Pet** — the room with everyone you have opened in it, eggs in the nest and creatures
  wandering, blinking and bobbing; tap one to pet it. It stays put while the rest scrolls under it: feeding the one on show, and
  the collection. A ta-da when something grows.
- **Album** — a page of its own, from the collection's heading or the app's face at the top left:
  every pet met at each stage, the stages to come greyed out, and where a picture is chosen as
  the app's face.

Stars come from a **daily quest**: ticking 1, 3 and 5 tasks in a day pays 1, 2 and 2 stars,
each collected from a popup that stays until you tap Collect, and the stars fly to the counter
in the header. The ring round the counter's star is today's progress; tapping it opens the
quest. Finish every task on today's page — at least 3 of them — and a chest at the end of the
progress bar shakes: tap it for a bonus star, before midnight. Once collected it is kept, even
if more tasks are added to the day afterwards. A task counts on the day you tick it, collected
rewards are kept when tasks are unticked, and stars from before the quest are kept. The rules
are in `Quest.kt` (and `DailyStars.kt` for the stars from before it), held to the web app's by
the parity cases, as the iOS app's are. Settings → Language opens a page listing every
language. Some pets come from **hidden achievements** instead of store eggs — a best streak of 5 and
10 days, a project of more than 5 tasks achieved, an every-day task done 30 days running — and
arrive as an egg of their own (or wait on the doorstep while the shelf is full). The collection
ends with every pet not yet met, greyed out, with a hint for those. The iOS repository's art
says which pet comes from which; the rules are in `Achievements.kt`. The words, both languages, the
two themes and the pixel art are the iOS app's, key for key and pixel for pixel. A backup
file from one app restores in the other.

**Two themes, Light and Dark**: Light grew from Swiss's whites and Dark from Dracula's greys,
sharing the rose accent (brighter in the dark), the goal colours' order and serif headings. A
theme saved before carries over — Dracula as Dark, the rest as Light. With **switch with the
time of day** on, it is Light from 7:00 to 19:00 by the phone's clock and Dark otherwise.

**Pets can sleep** (Preferences, off until turned on): a pet sleeps through its sleeping
hours — a daytime pet 21:00–7:00, a nocturnal one (the art says which; Moonmoth) 9:00–17:00,
`Sleep` in core — showing its blink frame, breathing rather than walking, with the zzz above its
head (four 16×16 frames, half a second each); a tap does nothing. Eggs never sleep.

**The streak reminder** (Notifications; off until turned on, which asks for the notification
permission on Android 13 and later) goes off at 3pm when a streak would end at midnight because
nothing is ticked yet today; no streak, no reminder. The app works out the next one whenever the
log changes (`Reminders.nextStreak` in core) and sets one alarm for it — `StreakAlarm`, which
the phone may deliver a few minutes late while dozing, and which is set again after a restart.

Every pet is **Common, Rare or Legendary**, shown as one to three sparkles in the
collection, the album, the feeding card and on hatch. The tier is set beside the drawings, in
the iOS repository's `art/creatures/animations.json`, and generated into `CreatureArt.kt`;
all four pets are Common for now. Rarer pets are earned: an egg only ever holds a pet you
don't have yet, Rare pets join the draw once two pets are adults and Legendary ones once a
Rare pet is, and within that each pet is weighted 6 / 3 / 1 on its own. So the store sells an
egg only while there is a new pet for it, and otherwise says what to do to find more. The
rules are in `Rarity.kt`, held to the web app's by the parity cases.

<table>
  <tr>
    <td><img src="docs/screenshots/day.png" width="200" alt="The Day tab"></td>
    <td><img src="docs/screenshots/pet.png" width="200" alt="The Pet tab"></td>
    <td><img src="docs/screenshots/progress.png" width="200" alt="The Progress tab"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/day-dark.png" width="200" alt="The Day tab in Dark"></td>
    <td><img src="docs/screenshots/settings.png" width="200" alt="Settings"></td>
    <td><img src="docs/screenshots/day-zh.png" width="200" alt="The Day tab in Chinese"></td>
  </tr>
</table>

The rest — the task form, a goal's page, the store, the room in Dark, Preferences and
Notifications — are in
[`docs/screenshots/`](docs/screenshots).

### Where it differs from the iOS app

Only where Android does a thing its own way:

- **Sign in with Apple** opens in a browser tab, which Firebase runs: Apple has no sign-in
  of its own on Android. It needs a little more setting up than on iOS (below).
- **Deleting an account** signed in with Apple deletes the account and everything in it, as
  on iOS, but does not also revoke the app's Sign in with Apple at Apple. The app says so
  when it's done, and that the person can remove it in their Apple Account settings. Google
  Play doesn't ask for it; the App Store does.
- **Exporting a backup** offers *Copy text* and *Download file* (the system's file picker),
  where iOS has a share sheet.
- Dates and times are picked with Android's own pickers, and the tab bar uses Material
  icons — except the Pet tab, which is the pixel egg on both.
- A phone with no Google account on it says so, rather than showing Google's error.

## Layout

```
app/                  the Android app
  src/main/kotlin/io/github/dh4618/hatchery/
    model/            AppModel (every change a person can make), World (what the screens show),
                      the phone's store, the demo week
    sync/             accounts (Firebase Auth: Google, Apple, email) and the account's store (Firestore)
    ui/               the screens, the themes, the two languages, pixel art, goal icons
  src/main/res/drawable-nodpi/   the room's pictures and the heart (generated — see The art)
  src/test/           the app model's tests, and the screenshots
core/                 the rules — plain Kotlin, no Android, no dependencies
  src/test/           the iOS app's tests, ported, and the parity fixtures
docs/                 the account's data format, and the screenshots
firestore.rules       who may read and write what in the cloud — the same as the iOS app's
```

Each layer only knows the one below it. The rules decide, the store saves, the screens show
— so the rules are tested on any computer with a JDK, and the screens never decide
anything. The screens read a `World`, worked out afresh from everything saved whenever it
changes, and change things only through `AppModel`.

### The art

The drawings are kept once, for both apps, in the iOS repository's
[`art/`](https://github.com/dh4618/Hatchery-iOS/tree/main/art): for each creature, a folder
per stage with a PNG per animation — its frames side by side, 24×24 each — and the room's
pictures and the heart. Its `scripts/make-sprites.py` writes this app's copy, so these are
generated, never edited by hand:

- `core/.../CreatureArt.kt` — the creatures, as data
- `app/src/main/res/drawable-nodpi/` — the pictures
- `app/.../ui/ArtDrawables.kt` — the list of pictures by name

With both repositories cloned side by side, run it from the iOS one and commit what changed
in each:

```
python3 scripts/make-sprites.py --android ../Hatchery-Android
```

[`art/README.md`](https://github.com/dh4618/Hatchery-iOS/blob/main/art/README.md) there has
the rules, and how to add an animation. `CreatureArt.kt` starts with an **Art** fingerprint:
when it matches the one in the iOS app's `Sprites+Creatures.swift`, the two apps have the
same drawings.

## Running the app

1. Install [Android Studio](https://developer.android.com/studio) and open this folder. It
   downloads Gradle, the Android SDK and the libraries the first time, which takes a few
   minutes.
2. Pick an emulator or your phone (with developer options and USB debugging on) at the top,
   and press **Run**.

From a terminal, `./gradlew :app:installDebug` builds it and installs it on whatever is
connected. It needs JDK 17 or later and the Android SDK, with `platforms;android-37.2`.

Without your Firebase settings file the app runs exactly the same, keeping everything on
the phone, and Settings says syncing isn't set up — see *Turning on accounts and sync*.

### Trying it with made-up data

A debug build launched with the `demo` extra opens on a made-up week, held in memory so it
never touches what you have saved — the same week as the iOS app's demo:

```
adb shell am start -n io.github.dh4618.hatchery/.MainActivity --ez demo true
```

Other extras open it on a particular screen — `--es tab pet`, `--es theme dark`,
`--es language zh-CN`, `--ez settings true`, `--es goal g-fitness`, `--es form add`. Stop
the app first (`adb shell am force-stop io.github.dh4618.hatchery`) so it starts afresh.
See `model/Demo.kt`.

### Tests and screenshots

```
./gradlew :core:test                  the rules: 114 tests, parity with the iOS app
./gradlew :app:testDebugUnitTest      the app model, and the screens drawn
./gradlew :app:verifyRoborazziDebug   the same, and each screen compared with docs/screenshots
./gradlew :app:recordRoborazziDebug   the screens drawn afresh into docs/screenshots
```

The screenshots are drawn on the computer, not a phone: Robolectric runs the app on the demo
week, with the clock held at the same Wednesday, and Roborazzi takes the pictures. They come
out the same every time, so CI checks every push against the ones in `docs/screenshots/`,
and a change to how a screen looks fails until the pictures are updated on purpose — run
`recordRoborazziDebug` and commit them, or run **Build and test** from the Actions tab with
*record screenshots* ticked.

## Storage and sync

The same design as the iOS app. Two stores behind one door (`RecordStore`, in
`model/Stores.kt`):

- **The phone**, while nobody is signed in: every record in one JSON file in the app's
  private storage, written whole and atomically on each change. A file that can't be read
  is set aside, never written over, and the app says so. Android's own backup carries it to
  a new phone.
- **The account**, once someone is: Firestore, under `users/{their id}`, through
  `CloudStore` in `sync/`. Firestore keeps a copy on the phone, so the app works offline and
  catches up when it is back online, and every device hears every change as it lands.
  It reads the whole account from the server only on a phone's first sync and once a week;
  otherwise it starts from that copy and asks only for what changed, so a long history
  costs no more to open than a new one (see `docs/cloud-format.md`).

Every change is the same edit in either store: `Ledger` in the core works out what a change
does to the records and which documents it writes, and the phone keeps the records while the
account gets the writes. So where a new item goes, what deleting a task takes with it, and
which copy of the hatchery is this phone's are decided once, and tested.

Signing in is never required. The first time a phone that has been used signs in, what it
holds joins the account — goals, tasks and ticks the account doesn't have are added, and the
two hatcheries are combined so that nothing anyone raised, bought or earned is lost — and
the phone's own store is cleared. Signing out leaves everything in the account.

The documents are exactly the iOS app's: [`docs/cloud-format.md`](docs/cloud-format.md) sets
them out, and is kept the same in both repositories. A change to the format is made to both
apps together, and is an addition — a new field with a default — never a rename or a
removal, since older copies of either app keep writing the old shape for a while.

## Turning on accounts and sync

Both apps use one Firebase project. If you have set it up for the iOS app, Firestore, its
rules and Google sign-in are already done; the Android app only needs adding to it.

1. **Add the Android app.** In the [Firebase console](https://console.firebase.google.com),
   open the project, then **Project settings → Add app → Android**, with the package name
   `io.github.dh4618.hatchery`.
2. **Tell it your signing key.** Google sign-in only answers apps it knows by their key's
   SHA-1 fingerprint. For the debug key Android Studio signs with:

   ```
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
   ```

   Add the **SHA1** line under the Android app in **Project settings**. Later, add your
   release key's too, and Google Play's app signing key from the Play Console.
3. **The settings file.** Download `google-services.json` from the same page and put it in
   `app/`. It is in `.gitignore`: keep your own copy safe, since a fresh clone won't have
   it. Download it again whenever you add a fingerprint.
4. **Sign-in methods.** **Authentication → Sign-in method**: **Google** and
   **Email/Password** should already be on — just *Email/Password*, not *Email link
   (passwordless sign-in)*, which neither app uses. Leave **Anonymous** off: neither app
   signs in anonymously, and with it on anyone could make throwaway accounts on your
   project. The emails Firebase sends — confirming a new address, resetting a password — are
   in **Authentication → Templates**, where you can set the sender's name and the language. The app shows *Sign in with Google* once the settings file has Google's web client
   in it, which it does when Google is on; without your key's fingerprint, Google turns the
   sign-in down with an error.
5. **Database.** If it isn't there yet: **Firestore Database → Create database**, in
   production mode, then **Rules**: paste in `firestore.rules` and publish.
6. **Sign in with Apple on Android** (needs the paid Apple developer account). In the
   Apple developer site, make a **Services ID** with Sign in with Apple on, and give it the
   return URL `https://YOUR-PROJECT-ID.firebaseapp.com/__/auth/handler`. Then, in Firebase's
   **Apple** sign-in method, fill in that Services ID, your Team ID, and a Sign in with Apple
   key (its ID and the private key file). Until then *Sign in with Apple* shows Firebase's
   error instead of signing in.

Then sign in on two devices with the same account.

Before release, the Play Console's **Data safety** form needs to say what is collected: the
email address Google or Apple shares, or that the person signs up with, and the tasks and
pets themselves, linked to the account and used only to run the app. Play also needs:

- **A privacy policy link.** One policy covers both apps; it lives in the iOS repository
  ([`docs/privacy.md`](https://github.com/dh4618/Hatchery-iOS/blob/main/docs/privacy.md))
  and is published at <https://dh4618.github.io/Hatchery-iOS/privacy/>.
- **A way to delete the account in the app** — that is in Settings, and it removes
  everything in the account.
- **A web page for asking for deletion without the app** — the policy's
  [*Deleting your account*](https://dh4618.github.io/Hatchery-iOS/privacy/#delete-account).
  It promises deletion within 30 days, done by hand in the Firebase console: the user under
  **Authentication → Users**, and their data under `users/{their id}` in **Firestore
  Database**.

## The core

`core/` is the iOS app's `HatcheryCore`, file for file, in Kotlin with no dependencies — not
even a JSON library: `Json.kt` reads and writes JSON forgivingly, the way stored data is read
everywhere in the app. It runs anywhere a JDK does.

The port is checked the way the iOS one was: `src/test/resources/fixtures/` holds cases the
web prototype's own rules worked out — seeds, dates, schedules, the task log, the day page,
reports, the room, every hatchery action, the sprites — and `ParityTests.kt` runs each
through the Kotlin rules and requires the same answer. The iOS app's own unit tests are
ported alongside, so the two apps are held to the same rules from both sides. A rule changed
on purpose — the real egg price, say — fails here and on iOS, and the fixtures and both apps
change together.

The prices and growth steps are still the testing values (`Game.kt`, `Items.kt`): an egg for
one star, one step per stage for every tier (`Tier` in `Rarity.kt`), so the whole loop can be
walked in a few taps. The real steps are Common `[5, 10, 15]`, Rare `[8, 15, 22]` and
Legendary `[10, 20, 30]`.
