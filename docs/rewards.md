# Rewards

[Back to the README](../README.md)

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

`command` runs at the player's position. With `"as": "server"` it runs with operator permission and `@s` is the player;
with `"as": "player"` it runs with the player's own permission.

One example for each type:

```json
[
  { "type": "item", "item": "minecraft:emerald", "count": 5 },
  { "type": "item", "item": { "id": "minecraft:diamond_sword", "components": { "minecraft:custom_name": "\"Old Faithful\"" } } },
  { "type": "xp", "amount": 3, "levels": true },
  { "type": "loot_table", "table": "minecraft:chests/simple_dungeon" },
  { "type": "command", "command": "time set day" },
  { "type": "unlock", "items": [ "minecraft:saddle", "#minecraft:boats" ] },
  { "type": "trigger", "id": "examplepack:bridge_built" },
  { "type": "quest", "id": "examplepack/first_night" }
]
```

Where rewards can be written in a quest:

| Field | When |
| --- | --- |
| `on_accept` | When the quest becomes active, for example the tool it asks to use. |
| `rewards` | When the quest is completed. |
| `pool_rewards` | When a [shared delivery](quests.md#shared-quests-together) is completed: currency is split by what each player brought, the rest goes to who brought the most. |
