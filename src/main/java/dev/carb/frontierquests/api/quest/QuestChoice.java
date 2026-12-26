package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.match.ItemSpec;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A choice of a quest line ({@code choices} in the line's file): quests of one giver that exclude each other, offered as
 * <em>one</em> offer. While at least two of them are new offers of that giver, the talk shows the choice once, with its own
 * {@code title}, {@code subtitle} and {@code description} (the dilemma, in the giver's voice) and one answer per quest,
 * the quest's {@code choice_label}; an answer accepts its quest, and {@code excludes} closes the others as before.
 * With a single one of them offered it is an offer like the others. The texts translate like a quest's, under
 * {@code quest.<line namespace>.<choice id>} (see {@link dev.carb.frontierquests.quest.QuestText#choiceBase}).
 */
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

    /** The JSON fields of a choice; anything else is reported as a typo by the loader. */
    public static final Set<String> FIELDS = Set.of("id", "title", "subtitle", "description", "icon", "quests");
}
