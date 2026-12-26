package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;

/**
 * An extra test on an entity found by an {@code entity_at} task (for instance "a Create train carries a
 * player"). Other mods add their own through {@link QuestRegistries#CONDITIONS}.
 */
public interface ConditionDef {
    MapCodec<ConditionDef> MAP_CODEC = QuestRegistries.CONDITIONS.codec().dispatchMap("type", ConditionDef::type, ConditionType::codec);
    Codec<ConditionDef> CODEC = MAP_CODEC.codec();

    ConditionType<?> type();

    /** Whether the entity satisfies the condition. Called on the server thread. */
    boolean test(Entity entity);

    /** Whether the entity satisfies the condition for this player. Existing conditions remain entity-only. */
    default boolean test(Entity entity, ServerPlayer player) {
        return test(entity);
    }

    default void validate(ValidationContext ctx) {}
}
