package dev.carb.frontierquests.api.match;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * "This registry entry, or any entry of this tag": {@code "minecraft:oak_log"} or {@code "#minecraft:logs"} in
 * JSON. Holds the id and not the entry, so a quest that names an item of a mod that is not installed still
 * loads (and never matches); the validator warns about it.
 */
public record RegistryMatcher<T>(ResourceKey<? extends Registry<T>> registry, @Nullable ResourceLocation id,
                                 @Nullable TagKey<T> tag) {
    public static final Codec<RegistryMatcher<Block>> BLOCK = codec(Registries.BLOCK);
    public static final Codec<RegistryMatcher<EntityType<?>>> ENTITY = codec(Registries.ENTITY_TYPE);
    public static final Codec<RegistryMatcher<Item>> ITEM = codec(Registries.ITEM);

    public RegistryMatcher {
        if ((id == null) == (tag == null))
            throw new IllegalArgumentException("a matcher has an id or a tag");
    }

    public static <T> RegistryMatcher<T> of(ResourceKey<? extends Registry<T>> registry, ResourceLocation id) {
        return new RegistryMatcher<>(registry, id, null);
    }

    public static <T> RegistryMatcher<T> ofTag(ResourceKey<? extends Registry<T>> registry, ResourceLocation tag) {
        return new RegistryMatcher<>(registry, null, TagKey.create(registry, tag));
    }

    public static <T> Codec<RegistryMatcher<T>> codec(ResourceKey<? extends Registry<T>> registry) {
        return Codec.STRING.comapFlatMap(s -> {
            boolean isTag = s.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(isTag ? s.substring(1) : s);
            if (id == null)
                return DataResult.error(() -> "Not a valid id" + (isTag ? " for a tag" : "") + ": '" + s + "'");
            return DataResult.success(isTag ? ofTag(registry, id) : of(registry, id));
        }, RegistryMatcher::toString);
    }

    public boolean isTag() {
        return tag != null;
    }

    public boolean matches(Holder<T> holder) {
        return tag != null ? holder.is(tag) : holder.is(id);
    }

    /** Whether the named entry exists; a tag counts as existing (tags are not loaded when quests are). */
    public boolean exists() {
        if (tag != null)
            return true;
        return BuiltInRegistries.REGISTRY.getOptional(registry.location())
                .map(r -> r.containsKey(id)).orElse(true);
    }

    /** The JSON string form: the id, or {@code #tag}. */
    @Override
    public String toString() {
        return tag != null ? "#" + tag.location() : id.toString();
    }
}
