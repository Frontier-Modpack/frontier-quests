# Text, translation and markup

[Back to the README](../README.md)

## Translation

The English text is written in the quest. Every text also has an automatic translation key
`quest.<line namespace>.<quest id with / turned into .>.<field>`; a lang file or resource pack that has the key wins,
otherwise the English text is shown. For line `examplepack:first_steps` and quest `examplepack/welcome`:

* `quest.examplepack.examplepack.welcome.title`, `.subtitle`, `.description`, `.hud`
* `quest.examplepack.examplepack.welcome.task.0` (custom title of task 0) and `.task.0.hud`
* `quest.examplepack.examplepack.welcome.variant.<variant id>.description`
* `quest.examplepack.examplepack.welcome.choice_label`, `.fact`, `.hint`

A [choice](quests.md#choices) uses the same keys with its own id. The other files have keys of their own:

| Text | Key |
| --- | --- |
| Chapter of the story | `story.<namespace>.chapter.<chapter id>` |
| Mission of the story | `story.<namespace>.mission.<mission id>` |
| Trade | `profession.<namespace>.<file name>` |
| Grade of a trade | `title.<namespace>.<grade id>` |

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
