package dev.carb.frontierquests.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class QuestCommands {
    private QuestCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("fq")
                .then(CodeCommand.node())
                .then(InspectCommands.validateNode())
                .then(InspectCommands.listNode())
                .then(QuestStateCommands.statusNode())
                .then(QuestStateCommands.giveNode())
                .then(QuestStateCommands.acceptNode())
                .then(QuestStateCommands.completeNode())
                .then(QuestStateCommands.abandonNode())
                .then(QuestStateCommands.resetNode())
                .then(QuestStateCommands.storyNode())
                .then(TriggerCommands.triggerNode())
                .then(TriggerCommands.counterNode()));
        MyQuestsCommand.register(dispatcher);
    }
}
