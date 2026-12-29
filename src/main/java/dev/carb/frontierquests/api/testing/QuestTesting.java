package dev.carb.frontierquests.api.testing;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import dev.carb.frontierquests.api.PlayMode;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.QuestCatalog;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Colony;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.runtime.WorldActionTasks;
import dev.carb.frontierquests.runtime.WorldMode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Hooks for <b>game tests only</b>: they bypass the rules the engine keeps in play (offers, the journal, rewards held
 * for room) and swap global state. Never call them from game logic. Everything runs on the server thread.
 */
public final class QuestTesting {
    private QuestTesting() {}

    // --- the quest book ---

    /** A book built from these lines, with an empty validation report; install it with {@link #setBook}. */
    public static QuestCatalog bookOf(Collection<QuestLine> lines) {
        return new QuestBook(lines, ValidationReport.EMPTY);
    }

    /**
     * Swaps the loaded book for an isolated one, or back to the one saved from
     * {@link dev.carb.frontierquests.api.QuestLookup#book()}. Only books from {@link #bookOf} or {@code QuestLookup}.
     */
    public static void setBook(QuestCatalog book) {
        Quests.set((QuestBook) book);
    }

    /** Parses one quest line file as the loader does; a quest that fails is left out and reported in {@code issues}. */
    public static Optional<QuestLine> parseLine(ResourceLocation id, JsonElement json, DynamicOps<JsonElement> ops,
                                                List<ValidationIssue> issues) {
        return QuestLoader.parseLine(id, json, ops, issues);
    }

    /** Validates lines as {@code /fq validate} does; {@code knownGiver} null skips the giver check. */
    public static ValidationReport validate(Collection<QuestLine> lines, List<ValidationIssue> loadIssues,
                                            @Nullable Predicate<String> knownGiver) {
        return QuestValidator.validate(lines, loadIssues, knownGiver);
    }

    // --- the runtime ---

    /** Runs the periodic step of the quest runtime as the server tick does, for these players at this tick count. */
    public static void tick(MinecraftServer server, Collection<ServerPlayer> players, int tickCount) {
        QuestRuntime.tick(server, players, tickCount);
    }

    /** The value a {@code region} task reads now for the player (1 inside, 0 outside). */
    public static long regionValue(ServerPlayer player, String regionId) {
        return WorldActionTasks.regionValue(player, regionId);
    }

    // --- forced state changes ---

    /** Accepts an OFFERED quest for the player, as the Accept button does. */
    public static AcceptResult accept(ServerPlayer player, String questId) {
        return QuestStates.accept(player, questId);
    }

    /** Completes a quest for the player now (from ACTIVE, or from nothing as an admin), with its rewards. */
    public static CompleteResult complete(ServerPlayer player, String questId) {
        return QuestStates.complete(player, questId);
    }

    /** Drops an ACTIVE optional quest back to OFFERED. */
    public static AbandonResult abandon(ServerPlayer player, String questId) {
        return QuestStates.abandon(player, questId);
    }

    /** The rewards of the last completion still held back for room (bit n = reward n); 0 = none. Offline-safe. */
    public static long heldRewards(MinecraftServer server, UUID player, String questId) {
        return QuestStates.heldRewards(server, player, questId);
    }

    /** Writes a personal counter straight into the saved progress, without the runtime reacting to it. */
    public static void setStoredPlayerCounter(MinecraftServer server, UUID player, ResourceLocation counter, long value) {
        QuestProgress.get(server).setPlayerCounter(player, counter, value);
    }

    /** Forgets the shared delivery totals of a quest ({@code pooled} tasks), so a test starts from nothing. */
    public static void clearPool(MinecraftServer server, String questId) {
        QuestProgress.get(server).pools().remove(questId);
    }

    // --- the mode of the world ---

    /**
     * Runs the test with the world in this mode, then puts back the mode it had, whether it was chosen and the chapters in
     * which somebody went on without those missing. The other tests share the world: they never see the mode changed.
     */
    public static void withPlayMode(MinecraftServer server, PlayMode mode, Runnable test) {
        WorldMode world = WorldMode.get(server);
        CompoundTag before = world.save(new CompoundTag(), server.registryAccess());
        try {
            WorldMode.choose(server, mode);
            test.run();
        } finally {
            world.read(before);
            QuestStates.refreshOffers(server);
        }
    }

    // --- the colony roster ---

    /** Puts a real player on the colony roster, as their login does. */
    public static void joinColony(ServerPlayer player) {
        Colony.onLogin(player);
    }

    /** Takes an offline member off the roster without re-settling quests; false if online or unknown. */
    public static boolean leaveColony(MinecraftServer server, UUID player) {
        return Colony.remove(server, player);
    }
}
