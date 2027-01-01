# Objectives of your own

[Back to the README](../README.md)

Before you make a new objective, look at the [list of tasks](tasks.md): `stat`, `advancement`, `use_block`, `kill` and the
others cover a lot. When none of them fits, choose a way from this table:

| You have | You want | Use |
| --- | --- | --- |
| A data pack | Something the player does, or has already done | [An advancement](#an-advancement) |
| A data pack | Something the player does after taking the quest | [A trigger fired by a function](#a-trigger-fired-by-a-function) |
| A data pack | The same thing several times | [A count kept by a function](#a-count-kept-by-a-function) |
| A mod | A named event, or a number your mod already keeps | [A trigger or a counter from code](#from-a-mod) |
| A mod | A task with fields of its own and its progress in the journal | [A task type](api.md#registering-task-reward-condition-and-predicate-types) |

The first three are in the [example pack](../examples), ready to try. They use the advancements of Minecraft as sensors: an
advancement without a `display` is never shown to the player, and the game has a criterion for most things a player can do
(the [list is on the Minecraft Wiki](https://minecraft.wiki/w/Advancement_definition)).

## An advancement

Write an advancement that describes what you want, and name it in an `advancement` task. Here: stand under the open sky at
height 130 or more.

`data/examplepack/advancement/objectives/high_ground.json`

```json
{
  "criteria": {
    "high_enough": {
      "trigger": "minecraft:location",
      "conditions": {
        "player": [
          {
            "condition": "minecraft:entity_properties",
            "entity": "this",
            "predicate": { "location": { "position": { "y": { "min": 130 } }, "can_see_sky": true } }
          }
        ]
      }
    }
  }
}
```

The task:

```json
{ "type": "advancement", "advancement": "examplepack:objectives/high_ground", "title": "Climb a high mountain", "icon": "minecraft:spyglass" }
```

An advancement is earned once, also before the quest is taken: a player who has already been up there finds the task done.

## A trigger fired by a function

Use this when only what happens **after** the quest is taken must count. The advancement runs a function, the function takes
the advancement back, so that it can be earned again, and fires a [`trigger`](tasks.md) task with `/fq trigger`.

`data/examplepack/advancement/objectives/tamed_animal.json`

```json
{
  "criteria": { "tamed": { "trigger": "minecraft:tame_animal" } },
  "rewards": { "function": "examplepack:objectives/tamed_animal" }
}
```

`data/examplepack/function/objectives/tamed_animal.mcfunction`

```mcfunction
advancement revoke @s only examplepack:objectives/tamed_animal
fq trigger @s examplepack:tamed_animal
```

The task:

```json
{ "type": "trigger", "id": "examplepack:tamed_animal", "title": "Tame an animal", "icon": "minecraft:bone" }
```

* A trigger that no open task waits for does nothing, so the function can fire it every time.
* The same id can be used by many quests, and in `start` to begin one.
* `/fq trigger` can also be run by a command block, or by any mod or script that runs commands. It needs permission level 2,
  which functions have unless `function-permission-level` was lowered in `server.properties`.

## A count kept by a function

A `trigger` task is done at the first event. To ask for three, keep the count in a scoreboard and fire the trigger at the third.

1. Create the scoreboard in a function of the tag `minecraft:load`:

   ```mcfunction
   scoreboard objectives add examplepack.bullseyes dummy
   ```

2. Set it to 0 when the quest is taken, in its `on_accept`:

   ```json
   "on_accept": [ { "type": "command", "command": "scoreboard players set @s examplepack.bullseyes 0" } ]
   ```

3. Count in the function of the advancement:

   ```mcfunction
   advancement revoke @s only examplepack:objectives/bullseye
   scoreboard players add @s examplepack.bullseyes 1
   execute if score @s examplepack.bullseyes matches 3.. run fq trigger @s examplepack:three_bullseyes
   ```

The journal does not show this count: say the number in the `title`. To show "2 / 3" you need a `counter` task or a task type,
both written by a mod.

## From a mod

Most of the time you do not need a new type:

```java
FrontierQuestsApi api = FrontierQuestsApi.get();
api.trigger(player, "examplepack:visited_cave");   // for a "trigger" task
```

`addPlayerCounter` and `setCounter` write the number of a `counter` task, and the journal shows its progress. To have fields of
your own in the JSON, register a [task type](api.md#registering-task-reward-condition-and-predicate-types).

## Write a title

Give every objective of your own a `title`, and a short `hud` for the list on screen: the mod cannot guess what a trigger or a
new type means. Without one the journal shows a plain line made from its id.
