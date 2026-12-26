package dev.carb.frontierquests.command;

import static dev.carb.frontierquests.command.CommandSupport.admin;
import static dev.carb.frontierquests.command.CommandSupport.fail;
import static dev.carb.frontierquests.command.CommandSupport.ok;
import static dev.carb.frontierquests.command.CommandSupport.outcome;
import static dev.carb.frontierquests.command.CommandSupport.playerQuest;
import static dev.carb.frontierquests.command.CommandSupport.quest;
import static dev.carb.frontierquests.command.CommandSupport.reply;
import static dev.carb.frontierquests.command.CommandSupport.taskLine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.GiveResult;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.StoryIndex;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.Commands;

/**
 * {@code /fq status|give|accept|complete|abandon|reset <player> <quest>} (admin): inspect and force the state
 * of one quest of one player. Quest ids contain a '/', so they are quoted in the chat. {@code /fq story [player]} shows
 * the chapter of the story a player has reached and what its goals still need; {@code /fq story set <player> <chapter>}
 * (a number or a chapter id) moves him by hand, then up to what his quests reach.
 */
final class QuestStateCommands {
    private QuestStateCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> statusNode() {
        return admin("status").then(playerQuest(QuestStateCommands::status));
    }

    static LiteralArgumentBuilder<CommandSourceStack> giveNode() {
        return admin("give").then(playerQuest(QuestStateCommands::give));
    }

    static LiteralArgumentBuilder<CommandSourceStack> acceptNode() {
        return admin("accept").then(playerQuest(QuestStateCommands::accept));
    }

    static LiteralArgumentBuilder<CommandSourceStack> completeNode() {
        return admin("complete").then(playerQuest(QuestStateCommands::complete));
    }

    static LiteralArgumentBuilder<CommandSourceStack> abandonNode() {
        return admin("abandon").then(playerQuest(QuestStateCommands::abandon));
    }

    static LiteralArgumentBuilder<CommandSourceStack> resetNode() {
        return admin("reset").then(playerQuest(QuestStateCommands::reset));
    }

    static LiteralArgumentBuilder<CommandSourceStack> storyNode() {
        return admin("story")
                .executes(ctx -> story(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("set")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("chapter", StringArgumentType.word())
                                        .suggests((ctx, b) -> {
                                            List<Chapter> chapters = Quests.book().story().story().chapters();
                                            for (int c = 0; c < chapters.size(); c++) {
                                                b.suggest(String.valueOf(c));
                                                b.suggest(chapters.get(c).id());
                                            }
                                            return b.buildFuture();
                                        })
                                        .executes(QuestStateCommands::setStory))))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> story(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"))));
    }

    /** The most quests listed as still needed by the goals. */
    private static final int MISSING_SHOWN = 12;

    private static int story(CommandSourceStack src, ServerPlayer player) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return fail(src, Component.translatable("frontier_quests.command.story.none"));
        QuestProgress prog = QuestProgress.get(src.getServer());
        String name = player.getGameProfile().getName();
        int chapter = StoryProgress.reached(prog, player.getUUID());
        if (chapter >= index.chapterCount()) {
            reply(src, Component.translatable("frontier_quests.command.story.beyond", name, index.chapterCount()));
        } else {
            Chapter at = index.story().chapters().get(chapter);
            reply(src, Component.translatable("frontier_quests.command.story.chapter", name, chapter, index.chapterCount() - 1,
                    at.title(), at.id()));
            for (Mission mission : at.missions()) {
                reply(src, Component.translatable("frontier_quests.command.story.mission", mission.title(), mission.id()));
                for (String goal : mission.goals())
                    reply(src, goalLine(book, prog, player, goal));
            }
            Set<String> missing = StoryProgress.missing(book, index, prog, player.getUUID(), chapter);
            if (!missing.isEmpty()) {
                StringBuilder list = new StringBuilder();
                int shown = 0;
                for (String id : missing) {
                    if (shown++ == MISSING_SHOWN) {
                        list.append(", ... (").append(missing.size()).append(")");
                        break;
                    }
                    if (list.length() > 0)
                        list.append(", ");
                    list.append(id).append(' ').append(QuestStates.status(player, id).name());
                }
                reply(src, Component.translatable("frontier_quests.command.story.missing", list.toString()));
            }
            Set<String> yellow = QuestStates.missionOffers(player);
            reply(src, Component.translatable("frontier_quests.command.story.yellow",
                    yellow.isEmpty() ? "-" : String.join(", ", yellow)));
        }
        if (dev.carb.frontierquests.progress.SideLimit.max() > 0)
            reply(src, Component.translatable("frontier_quests.command.story.side", QuestStates.sideQuests(player),
                    dev.carb.frontierquests.progress.SideLimit.max()));
        if (dev.carb.frontierquests.progress.SideLimit.perGiver() > 0) {
            java.util.Map<String, Integer> byGiver = new java.util.TreeMap<>(QuestStates.sideQuestsByGiver(player));
            StringBuilder list = new StringBuilder();
            byGiver.forEach((giver, n) -> list.append(list.isEmpty() ? "" : ", ").append(giver).append(' ').append(n));
            reply(src, Component.translatable("frontier_quests.command.story.side_by_giver",
                    list.isEmpty() ? "-" : list.toString(), dev.carb.frontierquests.progress.SideLimit.perGiver()));
        }
        reply(src, Component.translatable("frontier_quests.command.story.town", StoryProgress.reachedByAnyone(prog)));
        return 1;
    }

    private static Component goalLine(QuestBook book, QuestProgress prog, ServerPlayer player, String goal) {
        QuestState state = book.quest(goal) == null ? null : prog.state(player.getUUID(), goal);
        if (state != null && state.completions() > 0)
            return Component.translatable("frontier_quests.command.story.goal.done", goal);
        if (StoryProgress.settled(book, prog, player.getUUID(), goal))
            return Component.translatable("frontier_quests.command.story.goal.closed", goal);
        return Component.translatable("frontier_quests.command.story.goal.open", goal, QuestStates.status(player, goal).name());
    }

    private static int setStory(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        StoryIndex index = Quests.book().story();
        if (index.chapterCount() == 0)
            return fail(src, Component.translatable("frontier_quests.command.story.none"));
        String typed = StringArgumentType.getString(ctx, "chapter");
        int chapter = index.indexOf(typed);
        if (chapter == dev.carb.frontierquests.api.story.Story.NO_CHAPTER) {
            try {
                chapter = Integer.parseInt(typed);
            } catch (NumberFormatException e) {
                return fail(src, Component.translatable("frontier_quests.command.story.unknown", typed));
            }
            if (chapter < 0 || chapter > index.chapterCount())
                return fail(src, Component.translatable("frontier_quests.command.story.unknown", typed));
        }
        int now = StoryProgress.set(src.getServer(), player.getUUID(), chapter);
        String title = now < index.chapterCount() ? index.story().chapters().get(now).title() : "-";
        return ok(src, Component.translatable("frontier_quests.command.story.set", player.getGameProfile().getName(), now, title));
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Quest quest = quest(ctx);
        if (quest == null)
            return fail(src, Component.translatable("frontier_quests.command.result.unknown_quest"));
        MinecraftServer server = src.getServer();
        QuestStatus status = QuestStates.status(player, quest);
        reply(src, Component.translatable("frontier_quests.command.status", quest.id(),
                player.getGameProfile().getName(), status.name()));
        for (int i = 0; i < quest.tasks().size(); i++)
            reply(src, Component.literal("  ").append(taskLine(server, player, quest, i)));
        QuestState state = QuestStates.state(player, quest);
        int completions = state == null ? 0 : state.completions();
        reply(src, Component.translatable("frontier_quests.command.completions", completions));
        if (quest.isRepeatable() && completions > 0)
            replyRepeatWait(src, QuestStates.repeatWait(player, quest));
        return 1;
    }

    /** The wait before a repeatable quest can be taken again, in minutes (rounded up from ticks). */
    private static void replyRepeatWait(CommandSourceStack src, long waitTicks) {
        if (waitTicks == QuestStates.NEVER)
            reply(src, Component.translatable("frontier_quests.command.repeat.never"));
        else if (waitTicks == 0)
            reply(src, Component.translatable("frontier_quests.command.repeat.now"));
        else
            reply(src, Component.translatable("frontier_quests.command.repeat.wait", (waitTicks + 1199) / 1200));
    }

    private static int give(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Quest quest = quest(ctx);
        if (quest == null)
            return outcome(ctx.getSource(), GiveResult.UNKNOWN_QUEST, null);
        return outcome(ctx.getSource(), QuestStates.give(player, quest.id(), true),
                Component.translatable("frontier_quests.command.give", quest.id(), player.getGameProfile().getName()));
    }

    private static int accept(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Quest quest = quest(ctx);
        if (quest == null)
            return outcome(ctx.getSource(), AcceptResult.UNKNOWN_QUEST, null);
        return outcome(ctx.getSource(), QuestStates.accept(player, quest.id()),
                Component.translatable("frontier_quests.command.accept", quest.id(), player.getGameProfile().getName()));
    }

    private static int complete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Quest quest = quest(ctx);
        if (quest == null)
            return outcome(ctx.getSource(), CompleteResult.UNKNOWN_QUEST, null);
        return outcome(ctx.getSource(), QuestStates.complete(player, quest.id()),
                Component.translatable("frontier_quests.command.complete", quest.id(), player.getGameProfile().getName()));
    }

    private static int abandon(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Quest quest = quest(ctx);
        if (quest == null)
            return outcome(ctx.getSource(), AbandonResult.UNKNOWN_QUEST, null);
        return outcome(ctx.getSource(), QuestStates.abandon(player, quest.id()),
                Component.translatable("frontier_quests.command.abandon.done", quest.id(), player.getGameProfile().getName()));
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Quest quest = quest(ctx);
        if (quest == null)
            return fail(src, Component.translatable("frontier_quests.command.result.unknown_quest"));
        String name = player.getGameProfile().getName();
        if (!QuestStates.reset(src.getServer(), player.getUUID(), quest.id()))
            return fail(src, Component.translatable("frontier_quests.command.reset.none", name));
        return ok(src, Component.translatable("frontier_quests.command.reset", quest.id(), name));
    }
}
