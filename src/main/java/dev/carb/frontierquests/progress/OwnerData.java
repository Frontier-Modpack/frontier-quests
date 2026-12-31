package dev.carb.frontierquests.progress;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * Everything stored for one player: the quests (keys are quest ids; ids no longer in the book stay here,
 * ignored), the found quests already received, the items unlocked in the shops, and what each quest already handed
 * over in its current run ({@link Handed}).
 */
public final class OwnerData {
    final Map<String, QuestState> quests = new HashMap<>();
    final Set<String> received = new TreeSet<>();
    final Set<ResourceLocation> unlocked = new TreeSet<>();
    /** The shape of the saved data, written with it: to be raised when a change needs old data converted while loading. */
    static final int SCHEMA = 8;
    /** The shape this data was saved with ({@link #SCHEMA}); 0 in data saved before it was written. */
    int schema = SCHEMA;
    final Map<String, Handed> handed = new HashMap<>();
    /**
     * Dishes the player made with their own hands and has not handed over yet: by item id, how many
     * were taken by hand from a cooking station. {@code made_by_self} deliveries accept only up to this and use it up
     * when the giver keeps the dish. Machines and other players never add to it ({@link OwnerRecords#addMade}).
     */
    final Map<ResourceLocation, Long> made = new TreeMap<>();
    /**
     * The chapter of the story the player has reached ({@link StoryProgress}), saved by its id so chapters can be put in
     * between later: "" before the first chapter is closed (the prologue). With {@link #chapterClosed} the chapter is done
     * too: the player is past the last chapter the story file had then, and reaches the next one when it is written.
     */
    String chapter = "";
    boolean chapterClosed;
    /** The chapter card of the chapter reached has not been shown yet: something holds it back, or the player was offline. */
    boolean chapterCardHeld;
    /**
     * The quests this player had completed when the story in chapters began for his data, kept for good: a character may tell once, in passing, what a hand-in line now says to those who had
     * already handed it over. Empty for players who began after it.
     */
    final Set<String> doneBeforeStory = new TreeSet<>();
    /**
     * Rewards a player had from another quest before they moved to this one: by
     * quest id, the item ids and counts not to be paid again ({@link QuestState#paidRewards}). The grade such a quest gives
     * counts as earned already ({@link QuestStates#earnedAhead}).
     */
    final Map<String, Map<String, Integer>> earnedAhead = new TreeMap<>();

    /**
     * What a quest already handed to this player in one run (1 = the first, a repeat counts on): its {@code on_accept}
     * items, and bit n = the {@code gives} item of task n. Kept through an abandon, so taking the quest again in the same
     * run hands nothing over twice; only an admin reset or a forced give forgets it.
     */
    record Handed(int run, long tasks) {}

    /** The guide quests whose start has come while they could not start yet; kept until they do. */
    final Set<String> dueGuides = new TreeSet<>();

    public Set<String> dueGuides() {
        return Collections.unmodifiableSet(dueGuides);
    }

    public Map<String, QuestState> quests() {
        return Collections.unmodifiableMap(quests);
    }

    public Set<String> received() {
        return Collections.unmodifiableSet(received);
    }

    public Set<ResourceLocation> unlocked() {
        return Collections.unmodifiableSet(unlocked);
    }

    /** Whether the player had completed the quest when the story in chapters began for his data ({@link #doneBeforeStory}). */
    public boolean wasDoneBeforeStory(String questId) {
        return doneBeforeStory.contains(questId);
    }

    boolean isEmpty() {
        return quests.isEmpty() && received.isEmpty() && unlocked.isEmpty() && handed.isEmpty() && made.isEmpty()
                && chapter.isEmpty() && doneBeforeStory.isEmpty() && earnedAhead.isEmpty()
                && dueGuides.isEmpty() && !chapterCardHeld;
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        CompoundTag qs = new CompoundTag();
        for (Map.Entry<String, QuestState> e : new TreeMap<>(quests).entrySet())
            qs.put(e.getKey(), e.getValue().save(registries));
        tag.put("quests", qs);
        ListTag rec = new ListTag();
        received.forEach(id -> rec.add(StringTag.valueOf(id)));
        tag.put("received", rec);
        ListTag unl = new ListTag();
        unlocked.forEach(id -> unl.add(StringTag.valueOf(id.toString())));
        tag.put("unlocked", unl);
        CompoundTag hs = new CompoundTag();
        for (Map.Entry<String, Handed> e : new TreeMap<>(handed).entrySet()) {
            CompoundTag h = new CompoundTag();
            h.putInt("run", e.getValue().run());
            if (e.getValue().tasks() != 0)
                h.putLong("tasks", e.getValue().tasks());
            hs.put(e.getKey(), h);
        }
        tag.put("handed", hs);
        if (!made.isEmpty()) {
            CompoundTag ms = new CompoundTag();
            made.forEach((id, n) -> ms.putLong(id.toString(), n));
            tag.put("made", ms);
        }
        if (!chapter.isEmpty()) {
            tag.putString("chapter", chapter);
            if (chapterClosed)
                tag.putBoolean("chapter_closed", true);
        }
        if (chapterCardHeld)
            tag.putBoolean("chapter_card_held", true);
        if (!doneBeforeStory.isEmpty()) {
            ListTag done = new ListTag();
            doneBeforeStory.forEach(id -> done.add(StringTag.valueOf(id)));
            tag.put("done_before_story", done);
        }
        if (!earnedAhead.isEmpty()) {
            CompoundTag ahead = new CompoundTag();
            earnedAhead.forEach((quest, items) -> {
                CompoundTag counts = new CompoundTag();
                items.forEach(counts::putInt);
                ahead.put(quest, counts);
            });
            tag.put("earned_ahead", ahead);
        }
        if (!dueGuides.isEmpty()) {
            ListTag due = new ListTag();
            dueGuides.forEach(id -> due.add(StringTag.valueOf(id)));
            tag.put("due_guides", due);
        }
        tag.putInt("schema", schema);
        return tag;
    }

    static OwnerData load(CompoundTag tag, HolderLookup.Provider registries) {
        OwnerData data = new OwnerData();
        data.schema = tag.getInt("schema");     // 0 in data saved by older versions
        CompoundTag qs = tag.getCompound("quests");
        for (String id : qs.getAllKeys())
            data.quests.put(id, QuestState.load(qs.getCompound(id), registries));
        for (Tag t : tag.getList("received", Tag.TAG_STRING))
            data.received.add(t.getAsString());
        for (Tag t : tag.getList("unlocked", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
            if (id != null)
                data.unlocked.add(id);
        }
        if (tag.contains("handed", Tag.TAG_COMPOUND)) {
            CompoundTag hs = tag.getCompound("handed");
            for (String id : hs.getAllKeys())
                data.handed.put(id, new Handed(hs.getCompound(id).getInt("run"), hs.getCompound(id).getLong("tasks")));
        } else {
            // saved by older versions: whatever the player holds or has done was handed over already in that run
            data.quests.forEach((id, state) -> {
                if (state.run() > 0)
                    data.handed.put(id, new Handed(state.run(), state.isActive() ? state.giftFlags() : 0));
            });
        }
        data.chapter = tag.getString("chapter");       // "" in data saved by older versions
        data.chapterClosed = tag.getBoolean("chapter_closed");
        data.chapterCardHeld = tag.getBoolean("chapter_card_held");
        for (Tag t : tag.getList("done_before_story", Tag.TAG_STRING))      // absent in data saved by older versions
            data.doneBeforeStory.add(t.getAsString());
        CompoundTag ahead = tag.getCompound("earned_ahead");       // absent in data saved by older versions
        for (String quest : ahead.getAllKeys()) {
            CompoundTag counts = ahead.getCompound(quest);
            Map<String, Integer> items = new TreeMap<>();
            counts.getAllKeys().forEach(item -> items.put(item, counts.getInt(item)));
            data.earnedAhead.put(quest, items);
        }
        for (Tag t : tag.getList("due_guides", Tag.TAG_STRING))      // absent in data saved by older versions
            data.dueGuides.add(t.getAsString());
        CompoundTag ms = tag.getCompound("made");      // empty in data saved by older versions
        for (String key : ms.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && ms.getLong(key) > 0)
                data.made.put(id, ms.getLong(key));
        }
        return data;
    }
}
