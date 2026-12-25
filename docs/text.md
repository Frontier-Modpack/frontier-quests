# Text, translation and markup

[Back to the README](../README.md)

## Translation

Every text follows the language **each player** chose in Minecraft (Options > Language): on the same server one player
can read the quests in Italian and another in French. You write no code, only one small file for each language.

### Which text the player sees

You write the text in the quest file, usually in English. The game also gives every text a **key**, and looks for that
key in this order:

1. the lang file of the player's language, for example `it_it.json`;
2. the English lang file, `en_us.json`;
3. the text written in the quest file.

So a language you have not translated still works. You do not need an `en_us.json`: if you make one, it wins over the
quest file, also for players of the languages you have not translated.

### Step by step

1. **The quest** is in the data pack, in `data/examplepack/frontier_quests/first_steps.json`:

   ```json
   {
     "title": "First Steps",
     "giver": "journal",
     "quests": [
       {
         "id": "examplepack/welcome",
         "title": "Welcome",
         "description": "Bring <hl>{count} loaves</hl> to the camp.",
         "tasks": [ { "type": "deliver", "item": "minecraft:bread", "count": 3, "title": "Bring {count} loaves of bread" } ]
       }
     ]
   }
   ```

2. **Find the keys.** A key is `quest.`, the namespace (the folder after `data/`), the quest id with every `/` turned
   into a `.`, and the name of the field. Here the title is `quest.examplepack.examplepack.welcome.title`:
   `examplepack` is there twice because it is both the folder and the first part of the id.

3. **Write the Italian** in a resource pack, in `assets/examplepack/lang/it_it.json`:

   ```json
   {
     "quest.examplepack.examplepack.welcome.title": "Benvenuto",
     "quest.examplepack.examplepack.welcome.description": "Porta <hl>{count} pagnotte</hl> al campo.",
     "quest.examplepack.examplepack.welcome.task.0": "Porta {count} pagnotte"
   }
   ```

4. **Add another language** with another file beside it, such as `assets/examplepack/lang/fr_fr.json` for French:

   ```json
   {
     "quest.examplepack.examplepack.welcome.title": "Bienvenue",
     "quest.examplepack.examplepack.welcome.description": "Apporte <hl>{count} pains</hl> au camp.",
     "quest.examplepack.examplepack.welcome.task.0": "Apporte {count} pains"
   }
   ```

   The file name is Minecraft's code for the language, in small letters: `de_de`, `es_es`, `pt_br`, `ja_jp`...

5. **Load the files again**: `/reload` for the quests (data pack), `F3 + T` for the translations (resource pack). Then
   change the language in the options and open the journal.

Keep the [markup](#markup) tags (`<hl>`, `<item:...>`) and `{count}` in the translation: they work in every language. You
can move them in the sentence and translate the words between two tags, but not the tag itself. Save the files as UTF-8.

### Where the lang files go

**A data pack cannot carry translations.** The game reads `data/` on the server and `assets/` on each player's computer,
so the lang files must reach the players in one of these ways:

| Where | When to use it |
| --- | --- |
| A resource pack in the `resourcepacks` folder, turned on in the options | A modpack, or your own game. |
| `resources.zip` in the world's folder | A single player world you share: the game loads it with the world. |
| The server's resource pack (`resource-pack` in `server.properties`) | A server: players are asked to download it when they join. |
| `kubejs/assets/examplepack/lang/it_it.json` | A modpack with KubeJS: no resource pack to turn on. |
| The `assets` folder of a mod | If you have a mod of your own. |

A resource pack is a folder or a zip with the `assets` folder and a `pack.mcmeta` file (34 is the number for Minecraft
1.21.1):

```json
{ "pack": { "pack_format": 34, "description": "Texts of my quests" } }
```

### All the keys

For a quest, `<quest>` is `quest.<namespace>.<quest id with / turned into .>`, as in step 2.

| Text | Key |
| --- | --- |
| Title, subtitle, description, HUD line of a quest | `<quest>.title`, `<quest>.subtitle`, `<quest>.description`, `<quest>.hud` |
| `title` of a task | `<quest>.task.0` for the first task, `<quest>.task.1` for the second... |
| `hud` of a task | `<quest>.task.0.hud` |
| Description of a [variant](quests.md#variants) | `<quest>.variant.<variant id>.description` |
| Answer of a choice (`choice_label` of the quest) | `<quest>.choice_label` |
| `fact` and `hint` of a [collection](journal.md#collections) piece | `<quest>.fact`, `<quest>.hint` |
| Title, subtitle, description of a [choice](quests.md#choices) | The same as a quest, with the id of the choice: `quest.<namespace>.<choice id>.title`... |
| Name of a [giver file](quests.md#giver-files) | `giver.<namespace>.<file name>` |
| Chapter of the [story](journal.md#story) | `story.<namespace>.chapter.<chapter id>` |
| Mission of the story | `story.<namespace>.mission.<mission id>` |
| [Trade](journal.md#trades) | `profession.<namespace>.<file name>` |
| Grade of a trade | `title.<namespace>.<grade id>` |

* A task without a `title` needs no translation: the mod writes it by itself, with the names of items, blocks and mobs in
  the player's language. The names of biomes are Minecraft's own. Structures and dimensions have no name in Minecraft: add
  `structure.<namespace>.<id>` and `dimension.<namespace>.<id>` (such as `structure.minecraft.mansion`), or give the task
  a `title`.
* The `title` of a quest line is only for you: the journal does not show it, so there is nothing to translate.
* The name of a giver registered by a mod is up to that mod.

### Changing the texts of the mod

The words of the journal itself, such as buttons, headings and messages, have keys that start with `frontier_quests.`. You
can change them in the same way, in a resource pack, in `assets/frontier_quests/lang/en_us.json`. Write only the keys you
want to change. This one renames the "Main road" section:

```json
{ "frontier_quests.gui.part.road": "The Adventure" }
```

Write the same key in `it_it.json` for Italian, and so on: a language the mod already has keeps its own word otherwise. The
whole list of keys is the mod's own `assets/frontier_quests/lang/en_us.json` (open the jar as a zip). Keep every `%s`: the
game puts a name or a number there. To turn two of them around write `%2$s` and `%1$s`. The mod comes in English and
Italian; a file such as `fr_fr.json` with these keys translates it into French.

## Markup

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
