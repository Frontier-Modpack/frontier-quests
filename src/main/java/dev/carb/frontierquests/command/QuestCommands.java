package dev.carb.frontierquests.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * Root of the quest commands; each sub-command lives in its own class of this package.
 * <ul>
 *   <li>{@code /fq} (admin, permission 2): inspect and force quests of any player
 *       ({@link InspectCommands}, {@link QuestStateCommands}, {@link TriggerCommands}).</li>
 *   <li>{@code /fq code} (everyone): the player's own progress code ({@link CodeCommand}).</li>
 *   <li>{@code /quests} (everyone): the caller's active quests, abandoning and sharing one ({@link MyQuestsCommand}).</li>
 * </ul>
 * Quest ids contain a '/', so they are quoted in the chat: {@code /fq give @s "farmer/seed_hunting"}.
 */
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
