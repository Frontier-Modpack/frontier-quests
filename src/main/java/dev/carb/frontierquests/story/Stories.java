package dev.carb.frontierquests.story;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.story.Story;

public final class Stories {
    private record Loaded(Story story, String namespace) {}

    private static volatile Loaded loaded = new Loaded(Story.EMPTY, FrontierQuests.MODID);

    private Stories() {}

    public static Story story() {
        return loaded.story();
    }

    public static String namespace() {
        return loaded.namespace();
    }

    public static void set(Story newStory) {
        set(newStory, FrontierQuests.MODID);
    }

    public static void set(Story newStory, String namespace) {
        loaded = new Loaded(newStory, namespace);
    }

    public static String chapterKey(String chapterId) {
        return "story." + namespace() + ".chapter." + chapterId;
    }

    public static String missionKey(String missionId) {
        return "story." + namespace() + ".mission." + missionId;
    }
}
