<img src="icon.png" alt="Frontier Quests" width="160">

# Frontier Quests

Frontier Quests (`frontier_quests`) is a data-driven quest engine for NeoForge 1.21.1. Quests are plain JSON files in a
datapack, every player has their own quests and progress, and other mods can add task, reward and condition types and
react to quest events through a small public API.

It was built for the Frontier Rails modpack, but it does not depend on any other Frontier mod and it has no game
content of its own: no quests, no characters, no items besides the Quest Journal. Everything below uses an imaginary
pack called `examplepack` and vanilla items.

* Minecraft 1.21.1, NeoForge 21.1
* Mod id: `frontier_quests`, Java package: `dev.carb.frontierquests`
* JSON Schema for quest files: [`docs/quest.schema.json`](docs/quest.schema.json) (completion and checks in your editor)

## Documentation

This page covers the basics. The full reference, with an example for every type, is in [`docs/`](docs):

| Page | What is in it |
| --- | --- |
| [Quests](docs/quests.md) | Every field of a quest line and of a quest, choices, repeats, shared quests |
| [Tasks](docs/tasks.md) | Every task type with an example, conditions, item matchers |
| [Rewards](docs/rewards.md) | Every reward type with an example |
| [Text](docs/text.md) | Translation keys and markup tags |
| [The journal](docs/journal.md) | Story chapters, trades, collections, finds, extra tabs |
| [API](docs/api.md) | For mod developers: new types, quest givers, hooks, events |

On this page: [What it does](#what-it-does), [Loading quests](#loading-quests),
[A complete minimal example](#a-complete-minimal-example), [Commands](#commands),
[Client and server config](#client-and-server-config).

## What it does

* Reads quest lines from `data/<namespace>/frontier_quests/<line>.json` and checks them when the data reloads.
* Gives every player a **Quest Journal** (an item, also craftable; the `J` key opens it) with the quests they are
  offered, have under way or have finished, and a **HUD list** of pinned quests (`K` toggles it).
* Tracks progress per player, saved with the world, also for players who are offline.
* Quests can be started by an event (`start`), by a quest giver, or by using a block (`accept_at`). The engine itself
  has no NPCs: a giver is just an id that a mod registers, see [Quest givers](docs/api.md#quest-givers). A pack with no mod
  that offers quests can still use `start` triggers, `accept_at` and the commands.
* Quests with a `deliver` field are handed in to their giver; a `together` quest waits until everybody has joined it.
* Other mods add their own task, reward and condition types and listen to quest events (see the [API](docs/api.md)).
* The journal can also show a story in chapters, trades with grades and collections, each from a JSON file
  (see [the journal](docs/journal.md)).

## Loading quests

A file `data/<namespace>/frontier_quests/<line>.json` is one **quest line**; its id is `<namespace>:<line>`
(sub-folders are allowed: `data/examplepack/frontier_quests/town/mayor.json` is the line `examplepack:town/mayor`).
Datapacks and mod resources work the same. The files are read on every data reload (`/reload`, or a world load).

* A line header that cannot be read skips the whole file.
* A quest that cannot be read is reported with its file and position and skipped; the other quests still load.
* A field the engine does not know is reported as a warning (it is probably a typo) and ignored.
* The loaded quests are then checked as a whole: duplicate ids, unknown requirements, dependency cycles, quests nobody
  can ever get, tasks that cannot be completed, unknown items and so on.

Run **`/fq validate`** (permission level 2) to print the number of errors and warnings and the first 50 problems.
The same lines go to the game log when the data loads.

Quest ids are written without a namespace (`examplepack/welcome`; letters `a-z`, digits and `_ . / -`) and are unique
across **all** lines of the loaded data. By habit the id starts with the line name, but nothing requires it.
`requires`, `excludes` and the quest ids of tasks and rewards all use these plain ids.

## A complete minimal example

`data/examplepack/frontier_quests/first_steps.json` (the line `examplepack:first_steps`). This file needs no NPC: the
first quest starts when the player joins, the second one starts by itself when the first is complete.

```json
{
  "title": "First Steps",
  "quests": [
    {
      "id": "examplepack/welcome",
      "title": "Welcome",
      "subtitle": "Before you start",
      "description": "Gather some logs, then make a <item:minecraft:crafting_table>.\n\nTake your time: <hl>nothing here is urgent</hl>.",
      "hud": "Gather wood",
      "main": true,
      "start": [ { "type": "join" } ],
      "task_mode": "sequence",
      "tasks": [
        { "type": "item", "item": "#minecraft:logs", "count": 4, "title": "Gather four logs" },
        { "type": "craft", "item": "minecraft:crafting_table" }
      ],
      "rewards": [
        { "type": "item", "item": "minecraft:bread", "count": 5 },
        { "type": "xp", "amount": 30 }
      ]
    },
    {
      "id": "examplepack/first_night",
      "title": "The First Night",
      "description": "Zombies are about. Deal with <b>three</b> of them.",
      "requires": [ "examplepack/welcome" ],
      "start": [ { "type": "requirements" } ],
      "tasks": [
        { "type": "kill", "entity": "minecraft:zombie", "count": 3, "weapon": "#minecraft:swords" }
      ],
      "rewards": [
        { "type": "item", "item": { "id": "minecraft:iron_sword", "components": { "minecraft:custom_name": "\"Night Watch\"" } } },
        { "type": "command", "command": "tellraw @s {\"text\":\"Well done.\"}" }
      ]
    }
  ]
}
```

Two more patterns you will use all the time. A **delivery** quest (the player hands items to the giver `examplepack_cook`,
which a mod must register, or any giver you test with `/fq accept`):

```json
{
  "id": "examplepack/bread_run",
  "title": "Bread Run",
  "giver": "examplepack_cook",
  "deliver": {},
  "tasks": [ { "type": "deliver", "item": "minecraft:bread", "count": 10 } ],
  "rewards": [ { "type": "item", "item": "minecraft:emerald", "count": 2 } ]
}
```

and a **repeatable** daily quest:

```json
{
  "id": "examplepack/daily_wheat",
  "title": "Daily Wheat",
  "giver": "examplepack_cook",
  "repeat": { "reset": "daily" },
  "deliver": {},
  "tasks": [ { "type": "deliver", "item": "minecraft:wheat", "count": 16 } ],
  "rewards": [ { "type": "item", "item": "minecraft:gold_nugget", "count": 3 } ]
}
```

Next: [all quest fields](docs/quests.md), [all tasks](docs/tasks.md), [all rewards](docs/rewards.md).

## Commands

Quest ids contain a `/`, so quote them: `/fq give @s "examplepack/welcome"`.

Everyone:

| Command | What it does |
| --- | --- |
| `/quests` | Lists your active quests with their task progress. |
| `/quests abandon <quest>` | Abandons one of your active quests. |
| `/quests share <quest>` | Shows a read-only snapshot of one of your quests to the other players online (a short cooldown applies). |
| `/fq code` | Prints your progress code: one opaque line with the state of every quest, for the pack's own quest-map tools. |

Operators (permission level 2):

| Command | What it does |
| --- | --- |
| `/fq validate` | Reports the errors and warnings of the loaded quest data. |
| `/fq list [giver]` | Lists the loaded quests (all, or one giver's) with their titles. |
| `/fq status <player> <quest>` | Shows the quest's state, task progress, completions and repeat wait for a player. |
| `/fq give <player> <quest>` | Gives the quest already accepted, even if it is not offered (restarts it if it was done or active). |
| `/fq accept <player> <quest>` | Accepts the quest as the player would (it must be offered to them). |
| `/fq complete <player> <quest>` | Completes the quest and gives the rewards. |
| `/fq abandon <player> <quest>` | Abandons the quest for the player. |
| `/fq reset <player> <quest>` | Erases everything stored for that quest and player. |
| `/fq story [player]` | Shows the chapter of the [story](docs/journal.md#story) a player has reached and what is still missing. |
| `/fq story set <player> <chapter>` | Moves a player to a chapter, by number or id. |
| `/fq trigger <player> <id>` | Fires a trigger (`trigger` tasks and `start` triggers). |
| `/fq counter get <id>` | Reads a global counter. |
| `/fq counter set <id> <value>` | Sets a global counter. |
| `/fq code <player>` | The progress code of another player. |

## Client and server config

NeoForge writes `config/frontier_quests-common.toml` (server) and `config/frontier_quests-client.toml`.

| File | Key | Default | Meaning |
| --- | --- | --- | --- |
| common | `giveJournalOnFirstJoin` | `true` | Give every player a Quest Journal the first time they join the world. |
| common | `inactiveDays` | `7` (1 to 3650) | Real days without a login after which a player stops holding back `together` quests. |
| client | `hudSide` | `LEFT` | `LEFT` or `RIGHT`: the side of the screen for the pinned quests. |
| client | `hudScale` | `1.0` (0.5 to 2.0) | Size of the pinned list. |
| client | `hudVisible` | `true` | Show the pinned list (the HUD key toggles it). |
| client | `hudTopOffset` | `-1` (-1 to 4096) | Distance from the top (GUI pixels) on the right side. `-1`: automatic, below a minimap if there is one. |
| client | `pinEveryQuest` | `false` | Pin every accepted quest, not only the main ones. |
| client | `hudTextSize` | `NORMAL` | Text size of the pinned list: `SMALLEST`, `SMALLER`, `NORMAL`, `BIGGER` or `BIGGEST`. |
| client | `journalTextSize` | `SMALLER` | Text size of the journal, with the same values. |

Keys (change them in Controls): `J` opens the journal, `K` shows or hides the pinned list.

## Build

You need JDK 21. `./gradlew build` leaves the jar in `build/libs`.

## License

MIT, see [LICENSE](LICENSE).
