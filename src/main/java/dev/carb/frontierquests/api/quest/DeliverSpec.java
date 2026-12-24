package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record DeliverSpec(boolean consume) {
    public static final Codec<DeliverSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("consume", true).forGetter(DeliverSpec::consume)
    ).apply(i, DeliverSpec::new));
}
