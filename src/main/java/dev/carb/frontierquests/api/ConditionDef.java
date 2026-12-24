package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;

public interface ConditionDef {
    MapCodec<ConditionDef> MAP_CODEC = QuestRegistries.CONDITIONS.codec().dispatchMap("type", ConditionDef::type, ConditionType::codec);
    Codec<ConditionDef> CODEC = MAP_CODEC.codec();

    ConditionType<?> type();

    boolean test(Entity entity);

    default boolean test(Entity entity, ServerPlayer player) {
        return test(entity);
    }

    default void validate(ValidationContext ctx) {}
}
