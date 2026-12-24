package dev.carb.frontierquests.api.testing;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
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
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public final class QuestTesting {
    private QuestTesting() {}

    public static QuestCatalog bookOf(Collection<QuestLine> lines) {
        return new QuestBook(lines, ValidationReport.EMPTY);
    }

    public static void setBook(QuestCatalog book) {
        Quests.set((QuestBook) book);
    }

    public static Optional<QuestLine> parseLine(ResourceLocation id, JsonElement json, DynamicOps<JsonElement> ops,
                                                List<ValidationIssue> issues) {
        return QuestLoader.parseLine(id, json, ops, issues);
    }

    public static ValidationReport validate(Collection<QuestLine> lines, List<ValidationIssue> loadIssues,
                                            @Nullable Predicate<String> knownGiver) {
        return QuestValidator.validate(lines, loadIssues, knownGiver);
    }

    public static void tick(MinecraftServer server, Collection<ServerPlayer> players, int tickCount) {
        QuestRuntime.tick(server, players, tickCount);
    }

    public static long regionValue(ServerPlayer player, String regionId) {
        return WorldActionTasks.regionValue(player, regionId);
    }

    public static AcceptResult accept(ServerPlayer player, String questId) {
        return QuestStates.accept(player, questId);
    }

    public static CompleteResult complete(ServerPlayer player, String questId) {
        return QuestStates.complete(player, questId);
    }

    public static AbandonResult abandon(ServerPlayer player, String questId) {
        return QuestStates.abandon(player, questId);
    }

    public static long heldRewards(MinecraftServer server, UUID player, String questId) {
        return QuestStates.heldRewards(server, player, questId);
    }

    public static void setStoredPlayerCounter(MinecraftServer server, UUID player, ResourceLocation counter, long value) {
        QuestProgress.get(server).setPlayerCounter(player, counter, value);
    }

    public static void clearPool(MinecraftServer server, String questId) {
        QuestProgress.get(server).pools().remove(questId);
    }

    public static void joinColony(ServerPlayer player) {
        Colony.onLogin(player);
    }

    public static boolean leaveColony(MinecraftServer server, UUID player) {
        return Colony.remove(server, player);
    }
}
