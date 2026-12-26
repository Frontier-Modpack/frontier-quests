package dev.carb.frontierquests.api.match;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * A kind of extra item condition that item matchers and deliver tasks can carry ({@code "predicates": [...]}).
 * Another mod registers its own in {@link dev.carb.frontierquests.api.QuestRegistries#ITEM_PREDICATES} from its
 * mod constructor or common setup, on both sides: predicates travel to the client so that carried counts use the
 * same filter there.
 *
 * @param id    the type's id, the {@code type} field of the JSON object
 * @param codec the type's own fields
 */
public record ItemPredicateType<P extends ItemPredicate>(ResourceLocation id, MapCodec<P> codec) {}
