# The journal: story, trades, collections and tabs

[Back to the README](../README.md)

The Quest Journal has two tabs of its own, **Quests** and **Collections**. The Quests tab is divided into parts, and a
part shows only when the pack has something for it. Other mods can add more tabs.

| Section | What fills it |
| --- | --- |
| Quests: ordinary and daily quests | Any quest; those with `repeat` are listed apart. |
| Quests: Information | A quest line whose file is named [`guide.json`](#information). |
| Quests: [Story](#story) | A `frontier_story/story.json` file. |
| Quests: [Events](#events) | Quests with `"event": true`, and a calendar supplied by a mod. Needs a story file. |
| Quests: [Finds](#finds) | Quests with a `start`. Needs a story file. |
| Quests: [Trades](#trades) | `frontier_titles/<trade>.json` files. |
| [Collections](#collections) | A quest line whose file is named `collections.json`. |
| Any other tab | A mod that calls [`JournalTabs.register`](#adding-a-tab). |

The Dustwater modpack has two more tabs, Library and Holdings: they are not part of this mod, Frontier Core adds
them through `JournalTabs`.

## Information

The quests of the line `data/<namespace>/frontier_quests/guide.json` explain the game: the journal keeps them first, in
the order of the file, even after they are done.

## Story

`data/<namespace>/frontier_story/story.json` divides the main road into chapters. There is one story: if several
namespaces have the file, the first in alphabetical order is used and the others are ignored.

```json
{
  "chapters": [
    {
      "id": "arrival",
      "title": "Arrival",
      "opens": [ "examplepack_cook" ],
      "missions": [
        { "id": "settling_in", "title": "Settling In", "goals": [ "examplepack/first_night" ] }
      ]
    },
    {
      "id": "the_river",
      "title": "The River",
      "opens": [ "examplepack_mayor" ],
      "missions": [
        { "id": "across", "title": "Across the Water", "goals": [ "examplepack/bridge" ], "includes": [ "examplepack/bread_run" ] }
      ]
    }
  ]
}
```

| Where | Field | Meaning |
| --- | --- | --- |
| file | `chapters` | The chapters in order, counted from 0. |
| file | `partial` | `true` while the story is still being written: the checks on the missing chapters are left out. Default `false`. |
| file | `more_to_come` | `true` when the story goes on in a later version of the pack: who closes the last chapter sees a card that says so. Default `false`. |
| chapter | `id`, `title` | Required; the id is unique in the story. |
| chapter | `opens` | Givers whose side quests are offered from this chapter on. A giver is opened by one chapter only. The built-in `journal` is open from the start if no chapter names it; the [giver files](quests.md#giver-files) of a data pack must be opened like any other giver. |
| chapter | `missions` | At least one. The player does them in any order. |
| chapter | `waits_for_all` | `true`: the `together` quests of its missions wait for every active player also in a world where [each player follows their own story](quests.md#the-two-modes-of-a-world), for events that happen once for everybody. Default `false`. |
| mission | `id`, `title` | Required; the id is unique in the story. |
| mission | `goals` | At least one quest. The mission is done when each goal is completed, or closed by a choice (`excludes`). |
| mission | `includes` | Quests that belong to the mission but are not needed to close it. |

* A mission also holds the quests its goals need (`requires`), unless an earlier chapter or mission has them. The
  branches of a `requires_any` stay side quests.
* When all missions of a chapter are done the next chapter opens: the player sees a card with its title and
  `ChapterOpenedEvent` is posted.
* A player who had closed the last chapter reaches the next one as soon as the file has it: the card, the new quests and
  the event come once, at the next login.
* A quest outside the missions can wait for a chapter with its own `chapter` field.
* `/fq story [player]` shows the chapter reached and what is still missing; `/fq story set <player> <chapter>` moves a
  player to a chapter (its number or id).

## Events

The Events part lists the quests with `"event": true`. A mod with a calendar can add the coming dates with
`TownEvents.provide`.

## Finds

Quests that begin by themselves (with a `start`) are listed as finds. `"find": false` leaves one out. Event quests,
collections, `hidden` and `fixed` quests and the `guide` line are never finds.

## Trades

`data/<namespace>/frontier_titles/<trade>.json` groups the quests of a trade and names its grades.

```json
{
  "profession": "Baker",
  "order": 10,
  "giver": "examplepack_cook",
  "quests": [ "baking/*", "examplepack/bread_run" ],
  "titles": [
    { "id": "apprentice_baker", "quest": "examplepack/bread_run", "name": "Apprentice Baker" },
    { "id": "master_baker", "quest": "baking/wedding_cake", "name": "Master Baker" }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `profession` | Required. The name of the trade. |
| `giver` | Required. Who opens the trade: it shows once the story has opened this giver. |
| `quests` | Whole quest ids, or a prefix such as `baking/*`. A whole id wins over the prefixes of other trades. A file without `quests` is not a trade of the journal. |
| `order` | Its place in the journal (default 0). |
| `titles` | The grades in order, each with an `id`, a `name` and the `quest` that earns it. |
| `freight` | Long quests of the trade that stay open for most of the game, shown apart. Whole ids, not repeated in `quests`. |
| `givers`, `not_givers`, `not_lines` | Narrow down the prefixes: only quests of these givers, none of these givers, none of these lines. |

## Collections

The quests of the line `data/<namespace>/frontier_quests/collections.json` fill the Collections tab. There are two kinds:

* a **piece** is one thing to collect;
* a **page** has a `quests` task that lists its pieces, and shows them as a shelf.

Nobody offers them, so both need a `start`. They are never on the HUD and do not count among the quests under way. A
missing piece shows its `hint`, a found one its `fact`.

**With only a datapack**, leave out `giver`, as in the example below: each piece closes when its task is done, and the
page closes and gives its rewards when every piece is found. With `"giver": "journal"` the player closes them with the
button of the page instead.

**With a mod that has NPCs**, a `giver` keeps the collection: pieces and pages then close only at that giver. A piece is
handed in like any other quest, while a full page is shown to the giver (the mod calls `FrontierQuestsApi#showAlbum`).

```json
{
  "title": "Collections",
  "quests": [
    {
      "id": "collections/music",
      "title": "The Music Box",
      "icon": "minecraft:jukebox",
      "start": [ { "type": "item", "item": "minecraft:music_disc_cat" }, { "type": "item", "item": "minecraft:music_disc_13" } ],
      "tasks": [ { "type": "quests", "quests": [ "collections/disc_cat", "collections/disc_13" ] } ],
      "rewards": [ { "type": "item", "item": "minecraft:diamond", "count": 3 } ]
    },
    {
      "id": "collections/disc_cat",
      "title": "Cat",
      "icon": "minecraft:music_disc_cat",
      "start": [ { "type": "item", "item": "minecraft:music_disc_cat" } ],
      "tasks": [ { "type": "item", "item": "minecraft:music_disc_cat" } ],
      "hint": "Look in the chests of old dungeons.",
      "fact": "Creepers drop it when a skeleton shoots them."
    },
    {
      "id": "collections/disc_13",
      "title": "13",
      "icon": "minecraft:music_disc_13",
      "start": [ { "type": "item", "item": "minecraft:music_disc_13" } ],
      "tasks": [ { "type": "item", "item": "minecraft:music_disc_13" } ],
      "hint": "Somebody lost it underground."
    }
  ]
}
```

## Adding a tab

Client only, once during client setup. `LibraryScreen` is a screen of your own; `unreadCount` is the number shown on the
tab (0 for none). `JournalTabs.buttons` gives the row of tabs to add to your screen, so that the player can go back.

```java
JournalTabs.register(
        ResourceLocation.fromNamespaceAndPath("examplepack", "library"),
        () -> Component.translatable("gui.examplepack.library"),
        () -> new ItemStack(Items.BOOKSHELF),
        LibraryScreen::new,
        () -> 0);
```
