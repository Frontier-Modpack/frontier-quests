package dev.carb.frontierquests.find;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Reservations survive chunk unloading and server restarts. Time is overworld game time, never wall time. */
public final class DropClaims extends SavedData {
    public static final int LIFETIME = 6000;
    private record Key(UUID owner, String quest) {}
    private record Claim(UUID entity, long expires) {}
    private final Map<Key, Claim> claims = new HashMap<>();

    public static DropClaims get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(DropClaims::new, DropClaims::load, null), "frontier_quest_drops");
    }

    public boolean reserve(UUID owner, String quest, UUID entity, long now) {
        Key key = new Key(owner, quest);
        Claim old = claims.get(key);
        if (old != null && old.expires > now)
            return false;
        claims.entrySet().removeIf(e -> e.getValue().expires <= now);
        claims.put(key, new Claim(entity, now + LIFETIME));
        setDirty();
        return true;
    }

    public void release(UUID owner, String quest, UUID entity) {
        Key key = new Key(owner, quest);
        Claim claim = claims.get(key);
        if (claim != null && claim.entity.equals(entity)) {
            claims.remove(key);
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        claims.forEach((key, claim) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("owner", key.owner);
            entry.putString("quest", key.quest);
            entry.putUUID("entity", claim.entity);
            entry.putLong("expires", claim.expires);
            list.add(entry);
        });
        tag.put("claims", list);
        return tag;
    }

    public static DropClaims load(CompoundTag tag, HolderLookup.Provider registries) {
        DropClaims result = new DropClaims();
        for (Tag raw : tag.getList("claims", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            if (entry.hasUUID("owner") && entry.hasUUID("entity"))
                result.claims.put(new Key(entry.getUUID("owner"), entry.getString("quest")),
                        new Claim(entry.getUUID("entity"), entry.getLong("expires")));
        }
        return result;
    }
}
