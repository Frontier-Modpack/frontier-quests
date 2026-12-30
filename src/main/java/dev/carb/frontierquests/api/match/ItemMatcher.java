package dev.carb.frontierquests.api.match;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Which stacks count: an item ({@code "minecraft:wheat_seeds"}), any item of a tag ({@code "#c:ingots/iron"}),
 * or an item that carries given components ({@code {"id": "mymod:receipt", "components": {...}}}): the
 * stack must have each component of the patch with an equal value, and none the patch removes. A plain item
 * matches whatever components the stack has. Optional {@code predicates} add registered conditions
 * ({@link ItemPredicate}, all must pass), preserved in snapshots so carried counts use the same filter on both sides.
 */
public record ItemMatcher(RegistryMatcher<Item> item, DataComponentPatch components, List<ItemPredicate> predicates) {
    private static final Codec<ItemMatcher> OBJECT = RecordCodecBuilder.create(i -> i.group(
            RegistryMatcher.ITEM.fieldOf("id").forGetter(ItemMatcher::item),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(ItemMatcher::components),
            ItemPredicate.LIST_CODEC.optionalFieldOf("predicates", List.of()).forGetter(ItemMatcher::predicates)
    ).apply(i, ItemMatcher::new));

    public static final Codec<ItemMatcher> CODEC = Codec.either(OBJECT, RegistryMatcher.ITEM).xmap(
            e -> e.map(m -> m, item -> new ItemMatcher(item, DataComponentPatch.EMPTY)),
            m -> m.components.isEmpty() && m.predicates.isEmpty() ? Either.right(m.item) : Either.left(m));

    /** Over the network: the id or tag, components, and predicates. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemMatcher> STREAM_CODEC = StreamCodec.of(
            (buf, m) -> {
                buf.writeBoolean(m.item.isTag());
                buf.writeResourceLocation(m.item.isTag() ? m.item.tag().location() : m.item.id());
                DataComponentPatch.STREAM_CODEC.encode(buf, m.components);
                buf.writeBoolean(!m.predicates.isEmpty());
                if (!m.predicates.isEmpty())
                    ItemPredicate.LIST_STREAM_CODEC.encode(buf, m.predicates);
            },
            buf -> {
                boolean tag = buf.readBoolean();
                ResourceLocation id = buf.readResourceLocation();
                RegistryMatcher<Item> item = tag ? RegistryMatcher.ofTag(Registries.ITEM, id) : RegistryMatcher.of(Registries.ITEM, id);
                DataComponentPatch components = DataComponentPatch.STREAM_CODEC.decode(buf);
                List<ItemPredicate> predicates = buf.readBoolean() ? ItemPredicate.LIST_STREAM_CODEC.decode(buf) : List.of();
                return new ItemMatcher(item, components, predicates);
            });

    public ItemMatcher {
        predicates = List.copyOf(predicates);
    }

    public ItemMatcher(RegistryMatcher<Item> item, DataComponentPatch components) {
        this(item, components, List.of());
    }

    /** This matcher with more predicates, all of which must pass too (this one if there are none). */
    public ItemMatcher withPredicates(List<ItemPredicate> more) {
        if (more.isEmpty())
            return this;
        List<ItemPredicate> all = new ArrayList<>(predicates);
        for (ItemPredicate p : more)
            if (!all.contains(p))
                all.add(p);
        return new ItemMatcher(item, components, all);
    }

    public static ItemMatcher of(ResourceLocation id) {
        return new ItemMatcher(RegistryMatcher.of(Registries.ITEM, id), DataComponentPatch.EMPTY);
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty() || !item.matches(stack.getItemHolder()))
            return false;
        for (ItemPredicate predicate : predicates)
            if (!predicate.test(stack))
                return false;
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : components.entrySet())
            if (!hasComponent(stack, entry.getKey(), entry.getValue()))
                return false;
        return true;
    }

    /** The name of the item with what the predicates ask of it. */
    public net.minecraft.network.chat.Component describe(net.minecraft.network.chat.Component name) {
        for (ItemPredicate predicate : predicates)
            name = predicate.describe(name);
        return name;
    }

    private static <T> boolean hasComponent(ItemStack stack, DataComponentType<T> type, Optional<?> wanted) {
        return wanted.isPresent() ? wanted.get().equals(stack.get(type)) : !stack.has(type);
    }
}
