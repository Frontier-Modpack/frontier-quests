package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.client.QuestHud;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

public final class HudNotes {
    public record Note(Component title, int color, List<Component> lines, boolean only) {}

    private static final Map<String, Note> NOTES = new LinkedHashMap<>();

    private HudNotes() {}

    public static void set(String id, Component title, int color, List<Component> lines) {
        set(id, title, color, lines, false);
    }

    public static void set(String id, Component title, int color, List<Component> lines, boolean only) {
        NOTES.put(id, new Note(title, color, List.copyOf(lines), only));
        QuestHud.invalidate();
    }

    public static void remove(String id) {
        if (NOTES.remove(id) != null) QuestHud.invalidate();
    }

    public static java.util.Optional<Note> only() {
        return NOTES.values().stream().filter(Note::only).findFirst();
    }

    public static List<Note> all() {
        return new ArrayList<>(NOTES.values());
    }
}
