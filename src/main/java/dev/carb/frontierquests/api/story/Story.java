package dev.carb.frontierquests.api.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;

/**
 * The story of the pack, in chapters. The chapters are in order, numbered from 0; what each one holds is worked out
 * from the quests when the book is read ({@code QuestBook#chapterOf}, {@code missionOf}, {@code goalsOf},
 * {@code opensAt}).
 * <p>{@code partial}: the file does not have every chapter yet (they are written in blocks). Beyond the last chapter
 * written the rules of before hold, and the validator does not ask every giver to be opened by a chapter. Titles are
 * English; the translation keys are {@code story.<namespace>.chapter.<chapter id>} and
 * {@code story.<namespace>.mission.<mission id>}, with the namespace of the file.
 * <p>{@code moreToCome}: the story does not end with the last chapter of the file, the rest comes with an update. Who
 * closes the last chapter is told so by the chapter card, and reaches the next one when the file has it. Unlike
 * {@code partial} it changes no rule and no check.
 */
public record Story(boolean partial, boolean moreToCome, List<Chapter> chapters) {
    /** No story: no chapter, nothing changes for the quests. */
    public static final Story EMPTY = new Story(false, List.of());
    /** What {@code chapterOf} and {@code opensAt} answer for a quest or a giver outside the story. */
    public static final int NO_CHAPTER = -1;

    public static final Codec<Story> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("partial", false).forGetter(Story::partial),
            Codec.BOOL.optionalFieldOf("more_to_come", false).forGetter(Story::moreToCome),
            Chapter.CODEC.listOf().fieldOf("chapters").forGetter(Story::chapters)
    ).apply(i, Story::new));

    /** The JSON fields of the file; anything else is reported as a typo by the loader. */
    public static final Set<String> FIELDS = Set.of("partial", "more_to_come", "chapters");

    public Story {
        chapters = List.copyOf(chapters);
    }

    /** A story that ends with its last chapter. */
    public Story(boolean partial, List<Chapter> chapters) {
        this(partial, false, chapters);
    }

    public boolean isEmpty() {
        return chapters.isEmpty();
    }
}
