package dev.carb.frontierquests.command;

import static dev.carb.frontierquests.command.CommandSupport.reply;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.carb.frontierquests.progress.QuestStates;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /fq code [player]}: the progress code (see {@link ProgressCode}). It is the one {@code /fq} command open to
 * everybody, for the caller's own code; the code of another player is for the admins.
 */
final class CodeCommand {
    private CodeCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("code")
                .executes(ctx -> code(ctx, ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(CommandSupport::isAdmin)
                        .executes(ctx -> code(ctx, EntityArgument.getPlayer(ctx, "player"))));
    }

    /** The progress code of a player, as a line to click and copy; the console, which cannot click, gets the code itself. */
    private static int code(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        CommandSourceStack src = ctx.getSource();
        String code = ProgressCode.of(player, QuestStates.WORLD_CLOCK.day(src.getServer()));
        Component button = Component.translatable("frontier_quests.command.code.button")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, code))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("frontier_quests.command.code.hover"))));
        reply(src, Component.translatable("frontier_quests.command.code.reply", player.getGameProfile().getName(), button));
        if (src.getEntity() == null)
            reply(src, Component.literal(code));
        return 1;
    }
}
