package dev.carb.frontierquests.api.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;

public record QuestAnswer(int task, Component who, Component line) {
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestAnswer> CODEC = StreamCodec.composite(
            net.minecraft.network.codec.ByteBufCodecs.VAR_INT, QuestAnswer::task,
            ComponentSerialization.STREAM_CODEC, QuestAnswer::who,
            ComponentSerialization.STREAM_CODEC, QuestAnswer::line,
            QuestAnswer::new);
}
