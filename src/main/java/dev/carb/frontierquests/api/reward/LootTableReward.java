package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import net.minecraft.resources.ResourceLocation;

/**
 * Rolls a loot table and gives the result.
 * <p>JSON fields: "table" (loot table id).
 */
public record LootTableReward(ResourceLocation table) implements RewardDef {
    public static final RewardType<LootTableReward> TYPE = new RewardType<>(FrontierQuests.id("loot_table"), RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("table").forGetter(LootTableReward::table)
    ).apply(i, LootTableReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }
}
