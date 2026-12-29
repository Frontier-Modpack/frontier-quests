package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.config.QuestsConfig;
import dev.carb.frontierquests.view.QuestViews;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.ColonyMember;

/**
 * The roster of the world's players, called the colony: every real player who has logged into the world. A member is
 * <em>active</em> while online
 * or seen within the configured number of days; a {@code together} quest waits for all active members (see
 * {@link Together}). Written only on login, logout and removal; activity is computed when asked, nothing ticks.
 */
public final class Colony extends SavedData {
    public static final String NAME = "frontier_colony";


    /** What is stored for one member. */
    private static final class Entry {
        String name;
        long firstJoinGameTime;
        long firstJoinMillis;
        long lastSeenMillis;
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static Colony get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(Colony::new, Colony::load, null), NAME);
    }

    // --- events ---

    /** A real player logged in: they are a member (again), seen now. */
    public static void onLogin(ServerPlayer player) {
        if (player instanceof FakePlayer)
            return;
        Colony colony = get(player.server);
        Entry entry = colony.entries.get(player.getUUID());
        long now = System.currentTimeMillis();
        if (entry == null) {
            entry = new Entry();
            entry.firstJoinGameTime = player.server.overworld().getGameTime();
            entry.firstJoinMillis = now;
            colony.entries.put(player.getUUID(), entry);
        }
        entry.name = player.getGameProfile().getName();
        entry.lastSeenMillis = now;
        colony.setDirty();
        membersChanged(player.server);
    }

    /** A real player left: the last time they were seen. */
    public static void onLogout(ServerPlayer player) {
        if (player instanceof FakePlayer)
            return;
        Colony colony = get(player.server);
        Entry entry = colony.entries.get(player.getUUID());
        if (entry == null)
            return;
        entry.lastSeenMillis = System.currentTimeMillis();
        colony.setDirty();
    }

    /** Which quests the journals offer to join depends on who is active: they are looked at again. */
    private static void membersChanged(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(QuestViews::markDirty);
    }

    // --- asking ---

    /**
     * The members, by name: the roster plus the real players online who are not in it (a world saved before the roster
     * existed fills as players log in).
     */
    public static List<ColonyMember> members(MinecraftServer server) {
        Colony colony = get(server);
        long now = System.currentTimeMillis();
        long window = TimeUnit.DAYS.toMillis(QuestsConfig.inactiveDays());
        Map<UUID, ColonyMember> out = new HashMap<>();
        colony.entries.forEach((id, e) -> {
            boolean online = server.getPlayerList().getPlayer(id) != null;
            out.put(id, new ColonyMember(id, e.name, online, e.lastSeenMillis, online || now - e.lastSeenMillis <= window));
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (!(player instanceof FakePlayer) && !out.containsKey(player.getUUID()))
                out.put(player.getUUID(), new ColonyMember(player.getUUID(), player.getGameProfile().getName(), true, now, true));
        List<ColonyMember> list = new ArrayList<>(out.values());
        list.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return list;
    }

    /** The members a {@code together} quest waits for: the active ones. */
    public static List<ColonyMember> activeMembers(MinecraftServer server) {
        return members(server).stream().filter(ColonyMember::active).toList();
    }

    /** The member with this name (any case) or this UUID text, or null. */
    @Nullable
    public static ColonyMember find(MinecraftServer server, String nameOrId) {
        String wanted = nameOrId.toLowerCase(Locale.ROOT);
        for (ColonyMember member : members(server))
            if (member.name().toLowerCase(Locale.ROOT).equals(wanted) || member.id().toString().equals(wanted))
                return member;
        return null;
    }

    /**
     * Takes a member off the roster, so they no longer hold anybody back; they come back by logging in. Returns whether
     * they were on it. A player online cannot be removed (they would still count).
     */
    public static boolean remove(MinecraftServer server, UUID id) {
        if (server.getPlayerList().getPlayer(id) != null)
            return false;
        Colony colony = get(server);
        if (colony.entries.remove(id) == null)
            return false;
        colony.setDirty();
        membersChanged(server);
        return true;
    }

    // --- save and load ---

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        entries.forEach((id, e) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("name", e.name);
            t.putLong("firstJoinGameTime", e.firstJoinGameTime);
            t.putLong("firstJoinMillis", e.firstJoinMillis);
            t.putLong("lastSeenMillis", e.lastSeenMillis);
            list.add(t);
        });
        tag.put("members", list);
        return tag;
    }

    public static Colony load(CompoundTag tag, HolderLookup.Provider registries) {
        Colony out = new Colony();
        for (Tag t : tag.getList("members", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Entry e = new Entry();
            e.name = c.getString("name");
            e.firstJoinGameTime = c.getLong("firstJoinGameTime");
            e.firstJoinMillis = c.getLong("firstJoinMillis");
            e.lastSeenMillis = c.getLong("lastSeenMillis");
            out.entries.put(c.getUUID("id"), e);
        }
        return out;
    }
}
