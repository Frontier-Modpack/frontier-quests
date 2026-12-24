package dev.carb.frontierquests.api;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

public record RewardType<R extends RewardDef>(ResourceLocation id, MapCodec<R> codec) {}
