package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.quest.Codecs;

/**
 * Experience points, or whole levels.
 * <p>JSON fields: "amount", "levels" (default false).
 */
public record XpReward(int amount, boolean levels) implements RewardDef {
    public static final RewardType<XpReward> TYPE = new RewardType<>(FrontierQuests.id("xp"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codecs.COUNT.fieldOf("amount").forGetter(XpReward::amount),
            Codec.BOOL.optionalFieldOf("levels", false).forGetter(XpReward::levels)
    ).apply(i, XpReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }
}
