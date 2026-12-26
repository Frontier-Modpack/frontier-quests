package dev.carb.frontierquests.api.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a townsfolk answered when the player asked about a quest: kept for the player with the quest, shown under the
 * task it closed (or helped with) in the
 * journal until the quest is completed. The server keeps the line as a translatable component, so each client reads
 * it in its own language, markup ({@code <b>}, {@code <zone:...>}) included.
 *
 * @param task the task the answer belongs to
 * @param who  the name of who said it
 * @param line the line said
 */
public record QuestAnswer(int task, Component who, Component line) {
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestAnswer> CODEC = StreamCodec.composite(
            net.minecraft.network.codec.ByteBufCodecs.VAR_INT, QuestAnswer::task,
            ComponentSerialization.STREAM_CODEC, QuestAnswer::who,
            ComponentSerialization.STREAM_CODEC, QuestAnswer::line,
            QuestAnswer::new);
}
