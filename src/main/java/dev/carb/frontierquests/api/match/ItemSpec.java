package dev.carb.frontierquests.api.match;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record ItemSpec(ResourceLocation id, DataComponentPatch components) {
    private static final Codec<ItemSpec> OBJECT = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(ItemSpec::id),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(ItemSpec::components)
    ).apply(i, ItemSpec::new));

    public static final Codec<ItemSpec> CODEC = Codec.either(OBJECT, ResourceLocation.CODEC).xmap(
            e -> e.map(spec -> spec, id -> new ItemSpec(id, DataComponentPatch.EMPTY)),
            spec -> spec.components.isEmpty() ? Either.right(spec.id) : Either.left(spec));

    public ItemSpec(ResourceLocation id) {
        this(id, DataComponentPatch.EMPTY);
    }

    public ItemStack toStack(int count) {
        return BuiltInRegistries.ITEM.getHolder(id).map(h -> new ItemStack(h, count, components)).orElse(ItemStack.EMPTY);
    }

    public boolean exists() {
        return BuiltInRegistries.ITEM.containsKey(id);
    }
}
