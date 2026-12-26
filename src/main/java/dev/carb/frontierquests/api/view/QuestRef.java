package dev.carb.frontierquests.api.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The title of a quest the player has no page for, so a {@code <quest:id>} link in a text can still name it. */
public record QuestRef(String id, String keyBase, String title) {
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestRef> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, QuestRef::id,
            ByteBufCodecs.STRING_UTF8, QuestRef::keyBase,
            ByteBufCodecs.STRING_UTF8, QuestRef::title,
            QuestRef::new);
}
