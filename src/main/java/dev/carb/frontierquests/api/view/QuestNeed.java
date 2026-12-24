package dev.carb.frontierquests.api.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

public record QuestNeed(int task, ResourceLocation item, int count) {
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestNeed> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, QuestNeed::task,
            ResourceLocation.STREAM_CODEC, QuestNeed::item,
            ByteBufCodecs.VAR_INT, QuestNeed::count,
            QuestNeed::new);
}
