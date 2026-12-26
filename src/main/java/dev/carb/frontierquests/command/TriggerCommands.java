package dev.carb.frontierquests.command;

import static dev.carb.frontierquests.command.CommandSupport.admin;
import static dev.carb.frontierquests.command.CommandSupport.ok;
import static dev.carb.frontierquests.command.CommandSupport.reply;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** {@code /fq trigger <player> <id>} and {@code /fq counter get|set <id> [value]} (admin): drive trigger and counter tasks by hand. */
final class TriggerCommands {
    private TriggerCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> triggerNode() {
        return admin("trigger")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .executes(TriggerCommands::trigger)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> counterNode() {
        return admin("counter")
                .then(admin("get")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .executes(TriggerCommands::counterGet)))
                .then(admin("set")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .then(Commands.argument("value", LongArgumentType.longArg())
                                        .executes(TriggerCommands::counterSet))));
    }

    private static int trigger(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "id");
        FrontierQuestsApi.get().trigger(player, id);
        return ok(ctx.getSource(), Component.translatable("frontier_quests.command.trigger", id.toString(),
                player.getGameProfile().getName()));
    }

    private static int counterGet(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "id");
        reply(ctx.getSource(), Component.translatable("frontier_quests.command.counter", id.toString(),
                FrontierQuestsApi.get().counter(id)));
        return 1;
    }

    private static int counterSet(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "id");
        long value = LongArgumentType.getLong(ctx, "value");
        FrontierQuestsApi.get().setCounter(id, value);
        return ok(ctx.getSource(), Component.translatable("frontier_quests.command.counter", id.toString(),
                FrontierQuestsApi.get().counter(id)));
    }
}
