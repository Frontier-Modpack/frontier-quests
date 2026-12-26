package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.task.CounterTask;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * All stored quest progress, {@code frontier_quests.dat} in the overworld data storage:
 * <pre>
 * owners:   { "&lt;owner uuid&gt;": { quests: { "&lt;quest id&gt;": state }, received: [quest id], unlocked: ["ns:item"] } }
 * counters: { "ns:path": long }                                   global counters (freight)
 * player_counters: { "&lt;player uuid&gt;": { "ns:path": long } }   counters of one player (mail receipts)
 * players:  { "&lt;player uuid&gt;": { joined: bool, pins: [quest id] } }
 * pools:    { "&lt;quest id&gt;": pooled delivery totals }                shared deliveries ({@link PoolState})
 * </pre>
 * An owner is the player whose quests they are. Quest state is changed through {@link QuestStates}; counters,
 * join flags and pins have their own methods here. Marked dirty only when something changes. Being {@link SavedData} of the overworld, it belongs to one world and goes with it.
 */
public final class QuestProgress extends SavedData {
    public static final String NAME = "frontier_quests";
    public static final int MAX_PINS = 5;

    private final Map<UUID, OwnerData> owners = new HashMap<>();
    private final Map<ResourceLocation, Long> counters = new HashMap<>();
    private final Map<UUID, Map<ResourceLocation, Long>> playerCounters = new HashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    /** The shared totals of the {@code pooled} deliveries, by quest id ({@code PooledDelivery}). */
    private final Map<String, PoolState> pools = new HashMap<>();

    /** A player's own flags. */
    static final class PlayerData {
        boolean joined;
        final List<String> pins = new ArrayList<>();
    }

    public static QuestProgress get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(QuestProgress::new, QuestProgress::load, null), NAME);
    }

    /** The shared totals of the pooled deliveries, by quest id; changed in place by {@code PooledDelivery}. */
    public Map<String, PoolState> pools() {
        return pools;
    }

    // --- quest states (written by QuestStates) ---

    @Nullable
    public OwnerData owner(UUID id) {
        return owners.get(id);
    }

    OwnerData ownerOrCreate(UUID id) {
        return owners.computeIfAbsent(id, k -> new OwnerData());
    }

    @Nullable
    public QuestState state(UUID owner, String questId) {
        OwnerData data = owners.get(owner);
        return data == null ? null : data.quests.get(questId);
    }

    /** Every stored player, online or not. */
    public Set<UUID> ownerIds() {
        return Collections.unmodifiableSet(owners.keySet());
    }

    /** Whether any stored player, online or not, has taken or completed the quest. */
    public boolean anyOwnerHas(String questId) {
        for (OwnerData data : owners.values())
            if (data.quests.containsKey(questId))
                return true;
        return false;
    }

    /** Calls the visitor for every stored ACTIVE state (to build the runtime indices after loading). */
    public void forEachActive(ActiveVisitor visitor) {
        owners.forEach((owner, data) -> data.quests.forEach((quest, state) -> {
            if (state.isActive())
                visitor.visit(owner, quest, state);
        }));
    }

    @FunctionalInterface
    public interface ActiveVisitor {
        void visit(UUID owner, String questId, QuestState state);
    }

    /** Visits completed histories, including players who are offline and repeats now active. */
    public void forEachCompleted(CompletedVisitor visitor) {
        owners.forEach((owner, data) -> data.quests.forEach((quest, state) -> {
            if (state.isCompleted() || state.completions() > 0)
                visitor.visit(owner, quest, state.completedAt());
        }));
    }

    @FunctionalInterface
    public interface CompletedVisitor {
        void visit(UUID owner, String questId, long completedAt);
    }

    /** All quests completed by any stored player, online or not. */
    public Set<String> completedQuestIds() {
        Set<String> completed = new HashSet<>();
        owners.values().forEach(data -> data.quests.forEach((quest, state) -> {
            if (state.isCompleted() || state.completions() > 0)
                completed.add(quest);
        }));
        return Set.copyOf(completed);
    }

    // --- global counters ---

    public long counter(ResourceLocation id) {
        return counters.getOrDefault(id, 0L);
    }

    /** Sets a global counter; returns whether the value changed. */
    public boolean setCounter(ResourceLocation id, long value) {
        Long old = value == 0 ? counters.remove(id) : counters.put(id, value);
        boolean changed = (old == null ? 0 : old) != value;
        if (changed)
            setDirty();
        return changed;
    }

    public Map<ResourceLocation, Long> counters() {
        return Collections.unmodifiableMap(counters);
    }

    // --- player counters ---

    /** Includes offline players. */
    public boolean anyPlayerCounter(ResourceLocation id) {
        return playerCounters.values().stream().anyMatch(map -> map.getOrDefault(id, 0L) > 0);
    }

    public long playerCounter(UUID player, ResourceLocation id) {
        Map<ResourceLocation, Long> map = playerCounters.get(player);
        return map == null ? 0 : map.getOrDefault(id, 0L);
    }

    /** Sets the counter of a player; returns whether the value changed. */
    public boolean setPlayerCounter(UUID player, ResourceLocation id, long value) {
        long old;
        if (value == 0) {
            Map<ResourceLocation, Long> map = playerCounters.get(player);
            Long removed = map == null ? null : map.remove(id);
            if (map != null && map.isEmpty())
                playerCounters.remove(player);
            old = removed == null ? 0 : removed;
        } else {
            Long put = playerCounters.computeIfAbsent(player, k -> new HashMap<>()).put(id, value);
            old = put == null ? 0 : put;
        }
        boolean changed = old != value;
        if (changed)
            setDirty();
        return changed;
    }

    /** A counter as a {@code counter} task or a description variant reads it: the global one, or this player's. */
    public long counter(CounterTask.Scope scope, UUID player, ResourceLocation id) {
        return scope == CounterTask.Scope.PLAYER ? playerCounter(player, id) : counter(id);
    }

    /** The counters of one player (a read-only view; empty if they have none). */
    public Map<ResourceLocation, Long> playerCounters(UUID player) {
        Map<ResourceLocation, Long> map = playerCounters.get(player);
        return map == null ? Map.of() : Collections.unmodifiableMap(map);
    }

    // --- per player ---

    public boolean hasJoined(UUID player) {
        PlayerData data = players.get(player);
        return data != null && data.joined;
    }

    /** Records the first join; true if it was the first. */
    public boolean markJoined(UUID player) {
        PlayerData data = players.computeIfAbsent(player, k -> new PlayerData());
        if (data.joined)
            return false;
        data.joined = true;
        setDirty();
        return true;
    }

    /** The quest ids pinned to the HUD, in the order they were pinned. */
    public List<String> pins(UUID player) {
        PlayerData data = players.get(player);
        return data == null ? List.of() : List.copyOf(data.pins);
    }

    /** Pins a quest; false if it is already pinned or {@link #MAX_PINS} are. */
    public boolean pin(UUID player, String questId) {
        PlayerData data = players.computeIfAbsent(player, k -> new PlayerData());
        if (data.pins.size() >= MAX_PINS || data.pins.contains(questId))
            return false;
        data.pins.add(questId);
        setDirty();
        return true;
    }

    /** Pins a quest at the top, past {@link #MAX_PINS} (a fixed quest); false if it is already pinned. */
    public boolean pinFirst(UUID player, String questId) {
        PlayerData data = players.computeIfAbsent(player, k -> new PlayerData());
        if (data.pins.contains(questId))
            return false;
        data.pins.add(0, questId);
        setDirty();
        return true;
    }

    public boolean unpin(UUID player, String questId) {
        PlayerData data = players.get(player);
        if (data == null || !data.pins.remove(questId))
            return false;
        setDirty();
        return true;
    }

    // --- save and load ---

    public static QuestProgress load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestProgress out = new QuestProgress();
        CompoundTag pools = tag.getCompound("pools");
        for (String id : pools.getAllKeys())
            out.pools.put(id, PoolState.load(pools.getCompound(id), registries));
        CompoundTag os = tag.getCompound("owners");
        for (String key : os.getAllKeys()) {
            OwnerData owner = OwnerData.load(os.getCompound(key), registries);
            out.owners.put(UUID.fromString(key), owner);
            if (owner.schema < OwnerData.SCHEMA)
                dev.carb.frontierquests.FrontierQuests.LOGGER.warn("Quest progress of {} was saved by an older version (shape {}, now {}): it is read as it is", key, owner.schema, OwnerData.SCHEMA);
        }
        CompoundTag cs = tag.getCompound("counters");
        for (String key : cs.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null)
                out.counters.put(id, cs.getLong(key));
        }
        // older worlds keep these under "team_counters" (the key is the player's id)
        CompoundTag ts = tag.getCompound(tag.contains("player_counters") ? "player_counters" : "team_counters");
        for (String key : ts.getAllKeys()) {
            CompoundTag counters = ts.getCompound(key);
            UUID player = UUID.fromString(key);
            for (String name : counters.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(name);
                if (id != null && counters.getLong(name) != 0)
                    out.playerCounters.computeIfAbsent(player, k -> new HashMap<>()).put(id, counters.getLong(name));
            }
        }
        CompoundTag ps = tag.getCompound("players");
        for (String key : ps.getAllKeys()) {
            CompoundTag p = ps.getCompound(key);
            PlayerData data = new PlayerData();
            data.joined = p.getBoolean("joined");
            for (Tag t : p.getList("pins", Tag.TAG_STRING)) {
                String pin = t.getAsString();
                if (data.pins.size() < MAX_PINS && !data.pins.contains(pin))
                    data.pins.add(pin);
            }
            out.players.put(UUID.fromString(key), data);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag pools = new CompoundTag();
        this.pools.forEach((id, pool) -> pools.put(id, pool.save(registries)));
        tag.put("pools", pools);
        CompoundTag os = new CompoundTag();
        owners.forEach((id, data) -> {
            if (!data.isEmpty())
                os.put(id.toString(), data.save(registries));
        });
        tag.put("owners", os);
        CompoundTag cs = new CompoundTag();
        new TreeMap<>(counters).forEach((id, value) -> cs.putLong(id.toString(), value));
        tag.put("counters", cs);
        CompoundTag ts = new CompoundTag();
        playerCounters.forEach((player, map) -> {
            CompoundTag counters = new CompoundTag();
            new TreeMap<>(map).forEach((id, value) -> counters.putLong(id.toString(), value));
            ts.put(player.toString(), counters);
        });
        tag.put("player_counters", ts);
        CompoundTag ps = new CompoundTag();
        players.forEach((id, data) -> {
            CompoundTag p = new CompoundTag();
            p.putBoolean("joined", data.joined);
            ListTag pins = new ListTag();
            data.pins.forEach(pin -> pins.add(StringTag.valueOf(pin)));
            p.put("pins", pins);
            ps.put(id.toString(), p);
        });
        tag.put("players", ps);
        return tag;
    }
}
