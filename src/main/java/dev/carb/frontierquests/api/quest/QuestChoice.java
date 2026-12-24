package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.match.ItemSpec;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public record QuestChoice(String id, String title, String subtitle, String description, Optional<ItemSpec> icon,
                          List<String> quests) {
    public static final Codec<QuestChoice> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(QuestChoice::id),
            Codec.STRING.fieldOf("title").forGetter(QuestChoice::title),
            Codec.STRING.optionalFieldOf("subtitle", "").forGetter(QuestChoice::subtitle),
            Codec.STRING.fieldOf("description").forGetter(QuestChoice::description),
            ItemSpec.CODEC.optionalFieldOf("icon").forGetter(QuestChoice::icon),
            Codecs.QUEST_ID_CODEC.listOf().fieldOf("quests").forGetter(QuestChoice::quests)
    ).apply(i, QuestChoice::new));

    public static final Set<String> FIELDS = Set.of("id", "title", "subtitle", "description", "icon", "quests");
}
