package dev.carb.frontierquests.api;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

public record ConditionType<C extends ConditionDef>(ResourceLocation id, MapCodec<C> codec) {}
