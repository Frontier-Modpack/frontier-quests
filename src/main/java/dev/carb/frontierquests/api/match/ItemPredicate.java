package dev.carb.frontierquests.api.match;

import com.mojang.serialization.Codec;
import dev.carb.frontierquests.api.QuestRegistries;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * An extra condition on the stacks an {@link ItemMatcher} accepts, beyond item and components: for example a minimum
 * grade read from a mod's own data component. In JSON an object with the type's id and its fields,
 * {@code {"type": "mymod:grade", "min": "good"}}; types are registered in
 * {@link QuestRegistries#ITEM_PREDICATES}. Implementations should be records (value equality), and stateless.
 */
public interface ItemPredicate {
    Codec<ItemPredicate> CODEC = QuestRegistries.ITEM_PREDICATES.codec().dispatch("type", ItemPredicate::type, ItemPredicateType::codec);
    /** A JSON list of predicates; all of them must pass. */
    Codec<List<ItemPredicate>> LIST_CODEC = CODEC.listOf();
    /** Over the network, through the same codec. */
    StreamCodec<RegistryFriendlyByteBuf, List<ItemPredicate>> LIST_STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(LIST_CODEC);

    ItemPredicateType<?> type();

    /** Whether the stack passes; called on both sides, never with an empty stack. */
    boolean test(ItemStack stack);

    /**
     * The name of the item asked for with this condition said along with it ("Large Trout"), for the lines that name the
     * item themselves; the plain name by default. A translatable text around {@code name} follows the reader's language.
     */
    default Component describe(Component name) {
        return name;
    }
}
