package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.client.QuestItemTooltips;
import net.minecraft.world.item.ItemStack;

/** What the quests of the player at this client are waiting for, for the screens of other mods. Client thread only. */
public final class QuestItems {
    private QuestItems() {}

    /** Whether an active quest still asks for more of this item than the player carries (materials of a site included). */
    public static boolean wanted(ItemStack stack) {
        return !stack.isEmpty() && QuestItemTooltips.wanted(stack);
    }
}
