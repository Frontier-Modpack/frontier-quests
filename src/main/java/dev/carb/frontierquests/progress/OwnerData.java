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

public final class OwnerData {
    final Map<String, QuestState> quests = new HashMap<>();
    final Set<String> received = new TreeSet<>();
    final Set<ResourceLocation> unlocked = new TreeSet<>();
    int schema = ProgressMigrations.SCHEMA;
    final Map<String, Handed> handed = new HashMap<>();
    final Map<ResourceLocation, Long> made = new TreeMap<>();
    String chapter = "";
    boolean chapterClosed;
    final Set<String> doneBeforeStory = new TreeSet<>();
    final Map<String, Map<String, Integer>> earnedAhead = new TreeMap<>();
    boolean storyCatchUp;
    final Set<String> dropped = new TreeSet<>();

    record Handed(int run, long tasks) {}

    public Map<String, QuestState> quests() {
        return Collections.unmodifiableMap(quests);
    }

    public Set<String> received() {
        return Collections.unmodifiableSet(received);
    }

    public Set<ResourceLocation> unlocked() {
        return Collections.unmodifiableSet(unlocked);
    }

    public boolean wasDoneBeforeStory(String questId) {
        return doneBeforeStory.contains(questId);
    }

    boolean isEmpty() {
        return quests.isEmpty() && received.isEmpty() && unlocked.isEmpty() && handed.isEmpty() && made.isEmpty()
                && chapter.isEmpty() && doneBeforeStory.isEmpty() && earnedAhead.isEmpty();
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
        tag.putInt("schema", schema);
        return tag;
    }

    static OwnerData load(CompoundTag tag, HolderLookup.Provider registries) {
        OwnerData data = new OwnerData();
        data.schema = tag.getInt("schema");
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
            data.quests.forEach((id, state) -> {
                if (state.run() > 0)
                    data.handed.put(id, new Handed(state.run(), state.isActive() ? state.giftFlags() : 0));
            });
        }
        data.chapter = tag.getString("chapter");
        data.chapterClosed = tag.getBoolean("chapter_closed");
        for (Tag t : tag.getList("done_before_story", Tag.TAG_STRING))
            data.doneBeforeStory.add(t.getAsString());
        CompoundTag ahead = tag.getCompound("earned_ahead");
        for (String quest : ahead.getAllKeys()) {
            CompoundTag counts = ahead.getCompound(quest);
            Map<String, Integer> items = new TreeMap<>();
            counts.getAllKeys().forEach(item -> items.put(item, counts.getInt(item)));
            data.earnedAhead.put(quest, items);
        }
        CompoundTag ms = tag.getCompound("made");
        for (String key : ms.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && ms.getLong(key) > 0)
                data.made.put(id, ms.getLong(key));
        }
        return data;
    }
}
