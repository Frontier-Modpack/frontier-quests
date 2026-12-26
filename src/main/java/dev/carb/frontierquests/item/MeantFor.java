package dev.carb.frontierquests.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.registry.QuestComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The mark of an item a quest handed over for someone. A task {@code gives} item that a {@code deliver} task of the
 * same quest asks for carries it: the id of
 * the quest. It does not change the name, the look or the matching of the deliver task. While that deliver task is still
 * open for the player the item cannot be eaten or drunk ({@code MeantForItems}); once the quest is over it can.
 */
public record MeantFor(String quest) {
    public static final Codec<MeantFor> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("quest").forGetter(MeantFor::quest)
    ).apply(i, MeantFor::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, MeantFor> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(MeantFor::new, MeantFor::quest).cast();

    /** Marks the stack when a deliver task of the quest asks for this very item. The stack is the one just made. */
    public static void markIfDelivered(Quest quest, ItemStack stack) {
        for (var task : quest.tasks())
            if (task.def() instanceof DeliverTask deliver && deliver.matchingItems().matches(stack)) {
                stack.set(QuestComponents.MEANT_FOR.get(), new MeantFor(quest.id()));
                return;
            }
    }

    /** Whether the marked stack still waits for its delivery: the quest is active for the player and a matching deliver task is open. */
    public boolean waitsFor(ServerPlayer player, ItemStack stack) {
        Quest quest = Quests.book().quest(quest());
        var state = quest == null ? null : QuestStates.state(player, quest);
        if (state == null || !state.isActive())
            return false;
        for (int i = 0; i < quest.tasks().size(); i++)
            if (quest.tasks().get(i).def() instanceof DeliverTask deliver && deliver.matchingItems().matches(stack)
                    && !QuestStates.isTaskDone(player.server, player.getUUID(), quest, i))
                return true;
        return false;
    }
}
