package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.match.ItemSpec;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import net.minecraft.world.entity.EntityType;

/** An item the mobs of a type leave, with this chance, only while the quest is active. */
public record QuestDrop(RegistryMatcher<EntityType<?>> entity, ItemSpec item, double chance, int count) {
    public static final Codec<QuestDrop> CODEC = RecordCodecBuilder.create(i -> i.group(
            RegistryMatcher.ENTITY.fieldOf("entity").forGetter(QuestDrop::entity),
            ItemSpec.CODEC.fieldOf("item").forGetter(QuestDrop::item),
            Codec.DOUBLE.optionalFieldOf("chance", 1.0).forGetter(QuestDrop::chance),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(QuestDrop::count)
    ).apply(i, QuestDrop::new));
}
