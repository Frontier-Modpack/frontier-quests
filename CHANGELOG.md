# Changelog

## 0.1.10

- New `more_to_come` field for the story file: who closes its last chapter reads on the chapter card that the story goes on in the next update
- A player who had closed the last chapter and finds a longer story gets the card and the new quests of the next chapter, once, at the next login
- The chapter card of a player who was offline when the chapter opened is shown at the next login
- API: `ChapterCardHold` keeps the chapter card back until something of another mod is over, such as a scene; the card is saved with the player
- API: `ChapterOpenedEvent#isResumed` and `Story#moreToCome`
- Client and server must both run this version

Minecraft 1.21.1, NeoForge.

## 0.1.9

- Quests with several deliveries to the same person show a line that is ticked once you have everything with you
- Deliveries are ticked only when they have been handed over; one you already carry says it is ready, and the list on screen shows an arrow for it instead of a tick
- Short lines of a delivery can say what else is asked of the item, such as its size (`ItemPredicate#describe`)

Minecraft 1.21.1, NeoForge.

## 0.1.8

- Shorter labels in the journal, in English and in Italian

Minecraft 1.21.1, NeoForge.

## 0.1.7

- Clearer pin icons in the journal

Minecraft 1.21.1, NeoForge.

## 0.1.6

- A world can be played in a second mode, where each player follows their own story: shared quests wait for nobody and open with the player's own progress, while a choice still holds for everybody
- New `waits_for_all` field for the chapters of the story: their shared quests wait for everybody in both modes, and in the second one a button in the journal goes ahead without those missing
- In a quest done in sequence, an `entity_at` task stays done once the quest has gone on to the next task, even if the entity leaves
- API: `playMode`, `setPlayMode`, `playModeChosen`, `waitingFor`, `canGoAhead`, `goAhead` and `WaitingChangedEvent`
- Client and server must both run this version

## 0.1.5

- A shared quest a companion has under way can be joined from the journal, wherever you are, with the new "Join" button
- A toast tells when a companion takes a shared quest you can join
- The journal page says so before you join a quest of a chapter you have not reached yet
- API: `QuestDyn` tells who has a quest to join and whether the player is behind in the story
- Quests of the line named `guide` come one at a time: while one is unread no other starts, and the next one starts as soon as it is read, in the order of the file
- A guide quest whose start event comes while it cannot start yet is saved for the player and started later
- Client and server must both run this version

## 0.1.4

- The pinned quests stay in sight beside chests, the inventory and other screens with slots; the lists of EMI move out of their way (`hudInContainers`)
- API: `QuestItems.wanted` tells whether an active quest still asks for an item

## 0.1.3

- A toast tells when a task is done and the quest goes on, for every task that asks the player to do something (items to have or hand over excluded)
- A story quest that gets a new requirement in an update no longer blocks its mission for players who already had it under way; `takeBack` in the API returns it to them in its turn
- The modpack this mod is made for is now called Dustwater

Minecraft 1.21.1, NeoForge.

## 0.1.2

- Shorter journal, tracker and album texts, in English and Italian
- The Italian texts always say "missione" for a quest

Minecraft 1.21.1, NeoForge.

## 0.1.1

- New `used_up` field for item tasks: the task stays done when later tasks use the items up
- Items named by an unlock reward show their tooltip in the journal and in the completion notice

Minecraft 1.21.1, NeoForge.

## 0.1.0

First public beta.

- Quests from datapacks, with chapters, a journal and pinned quests
- Quests accepted and delivered in the journal, with no NPC or other mod needed
- Tasks for advancements, biomes, structures, dimensions and statistics
- Commands to check, reload and give quests
- Java API for characters, tasks, rewards and conditions

Minecraft 1.21.1, NeoForge.
