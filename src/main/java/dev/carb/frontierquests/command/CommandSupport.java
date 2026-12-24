package dev.carb.frontierquests.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

final class CommandSupport {
    private static final Pattern PLAIN_ID = Pattern.compile("[0-9A-Za-z_.+\\-]+");

    private CommandSupport() {}

    static boolean isAdmin(CommandSourceStack src) {
        return src.hasPermission(2);
    }

    static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(CommandSupport::isAdmin);
    }

    static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> playerQuest(Command<CommandSourceStack> action) {
        return Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("quest", StringArgumentType.string())
                        .suggests((ctx, b) -> suggestQuests(Quests.book().quests(), b))
                        .executes(action));
    }

    static Quest quest(CommandContext<CommandSourceStack> ctx) {
        return Quests.book().quest(StringArgumentType.getString(ctx, "quest"));
    }

    static CompletableFuture<Suggestions> suggestQuests(Iterable<Quest> quests, SuggestionsBuilder b) {
        String typed = b.getRemaining();
        boolean quoted = typed.startsWith("\"");
        String prefix = quoted ? typed.substring(1) : typed;
        for (Quest quest : quests)
            if (quest.id().startsWith(prefix))
                b.suggest(quoted || !PLAIN_ID.matcher(quest.id()).matches() ? "\"" + quest.id() + "\"" : quest.id());
        return b.buildFuture();
    }

    static List<Quest> activeFor(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        return player == null ? List.of() : activeFor(player);
    }

    static List<Quest> activeFor(ServerPlayer player) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : Quests.book().quests())
            if (QuestStates.status(player, quest) == QuestStatus.ACTIVE)
                out.add(quest);
        return out;
    }

    static List<Quest> shareableFor(CommandSourceStack src) {
        ServerPlayer player = src.getPlayer();
        if (player == null)
            return List.of();
        List<Quest> out = new ArrayList<>();
        for (Quest quest : Quests.book().quests()) {
            QuestState state = QuestStates.state(player, quest);
            QuestStatus status = QuestStates.status(player, quest);
            if (state != null && (status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED
                    || status == QuestStatus.OFFERED && state.isCompleted()))
                out.add(quest);
        }
        return out;
    }

    static void reply(CommandSourceStack src, Component message) {
        src.sendSuccess(() -> message, false);
    }

    static int ok(CommandSourceStack src, Component message) {
        src.sendSuccess(() -> message, true);
        return 1;
    }

    static int fail(CommandSourceStack src, Component message) {
        src.sendFailure(message);
        return 0;
    }

    static int outcome(CommandSourceStack src, Enum<?> result, Component success) {
        if (result.name().equals("OK"))
            return ok(src, success);
        return fail(src, Component.translatable("frontier_quests.command.result." + result.name().toLowerCase(Locale.ROOT)));
    }

    static Component taskLine(MinecraftServer server, ServerPlayer player, Quest quest, int index) {
        long target = dev.carb.frontierquests.api.PooledDelivery.target(server, player.getUUID(), quest, index);
        Component name = QuestText.task(quest, index, target).<Component>map(c -> c)
                .orElseGet(() -> Component.translatable("frontier_quests.command.task_number", index + 1));
        long progress = QuestStates.progress(server, player.getUUID(), quest, index);
        return Component.translatable("frontier_quests.command.task", name, progress, target);
    }
}
