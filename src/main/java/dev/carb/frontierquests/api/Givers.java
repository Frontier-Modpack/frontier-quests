package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.JournalGiver;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * The quest givers, by id: those registered at startup by the mods that have NPCs, and those of the journal, which need
 * no mod (the built-in {@code journal} and the ones datapacks add). Read on the server thread.
 */
public final class Givers {
    private static final Map<String, GiverInfo> GIVERS = Collections.synchronizedMap(new TreeMap<>());
    /** The givers no mod registered: {@link JournalGiver#DEFAULT} and those of the datapacks, replaced whole by a reload. */
    private static volatile Map<String, GiverInfo> fromData = Map.of(JournalGiver.DEFAULT.id(), JournalGiver.DEFAULT);
    /**
     * Givers who are gone for good, and who stands in for them now (absent -> stand-in). The stand-in closes every
     * quest the players already have ACTIVE with the absent giver, and offers in its place only the quests handed over
     * to it: what else the absent giver would still offer is the mod's business (an availability event), so a
     * stand-in never hands out quests that are not meant for it.
     */
    private static final Map<String, StandIn> STAND_INS = new ConcurrentHashMap<>();

    /** Who stands in for an absent giver, and which of its quests they also offer. */
    private record StandIn(String present, Predicate<Quest> handedOver) {}

    /**
     * Givers a mod knows will come later (a newcomer whose slot is installed only when it arrives, like the finale's
     * people): the story may open them before they are registered, so the validator does not call them unknown.
     */
    private static volatile Set<String> expected = Set.of();

    /**
     * Givers who come and go (a carter on his mail days), and whether each is away now. Registered at startup by the mod
     * that owns them; a giver without a rule is never away.
     */
    private static final Map<String, Predicate<MinecraftServer>> AWAY = new ConcurrentHashMap<>();

    /** Whether a player has met a giver ({@link #metWhen}); until a mod says how to tell, everybody is met. */
    private static volatile BiPredicate<ServerPlayer, String> met = (player, giver) -> true;

    private Givers() {}

    /** Registers how to tell whether a player has met a giver; set at startup by the mod that has the NPCs. */
    public static void metWhen(BiPredicate<ServerPlayer, String> rule) {
        met = rule;
    }

    /** Whether the player has met this giver: the journal shows no face he has not seen. */
    public static boolean met(ServerPlayer player, String giver) {
        return inJournal(giver) || met.test(player, giver);
    }

    /** Registers when this giver is away: then a talk task's {@code or_giver} answers for it. */
    public static void awayWhen(String giver, Predicate<MinecraftServer> away) {
        AWAY.put(giver, away);
    }

    /** Whether this giver is away now (see {@link #awayWhen}). */
    public static boolean away(MinecraftServer server, String giver) {
        Predicate<MinecraftServer> away = AWAY.get(giver);
        return away != null && away.test(server);
    }

    /** Registers a giver; a second one with the same id replaces the first. */
    public static void register(GiverInfo giver) {
        GIVERS.put(giver.id(), giver);
    }

    /** Replaces the givers expected later (see {@link #expected}). */
    public static void expect(Collection<String> ids) {
        expected = Set.copyOf(ids);
    }

    /** From now on {@code present} closes the active quests of {@code absent} (and offers none of them); null: {@code absent} closes its own again. */
    public static void standIn(String absent, @Nullable String present) {
        standIn(absent, present, quest -> false);
    }

    /**
     * From now on {@code present} closes the active quests of {@code absent} and also offers those of its quests that
     * pass {@code handedOver}; null: {@code absent} gives and closes its own again.
     */
    public static void standIn(String absent, @Nullable String present, Predicate<Quest> handedOver) {
        if (present == null || present.equals(absent)) STAND_INS.remove(absent);
        else STAND_INS.put(absent, new StandIn(present, handedOver));
    }

    /** Forgets every stand-in; called when the server stops (the owning mod sets them again when it starts). */
    @org.jetbrains.annotations.ApiStatus.Internal
    public static void clearStandIns() {
        STAND_INS.clear();
    }

    /** The givers whose active quests {@code present} closes (usually none: an empty list, no allocation). */
    public static List<String> absentFor(String present) {
        if (STAND_INS.isEmpty()) return List.of();
        return STAND_INS.entrySet().stream().filter(e -> e.getValue().present().equals(present)).map(Map.Entry::getKey).toList();
    }

    /** Whether a talk with {@code present} counts as a talk with {@code giver}: the same, or its stand-in. */
    public static boolean answersFor(String present, String giver) {
        if (present.equals(giver)) return true;
        StandIn standIn = STAND_INS.get(giver);
        return standIn != null && standIn.present().equals(present);
    }

    /** Whether the stand-in of this quest's absent giver offers it now (false while its giver is still there). */
    public static boolean handedOver(Quest quest) {
        if (STAND_INS.isEmpty()) return false;
        StandIn standIn = quest.giver().map(STAND_INS::get).orElse(null);
        return standIn != null && standIn.handedOver().test(quest);
    }

    /** Who offers this quest now: its giver, or the stand-in it was handed over to. */
    public static Optional<String> offeredBy(Quest quest) {
        if (!handedOver(quest)) return quest.giver();
        return quest.giver().map(STAND_INS::get).map(StandIn::present);
    }

    public static Optional<GiverInfo> get(String id) {
        GiverInfo mods = GIVERS.get(id);
        return Optional.ofNullable(mods != null ? mods : fromData.get(id));
    }

    /** Whether the quests of this giver are taken and handed in on the journal ({@link GiverInfo#inJournal}). */
    public static boolean inJournal(String id) {
        return get(id).map(GiverInfo::inJournal).orElse(false);
    }

    /** Whether a mod registered this giver: no datapack can take its place. */
    public static boolean isFromMod(String id) {
        return GIVERS.containsKey(id);
    }

    /** Replaces the givers of the datapacks; the built-in one stays, unless one of these has its id. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public static void setFromData(Collection<GiverInfo> givers) {
        Map<String, GiverInfo> map = new TreeMap<>();
        map.put(JournalGiver.DEFAULT.id(), JournalGiver.DEFAULT);
        for (GiverInfo giver : givers)
            map.put(giver.id(), giver);
        fromData = Map.copyOf(map);
    }

    public static Collection<GiverInfo> all() {
        Map<String, GiverInfo> all = new TreeMap<>(fromData);
        synchronized (GIVERS) {
            all.putAll(GIVERS);
        }
        return List.copyOf(all.values());
    }

    /**
     * For the validator: tells whether an id is a known giver, or null while no mod has registered one (then the check is
     * skipped: a mod may still tell us about its NPCs, so every id but those of the journal would look unknown).
     */
    @Nullable
    public static Predicate<String> knownPredicate() {
        return GIVERS.isEmpty() ? null : Givers::isKnown;
    }

    /** Whether this giver exists now, from a mod or for the journal, or a mod said it comes later. */
    public static boolean isKnown(String id) {
        return GIVERS.containsKey(id) || fromData.containsKey(id) || expected.contains(id);
    }

    /** Whether a mod said this giver comes later ({@link #expect}), even before any giver is registered. */
    public static boolean isExpected(String id) {
        return expected.contains(id);
    }
}
