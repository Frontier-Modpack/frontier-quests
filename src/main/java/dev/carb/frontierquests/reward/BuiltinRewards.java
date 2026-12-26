package dev.carb.frontierquests.reward;

import dev.carb.frontierquests.api.QuestRegistries;
import dev.carb.frontierquests.api.reward.CommandReward;
import dev.carb.frontierquests.api.reward.ItemReward;
import dev.carb.frontierquests.api.reward.LootTableReward;
import dev.carb.frontierquests.api.reward.QuestReward;
import dev.carb.frontierquests.api.reward.TriggerReward;
import dev.carb.frontierquests.api.reward.UnlockReward;
import dev.carb.frontierquests.api.reward.XpReward;

/** The reward types of Frontier Quests. */
public final class BuiltinRewards {
    private BuiltinRewards() {}

    public static void register() {
        var rewards = QuestRegistries.REWARDS;
        rewards.register(ItemReward.TYPE);
        rewards.register(XpReward.TYPE);
        rewards.register(LootTableReward.TYPE);
        rewards.register(CommandReward.TYPE);
        rewards.register(UnlockReward.TYPE);
        rewards.register(TriggerReward.TYPE);
        rewards.register(QuestReward.TYPE);
    }
}
