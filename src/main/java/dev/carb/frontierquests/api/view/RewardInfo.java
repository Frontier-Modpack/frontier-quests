package dev.carb.frontierquests.api.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** A reward as the screens show it: an item (with count) or a line of text. Commands and triggers are not shown. */
public record RewardInfo(ItemStack stack, Component text) {
    public static final StreamCodec<RegistryFriendlyByteBuf, RewardInfo> CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, RewardInfo::stack,
            ComponentSerialization.STREAM_CODEC, RewardInfo::text,
            RewardInfo::new);

    public static RewardInfo item(ItemStack stack) {
        return new RewardInfo(stack, Component.empty());
    }

    public static RewardInfo text(Component text) {
        return new RewardInfo(ItemStack.EMPTY, text);
    }

    public boolean isItem() {
        return !stack.isEmpty();
    }
}
