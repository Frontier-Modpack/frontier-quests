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

public final class Givers {
    private static final Map<String, GiverInfo> GIVERS = Collections.synchronizedMap(new TreeMap<>());
    private static volatile Map<String, GiverInfo> fromData = Map.of(JournalGiver.DEFAULT.id(), JournalGiver.DEFAULT);
    private static final Map<String, StandIn> STAND_INS = new ConcurrentHashMap<>();

    private record StandIn(String present, Predicate<Quest> handedOver) {}

    private static volatile Set<String> expected = Set.of();

    private static final Map<String, Predicate<MinecraftServer>> AWAY = new ConcurrentHashMap<>();

    private static volatile BiPredicate<ServerPlayer, String> met = (player, giver) -> true;

    private Givers() {}

    public static void metWhen(BiPredicate<ServerPlayer, String> rule) {
        met = rule;
    }

    public static boolean met(ServerPlayer player, String giver) {
        return inJournal(giver) || met.test(player, giver);
    }

    public static void awayWhen(String giver, Predicate<MinecraftServer> away) {
        AWAY.put(giver, away);
    }

    public static boolean away(MinecraftServer server, String giver) {
        Predicate<MinecraftServer> away = AWAY.get(giver);
        return away != null && away.test(server);
    }

    public static void register(GiverInfo giver) {
        GIVERS.put(giver.id(), giver);
    }

    public static void expect(Collection<String> ids) {
        expected = Set.copyOf(ids);
    }

    public static void standIn(String absent, @Nullable String present) {
        standIn(absent, present, quest -> false);
    }

    public static void standIn(String absent, @Nullable String present, Predicate<Quest> handedOver) {
        if (present == null || present.equals(absent)) STAND_INS.remove(absent);
        else STAND_INS.put(absent, new StandIn(present, handedOver));
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public static void clearStandIns() {
        STAND_INS.clear();
    }

    public static List<String> absentFor(String present) {
        if (STAND_INS.isEmpty()) return List.of();
        return STAND_INS.entrySet().stream().filter(e -> e.getValue().present().equals(present)).map(Map.Entry::getKey).toList();
    }

    public static boolean answersFor(String present, String giver) {
        if (present.equals(giver)) return true;
        StandIn standIn = STAND_INS.get(giver);
        return standIn != null && standIn.present().equals(present);
    }

    public static boolean handedOver(Quest quest) {
        if (STAND_INS.isEmpty()) return false;
        StandIn standIn = quest.giver().map(STAND_INS::get).orElse(null);
        return standIn != null && standIn.handedOver().test(quest);
    }

    public static Optional<String> offeredBy(Quest quest) {
        if (!handedOver(quest)) return quest.giver();
        return quest.giver().map(STAND_INS::get).map(StandIn::present);
    }

    public static Optional<GiverInfo> get(String id) {
        GiverInfo mods = GIVERS.get(id);
        return Optional.ofNullable(mods != null ? mods : fromData.get(id));
    }

    public static boolean inJournal(String id) {
        return get(id).map(GiverInfo::inJournal).orElse(false);
    }

    public static boolean isFromMod(String id) {
        return GIVERS.containsKey(id);
    }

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

    @Nullable
    public static Predicate<String> knownPredicate() {
        return GIVERS.isEmpty() ? null : Givers::isKnown;
    }

    public static boolean isKnown(String id) {
        return GIVERS.containsKey(id) || fromData.containsKey(id) || expected.contains(id);
    }

    public static boolean isExpected(String id) {
        return expected.contains(id);
    }
}
