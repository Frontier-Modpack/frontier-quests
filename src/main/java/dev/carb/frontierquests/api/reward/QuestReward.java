package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.quest.Codecs;

public record QuestReward(String id) implements RewardDef {
    public static final RewardType<QuestReward> TYPE = new RewardType<>(FrontierQuests.id("quest"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(QuestReward::id)
    ).apply(i, QuestReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.quest(id);
    }
}
