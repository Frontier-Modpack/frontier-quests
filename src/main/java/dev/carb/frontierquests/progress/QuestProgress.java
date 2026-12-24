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

public final class QuestProgress extends SavedData {
    public static final String NAME = "frontier_quests";
    public static final int MAX_PINS = 5;

    private final Map<UUID, OwnerData> owners = new HashMap<>();
    private final Map<ResourceLocation, Long> counters = new HashMap<>();
    private final Map<UUID, Map<ResourceLocation, Long>> playerCounters = new HashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Map<String, PoolState> pools = new HashMap<>();

    static final class PlayerData {
        boolean joined;
        final List<String> pins = new ArrayList<>();
    }

    public static QuestProgress get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(QuestProgress::new, QuestProgress::load, null), NAME);
    }

    public Map<String, PoolState> pools() {
        return pools;
    }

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

    public Set<UUID> ownerIds() {
        return Collections.unmodifiableSet(owners.keySet());
    }

    public boolean anyOwnerHas(String questId) {
        for (OwnerData data : owners.values())
            if (data.quests.containsKey(questId))
                return true;
        return false;
    }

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

    public Set<String> completedQuestIds() {
        Set<String> completed = new HashSet<>();
        owners.values().forEach(data -> data.quests.forEach((quest, state) -> {
            if (state.isCompleted() || state.completions() > 0)
                completed.add(quest);
        }));
        return Set.copyOf(completed);
    }

    public long counter(ResourceLocation id) {
        return counters.getOrDefault(id, 0L);
    }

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

    public boolean anyPlayerCounter(ResourceLocation id) {
        return playerCounters.values().stream().anyMatch(map -> map.getOrDefault(id, 0L) > 0);
    }

    public long playerCounter(UUID player, ResourceLocation id) {
        Map<ResourceLocation, Long> map = playerCounters.get(player);
        return map == null ? 0 : map.getOrDefault(id, 0L);
    }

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

    public long counter(CounterTask.Scope scope, UUID player, ResourceLocation id) {
        return scope == CounterTask.Scope.PLAYER ? playerCounter(player, id) : counter(id);
    }

    public Map<ResourceLocation, Long> playerCounters(UUID player) {
        Map<ResourceLocation, Long> map = playerCounters.get(player);
        return map == null ? Map.of() : Collections.unmodifiableMap(map);
    }

    public boolean hasJoined(UUID player) {
        PlayerData data = players.get(player);
        return data != null && data.joined;
    }

    public boolean markJoined(UUID player) {
        PlayerData data = players.computeIfAbsent(player, k -> new PlayerData());
        if (data.joined)
            return false;
        data.joined = true;
        setDirty();
        return true;
    }

    public List<String> pins(UUID player) {
        PlayerData data = players.get(player);
        return data == null ? List.of() : List.copyOf(data.pins);
    }

    public boolean pin(UUID player, String questId) {
        PlayerData data = players.computeIfAbsent(player, k -> new PlayerData());
        if (data.pins.size() >= MAX_PINS || data.pins.contains(questId))
            return false;
        data.pins.add(questId);
        setDirty();
        return true;
    }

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

    public static QuestProgress load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestProgress out = new QuestProgress();
        CompoundTag pools = tag.getCompound("pools");
        for (String id : pools.getAllKeys())
            out.pools.put(id, PoolState.load(pools.getCompound(id), registries));
        CompoundTag os = tag.getCompound("owners");
        for (String key : os.getAllKeys()) {
            OwnerData owner = OwnerData.load(os.getCompound(key), registries);
            out.owners.put(UUID.fromString(key), owner);
            if (ProgressMigrations.migrateOwner(owner, registries))
                out.setDirty();
        }
        CompoundTag cs = tag.getCompound("counters");
        for (String key : cs.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null)
                out.counters.put(id, cs.getLong(key));
        }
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
            OwnerData owner = out.owners.get(UUID.fromString(key));
            for (Tag t : p.getList("pins", Tag.TAG_STRING)) {
                String oldPin = t.getAsString();
                String pin = ProgressMigrations.pin(oldPin);
                if (!pin.equals(oldPin)) out.setDirty();
                if (owner != null && owner.dropped.contains(pin))
                    continue;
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
