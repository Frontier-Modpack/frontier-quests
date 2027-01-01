# Tasks

[Back to the README](../README.md)

Every task is an object with a `type` and the fields of that type. The built-in types are written short
(`"type": "kill"`); types added by other mods carry their namespace (`"type": "mymod:train"`). To make
your own see [Objectives of your own](objectives.md). Any task can also have
these **common fields**:

| Field | Meaning |
| --- | --- |
| `title` | Replaces the automatic description of the task. |
| `hud` | Very short line for the pinned list while this is the task to do. |
| `gives` | `{ "item": <item spec>, "count": n }`: items the player gets when this task is completed. |
| `fires` | A reward trigger id run when this task is completed, once per run (`FrontierQuestsApi#onRewardTrigger`). |
| `icon` | Item spec: the icon in the journal for a task that is about no item of its own (`trigger`, `counter`, `site`...). |
| `secret` | `true` hides the item's icon and name, for something the player has to find out. Needs a `hud` or `title` to show instead. |
| `pooled` | Whether a delivery of a `together` quest is shared. Default `true` there; see [shared quests](quests.md#shared-quests-together). |
| `per_colonist` | For a pooled task: how much of `count` is added for each player after the first. Default `0.5`, or `0` when `count` is 1. |

When a task is done and its quest goes on, the player sees a toast with its `hud` or `title`. The `item`, `deliver`,
`join`, `requirements`, `quests` and `checkmark` tasks stay silent; a task type of another mod can do the same by
overriding `TaskDef#announced`.

Blocks and entities are written as an id (`minecraft:oak_log`) or a tag (`#minecraft:logs`). Positions are `[x, y, z]`.
`dimension` is a dimension id, default `minecraft:overworld`. A `count` is a whole number of 1 or more, default 1.

| `type` | What it asks | JSON fields |
| --- | --- | --- |
| `join` | The first time the player joins. Mostly used as a `start` trigger. | none |
| `talk` | Talk to a quest giver (the mod that owns the giver reports it). | `giver` (required), `or_giver` (a second giver who answers while the first is away, see `giverAwayWhen`) |
| `location` | Get near a position. | `pos` (required), `radius` (0-512, default 3), `dimension`, `time` (`day` or `night`: only counts at that part of the day), `after_town_change` (a change id that must stand), `everyone` (true: counts only while every online player is in the area and has reached the task), `days` and `hours` (see [below](#days-and-hours)) |
| `use_block` | Right-click a block. | `block` (required), `pos`, `item` (an item matcher the player must hold) |
| `entity_at` | An entity is inside an area and passes every condition. The task is undone if the entity leaves, unless a `sequence` has already gone on to the next task. | `entity` (required), the area as `from` + `to` (two opposite corners) or `pos` + `radius`, `dimension`, `conditions` (list of [conditions](#conditions)) |
| `kill` | Kill mobs. | `entity` (required), `count`, `weapon` (item matcher) |
| `item` | Have items in the inventory (a state task: it also counts what the player already holds; in a `deliver` quest it is handed in). | `item` (required), `count`, `consume` |
| `deliver` | Hand items to the quest's giver, at once or in parts. | `item` (required), `count`, `consume`, `predicates` (list of [item predicates](#item-matchers)), `giver` (hand them to another giver instead), `or_giver` (a second giver who takes them just as well; only with `giver`), `made_by_self` (true: only items the player made by hand, as reported by `FrontierQuestsApi#madeByHand`), `hours` (see [below](#days-and-hours)) |
| `trigger` | A named event fired by code or by `/fq trigger`. | `id` |
| `counter` | A counter written by code reaches a value (also counts what happened before the quest was taken). | `id`, `count` (required), `scope` (`global` default, or `player`) |
| `quests` | Complete other quests. | `quests` (list of quest ids; `"id@active"` counts as soon as that quest is taken) |
| `biome` | Reach a biome. | `biome` (required, id or `#tag`), `dimension` (default: any) |
| `structure` | Step inside a generated structure (one of its rooms, not just near it). | `structure` (required, id or `#tag`) |
| `dimension` | Travel to a dimension. | `dimension` (required) |
| `advancement` | Have an advancement, also one earned before the quest was taken. | `advancement` (required) |
| `stat` | A statistic of the player goes up, as in the Statistics screen. | `stat` (required: the id of a custom statistic, or `{ "type": ..., "value": ... }`), `count`, `since_start` (default `true`: count from when the task is under way; `false`: the player's whole total) |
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

* `item`, `deliver`, `counter`, `quests`, `restore`, `site`, `advancement` and `stat` with `"since_start": false` are **state tasks**: their progress is read from the
  world, so they can already be done when the quest is taken.
* `biome`, `structure` and `dimension` are done once the player has been there, and stay done. They are looked at every half
  second, and only for players who need them.
* Statistics count in the game's own units: `minecraft:play_time` in ticks (20 a second), distances such as
  `minecraft:walk_one_cm` in centimetres. Other types are `minecraft:mined`, `minecraft:crafted`, `minecraft:used`,
  `minecraft:broken`, `minecraft:picked_up`, `minecraft:dropped`, `minecraft:killed` and `minecraft:killed_by`.
* A biome, structure, dimension or advancement that does not exist is a warning of `/fq validate`.
* A task whose target is below 1 is an error. The target is the `count` (for `quests`, the number of quests).

### Days and hours

`"days": [ "saturday", "sunday" ]` and `"hours": { "from": "8:00", "to": "12:00" }` limit when a task counts. Days are
`monday` to `sunday`; day 0 of the world is a Monday and a day begins at 6:00. `from` is included and `to` is not; a
span whose `from` is later than its `to` runs past midnight. A `location` accepts both, a `deliver` only `hours`.

### Examples

One example for each type. `join` and `requirements` are used in [`start`](quests.md#start).

**Places and people**

```json
[
  { "type": "talk", "giver": "examplepack_mayor", "or_giver": "examplepack_cook" },
  { "type": "location", "pos": [ 100, 70, 200 ], "radius": 8, "time": "night", "title": "Be at the lighthouse by night" },
  { "type": "location", "pos": [ 0, 64, 0 ], "radius": 10, "days": [ "sunday" ], "hours": { "from": "8:00", "to": "12:00" }, "everyone": true },
  { "type": "region", "id": "old_mine" },
  { "type": "biome", "biome": "#minecraft:is_forest" },
  { "type": "biome", "biome": "minecraft:basalt_deltas", "dimension": "minecraft:the_nether" },
  { "type": "structure", "structure": "#minecraft:village" },
  { "type": "dimension", "dimension": "minecraft:the_end" },
  { "type": "use_block", "block": "minecraft:lectern", "pos": [ 12, 65, -8 ] },
  { "type": "use_block", "block": "#minecraft:campfires", "item": "minecraft:flint_and_steel", "title": "Light a campfire" },
  { "type": "entity_at", "entity": "minecraft:cow", "from": [ 10, 60, 10 ], "to": [ 20, 70, 20 ],
    "conditions": [ { "type": "tag", "tag": "lost_cow" } ], "title": "Bring the lost cow to the pen" }
]
```

**Items and blocks**

```json
[
  { "type": "item", "item": "#minecraft:logs", "count": 16 },
  { "type": "craft", "item": "minecraft:furnace" },
  { "type": "kill", "entity": "#minecraft:skeletons", "count": 5, "weapon": "minecraft:bow" },
  { "type": "break_block", "block": "#minecraft:coal_ores", "count": 10 },
  { "type": "place_block", "block": "minecraft:lantern", "count": 4, "pos": [ 0, 64, 0 ], "radius": 16 },
  { "type": "buy", "item": "minecraft:bread", "count": 3 },
  { "type": "sell", "shop": "examplepack:general_store", "item": "#c:ingots/iron", "count": 8 }
]
```

**Deliveries** (the quest needs `"deliver": {}`)

```json
[
  { "type": "deliver", "item": "minecraft:bread", "count": 10 },
  { "type": "deliver", "item": "minecraft:filled_map", "consume": false, "secret": true, "hud": "Show what you found" },
  { "type": "deliver", "item": "minecraft:cake", "made_by_self": true },
  { "type": "deliver", "item": "minecraft:paper", "giver": "examplepack_postman", "or_giver": "examplepack_cook",
    "hours": { "from": "5:00", "to": "7:00" }, "gives": { "item": "minecraft:emerald" }, "fires": "examplepack:letter_sent" }
]
```

**Events, counters and other quests**

```json
[
  { "type": "trigger", "id": "examplepack:rang_the_bell", "title": "Ring the bell", "icon": "minecraft:bell" },
  { "type": "counter", "id": "examplepack:freight/iron", "count": 500, "title": "Ship 500 iron" },
  { "type": "counter", "id": "examplepack:letters_posted", "count": 10, "scope": "player", "title": "Post ten letters" },
  { "type": "quests", "quests": [ "examplepack/welcome", "examplepack/bread_run@active" ] },
  { "type": "advancement", "advancement": "minecraft:story/mine_diamond" },
  { "type": "stat", "stat": "minecraft:jump", "count": 100 },
  { "type": "stat", "stat": { "type": "minecraft:mined", "value": "minecraft:stone" }, "count": 500, "since_start": false },
  { "type": "checkmark", "title": "I have read the notice" }
]
```

**Restorations and building sites** (both need a mod that counts them, see the [API](api.md#other-hooks-of-frontierquestsapi))

```json
[
  { "type": "restore", "group": "old_chapel" },
  { "type": "site", "site": "examplepack:bank", "stage": "walls" }
]
```

### Task modes

A `sequence` leads the player step by step. With `finale` the tasks go in any order, but the last one waits for the
others; with `any` one task is enough.

```json
{
  "id": "examplepack/lighthouse",
  "title": "The Lighthouse",
  "giver": "examplepack_mayor",
  "task_mode": "finale",
  "tasks": [
    { "type": "break_block", "block": "minecraft:cobweb", "count": 12, "title": "Clear the stairs" },
    { "type": "craft", "item": "minecraft:lantern" },
    { "type": "use_block", "block": "minecraft:lever", "pos": [ 100, 90, 200 ], "title": "Turn on the light" }
  ]
}
```

## Conditions

Conditions are extra tests on an entity found by an `entity_at` task. They are objects with a `type`.

| `type` | What it tests | JSON fields |
| --- | --- | --- |
| `tag` | The entity has this scoreboard tag (`/tag <entity> add <tag>`). | `tag` |

## Item matchers

An **item spec** (rewards, `icon`, `gives`) is one concrete item: an id, or an object with data components.

```jsonc
"minecraft:paper"
{ "id": "examplepack:receipt", "components": { "minecraft:custom_name": "\"Receipt\"" } }
```

An **item matcher** (tasks) says which stacks count. It is an item id, a `#tag`, or an object:

```jsonc
"minecraft:wheat_seeds"
"#c:ingots/iron"
{ "id": "examplepack:receipt", "components": { "minecraft:custom_name": "\"Receipt\"" }, "predicates": [ { "type": "mymod:grade", "min": "good" } ] }
```

A plain id or tag matches whatever components the stack has. With `components`, the stack must have each listed
component with an equal value, and none that the patch removes (a key starting with `!`).

**Predicates** are extra conditions on a stack, for example a minimum quality read from another mod's component. A
predicate is an object with a `type` and the type's own fields, and **all** predicates of a matcher must pass. They can
be written on a matcher or, for a `deliver` task, in its `predicates` list. Frontier Quests registers no predicate type
itself: other mods add them (see [Registering types](api.md#registering-task-reward-condition-and-predicate-types)).
