package dev.carb.frontierquests.api;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * A quest giver as the quest screens need to show it. The mod that owns the NPCs registers one per NPC
 * ({@link FrontierQuestsApi#registerGiver}); later versions will add the skin and the position for the
 * journal and the map.
 */
public interface GiverInfo {
    /** The id quests name in {@code giver}: {@code village_farmer}. */
    String id();

    /** The name to show (follows replacements of the NPC). */
    Component displayName();

    /**
     * The skin texture of the giver ({@code ns:textures/entity/...png}, a 64-wide player skin) for the face drawn in
     * the journal's left column. Optional: without it the client falls back to the icon of the giver's first quest.
     */
    default Optional<ResourceLocation> skin() {
        return Optional.empty();
    }

    /**
     * An item drawn where the face would be, for a giver without a {@link #skin}. Return the same stack every time: it is
     * sent to the players when it changes. Only a giver of the journal ({@link #inJournal}) has it shown.
     */
    default Optional<ItemStack> icon() {
        return Optional.empty();
    }

    /**
     * Whether this giver is nobody the player can meet: its quests are offered, accepted and handed in on the pages of
     * the journal. False for an NPC, whose own window does it; the journal then refuses, whatever a client asks.
     */
    default boolean inJournal() {
        return false;
    }

    /**
     * The trigger reward that brings this giver to town ({@code arrives_on} of Frontier's town manifest), if it comes
     * later: the story validator wants the quest that gives it in the chapter that opens the giver. Empty for a giver
     * who is there from the start.
     */
    default Optional<ResourceLocation> arrivesOn() {
        return Optional.empty();
    }
}
