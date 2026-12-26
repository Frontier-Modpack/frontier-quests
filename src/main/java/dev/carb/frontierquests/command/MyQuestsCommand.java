package dev.carb.frontierquests.command;

import static dev.carb.frontierquests.command.CommandSupport.activeFor;
import static dev.carb.frontierquests.command.CommandSupport.fail;
import static dev.carb.frontierquests.command.CommandSupport.outcome;
import static dev.carb.frontierquests.command.CommandSupport.quest;
import static dev.carb.frontierquests.command.CommandSupport.reply;
import static dev.carb.frontierquests.command.CommandSupport.shareableFor;
import static dev.carb.frontierquests.command.CommandSupport.suggestQuests;
import static dev.carb.frontierquests.command.CommandSupport.taskLine;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.carb.frontierquests.net.QuestSharing;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestText;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import dev.carb.frontierquests.api.quest.AbandonResult;

/** {@code /quests} (everyone): the caller's active quests, {@code abandon <quest>} and {@code share <quest>}. */
final class MyQuestsCommand {
    private MyQuestsCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("quests")
                .executes(MyQuestsCommand::list)
                .then(Commands.literal("abandon")
                        .then(Commands.argument("quest", StringArgumentType.string())
                                .suggests((ctx, b) -> suggestQuests(activeFor(ctx.getSource()), b))
                                .executes(MyQuestsCommand::abandon)))
                .then(Commands.literal("share")
                        .then(Commands.argument("quest", StringArgumentType.string())
                                .suggests((ctx, b) -> suggestQuests(shareableFor(ctx.getSource()), b))
                                .executes(MyQuestsCommand::share))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        List<Quest> active = activeFor(player);
        if (active.isEmpty()) {
            reply(src, Component.translatable("frontier_quests.command.quests.none"));
            return 0;
        }
        for (Quest quest : active) {
            reply(src, QuestText.title(quest).withStyle(quest.main() ? ChatFormatting.GOLD : ChatFormatting.YELLOW));
            for (int i = 0; i < quest.tasks().size(); i++)
                reply(src, Component.literal("  ").append(taskLine(src.getServer(), player, quest, i)));
        }
        return active.size();
    }

    private static int abandon(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        Quest quest = quest(ctx);
        if (quest == null)
            return outcome(src, AbandonResult.UNKNOWN_QUEST, null);
        return outcome(src, QuestStates.abandon(player, quest.id()),
                Component.translatable("frontier_quests.command.abandon.self", QuestText.title(quest)));
    }

    private static int share(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        Quest quest = quest(ctx);
        if (quest == null)
            return fail(src, Component.translatable("frontier_quests.command.share.unknown_quest"));
        QuestSharing.Result result = QuestSharing.share(player, quest.id());
        if (result != QuestSharing.Result.SENT)
            return fail(src, Component.translatable("frontier_quests.command.share." + result.name().toLowerCase(Locale.ROOT)));
        reply(src, Component.translatable("frontier_quests.command.share.sent"));
        return 1;
    }
}
