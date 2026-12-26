package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The story part of a player's journal: the chapter reached, its missions with the
 * quests the player has under way for each and the people who have the next step for him, and the chapters already
 * closed, each with its missions and the quests the player completed in them (to read again). Never a chapter after
 * the one reached, never a step held back: a mission shows only what is
 * under way and who offers its yellow quest now. Titles travel as a translation key and the English of the story file;
 * the client reads them in the language of the stories.
 *
 * @param number  the chapter reached, from 0 (the prologue); {@code -1}: no story file, the journal is as before
 * @param chapter the chapter reached; {@link Title#NONE} past the last chapter written
 * @param parts   the missions of the chapter reached in order, then missions of earlier chapters that still have
 *                something under way or offered, then a last part without a title for the rest
 * @param past    the chapters closed, in order, each with its missions
 */
public record StoryView(int number, Title chapter, List<Part> parts, List<Past> past) {
    /** No story file: nothing to show. */
    public static final StoryView NONE = new StoryView(-1, Title.NONE, List.of(), List.of());

    public StoryView {
        parts = List.copyOf(parts);
        past = List.copyOf(past);
    }

    /** Whether the pack has a story file: the journal then has its story part. */
    public boolean present() {
        return number >= 0;
    }

    /** Past the last chapter written in a story file written in blocks. */
    public boolean beyondWritten() {
        return present() && chapter.key().isEmpty();
    }

    /** A chapter or mission title: its number (chapters only), translation key and English. */
    public record Title(int number, String key, String english) {
        public static final Title NONE = new Title(-1, "", "");
        public static final StreamCodec<RegistryFriendlyByteBuf, Title> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, t -> t.number + 1,
                ByteBufCodecs.STRING_UTF8, Title::key,
                ByteBufCodecs.STRING_UTF8, Title::english,
                (n, key, english) -> new Title(n - 1, key, english));
    }

    /**
     * One mission: its title ({@link Title#NONE} for the last part, which has the missions of the story that belong to
     * no mission shown), whether all its goals are settled, the quests under way, or offered on the
     * journal by a giver with no NPC, that belong to it and, in the chapter
     * reached, then the ones of it completed (their ids, pages in the journal) and the givers who offer its
     * yellow quest now (their ids, never the quest).
     */
    public record Part(Title title, boolean done, List<String> quests, List<String> givers) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Part> CODEC = StreamCodec.composite(
                Title.CODEC, Part::title,
                ByteBufCodecs.BOOL, Part::done,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256)), Part::quests,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), Part::givers,
                Part::new);

        public Part {
            quests = List.copyOf(quests);
            givers = List.copyOf(givers);
        }
    }

    /**
     * A chapter closed: its title and its missions, each a {@link Part} whose {@code quests} are the quests of that
     * mission the player completed (pages in the journal), in the order of the story, and without givers.
     */
    public record Past(Title title, List<Part> missions) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Past> CODEC = StreamCodec.composite(
                Title.CODEC, Past::title,
                Part.CODEC.apply(ByteBufCodecs.list(64)), Past::missions,
                Past::new);

        public Past {
            missions = List.copyOf(missions);
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StoryView> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, v -> v.number + 1,
            Title.CODEC, StoryView::chapter,
            Part.CODEC.apply(ByteBufCodecs.list(64)), StoryView::parts,
            Past.CODEC.apply(ByteBufCodecs.list(256)), StoryView::past,
            (n, chapter, parts, past) -> new StoryView(n - 1, chapter, parts, past));
}
