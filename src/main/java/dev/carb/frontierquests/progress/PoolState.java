package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.RewardDef;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;

/**
 * World delivery totals, frozen targets and unpaid shares. Missing in old saves means no pools yet.
 * <p>
 * A repeatable quest pools each run on its own: the {@code edition} counts the runs, and a player who
 * takes the quest again after the run of the pool was closed ({@link #distributed}) opens the next one
 * ({@link #nextEdition}). Each {@link QuestState} remembers the edition it works on.
 */
public final class PoolState {
    public final Map<Integer, Long> targets = new TreeMap<>();
    public final Map<Integer, Long> totals = new TreeMap<>();
    public final Map<Integer, Map<UUID, Long>> taskContributions = new TreeMap<>();
    public final Map<UUID, Long> contributions = new TreeMap<>();
    public final Map<UUID, String> names = new HashMap<>();
    public final Map<UUID, List<RewardDef>> pending = new TreeMap<>();
    public boolean distributed;
    /** Which run of a repeatable quest this pool collects for; 0 for a quest that does not repeat, and in old saves. */
    public int edition;

    /**
     * Starts the pool of the next run: no targets (each task gets its own again, scaled by the colonists of now), no
     * totals and no contributors. Unpaid shares of the earlier runs stay until their owners collect them.
     */
    public void nextEdition() {
        edition++;
        targets.clear();
        totals.clear();
        taskContributions.clear();
        contributions.clear();
        names.clear();
        distributed = false;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        CompoundTag tasks = new CompoundTag();
        targets.forEach((i, target) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("target", target);
            t.putLong("total", totals.getOrDefault(i, 0L));
            CompoundTag credits = new CompoundTag();
            taskContributions.getOrDefault(i, Map.of()).forEach((id, amount) -> credits.putLong(id.toString(), amount));
            t.put("credits", credits);
            tasks.put(i.toString(), t);
        });
        tag.put("tasks", tasks);
        CompoundTag people = new CompoundTag();
        contributions.forEach((id, amount) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("amount", amount);
            t.putString("name", names.getOrDefault(id, id.toString()));
            people.put(id.toString(), t);
        });
        tag.put("people", people);
        tag.putBoolean("distributed", distributed);
        if (edition > 0) tag.putInt("edition", edition);
        CompoundTag payments = new CompoundTag();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        pending.forEach((id, rewards) -> payments.put(id.toString(), RewardDef.CODEC.listOf().encodeStart(ops, rewards).getOrThrow()));
        tag.put("pending", payments);
        return tag;
    }

    public static PoolState load(CompoundTag tag, HolderLookup.Provider registries) {
        PoolState out = new PoolState();
        CompoundTag tasks = tag.getCompound("tasks");
        for (String key : tasks.getAllKeys()) {
            int i = Integer.parseInt(key);
            long target = Math.max(1, tasks.getCompound(key).getLong("target"));
            CompoundTag credits = tasks.getCompound(key).getCompound("credits");
            Map<UUID, Long> amounts = new TreeMap<>();
            for (String id : credits.getAllKeys()) amounts.put(UUID.fromString(id), Math.max(0, credits.getLong(id)));
            out.taskContributions.put(i, amounts);
            out.targets.put(i, target);
            out.totals.put(i, Math.max(0, Math.min(target, tasks.getCompound(key).getLong("total"))));
        }
        CompoundTag people = tag.getCompound("people");
        for (String key : people.getAllKeys()) {
            UUID id = UUID.fromString(key);
            out.contributions.put(id, Math.max(0, people.getCompound(key).getLong("amount")));
            out.names.put(id, people.getCompound(key).getString("name"));
        }
        out.distributed = tag.getBoolean("distributed");
        out.edition = tag.getInt("edition");
        CompoundTag payments = tag.getCompound("pending");
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        for (String key : payments.getAllKeys())
            out.pending.put(UUID.fromString(key), new ArrayList<>(RewardDef.CODEC.listOf().parse(ops, payments.get(key)).getOrThrow()));
        return out;
    }
}
