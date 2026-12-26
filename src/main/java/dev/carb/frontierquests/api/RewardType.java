package dev.carb.frontierquests.api;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

/** A kind of reward: its id (the JSON {@code type}) and the codec of its fields. */
public record RewardType<R extends RewardDef>(ResourceLocation id, MapCodec<R> codec) {}
