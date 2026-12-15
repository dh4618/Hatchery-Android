# The account's data in Firestore

What the iOS and Android apps both write, so that one account reads the same on every
device. Here the shapes are in `core/src/main/kotlin/io/github/dh4618/hatchery/core/Documents.kt`
and `Ledger.kt`, tested in `SyncTests.kt` and `LedgerTests.kt`; in the iOS app they are
`Documents.swift` and its `SyncTests.swift`. This page says the same in words, and is
kept the same in both repositories: a change to the format is made to both apps together.

Everything for one account is under `users/{uid}`, where `uid` is the Firebase Auth user
id. `firestore.rules` lets an account read and write that and nothing else.

Every value is plain JSON: strings, numbers, booleans, null, arrays and maps — no
Firestore timestamps or references. Times are seconds since 1970 as numbers. Dates are
`"YYYY-MM-DD"` strings, the local calendar day the person was living.

## Collections

| Collection | Document id | Fields |
|---|---|---|
| `goals` | the goal's id | `id`, `name`, `kind` (`"project"` — a mission — or absent for a category), `achievedDate`, `colorSlot` (a colour counted in fives, from before `color`), `color` (a category's colour, 0–7: given when it is made, and written once on one from before; wins over `colorSlot`), `icon`, and for a mission `parentId` (its category) and `deadline`, **`position`** |
| `repeats` | the repeat's id | `id`, `name`, `time` (`"HH:mm"`), `goalId`, `freq` (`"weekly"`, `"monthly"`, or absent for weekly), `days` (weekdays, 0 = Sunday), `monthDays`, `createdDate`, `endDate`, **`position`** |
| `presets` | the preset's id | `id`, `name`, `time`, `goalId`, `carryOver`, **`position`** |
| `tasks` | the task's id | `id`, `name`, `time`, `goalId`, `carryOver`, `deadline`, `addedOn` (the day it first went on a list with no day), `fromList` (`true` only: ticked straight from a list), **`date`** (the day it is stored on), **`position`** (its order on that day) |
| `undated` | the task's id | a task with no day, waiting in a mission or Someday: `id`, `name`, `goalId` (its mission or category), `deadline`, `addedOn`, `missedOn`, **`position`**. Planning it moves it to `tasks` with the same id; a copy left behind by a sync is ignored while the task is on a day |
| `ticks` | `{date}_{taskId}` | `date`, `taskId`, `done`, `at`, and **`on`** — the day the tick was made, for a tick (`done: true`) made since the daily limit |
| `skips` | `{date}_{repeatId}` | `date`, `repeatId` |
| `games` | the device's id | the hatchery — `baseline`, `spent`, `eggs`, `creatures`, `activeId`, `icon`, `owned`, `room`, and once anything is owed **`debts`** (`{date: stars}`) and **`forgiven`**; **`missionsFrom`**, the day the account moved to missions; and once a finished mission's chest is collected **`missionChests`** (`{missionId: stars}`, 1–5, merged by the most any copy paid); and once a pet lives outside the living room **`homes`** (`{creatureId: roomId}`, merged pet by pet from the newest copy; the rooms bought are ids in `owned`) — and `at` |

Every document also carries **`updated`**, when it was written (seconds since 1970, the
writing device's clock), and a deleted record is a **tombstone**, `{deleted: true,
updated}`, in place of its document. Readers skip tombstones.

Empty optional fields are left out of goals, repeats, presets, tasks and undated tasks; the hatchery
writes them as null. Readers must be forgiving: a field of the wrong
type is treated as absent, and a document that isn't a record is skipped — never fail the
rest because of one.

## Rules that matter for a second app

- **Order.** Lists sort by `position`, then by id. A new item goes after the largest
  position in its list (for tasks: on its day).
- **Ticks** say the latest word on whether a task was done on a day; unticking writes
  `done: false` rather than deleting. Stars count ticks with `done: true`.
- **The daily limit.** A day earns at most five stars, counted by a tick's `on` — the day it
  was ticked, not the day it is on — and a tick with no `on`, saved before the limit, counts
  with no limit. Write `on` (today) with every tick, and none with an untick. A task
  unticked after its star was spent leaves the balance at zero and owes the star from
  tomorrow: `debts[tomorrow] += 1` and `forgiven += 1`, carried on past tomorrow if more
  than five are owed. The rules are `DailyStars` in the core, held to the web app's.
- **Deleting** anything writes a tombstone over its document rather than deleting it, so
  a device that only asks what changed hears of it. Deleting a task tombstones its
  document and its tick on the day it is stored on. Only deleting the account deletes
  documents outright.
- **Reading only what changed.** Once a device has read the whole account from the
  server, it remembers when. On later launches it starts from Firestore's copy on the
  phone and listens only to documents with `updated` from a day before its last sync —
  the day covers clocks that disagree. It reads everything again every week, and whenever
  its copy is empty. Keep Firestore's copy unlimited in size, so nothing is trimmed from
  it. The rules are `Sync` in the core, tested in `IncrementalSyncTests`.
- **The hatchery** is one document per device. A device writes only its own, built on the
  merge of all of them; readers merge every copy with `Game.merging`: every egg and
  creature at its furthest progress, the most spent, the earliest baseline, the most owed
  on each day and the most forgiven, everything owned, and the choices (which pet is on show, the pinned icon, the room) from the copy
  with the latest `at`.
- **First sign-in on a used device.** Its records are added to the account only where the
  account has none with that id or key, and its hatchery is combined with the account's by
  `Game.combining` (both sides' spending counted) and saved as that device's copy — see
  `Records.joining`. Wait until every collection has been read from the server, not just
  the local cache, before working this out.
- **Restoring a backup** replaces whole collections, and for the hatchery deletes every
  device's copy and writes one.
