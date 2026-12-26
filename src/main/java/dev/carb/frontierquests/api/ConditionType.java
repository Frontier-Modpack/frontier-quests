package dev.carb.frontierquests.api;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

/** A kind of condition: its id (the JSON {@code type}) and the codec of its fields. */
public record ConditionType<C extends ConditionDef>(ResourceLocation id, MapCodec<C> codec) {}
