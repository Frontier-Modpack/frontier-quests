package dev.carb.frontierquests.api.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * One material a task still waits for, as the journal shows it under the task: for a {@code site} task, what the
 * crate of the stage being supplied
 * still asks to be brought. The same for everybody working on the site; the mod that keeps the sites sets it
 * ({@link dev.carb.frontierquests.api.FrontierQuestsApi#siteNeeds}).
 *
 * @param task  the task it belongs to
 * @param item  the item's id
 * @param count how many are still to bring
 */
public record QuestNeed(int task, ResourceLocation item, int count) {
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestNeed> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, QuestNeed::task,
            ResourceLocation.STREAM_CODEC, QuestNeed::item,
            ByteBufCodecs.VAR_INT, QuestNeed::count,
            QuestNeed::new);
}
