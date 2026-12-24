package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.api.quest.Quest;
import net.minecraft.server.level.ServerPlayer;

public interface RewardDef {
    MapCodec<RewardDef> MAP_CODEC = QuestRegistries.REWARDS.codec().dispatchMap("type", RewardDef::type, RewardType::codec);
    Codec<RewardDef> CODEC = MAP_CODEC.codec();

    RewardType<?> type();

    default void validate(ValidationContext ctx) {}

    default void grant(ServerPlayer player, Quest quest) {}
}
