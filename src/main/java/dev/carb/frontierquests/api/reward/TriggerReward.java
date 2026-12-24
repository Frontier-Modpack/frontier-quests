package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import net.minecraft.resources.ResourceLocation;

public record TriggerReward(ResourceLocation id) implements RewardDef {
    public static final RewardType<TriggerReward> TYPE = new RewardType<>(FrontierQuests.id("trigger"), RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(TriggerReward::id)
    ).apply(i, TriggerReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }
}
