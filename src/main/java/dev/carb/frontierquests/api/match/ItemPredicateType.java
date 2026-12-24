package dev.carb.frontierquests.api.match;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

public record ItemPredicateType<P extends ItemPredicate>(ResourceLocation id, MapCodec<P> codec) {}
