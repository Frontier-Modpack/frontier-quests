package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemSpec;
import dev.carb.frontierquests.api.quest.Codecs;

/**
 * Gives items; a full inventory drops them at the player's feet.
 * <p>JSON fields: "item" (item spec), "count" (default 1).
 */
public record ItemReward(ItemSpec item, int count) implements RewardDef {
    public static final RewardType<ItemReward> TYPE = new RewardType<>(FrontierQuests.id("item"), RecordCodecBuilder.mapCodec(i -> i.group(
            ItemSpec.CODEC.fieldOf("item").forGetter(ItemReward::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(ItemReward::count)
    ).apply(i, ItemReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.item(item.id());
    }
}
