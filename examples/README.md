# Example pack

[`examplepack`](examplepack) is a small set of quests that needs only Minecraft and Frontier Quests. Copy it and change it: it
is under the same MIT license as the mod.

## Try it

1. Download `examplepack-<version>.zip` from the [releases](https://github.com/Frontier-Modpack/frontier-quests/releases)
   (from the one after 0.1.10 on) and put it into `datapacks`, in the folder of a world, without opening it. The folder
   `examplepack` of this page works too.
2. Open the world, or run `/reload` if it is already open. A new player gets the first quest at once; `J` opens the journal.
   Who has already played in that world runs `/fq give @s "first_days/welcome"` instead.
3. For the Italian texts, copy the same zip or folder into `resourcepacks` too and turn it on in the options. A data pack cannot
   carry translations, but one pack can be both (`supported_formats` in `pack.mcmeta` says so).

`/fq validate` checks the quests after every change, and `/fq complete <player> <quest>` skips one while you try the next.

With KubeJS, copy what is inside `data` and `assets` into `kubejs/data` and `kubejs/assets`: it works in every world of the
modpack.

## What is in it

| File | What it shows |
| --- | --- |
| `frontier_quests/first_days.json` | A quest that starts when the player joins, tasks in order, a delivery, a choice between two quests |
| `frontier_quests/notice_board.json` | Three [objectives of your own](../docs/objectives.md), one for each way of making them |
| `frontier_quests/daily.json` | A quest that comes back every day |
| `frontier_givers/notice_board.json` | A giver with a name and an icon, without NPCs |
| `advancement/objectives`, `function/objectives` | What tells the quests that something has happened |
| `function/load.mcfunction` | Creates the scoreboard used to count |
| `assets/examplepack/lang/it_it.json` | The Italian texts |

All but the last are in `data/examplepack`.
