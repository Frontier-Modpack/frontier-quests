package dev.carb.frontierquests.item;

import dev.carb.frontierquests.client.QuestsClient;
import dev.carb.frontierquests.config.QuestsConfig;
import dev.carb.frontierquests.registry.QuestItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class QuestJournalItem extends Item {
    public QuestJournalItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide)
            QuestsClient.openJournal();
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public static void giveFirst(ServerPlayer player) {
        if (!QuestsConfig.giveJournal())
            return;
        ItemStack stack = new ItemStack(QuestItems.QUEST_JOURNAL.get());
        if (!player.getInventory().add(stack))
            player.drop(stack, false);
    }
}
