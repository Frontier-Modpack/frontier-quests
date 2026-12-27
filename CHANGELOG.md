# Changelog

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
