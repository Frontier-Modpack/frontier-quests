package dev.carb.frontierquests.story;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.story.Story;

/** The loaded story: one volatile reference, swapped whole on every reload (like {@link dev.carb.frontierquests.quest.Quests}). */
public final class Stories {
    private record Loaded(Story story, String namespace) {}

    private static volatile Loaded loaded = new Loaded(Story.EMPTY, FrontierQuests.MODID);

    private Stories() {}

    public static Story story() {
        return loaded.story();
    }

    /** The namespace of the story file: the translation keys of its titles have it ({@code story.<namespace>.chapter.<id>}). */
    public static String namespace() {
        return loaded.namespace();
    }

    /** Swaps the story (game tests that need a story of their own): its titles are read under {@code frontier_quests}. */
    public static void set(Story newStory) {
        set(newStory, FrontierQuests.MODID);
    }

    /** Swaps the story and the namespace of its file: the loader on every reload. */
    public static void set(Story newStory, String namespace) {
        loaded = new Loaded(newStory, namespace);
    }

    /** The translation key of a chapter's title. */
    public static String chapterKey(String chapterId) {
        return "story." + namespace() + ".chapter." + chapterId;
    }

    /** The translation key of a mission's title. */
    public static String missionKey(String missionId) {
        return "story." + namespace() + ".mission." + missionId;
    }
}
