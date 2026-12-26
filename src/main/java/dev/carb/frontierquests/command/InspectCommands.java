package dev.carb.frontierquests.command;

import static dev.carb.frontierquests.command.CommandSupport.admin;
import static dev.carb.frontierquests.command.CommandSupport.fail;
import static dev.carb.frontierquests.command.CommandSupport.reply;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.quest.WorldChecks;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** {@code /fq validate} (quests, then the chapters of the story) and {@code /fq list [giver]}: read-only views of the loaded quest book (admin). */
final class InspectCommands {
    private static final int MAX_VALIDATION_LINES = 50;

    private InspectCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> validateNode() {
        return admin("validate").executes(InspectCommands::validate);
    }

    static LiteralArgumentBuilder<CommandSourceStack> listNode() {
        return admin("list")
                .executes(ctx -> list(ctx, null))
                .then(Commands.argument("giver", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Quests.book().givers(), b))
                        .executes(ctx -> list(ctx, StringArgumentType.getString(ctx, "giver"))));
    }

    private static int validate(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        List<ValidationIssue> all = new ArrayList<>(Quests.book().report().issues());
        all.addAll(QuestValidator.changeIssues(Quests.book().quests()));
        all.addAll(WorldChecks.issues(src.getServer(), Quests.book().quests()));
        StoryIndex story = Quests.book().story();
        all.addAll(QuestValidator.storyIssues(Quests.book(), story, Givers.knownPredicate(), QuestValidator.registeredArrivals()));
        all.addAll(Quests.book().trades().issues());
        ValidationReport report = new ValidationReport(all);
        reply(src, Component.translatable("frontier_quests.command.validate",
                report.errors().size(), report.warnings().size()));
        int shown = 0;
        for (ValidationIssue issue : report.issues()) {
            if (shown == MAX_VALIDATION_LINES) {
                reply(src, Component.translatable("frontier_quests.command.validate.more", report.issues().size() - shown));
                break;
            }
            ChatFormatting color = issue.severity() == ValidationIssue.Severity.ERROR ? ChatFormatting.RED : ChatFormatting.YELLOW;
            reply(src, Component.literal(issue.where() + ": " + issue.message()).withStyle(color));
            shown++;
        }
        printStory(src, story);
        return 1;
    }

    /** The chapters of the story with their missions and the quests each one holds (phase 1 of the chapters). */
    private static void printStory(CommandSourceStack src, StoryIndex story) {
        if (story.story().isEmpty()) {
            reply(src, Component.translatable("frontier_quests.command.validate.no_story"));
            return;
        }
        int quests = 0;
        for (int c = 0; c < story.chapterCount(); c++)
            quests += story.questsOf(c).size();
        reply(src, Component.translatable(story.story().partial() ? "frontier_quests.command.validate.story_partial"
                : "frontier_quests.command.validate.story", story.chapterCount(), quests));
        for (int c = 0; c < story.chapterCount(); c++) {
            Chapter chapter = story.story().chapters().get(c);
            reply(src, Component.translatable("frontier_quests.command.validate.chapter", c, chapter.title(),
                    story.questsOf(c).size(), chapter.opens().isEmpty() ? "-" : String.join(", ", chapter.opens())));
            for (Mission mission : chapter.missions())
                reply(src, Component.literal("  " + mission.title() + ": " + String.join(", ", story.questsOf(mission)))
                        .withStyle(ChatFormatting.GRAY));
        }
        List<String> closed = Quests.book().givers().stream().filter(g -> story.opensAt(g) == Story.NO_CHAPTER).sorted().toList();
        if (story.story().partial() && !closed.isEmpty())
            reply(src, Component.translatable("frontier_quests.command.validate.not_opened", String.join(", ", closed))
                    .withStyle(ChatFormatting.GRAY));
    }

    private static int list(CommandContext<CommandSourceStack> ctx, String giver) {
        List<Quest> quests = giver == null ? new ArrayList<>(Quests.book().quests()) : Quests.book().byGiver(giver);
        if (quests.isEmpty())
            return fail(ctx.getSource(), Component.translatable("frontier_quests.command.list.none"));
        for (Quest quest : quests)
            reply(ctx.getSource(), Component.translatable("frontier_quests.command.list_line", quest.id(), QuestText.title(quest)));
        return quests.size();
    }
}
