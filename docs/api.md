# API for mod developers

[Back to the README](../README.md)

Everything in `dev.carb.frontierquests.api` and its sub-packages is the public API; every other package is internal and
may change. Compile against the mod jar (`compileOnly`) and declare the dependency in your `neoforge.mods.toml`:

```toml
[[dependencies.mymod]]
modId = "frontier_quests"
type = "required"
versionRange = "[0.1.0,)"
ordering = "NONE"
side = "BOTH"
```

All calls run on the **server thread** unless a class says otherwise.

| Class | What it is for |
| --- | --- |
| `api.FrontierQuestsApi` | The main entry point: triggers, counters, accept/deliver/abandon, status, offers, registration of givers and hooks. `FrontierQuestsApi.get()` |
| `api.QuestLookup` | Reading the loaded quest definitions (safe from any thread): `quest(id)`, `quests()`, `lines()`, `dependents(id)`. |
| `api.QuestProgressApi` | Static helpers for the state of players, online or offline: status, task progress, scans over all players, `setProgress`, `give`, `reset`. |
| `api.QuestJournal` | Quest pages as the player sees them, for a mod that shows quests in its own window; titles in the player's language. |
| `api.DefaultNamespace` | The namespace assumed for ids written without one in quest content (sites, zones, triggers). `minecraft` unless set. |
| `api.QuestRegistries` | The registries of task, reward, condition and item predicate types. |
| `api.quest` | The data model: `Quest`, `QuestLine`, `Task`, `Requirement`, `Repeat`... and the result enums (`AcceptResult`, ...). |
| `api.task`, `api.reward` | The built-in task and reward records (`KillTask`, `ItemReward`...), one per type; their JSON fields are in [tasks](tasks.md) and [rewards](rewards.md). |
| `api.match` | `ItemMatcher`, `ItemSpec`, `RegistryMatcher`, `Area`, `ItemPredicate`, `ItemPredicateType`. |
| `api.view` | Immutable snapshots sent to the client journal: `QuestView`, `QuestInfo`, `QuestDyn`. |
| `api.text` | `Markup`: parses the markup tags; the tags are listed in [text](text.md#markup). |
| `api.story` | The story as written: `Story`, `Chapter`, `Mission`. |
| `api.event` | The events the engine posts on `NeoForge.EVENT_BUS`. |
| `api.client`, `api.client.ui` | Client only: `QuestJournalClient`, `JournalTabs` (add journal pages), `QuestPageLinks`, widgets. |
| `api.testing` | `QuestTesting`: hooks for game tests only (isolated quest books, progress snapshots). |

## Registering task, reward, condition and predicate types

Register in your mod constructor or in `FMLCommonSetupEvent`. The registries are frozen when mod loading completes,
and a late registration throws. In JSON a type of Frontier Quests is written short (`"item"`); yours is written with
its namespace (`"examplepack:sneak"`). Only the server parses the JSON, so nothing needs to be synced, except item
predicates, which must be registered on **both sides** because carried counts use the same filter on the client.

A **task type**: the record holds the definition; the engine does not know when to move your task's progress, so you
do that yourself (here with `QuestProgressApi.setProgress`, offline-safe).

```java
public record SneakTask(int seconds) implements TaskDef {
    public static final TaskType<SneakTask> TYPE = new TaskType<>(
            ResourceLocation.fromNamespaceAndPath("examplepack", "sneak"),
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.intRange(1, 3600).fieldOf("seconds").forGetter(SneakTask::seconds)
            ).apply(i, SneakTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {          // how much progress completes the task
        return seconds;
    }

    @Override
    public void validate(ValidationContext ctx) {   // shown by /fq validate
        if (seconds > 600)
            ctx.warn("a very long sneak: " + seconds + " seconds");
    }
}

// in the mod constructor
QuestRegistries.TASKS.register(SneakTask.TYPE);

// later, whenever the player has sneaked one more second
void addSecond(ServerPlayer player) {
    MinecraftServer server = player.server;
    for (Quest quest : QuestLookup.quests())
        for (int task = 0; task < quest.tasks().size(); task++)
            if (quest.tasks().get(task).def() instanceof SneakTask
                    && QuestProgressApi.taskOpen(server, player.getUUID(), quest, task))
                QuestProgressApi.setProgress(server, player.getUUID(), quest, task,
                        QuestProgressApi.progress(server, player.getUUID(), quest, task) + 1);
}
```

(For anything that fits a named event or a counter, you do not need a type: fire `FrontierQuestsApi.get().trigger(player, "examplepack:visited_cave")`
or `setCounter` / `addPlayerCounter`, and quests use the `trigger` and `counter` tasks.)

A **condition type** (used by `entity_at`) works the same way, with `ConditionDef#test(Entity)`:

```java
public record InWaterCondition() implements ConditionDef {
    public static final ConditionType<InWaterCondition> TYPE = new ConditionType<>(
            ResourceLocation.fromNamespaceAndPath("examplepack", "in_water"), MapCodec.unit(new InWaterCondition()));

    @Override public ConditionType<?> type() { return TYPE; }
    @Override public boolean test(Entity entity) { return entity.isInWater(); }
}

QuestRegistries.CONDITIONS.register(InWaterCondition.TYPE);
```

An **item predicate type**: a record, with value equality and no state.

```java
public record MinGrade(int min) implements ItemPredicate {
    public static final ItemPredicateType<MinGrade> TYPE = new ItemPredicateType<>(
            ResourceLocation.fromNamespaceAndPath("examplepack", "min_grade"),
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.INT.fieldOf("min").forGetter(MinGrade::min)
            ).apply(i, MinGrade::new)));

    @Override public ItemPredicateType<?> type() { return TYPE; }
    @Override public boolean test(ItemStack stack) {      // never called with an empty stack
        return stack.getOrDefault(MyComponents.GRADE.get(), 0) >= min;
    }
}

QuestRegistries.ITEM_PREDICATES.register(MinGrade.TYPE);   // on both sides
```

In a quest: `{ "type": "deliver", "item": "examplepack:apple", "count": 4, "predicates": [ { "type": "examplepack:min_grade", "min": 2 } ] }`.

A **reward type** is registered the same way (`QuestRegistries.REWARDS.register(new RewardType<>(id, codec))` with a
`RewardDef` record). Override `grant` to give it; the engine calls it on the server thread, once per grant, in the order
of the quest's rewards (also at login for quests completed while the player was away):

```java
public record BadgeReward(String badge) implements RewardDef {
    public static final RewardType<BadgeReward> TYPE = new RewardType<>(id("badge"),
            RecordCodecBuilder.mapCodec(i -> i.group(Codec.STRING.fieldOf("badge").forGetter(BadgeReward::badge))
                    .apply(i, BadgeReward::new)));

    @Override public RewardType<?> type() { return TYPE; }

    @Override public void grant(ServerPlayer player, Quest quest) {
        Badges.give(player, badge);   // your own code
    }
}
```

Alternatives: listen to `QuestCompletedEvent`, or use the built-in `trigger` reward with
`FrontierQuestsApi#onRewardTrigger`.

## Quest givers

A pack without NPCs needs none of this: the giver `journal` and the [giver files](quests.md#giver-files) of a datapack are
served by the journal itself (`GiverInfo#inJournal()`). The journal never accepts or hands in a quest of any other giver.

The engine has no NPCs of its own. A mod that has them registers one `GiverInfo` per NPC and reports when the player talks to it;
the offers and deliveries then go through the API:

```java
FrontierQuestsApi api = FrontierQuestsApi.get();

api.registerGiver(new GiverInfo() {
    @Override public String id() { return "examplepack_cook"; }
    @Override public Component displayName() { return Component.literal("The Cook"); }
});

// when the player opens the cook's dialogue
api.talked(player, "examplepack_cook");                      // completes every talk task for the cook at once
List<Quest> offers = api.offered(player, "examplepack_cook");   // for the Quests button / a "!" sign
List<Quest> active = api.active(player, "examplepack_cook");    // for the Deliver button / a "?" sign
api.accept(player, offers.get(0).id());                       // returns an AcceptResult
api.deliver(player, "examplepack_cook");                      // hands the items in, returns a DeliverResult
```

Instead of `talked`, a dialogue can have one "Ask" button per quest: `api.askable(player, giverId)` returns the ids of the
quests that wait for a talk with this giver, and `api.asked(player, giverId, questId)` completes that one only.

For a talk window of your own, `QuestJournal.forGiver(player, giverId)` returns the pages (`QuestView`) in the order the
journal shows them.

## Other hooks of `FrontierQuestsApi`

| Call | Use |
| --- | --- |
| `trigger(player, id)` | Completes `trigger` tasks with this id and gives quests whose `start` names it. |
| `setCounter`, `counter`, `addPlayerCounter`, `playerCounter` | Global and per-player counters for `counter` tasks. |
| `status`, `isCompleted`, `complete`, `abandon` | Read or change one player's quest state. |
| `takeBack` | After an update gave a quest a new requirement: take it back from a player who has it under way with nothing done; it is offered again in its turn. |
| `setRegionProvider(BiPredicate<ServerPlayer, String>)` | Supplies the regions that `region` tasks ask for. |
| `setRestoreSource`, `setSiteSource` | Supply the groups and sites that `restore` and `site` tasks count (then call `restoreChanged` / `siteChanged`). |
| `setDefaultNamespace(ns)` | Namespace for ids written without one in quest content. Call in mod setup. |
| `traded(player, shop, stack, count, selling)` | Reports a purchase or sale for `buy` / `sell` tasks. |
| `onRewardTrigger(id, handler)` | Reacts to `trigger` rewards with this id. |
| `onItemReward(teller)` | Tell item rewards yourself (money, say) and skip the engine's chat line. |
| `deadline(questId, lastDayFn)` | Show a deadline under an active quest's status. |
| `acceptAt`, `offeredAt`, `activeAt`, `limitTakenAt` | Quests taken by using a block (`accept_at`). |
| `standIn(absent, present)` | A giver gone for good: another takes over the active quests. |
| `standIn(absent, present, handedOver)` | The same, and the second giver also offers the quests that pass the test. |
| `giverAwayWhen(giver, test)` | When a giver is away, so that the `or_giver` of a `talk` task answers. |
| `expectGivers(ids)` | Givers that will be registered later, so the validator already knows them. |
| `give(player, id)` | Hands over a `fixed` quest, again at every need. |
| `giveLostGift(player, giver)` | Gives again an item from a `talk` task that a later `deliver` still needs, if the player lost it. |
| `madeByHand(player, stack)` | Reports items made by hand, for `made_by_self`. |
| `isUnlocked(player, item)` | Whether an `unlock` reward opened the item. |
| `everybodyOnBoard(server, trigger)`, `onBoard(player, trigger)` | Whether a `together` quest still waits for somebody. |
| `waitingFor(server, questId)`, `waitingFor(server, trigger)` | The active players still waited for; empty when nobody is. |
| `playMode(server)`, `playModeChosen(server)`, `setPlayMode(server, mode)` | The [mode of the world](quests.md#the-two-modes-of-a-world), and whether somebody chose it. |
| `canGoAhead(player, questId)`, `goAhead(player, questId)` | Going ahead without those missing, in a chapter with `waits_for_all`. |
| `pooledRemaining`, `pooledDeliver` | What shared deliveries still need, and adding items to them (a delivery crate, say). |
| `worldChanged(server)` | A world change is in place: quests with `requires_change` are looked at again. See `TownChangeState.provide`. |
| `albumToShow`, `showAlbum`, `isAlbumPage` | The full [collection](journal.md#collections) pages a giver can close. |

**Offers.** How many quests a giver offers at once. Set these once at startup.

| Call | Use |
| --- | --- |
| `offered`, `waiting` | The offers in front, and those that wait behind them. |
| `setOfferSlots(rule)` | Decide which quests share a "place" with a giver (default: main road, and the rest). |
| `setOneOfferPerLine(on)` | A giver offers one new quest per line at a time. |
| `setOneOfferPerGiver(on)` | One side offer per giver (only with a story). |
| `setSideLimit(max)`, `setSidePerGiver(max)` | The most side quests under way for a player, in all or per giver (only with a story; 0 for no limit). |

**Story.**

| Call | Use |
| --- | --- |
| `chapter(server, player)` | The chapter a player has reached, from 0. |
| `chapterOfTheTown(server)` | The highest chapter any player has reached. |
| `chapterCount()`, `chapterIndex(chapterId)`, `chapterOf(questId)` | The loaded story (`-1` when not found). |
| `isMission(player, quest)` | Whether the quest is a mission of the story for this player now. |

**Your own task types.** `openTasks(player, type)`, `advance(player, type, filter, amount)` and
`finishTask(player, type, questId, task)` read and move the open tasks of a type from an index, without a scan of all
quests.

## Other extension points

| Class | Use |
| --- | --- |
| `api.TownChangeState` | `provide(test)`: whether a world change (`requires_change`, `after_town_change`) is in place. |
| `api.TownEvents` | `provide(events)`: the coming events of a calendar, for the journal. |
| `api.QuestItemSources` | Items a quest may count and take from other storage, such as a backpack. |
| `api.RewardHold` | Holds an item reward back until the player has room for it, or sends it elsewhere. |
| `api.JournalActions` | Buttons of your own on a quest's journal page, run on the server. |
| `api.ChapterCardHold` | `holdWhile(busy)`, `release(player)`: keeps the chapter card back on the server, saved with the player, until something of yours is over. |
| `api.HudLayout` | `rightTop(bottom)`: how far down your minimap reaches, so the pinned list starts below it. |
| `api.client.JournalTabs` | [Journal tabs](journal.md#adding-a-tab). |
| `api.client.JournalWheel` | A screen of yours when the player holds the journal key. |
| `api.client.QuestItems` | `wanted(stack)`: whether an active quest still asks for more of an item than the player carries. |
| `api.client.HudNotes` | Short notes above the pinned quests. |
| `api.client.ChapterCards` | `waitWhile(busy)`: delays the chapter card, for example during a cutscene. |

## Events

The engine posts these on `NeoForge.EVENT_BUS` (package `api.event`):

| Event | When |
| --- | --- |
| `QuestOfferedEvent` | A quest has just become offered to a player (`getOwner()`, `getQuest()`). |
| `QuestAcceptedEvent` | A quest became active: accepted or given. |
| `QuestTaskCompletedEvent` | An active task reached its target (`getTask()` is the zero-based index; the player may be null if offline). |
| `QuestCompletedEvent` | A quest was completed; `getCompleter()` gets the rewards. |
| `QuestProgressClearedEvent` | An abandon or admin reset cleared a player's state for a quest. |
| `QuestItemRewardEvent` | Just before each item stack of a reward goes to the player. |
| `QuestAvailabilityEvent` | A cancellable query: cancel it to keep an unaccepted quest locked for a player (extra availability rules). |
| `ChapterOpenedEvent` | A player reached a new chapter of the story (`getNumber()`, `getChapter()`; the player may be null if offline). `isResumed()`: the chapter before was closed in an earlier version of the story, when it was the last one. |
| `WaitingChangedEvent` | The shared quests may wait for other players than before: the mode of the world changed, or a player went ahead without those missing. Ask `everybodyOnBoard` again here. |
| `PooledDeliveryChangedEvent` | A shared delivery changed (package `api`, not `api.event`). |
| `DepositHarvestedEvent` | Fired **by you** (through the NeoForge bus) when a player harvests from a persistent deposit; quests listen to it. |

```java
NeoForge.EVENT_BUS.addListener(QuestCompletedEvent.class, event -> {
    if (event.getQuest().id().equals("examplepack/welcome"))
        giveStarterKit(event.getCompleter());       // your own method
});

// keep winter quests closed until it is winter in your mod
NeoForge.EVENT_BUS.addListener(QuestAvailabilityEvent.class, event -> {
    if (event.getQuest().id().startsWith("examplepack/winter_") && !MySeasons.isWinter(event.getServer()))
        event.setCanceled(true);
});
```

## Reading quests and progress

```java
Quest quest = QuestLookup.quest("examplepack/welcome");             // null if missing, any thread
QuestStatus status = QuestProgressApi.status(player, "examplepack/welcome");   // LOCKED, OFFERED, ACTIVE, COMPLETED
long done = QuestProgressApi.progress(server, player.getUUID(), quest, 0);     // offline-safe
QuestProgressApi.forEachActive(server, (owner, questId) -> { /* every active quest of every player */ });
```

The classes in `api.testing` (`QuestTesting`, `ProgressSnapshot`) are for game tests only: they bypass the engine's
rules and swap global state, so never call them from game logic.
