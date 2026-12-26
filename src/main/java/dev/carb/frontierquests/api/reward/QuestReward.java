package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.quest.Codecs;

/**
 * Starts another quest for the one who completed this one, as if it were accepted at once: ACTIVE, its
 * {@code on_accept} items given, pinned and announced. Nothing happens if the owner has it ACTIVE or COMPLETED
 * already. The target must exist in the book (checked by the validator).
 * <p>JSON fields: "id" (quest id).
 */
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
