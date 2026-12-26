package dev.carb.frontierquests.api;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;

/** A kind of task: its id (the JSON {@code type}) and the codec of its fields. */
public record TaskType<T extends TaskDef>(ResourceLocation id, MapCodec<T> codec) {}
