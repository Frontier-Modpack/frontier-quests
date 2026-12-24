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
* JSON Schema for quest files: [`docs/quest.schema.json`](docs/quest.schema.json)

## Contents

1. [What it does](#what-it-does)
2. [Loading quests](#loading-quests)
3. [A complete minimal example](#a-complete-minimal-example)
4. [Quest line fields](#quest-line-fields)
5. [Quest fields](#quest-fields)
6. [Tasks](#tasks)
7. [Rewards](#rewards)
8. [Conditions](#conditions)
9. [Item matchers and predicates](#item-matchers-and-predicates)
10. [Text, translation and markup](#text-translation-and-markup)
11. [Players, progress and shared quests](#players-progress-and-shared-quests)
12. [Commands](#commands)
13. [Client and server config](#client-and-server-config)
14. [API for mod developers](#api-for-mod-developers)

## What it does

* Reads quest lines from `data/<namespace>/frontier_quests/<line>.json` and checks them when the data reloads.
* Gives every player a **Quest Journal** (an item, also craftable; the `J` key opens it) with the quests they are
  offered, have under way or have finished, and a **HUD list** of pinned quests (`K` toggles it).
* Tracks progress per player, saved with the world, also for players who are offline.
* Quests can be started by an event (`start`), by a quest giver, or by using a block (`accept_at`). The engine itself
  has no NPCs: a giver is just an id that a mod registers, see [Quest givers](#quest-givers). A pack with no mod
  that offers quests can still use `start` triggers, `accept_at` and the commands.
* Quests with a `deliver` field are handed in to their giver; a `together` quest waits until everybody has joined it.
* Other mods add their own task, reward and condition types and listen to quest events (see the [API](#api-for-mod-developers)).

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

## Quest line fields

| Field | Type | Meaning |
| --- | --- | --- |
| `title` | string, required | The name of the line. |
| `giver` | string or null | Default giver id of the line's quests. A quest that sets its own `giver` (even `null`) overrides it. |
| `quests` | list | The quests of the line, in the order they are shown. |
| `line` | string | Optional, ignored: the file name is the line id (a warning is logged if they differ). |

## Quest fields

Only `id` and `title` are required, but a quest that is not given by a giver, a `start` trigger or `accept_at`, or that
has no tasks, is reported as an error by the validator.

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `id` | string | required | Unique quest id (`a-z 0-9 _ . / -`). Also part of the translation keys. |
| `title` | string | required | The quest's name (English; see [translation](#text-translation-and-markup)). |
| `subtitle` | string | `""` | A short line under the title. |
| `description` | string | `""` | The text of the quest page. Supports [markup](#text-translation-and-markup). |
| `hud` | string | `""` | Very short line for the pinned list (it shows about 24 characters). |
| `icon` | item spec | none | Icon in the journal: `"minecraft:paper"` or `{ "id": ..., "components": {...} }`. |
| `giver` | string or null | the line's | Id of the quest giver. Explicit `null` means "no giver", whatever the line says. |
| `main` | boolean | `false` | A main-road quest: pinned to the HUD by itself and counted separately when a giver limits offers. |
| `pin` | `"auto"` or `"never"` | `"auto"` | `never` keeps an accepted quest off the HUD list unless the player pins it. |
| `requires` | list of strings | `[]` | What must be done before the quest is offered; see below. |
| `requires_mode` | `"all"` or `"any"` | `"all"` | Whether all of `requires`, or any one of them, is needed. |
| `requires_any` | list of strings | `[]` | At least one of these must be met, on top of `requires`. Must not be written empty. |
| `excludes` | list of quest ids | `[]` | Quests that close this one for a player once they have taken (or completed) any of them: alternative choices. |
| `preview` | boolean | `false` | The quest shows in the journal (locked) before it is available, once the player knows its giver. |
| `together` | boolean | `false` | The quest changes the world for good: it waits for everybody; see [shared quests](#shared-quests-together). |
| `event` | boolean | `false` | Tied to a scheduled event of the world: its giver always offers it, outside the one-new-quest-at-a-time limit. |
| `start` | list | `[]` | Triggers that give the quest, already accepted; see below. |
| `drops` | list | `[]` | Extra mob drops that exist only while the quest is active; see below. |
| `tasks` | list | `[]` | What the player must do; see [Tasks](#tasks). |
| `task_mode` | string | `"all"` | How the tasks combine: `all` (every task), `any` (one is enough), `sequence` (one at a time, in order), `finale` (all, in any order, but the last one only after the others). |
| `on_accept` | list of rewards | `[]` | Rewards given when the quest becomes active. |
| `rewards` | list of rewards | `[]` | Rewards given on completion. |
| `pool_rewards` | list of rewards | `[]` | Rewards for a shared (`pooled`) delivery, split by contribution. Needs a pooled task. |
| `repeat` | object | none | Makes the quest repeatable; see below. |
| `deliver` | object | none | The quest's items are handed to its giver; see below. |
| `variants` | list | `[]` | Other descriptions shown instead of the base one while a condition holds; see below. |
| `accept_at` | block id | none | The quest is taken by using this block (the block's mod calls `FrontierQuestsApi#acceptAt`), not from a giver's list. |
| `requires_change` | list of ids | `[]` | World changes (ids such as `examplepack:bridge_built`, reported by a mod through `TownChangeState`) that must all be in place before the quest is offered. |

### `requires`

Each entry is a quest id, optionally with a suffix:

* `"examplepack/welcome"`: that quest was completed.
* `"examplepack/welcome#1"`: task number 1 (counting from 0) of that quest is done.
* `"examplepack/bread_run@active"`: that quest was accepted (under way or already completed).

### `start`

A quest with `start` is not offered by a giver: when the event happens the quest is given already accepted, once per
player. Each entry is a task definition used as a trigger, plus an optional `chance` (0 to 1, default 1). Allowed types:
`join` (the first time the player joins), `trigger`, `kill`, `use_block`, `location`, `item` and `requirements`.
`{ "type": "requirements" }` starts the quest as soon as its own `requires`, `requires_any` and `requires_change` hold
(it needs at least one of them, otherwise it would start for everybody at once).

### `drops`

```json
"drops": [ { "entity": "minecraft:zombie", "item": "examplepack:rusty_key", "chance": 0.25, "count": 1 } ]
```

`entity` is an entity type or `#tag`, `item` an item spec, `chance` is 0 to 1 (default 1), `count` default 1.

### `repeat`

All three fields are optional; `{}` repeats without end.

| Field | Meaning |
| --- | --- |
| `reset` | `"daily"`: offered again every game day. |
| `cooldown` | Wait after completion: `"3d"` (game days), `"6h"` (game hours) or a number of ticks. |
| `max` | How many completions are allowed (default: unlimited). |

### `deliver`

`"deliver": {}` makes the quest a delivery: the player hands the quest's `item`/`deliver` tasks to its giver (the
Deliver button) instead of just carrying them. `"consume": true` (default) means the giver keeps the items, `false`
means the giver only checks them. A task can override this with its own `consume`. A delivery quest needs a giver.

### `variants`

Another description, shown instead of the base one while its condition holds for the player; the first variant that
holds wins.

```json
"variants": [
  { "id": "mayor_dead", "when": { "counter": "examplepack:story/mayor_dead", "scope": "global", "count": 1 }, "description": "..." },
  { "id": "bridge_open", "when": { "quest": "examplepack/bridge" }, "description": "..." }
]
```

`when` is either a counter reached (`counter`, `scope` `global` (default, `world` is the same) or `player`, `count` default 1)
or a quest the player completed (`quest`). `id` uses only `a-z 0-9 _` (it is part of the translation key).

## Tasks

Every task is an object with a `type` and the fields of that type. The built-in types are written short
(`"type": "kill"`); types added by other mods carry their namespace (`"type": "mymod:train"`). Any task can also have
these **common fields**:

| Field | Meaning |
| --- | --- |
| `title` | Replaces the automatic description of the task. |
| `hud` | Very short line for the pinned list while this is the task to do. |
| `gives` | `{ "item": <item spec>, "count": n }`: items the player gets when this task is completed. |
| `pooled` | `true` for a shared delivery (see below). |
| `per_colonist` | A number 0 or more: scales a pooled delivery with the number of players. Needs `pooled`. |

Blocks and entities are written as an id (`minecraft:oak_log`) or a tag (`#minecraft:logs`). Positions are `[x, y, z]`.
`dimension` is a dimension id, default `minecraft:overworld`. A `count` is a whole number of 1 or more, default 1.

| `type` | What it asks | JSON fields |
| --- | --- | --- |
| `join` | The first time the player joins. Mostly used as a `start` trigger. | none |
| `talk` | Talk to a quest giver (the mod that owns the giver reports it). | `giver` |
| `location` | Get near a position. | `pos` (required), `radius` (0-512, default 3), `dimension`, `time` (`day` or `night`: only counts at that part of the day), `after_town_change` (a change id that must stand), `everyone` (true: counts only while every online player is in the area and has reached the task), `fires` (a reward trigger id run when done) |
| `use_block` | Right-click a block. | `block` (required), `pos`, `item` (an item matcher the player must hold) |
| `entity_at` | An entity is inside an area and passes every condition. | `entity` (required), the area as `from` + `to` (two opposite corners) or `pos` + `radius`, `dimension`, `conditions` (list of [conditions](#conditions)) |
| `kill` | Kill mobs. | `entity` (required), `count`, `weapon` (item matcher) |
| `item` | Have items in the inventory (a state task: it also counts what the player already holds; in a `deliver` quest it is handed in). | `item` (required), `count`, `consume` |
| `deliver` | Hand items to the quest's giver, at once or in parts. | `item` (required), `count`, `consume`, `predicates` (list of [item predicates](#item-matchers-and-predicates)), `giver` (hand them to another giver instead) |
| `trigger` | A named event fired by code or by `/fq trigger`. | `id` |
| `counter` | A counter written by code reaches a value (also counts what happened before the quest was taken). | `id`, `count` (required), `scope` (`global` default, or `player`) |
| `quests` | Complete other quests. | `quests` (list of quest ids; `"id@active"` counts as soon as that quest is taken) |
| `break_block` | Break blocks. | `block`, `count` |
| `place_block` | Place blocks, optionally only inside a cube. | `block`, `count`, `pos`, `radius` (default 3), `dimension` |
| `craft` | Craft items by hand (machines do not count). | `item`, `count` |
| `region` | Enter a named region (the regions come from a provider another mod sets). | `id` |
| `buy`, `sell` | Buy or sell items at a shop (reported by the mod that owns the shops). | `shop` (optional: any shop), `item`, `count` |
| `checkmark` | The player ticks it by hand in the journal (read-only or lore quests). | none |
| `restore` | Mend every ruined piece of a restoration group (counted by a mod's `RestoreTask.Source`). | `group` (`a-z 0-9 _`) |
| `site` | Work on a building site (counted by a mod's `SiteTask.Source`). | `site` (a site id), `stage` (a stage id or number, optional) |
| `requirements` | **Only for `start`.** Starts the quest when its own requirements are met. Not a real task. | none |

Notes:

* `item`, `deliver`, `counter`, `quests`, `restore` and `site` are **state tasks**: their progress is read from the
  world, so they can already be done when the quest is taken.
* A task whose target is below 1 is an error. The target is the `count` (for `quests`, the number of quests).
* `pooled` deliveries (a `deliver` task with `pooled: true`) belong to `together` quests that consume items: players
  contribute to a shared total. They cannot repeat. Use `pool_rewards` to split a reward by contribution.

## Rewards

Rewards (`rewards`, `on_accept`, `pool_rewards`) are objects with a `type`. A full inventory drops items at the
player's feet.

| `type` | What it does | JSON fields |
| --- | --- | --- |
| `item` | Gives items. | `item` (item spec, required), `count` (default 1) |
| `xp` | Gives experience points, or whole levels. | `amount` (required, 1 or more), `levels` (default false) |
| `loot_table` | Rolls a loot table and gives the result. | `table` (loot table id) |
| `command` | Runs a command, without the leading slash. | `command`, `as` (`server` default, or `player`) |
| `unlock` | Unlocks items for the player; a shop mod can ask `FrontierQuestsApi#isUnlocked`. | `items` (list of item ids or `#tags`) |
| `trigger` | Fires a named hook that code reacts to (`FrontierQuestsApi#onRewardTrigger`). | `id` |
| `quest` | Starts another quest for the player, already accepted. | `id` (quest id) |

## Conditions

Conditions are extra tests on an entity found by an `entity_at` task. They are objects with a `type`.

| `type` | What it tests | JSON fields |
| --- | --- | --- |
| `tag` | The entity has this scoreboard tag (`/tag <entity> add <tag>`). | `tag` |

## Item matchers and predicates

An **item spec** (rewards, `icon`, `gives`) is one concrete item: an id, or an object with data components.

```json
"minecraft:paper"
{ "id": "examplepack:receipt", "components": { "minecraft:custom_name": "\"Receipt\"" } }
```

An **item matcher** (tasks) says which stacks count. It is an item id, a `#tag`, or an object:

```json
"minecraft:wheat_seeds"
"#c:ingots/iron"
{ "id": "examplepack:receipt", "components": { "minecraft:custom_name": "\"Receipt\"" }, "predicates": [ { "type": "mymod:grade", "min": "good" } ] }
```

A plain id or tag matches whatever components the stack has. With `components`, the stack must have each listed
component with an equal value, and none that the patch removes (a key starting with `!`).

**Predicates** are extra conditions on a stack, for example a minimum quality read from another mod's component. A
predicate is an object with a `type` and the type's own fields, and **all** predicates of a matcher must pass. They can
be written on a matcher or, for a `deliver` task, in its `predicates` list. Frontier Quests registers no predicate type
itself: other mods add them (see [Registering types](#registering-task-reward-condition-and-predicate-types)).

## Text, translation and markup

The English text is written in the quest. Every text also has an automatic translation key
`quest.<line namespace>.<quest id with / turned into .>.<field>`; a lang file or resource pack that has the key wins,
otherwise the English text is shown. For line `examplepack:first_steps` and quest `examplepack/welcome`:

* `quest.examplepack.examplepack.welcome.title`, `.subtitle`, `.description`, `.hud`
* `quest.examplepack.examplepack.welcome.task.0` (custom title of task 0) and `.task.0.hud`
* `quest.examplepack.examplepack.welcome.variant.<variant id>.description`

Markup tags stay in the string and are applied after translation, on the client, so they work in translated texts too.
Text that is not a well formed known tag stays plain text; the parser never throws.

| Tag | Example | Result |
| --- | --- | --- |
| `<hl>…</hl>` | `<hl>careful</hl>` | Accent colour. |
| `<b>`, `<i>`, `<u>` | `<b>three</b>` | Bold, italic, underline; they add up. |
| `<color:…>…</color>` | `<color:#c08040>rust</color>` | Any colour name or hex value; the innermost colour wins. |
| `<item:id>` | `<item:minecraft:carrot*8>` | The item's name (with a count); hovering shows the item. |
| `<item:id\|words>` | `<item:minecraft:carrot\|carrots>` | The same, with other words in place of the name (plurals); just the words if the item is missing. |
| `<tag:#tag>` | `<tag:#c:ingots/iron>` | The first item of the tag, shown like an item. |
| `<npc:giver_id>` | `<npc:examplepack_cook>` | The giver's display name. |
| `<player>` | `Welcome, <player>.` | The reader's own name ("friend" if unknown). |
| `<pos:x,y,z>` | `<pos:10,64,-20>` | Coordinates; a click copies them. |
| `<key:key.name>` | `<key:key.sneak>` | The key as the player set it. |
| `<weight:n>` | `<weight:16>` | A catch weight in ounces, shown in the reader's units. |
| `<area:n>` | `<area:5000>` | A land area in square blocks, shown in the reader's units. |
| `<quest:id>` | `<quest:examplepack/welcome>` | The quest's title; a click opens it in the journal. |
| `<image:ns:textures/…png>` | `<image:examplepack:textures/quests/map.png>` | An illustration inside a description (left out in plain text). |
| `<together>` | `Best done <together> with friends.` | The journal's badge of a shared quest, inline. |
| `<zone:id>…</zone>` | `<zone:old_mill:large>the mill</zone>` | Bold words that open the map on an area (`small`, `medium` or `large`), if a mod installs `Markup.setZoneLinks`; otherwise only bold. |

`\n` in a JSON string is a new line.

## Players, progress and shared quests

* **Every player has their own quests.** Offers, accepted quests, task progress, completions, repeat cooldowns and
  unlocked items are stored per player UUID in the world's saved data. Nobody else's progress changes yours. There
  are no teams or parties.
* Counters can be written for players who are offline, and the API has offline-safe calls for reading and writing
  progress (see below).
* A player who first joins gets a Quest Journal (`giveJournalOnFirstJoin`, on by default).
* A giver shows at most one new main quest and one new side quest at a time; the others wait behind them. A mod can
  change how quests share these places (`OfferSlots`).
* Rewards are given to the player who completes the quest; a full purse or inventory holds or drops them.
* Quest ids in `requires` look at the **same player**, except for `together` quests (below).

### Shared quests (`together`)

A `together` quest is for changes that touch the whole world (a bridge built, a newcomer arriving, a mine puzzle
solved). Each player still has their own copy, but the quest goes ahead only when **every active player** has taken it:
nobody completes it while an active player has not accepted it yet. "Active" means anyone who has logged in to the
world, online or not, and who has been seen in the last `inactiveDays` real days (server option, default 7); a player
who has been away longer stops holding the others back. The journal marks these quests with a badge and says they are
best done with everybody there. A mod that changes the world for such a quest asks `Together.missing` / the API
(`FrontierQuestsApi#everybodyOnBoard`) first.

The `pooled` + `per_colonist` task fields turn a shared quest's delivery into a total that every player adds to
(`FrontierQuestsApi#pooledRemaining` / `pooledDeliver`).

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

Keys (change them in Controls): `J` opens the journal, `K` shows or hides the pinned list.

## API for mod developers

Everything in `dev.carb.frontierquests.api` and its sub-packages is the public API; every other package is internal and
may change. Compile against the mod jar (`compileOnly`) and declare the dependency in your `neoforge.mods.toml`:

```toml
[[dependencies.mymod]]
modId = "frontier_quests"
type = "required"
versionRange = "[0.1.0,)"
ordering = "NONE"
side = "BOTH"
```

All calls run on the **server thread** unless a class says otherwise.

| Class | What it is for |
| --- | --- |
| `api.FrontierQuestsApi` | The main entry point: triggers, counters, accept/deliver/abandon, status, offers, registration of givers and hooks. `FrontierQuestsApi.get()` |
| `api.QuestLookup` | Reading the loaded quest definitions (safe from any thread): `quest(id)`, `quests()`, `lines()`, `dependents(id)`. |
| `api.QuestProgressApi` | Static helpers for the state of players, online or offline: status, task progress, scans over all players, `setProgress`, `give`, `reset`. |
| `api.QuestJournal` | Quest pages as the player sees them, for a mod that shows quests in its own window; titles in the player's language. |
| `api.DefaultNamespace` | The namespace assumed for ids written without one in quest content (sites, zones, triggers). `minecraft` unless set. |
| `api.QuestRegistries` | The registries of task, reward, condition and item predicate types. |
| `api.quest` | The data model: `Quest`, `QuestLine`, `Task`, `Requirement`, `Repeat`... and the result enums (`AcceptResult`, ...). |
| `api.task`, `api.reward` | The built-in task and reward records (`KillTask`, `ItemReward`...), each with its JSON fields in its Javadoc. |
| `api.match` | `ItemMatcher`, `ItemSpec`, `RegistryMatcher`, `Area`, `ItemPredicate`, `ItemPredicateType`. |
| `api.view` | Immutable snapshots sent to the client journal: `QuestView`, `QuestInfo`, `QuestDyn`. |
| `api.text` | `Markup`: parses the markup tags; its Javadoc lists every tag. |
| `api.event` | The events the engine posts on `NeoForge.EVENT_BUS`. |
| `api.client`, `api.client.ui` | Client only: `QuestJournalClient`, `JournalTabs` (add journal pages), `QuestPageLinks`, widgets. |
| `api.testing` | `QuestTesting`: hooks for game tests only (isolated quest books, progress snapshots). |

### Registering task, reward, condition and predicate types

Register in your mod constructor or in `FMLCommonSetupEvent`. The registries are frozen when mod loading completes,
and a late registration throws. In JSON a type of Frontier Quests is written short (`"item"`); yours is written with
its namespace (`"examplepack:sneak"`). Only the server parses the JSON, so nothing needs to be synced, except item
predicates, which must be registered on **both sides** because carried counts use the same filter on the client.

A **task type**: the record holds the definition; the engine does not know when to move your task's progress, so you
do that yourself (here with `QuestProgressApi.setProgress`, offline-safe).

```java
public record SneakTask(int seconds) implements TaskDef {
    public static final TaskType<SneakTask> TYPE = new TaskType<>(
            ResourceLocation.fromNamespaceAndPath("examplepack", "sneak"),
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.intRange(1, 3600).fieldOf("seconds").forGetter(SneakTask::seconds)
            ).apply(i, SneakTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {          // how much progress completes the task
        return seconds;
    }

    @Override
    public void validate(ValidationContext ctx) {   // shown by /fq validate
        if (seconds > 600)
            ctx.warn("a very long sneak: " + seconds + " seconds");
    }
}

// in the mod constructor
QuestRegistries.TASKS.register(SneakTask.TYPE);

// later, whenever the player has sneaked one more second
void addSecond(ServerPlayer player) {
    MinecraftServer server = player.server;
    for (Quest quest : QuestLookup.quests())
        for (int task = 0; task < quest.tasks().size(); task++)
            if (quest.tasks().get(task).def() instanceof SneakTask
                    && QuestProgressApi.taskOpen(server, player.getUUID(), quest, task))
                QuestProgressApi.setProgress(server, player.getUUID(), quest, task,
                        QuestProgressApi.progress(server, player.getUUID(), quest, task) + 1);
}
```

(For anything that fits a named event or a counter, you do not need a type: fire `FrontierQuestsApi.get().trigger(player, "examplepack:visited_cave")`
or `setCounter` / `addPlayerCounter`, and quests use the `trigger` and `counter` tasks.)

A **condition type** (used by `entity_at`) works the same way, with `ConditionDef#test(Entity)`:

```java
public record InWaterCondition() implements ConditionDef {
    public static final ConditionType<InWaterCondition> TYPE = new ConditionType<>(
            ResourceLocation.fromNamespaceAndPath("examplepack", "in_water"), MapCodec.unit(new InWaterCondition()));

    @Override public ConditionType<?> type() { return TYPE; }
    @Override public boolean test(Entity entity) { return entity.isInWater(); }
}

QuestRegistries.CONDITIONS.register(InWaterCondition.TYPE);
```

An **item predicate type**: a record, with value equality and no state.

```java
public record MinGrade(int min) implements ItemPredicate {
    public static final ItemPredicateType<MinGrade> TYPE = new ItemPredicateType<>(
            ResourceLocation.fromNamespaceAndPath("examplepack", "min_grade"),
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.INT.fieldOf("min").forGetter(MinGrade::min)
            ).apply(i, MinGrade::new)));

    @Override public ItemPredicateType<?> type() { return TYPE; }
    @Override public boolean test(ItemStack stack) {      // never called with an empty stack
        return stack.getOrDefault(MyComponents.GRADE.get(), 0) >= min;
    }
}

QuestRegistries.ITEM_PREDICATES.register(MinGrade.TYPE);   // on both sides
```

In a quest: `{ "type": "deliver", "item": "examplepack:apple", "count": 4, "predicates": [ { "type": "examplepack:min_grade", "min": 2 } ] }`.

A **reward type** is registered the same way (`QuestRegistries.REWARDS.register(new RewardType<>(id, codec))` with a
`RewardDef` record). Override `grant` to give it; the engine calls it on the server thread, once per grant, in the order
of the quest's rewards (also at login for quests completed while the player was away):

```java
public record BadgeReward(String badge) implements RewardDef {
    public static final RewardType<BadgeReward> TYPE = new RewardType<>(id("badge"),
            RecordCodecBuilder.mapCodec(i -> i.group(Codec.STRING.fieldOf("badge").forGetter(BadgeReward::badge))
                    .apply(i, BadgeReward::new)));

    @Override public RewardType<?> type() { return TYPE; }

    @Override public void grant(ServerPlayer player, Quest quest) {
        Badges.give(player, badge);   // your own code
    }
}
```

Alternatives: listen to `QuestCompletedEvent`, or use the built-in `trigger` reward with
`FrontierQuestsApi#onRewardTrigger`.

### Quest givers

The engine has no NPCs. A mod that has them registers one `GiverInfo` per NPC and reports when the player talks to it;
the offers and deliveries then go through the API:

```java
FrontierQuestsApi api = FrontierQuestsApi.get();

api.registerGiver(new GiverInfo() {
    @Override public String id() { return "examplepack_cook"; }
    @Override public Component displayName() { return Component.literal("The Cook"); }
});

// when the player opens the cook's dialogue
api.talked(player, "examplepack_cook");                      // completes talk tasks
List<Quest> offers = api.offered(player, "examplepack_cook");   // for the Quests button / a "!" sign
List<Quest> active = api.active(player, "examplepack_cook");    // for the Deliver button / a "?" sign
api.accept(player, offers.get(0).id());                       // returns an AcceptResult
api.deliver(player, "examplepack_cook");                      // hands the items in, returns a DeliverResult
```

For a talk window of your own, `QuestJournal.forGiver(player, giverId)` returns the pages (`QuestView`) in the order the
journal shows them.

### Other hooks of `FrontierQuestsApi`

| Call | Use |
| --- | --- |
| `trigger(player, id)` | Completes `trigger` tasks with this id and gives quests whose `start` names it. |
| `setCounter`, `counter`, `addPlayerCounter`, `playerCounter` | Global and per-player counters for `counter` tasks. |
| `status`, `isCompleted`, `complete`, `abandon` | Read or change one player's quest state. |
| `setRegionProvider(BiPredicate<ServerPlayer, String>)` | Supplies the regions that `region` tasks ask for. |
| `setRestoreSource`, `setSiteSource` | Supply the groups and sites that `restore` and `site` tasks count (then call `restoreChanged` / `siteChanged`). |
| `setDefaultNamespace(ns)` | Namespace for ids written without one in quest content. Call in mod setup. |
| `traded(player, shop, stack, count, selling)` | Reports a purchase or sale for `buy` / `sell` tasks. |
| `onRewardTrigger(id, handler)` | Reacts to `trigger` rewards with this id. |
| `onItemReward(teller)` | Tell item rewards yourself (money, say) and skip the engine's chat line. |
| `deadline(questId, lastDayFn)` | Show a deadline under an active quest's status. |
| `acceptAt`, `offeredAt`, `activeAt`, `limitTakenAt` | Quests taken by using a block (`accept_at`). |
| `standIn(absent, present)` | A giver gone for good: another takes over the active quests. |
| `setOfferSlots(rule)` | Decide which quests share a "place" with a giver (default: main road, and the rest). |

### Events

The engine posts these on `NeoForge.EVENT_BUS` (package `api.event`):

| Event | When |
| --- | --- |
| `QuestOfferedEvent` | A quest has just become offered to a player (`getOwner()`, `getQuest()`). |
| `QuestAcceptedEvent` | A quest became active: accepted or given. |
| `QuestTaskCompletedEvent` | An active task reached its target (`getTask()` is the zero-based index; the player may be null if offline). |
| `QuestCompletedEvent` | A quest was completed; `getCompleter()` gets the rewards. |
| `QuestProgressClearedEvent` | An abandon or admin reset cleared a player's state for a quest. |
| `QuestItemRewardEvent` | Just before each item stack of a reward goes to the player. |
| `QuestAvailabilityEvent` | A cancellable query: cancel it to keep an unaccepted quest locked for a player (extra availability rules). |
| `DepositHarvestedEvent` | Fired **by you** (through the NeoForge bus) when a player harvests from a persistent deposit; quests listen to it. |

```java
NeoForge.EVENT_BUS.addListener(QuestCompletedEvent.class, event -> {
    if (event.getQuest().id().equals("examplepack/welcome"))
        giveStarterKit(event.getCompleter());       // your own method
});

// keep winter quests closed until it is winter in your mod
NeoForge.EVENT_BUS.addListener(QuestAvailabilityEvent.class, event -> {
    if (event.getQuest().id().startsWith("examplepack/winter_") && !MySeasons.isWinter(event.getServer()))
        event.setCanceled(true);
});
```

### Reading quests and progress

```java
Quest quest = QuestLookup.quest("examplepack/welcome");             // null if missing, any thread
QuestStatus status = QuestProgressApi.status(player, "examplepack/welcome");   // LOCKED, OFFERED, ACTIVE, COMPLETED
long done = QuestProgressApi.progress(server, player.getUUID(), quest, 0);     // offline-safe
QuestProgressApi.forEachActive(server, (owner, questId) -> { /* every active quest of every player */ });
```

The classes in `api.testing` (`QuestTesting`, `ProgressSnapshot`) are for game tests only: they bypass the engine's
rules and swap global state, so never call them from game logic.

## Build

You need JDK 21. `./gradlew build` leaves the jar in `build/libs`.

## License

MIT, see [LICENSE](LICENSE).
