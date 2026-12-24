package dev.carb.frontierquests.api.match;

import com.mojang.serialization.Codec;
import dev.carb.frontierquests.api.QuestRegistries;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

public interface ItemPredicate {
    Codec<ItemPredicate> CODEC = QuestRegistries.ITEM_PREDICATES.codec().dispatch("type", ItemPredicate::type, ItemPredicateType::codec);
    Codec<List<ItemPredicate>> LIST_CODEC = CODEC.listOf();
    StreamCodec<RegistryFriendlyByteBuf, List<ItemPredicate>> LIST_STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(LIST_CODEC);

    ItemPredicateType<?> type();

    boolean test(ItemStack stack);
}
