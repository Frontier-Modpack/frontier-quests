package dev.carb.frontierquests.api.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.List;
import java.util.Set;

/**
 * One mission of a chapter of the story ({@code frontier_story/story.json}): what the player does in any order with
 * the other missions of the chapter.
 * <p>{@code goals} are the quests that close the mission: once each is completed, or closed by a choice already made,
 * the mission is done. The mission also holds what the goals need first ({@code requires} in "all" mode and the quests
 * that earn a {@code requires_change}), unless an earlier chapter or mission holds it; the branches of a
 * {@code requires_any} stay side quests of their giver. {@code includes} names quests that belong to the mission
 * without closing it (with what they need). The id is unique in the story; the title is English, the translation key
 * is {@code story.<namespace>.mission.<id>} (see {@link Story}).
 */
public record Mission(String id, String title, List<String> goals, List<String> includes) {
    public static final Codec<Mission> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(Mission::id),
            Codec.STRING.fieldOf("title").forGetter(Mission::title),
            Codecs.QUEST_ID_CODEC.listOf().fieldOf("goals").forGetter(Mission::goals),
            Codecs.QUEST_ID_CODEC.listOf().optionalFieldOf("includes", List.of()).forGetter(Mission::includes)
    ).apply(i, Mission::new));

    /** The JSON fields of a mission; anything else is reported as a typo by the loader. */
    public static final Set<String> FIELDS = Set.of("id", "title", "goals", "includes");

    public Mission {
        goals = List.copyOf(goals);
        includes = List.copyOf(includes);
    }
}
