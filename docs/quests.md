# Quest files: lines and quests

[Back to the README](../README.md)

All fields of a quest line and of a quest, with examples. Tasks and rewards have their own pages:
[tasks](tasks.md), [rewards](rewards.md).

## Quest line fields

| Field | Type | Meaning |
| --- | --- | --- |
| `title` | string, required | The name of the line. |
| `giver` | string or null | Default giver id of the line's quests. A quest that sets its own `giver` (even `null`) overrides it. |
| `quests` | list | The quests of the line, in the order they are shown. |
| `choices` | list | Quests offered together as one choice; see [Choices](#choices). |
| `line` | string | Optional, ignored: the file name is the line id (a warning is logged if they differ). |

## Quest fields

Only `id` and `title` are required, but a quest that is not given by a giver, a `start` trigger or `accept_at`, or that
has no tasks, is reported as an error by the validator.

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `id` | string | required | Unique quest id (`a-z 0-9 _ . / -`). Also part of the translation keys. |
| `title` | string | required | The quest's name (English; see [translation](text.md#translation)). |
| `subtitle` | string | `""` | A short line under the title. |
| `description` | string | `""` | The text of the quest page. Supports [markup](text.md#markup). |
| `hud` | string | `""` | Very short line for the pinned list (it shows about 24 characters). |
| `icon` | item spec | none | Icon in the journal: `"minecraft:paper"` or `{ "id": ..., "components": {...} }`. |
| `giver` | string or null | the line's | Id of the quest giver: `"journal"`, a [giver file](#giver-files) of a datapack, or an NPC of a mod. Explicit `null` means "no giver", whatever the line says. |
| `main` | boolean | `false` | A main-road quest: pinned to the HUD by itself and counted separately when a giver limits offers. With a complete [story file](journal.md#story) the story alone decides this, and writing `main` is an error. |
| `pin` | `"auto"` or `"never"` | `"auto"` | `never` keeps an accepted quest off the HUD list unless the player pins it. |
| `requires` | list of strings | `[]` | What must be done before the quest is offered; see below. |
| `requires_mode` | `"all"` or `"any"` | `"all"` | Whether all of `requires`, or any one of them, is needed. |
| `requires_any` | list of strings | `[]` | At least one of these must be met, on top of `requires`. Must not be written empty. |
| `excludes` | list of quest ids | `[]` | Quests that close this one for a player once they have taken (or completed) any of them: alternative choices. |
| `preview` | boolean | `false` | The quest shows in the journal (locked) before it is available, once the player knows its giver. |
| `together` | boolean | `false` | A shared quest: it goes ahead once every active player has taken it, and deliveries count for all; see [shared quests](#shared-quests-together). |
| `one_at_a_time` | boolean | `false` | One player does it for everybody, one player at a time; see [below](#one_at_a_time). |
| `event` | boolean | `false` | Tied to a scheduled event of the world: its giver always offers it, outside the one-new-quest-at-a-time limit. |
| `start` | list | `[]` | Triggers that give the quest, already accepted; see below. |
| `drops` | list | `[]` | Extra mob drops that exist only while the quest is active; see below. |
| `tasks` | list | `[]` | What the player must do; see [Tasks](tasks.md). |
| `task_mode` | string | `"all"` | How the tasks combine: `all` (every task), `any` (one is enough), `sequence` (one at a time, in order), `finale` (all, in any order, but the last one only after the others). |
| `show_all_tasks` | boolean | `false` | Only for a `sequence`: the journal shows every task from the start, instead of only those reached. |
| `on_accept` | list of rewards | `[]` | Rewards given when the quest becomes active. Items, experience and loot are given once per run, so dropping the quest and taking it again gives no more. |
| `rewards` | list of rewards | `[]` | Rewards given on completion. |
| `pool_rewards` | list of rewards | `[]` | Rewards given once for a whole [shared delivery](#shared-quests-together), by contribution. Needs a pooled task. |
| `repeat` | object | none | Makes the quest repeatable; see below. |
| `deliver` | object | none | The quest's items are handed to its giver; see below. |
| `variants` | list | `[]` | Other descriptions shown instead of the base one while a condition holds; see below. |
| `accept_at` | block id | none | The quest is taken by using this block (the block's mod calls `FrontierQuestsApi#acceptAt`), not from a giver's list. |
| `requires_change` | list of ids | `[]` | World changes (ids such as `examplepack:bridge_built`, reported by a mod through `TownChangeState`) that must all be in place before the quest is offered. |
| `chapter` | chapter id | `""` | The quest is not offered before this chapter of the [story](journal.md#story). Not for quests that belong to a mission. |
| `choice_label` | string | `""` | The short answer that takes this quest in a [choice](#choices). |
| `fixed` | boolean | `false` | A quest the game hands over by itself, whenever code calls `FrontierQuestsApi#give`: never offered, silent, pinned, and the player cannot abandon it. |
| `hidden` | boolean | `false` | A quest the player never sees (no offer, journal page, HUD line or message). It needs a `start` and `"giver": null`, and closes by its tasks. Useful as a condition for other quests. |
| `find` | boolean | `true` | `false` keeps a quest with a `start` out of the journal's [Finds](journal.md#finds). |
| `fact` | string | `""` | For a [collection](journal.md#collections) piece: a curiosity shown once the piece is on the shelf. |
| `hint` | string | `""` | For a collection piece: where to look for it, shown while it is missing. |

### Giver files

The giver `journal` always exists and needs no mod: its quests are offered on the journal, with an **Accept** button, and
handed in there with the **Deliver** button (**Complete** when there is nothing to hand in). The button is lit when it
would do something. The answers of a [choice](#choices) are picked on the page too.

A datapack can add more givers that work the same way, each with its own heading in the journal:
`data/<namespace>/frontier_givers/<id>.json`. The file name is the id written in `giver`, without the namespace.

| Field | Type | Meaning |
| --- | --- | --- |
| `name` | string | Required. The name in the journal. Translation key: `giver.<namespace>.<id>`. |
| `icon` | item spec | The item drawn beside the name. |
| `skin` | texture | A player skin whose face is drawn instead, e.g. `"examplepack:textures/givers/cook.png"` (from a resource pack). |

```json
{ "name": "The Notice Board", "icon": "minecraft:oak_sign" }
```

* The files are read again by `/reload`. A file never replaces a giver registered by a mod: the mod's is kept, with a
  warning in the log.
* Like any giver, the journal does not offer everything at once: the new quests that wait behind another one, or whose
  line already has a quest under way with the same giver, are not shown until their turn. Use several givers to offer more side by side.
* A single task can be meant for the journal even if an NPC gave the quest: `"giver": "journal"` on the `deliver` task.
* A `talk` task cannot name one of these givers: there is nobody to talk to.

### `requires`

Each entry is a quest id, optionally with a suffix:

* `"examplepack/welcome"`: that quest was completed.
* `"examplepack/welcome#1"`: task number 1 (counting from 0) of that quest is done.
* `"examplepack/bread_run@active"`: that quest was accepted (under way or already completed).

A quest that needs the welcome quest **and** one of two others:

```json
{
  "id": "examplepack/town_feast",
  "title": "The Town Feast",
  "giver": "examplepack_cook",
  "requires": [ "examplepack/welcome" ],
  "requires_any": [ "examplepack/bread_run", "examplepack/first_night#0" ],
  "deliver": {},
  "tasks": [ { "type": "deliver", "item": "minecraft:cake" } ]
}
```

### `start`

A quest with `start` is not offered by a giver: when the event happens the quest is given already accepted, once per
player. Each entry is a task definition used as a trigger, plus an optional `chance` (0 to 1, default 1). Allowed types:
`join` (the first time the player joins), `trigger`, `kill`, `use_block`, `location`, `item`, `biome`, `structure`,
`dimension`, `advancement`, `stat` and `requirements`. As a trigger `stat` always looks at the player's whole total.
`{ "type": "requirements" }` starts the quest as soon as its own `requires`, `requires_any` and `requires_change` hold
(it needs at least one of them, otherwise it would start for everybody at once).

The quests of a line named `guide` that have a `start` come one at a time. While a player has a guide quest under way,
no other is started for them; when it is completed, the next one due starts, in the order of the file. A `requirements`
start simply waits. The moment of any other start (a `trigger`, an action, a state) is saved for the player, also when
only the quest's requirements were missing, and the quest starts as soon as it can. Quests given by `/fq` commands or
through the API are not held, and no other line is affected.

A quest that may begin when the player picks up a map, or one time in ten when they kill a witch:

```json
{
  "id": "examplepack/old_map",
  "title": "An Old Map",
  "start": [
    { "type": "item", "item": "minecraft:map" },
    { "type": "kill", "entity": "minecraft:witch", "chance": 0.1 }
  ],
  "tasks": [ { "type": "location", "pos": [ 120, 64, -340 ], "radius": 12 } ]
}
```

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

`"repeat": { "cooldown": "3d", "max": 5 }` offers the quest again three game days after each completion, five times in
all. A quest with a `start` trigger is given only once, so `repeat` does not suit it.

### `deliver`

`"deliver": {}` makes the quest a delivery: the player hands the quest's `item`/`deliver` tasks to its giver (the
Deliver button) instead of just carrying them. `"consume": true` (default) means the giver keeps the items, `false`
means the giver only checks them. A task can override this with its own `consume`. A
delivery quest needs a giver; without NPCs, write `"giver": "journal"`.

### `variants`

Another description, shown instead of the base one while its condition holds for the player; the first variant that
holds wins.

```json
"variants": [
  { "id": "mayor_dead", "when": { "counter": "examplepack:story/mayor_dead", "scope": "global", "count": 1 }, "description": "..." },
  { "id": "bridge_open", "when": { "quest": "examplepack/bridge" }, "description": "..." }
]
```

`when` is one of these. `id` uses only `a-z 0-9 _` (it is part of the translation key).

| Form | Holds when |
| --- | --- |
| `{ "counter": id, "scope": ..., "count": n }` | The counter has reached `count` (default 1). `scope` is `global` (default; `world` is the same) or `player`. |
| `{ "quest": "id" }` | The player completed the quest. The suffixes of [`requires`](#requires) work too: `"id#0"`, `"id@active"`. |
| `{ "all": [ ... ] }` | Every condition of the list holds. |

```json
{
  "id": "bridge_open_no_mayor",
  "when": { "all": [
    { "quest": "examplepack/bridge" },
    { "counter": "examplepack:story/mayor_dead" }
  ] },
  "description": "..."
}
```

### `excludes`

Two quests that close each other: the player who takes one can no longer take the other. Each lists the other.

```json
{ "id": "examplepack/join_guard", "title": "Join the Guard", "giver": "examplepack_mayor", "excludes": [ "examplepack/join_thieves" ],
  "tasks": [ { "type": "kill", "entity": "#minecraft:raiders", "count": 5 } ] }
```

### `accept_at`

The quest is taken by using a block. The mod that owns the block calls `FrontierQuestsApi#acceptAt`; the giver still
closes the quest and pays.

```json
{ "id": "examplepack/notice", "title": "A Notice", "giver": "examplepack_mayor", "accept_at": "examplepack:notice_board", "deliver": {},
  "tasks": [ { "type": "deliver", "item": "minecraft:paper", "count": 3 } ] }
```

### `one_at_a_time`

For a job of the whole town that one player does for everybody. Every player is offered it; once somebody takes it,
nobody else is, until that player finishes or abandons it (being offline does not free it). Delivery and rewards belong
to that player alone. Once done it is closed for everybody; if it repeats, the wait counts from the last run of anyone.
Its `requires` and `excludes` look at the progress of any player. It needs a giver, and does not go with `together`,
`start`, `fixed` or `hidden`.

### Choices

`choices` belongs to the quest line. It shows several quests of one giver as **one** offer: a title, a text, and one
answer per quest (its `choice_label`). The answer accepts that quest and `excludes` closes the others. When only one of
the quests is on offer it is shown as an ordinary offer.

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | string, required | Unique, and not the id of a quest. Also part of the translation keys. |
| `title`, `description` | string, required | The text of the choice. |
| `subtitle` | string | A short line under the title. |
| `icon` | item spec | Its icon. |
| `quests` | list of quest ids, required | At least two quests of the same giver. |

Each quest needs a `choice_label`, must list all the others in its `excludes`, and must be a plain offer of its giver
(no `start`, `repeat`, `event` or `accept_at`). A quest can be in one choice only.

```json
{
  "title": "The Old Mill",
  "giver": "examplepack_mayor",
  "choices": [
    {
      "id": "examplepack/mill_choice",
      "title": "What to Do with the Mill",
      "description": "The mill is ours again. Shall we grind flour, or saw timber?",
      "quests": [ "examplepack/mill_flour", "examplepack/mill_timber" ]
    }
  ],
  "quests": [
    { "id": "examplepack/mill_flour", "title": "Flour", "choice_label": "Grind flour.", "excludes": [ "examplepack/mill_timber" ],
      "deliver": {}, "tasks": [ { "type": "deliver", "item": "minecraft:wheat", "count": 32 } ] },
    { "id": "examplepack/mill_timber", "title": "Timber", "choice_label": "Saw timber.", "excludes": [ "examplepack/mill_flour" ],
      "deliver": {}, "tasks": [ { "type": "deliver", "item": "#minecraft:logs", "count": 32 } ] }
  ]
}
```

## Players and progress

* **Every player has their own quests.** Offers, accepted quests, task progress, completions, repeat cooldowns and
  unlocked items are stored per player UUID in the world's saved data. Nobody else's progress changes yours. There
  are no teams or parties.
* Counters can be written for players who are offline, and the API has offline-safe calls for reading and writing
  progress (see below).
* A player who first joins gets a Quest Journal (`giveJournalOnFirstJoin`, on by default).
* A giver shows at most one new main quest and one new side quest at a time; the others wait behind them. A mod can
  change how quests share these places (`OfferSlots`).
* Rewards are given to the player who completes the quest; a full purse or inventory holds or drops them.
* Quest ids in `requires` look at the **same player**, except for `together` and `one_at_a_time` quests, where the
  progress of any player counts.

## Shared quests (`together`)

A `together` quest is shared by all the players of the world: a big delivery, a feast to prepare, a bridge to build.
Each player still has their own copy, but the quest goes ahead only when **every active player** has taken it, and what
is handed in counts for everybody. Nobody completes it while an active player has not accepted it yet. "Active" means anyone who has logged in to the
world, online or not, and who has been seen in the last `inactiveDays` real days (server option, default 7); a player
who has been away longer stops holding the others back. The journal marks these quests with a badge and says they are
to be done all together. A mod can also use them for something that happens once for the whole world, such as the bridge
appearing: before it makes the change it asks `FrontierQuestsApi#everybodyOnBoard`.

**Joining from the journal.** The first to take a `together` quest goes to the giver. From then on, while that player has
it under way, the others find it in their journal with a "Join" button and accept it wherever they are, with the same
`on_accept` items. A quest that is part of a choice or that has to do with `excludes`, one taken at a block and one that
the companions have only completed are taken from the giver as usual.

**Shared deliveries.** In a `together` quest every task that hands items over (and lets the giver keep them) is *pooled*
by default: all players add to one total. When more than one item is asked, the total grows by half the base count for
each player after the first (16 for one player, 24 for two, 32 for three). Change this with the task fields
`"per_colonist"` (`0` for a fixed total) and `"pooled": false` (everybody brings their own). A repeatable quest gets a
new pool for each run. In a task `title`, write `{count}` instead of the number, so that it follows the total.

`rewards` go to every player in full. `pool_rewards` are given once for the whole delivery: items in the tag
`frontier_quests:currency` (empty by default: a pack adds its coins there) are shared out according to what each player
brought, and any other reward goes whole to the player who brought the most.

```json
{
  "id": "examplepack/bridge",
  "title": "The Bridge",
  "giver": "examplepack_mayor",
  "together": true,
  "deliver": {},
  "tasks": [
    { "type": "deliver", "item": "#minecraft:planks", "count": 64, "per_colonist": 0.25, "title": "Bring {count} planks" },
    { "type": "deliver", "item": "minecraft:bell", "pooled": false }
  ],
  "pool_rewards": [ { "type": "item", "item": "minecraft:emerald", "count": 12 } ],
  "rewards": [ { "type": "trigger", "id": "examplepack:bridge_built" } ]
}
```

### The two modes of a world

A world has one of two modes, saved with it. A mod sets it with `FrontierQuestsApi.setPlayMode`; a world where nobody chose
is `TOGETHER`.

| | `TOGETHER` | `SEPARATE` |
| --- | --- | --- |
| A `together` quest waits for | every active player | nobody |
| Its `requires` and its chapter look at | the progress of any player | the player's own progress |
| Its `excludes` look at | the choice of any player | the choice of any player |
| The amount of a shared delivery | grows with the active players | is that of one player |
| An `everyone` location waits for | every player online | the players online who have the quest under way |

* A player can join a companion's quest from the journal in both modes, also when behind in the story.
* A `one_at_a_time` quest is the same in both modes, and once done it counts for everybody who needs it.
* A chapter of the story with [`waits_for_all`](journal.md#story) waits for every active player in both modes. In `SEPARATE`
  the page of a quest that waits has a button to go ahead without those missing, once confirmed: from then on nobody is
  waited for in that chapter.
* The mode can change at any moment. Going `SEPARATE`, what was only waiting closes. Going back `TOGETHER`, the quests under
  way wait for everybody again and the finished ones stay finished. Shared deliveries already begun keep their amount.
