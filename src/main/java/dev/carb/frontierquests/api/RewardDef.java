package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.api.quest.Quest;
import net.minecraft.server.level.ServerPlayer;

/** What a quest gives when it is completed: the data of one reward. */
public interface RewardDef {
    MapCodec<RewardDef> MAP_CODEC = QuestRegistries.REWARDS.codec().dispatchMap("type", RewardDef::type, RewardType::codec);
    Codec<RewardDef> CODEC = MAP_CODEC.codec();

    RewardType<?> type();

    default void validate(ValidationContext ctx) {}

    /**
     * Gives this reward to the player. Called by the engine on the server thread, once for each time the quest's rewards are
     * given to a player (when the player completes the quest, or at login for a quest completed while away; for
     * {@code on_accept} rewards when the quest is accepted), in the order of the quest's reward list, for reward types other
     * than the built-in ones. Never held back for room in the inventory (only item rewards are): do that yourself. An
     * exception is logged and does not stop the other rewards. The default does nothing, for rewards a mod handles
     * itself (for example by listening to {@code QuestCompletedEvent}).
     *
     * @param player the player who gets the reward
     * @param quest  the quest that gives it
     */
    default void grant(ServerPlayer player, Quest quest) {}
}
