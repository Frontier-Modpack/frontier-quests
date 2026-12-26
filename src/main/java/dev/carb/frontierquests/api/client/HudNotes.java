package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.client.QuestHud;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

/**
 * Notes another mod pins at the top of the Journal on the screen, above the quests: a title and a few short lines,
 * kept until removed. Setting or removing
 * one lays the list out again once; nothing is asked per frame. A note set {@code only} replaces the quests on the
 * screen while it is there, and
 * takes the place of the quests in the open Journal too.
 * Client only, client thread.
 */
public final class HudNotes {
    /** One note: its title, drawn in {@code color}, and its lines (already in the client's language when drawn). */
    public record Note(Component title, int color, List<Component> lines, boolean only) {}

    private static final Map<String, Note> NOTES = new LinkedHashMap<>();

    private HudNotes() {}

    /** Puts (or replaces) the note under {@code id}. */
    public static void set(String id, Component title, int color, List<Component> lines) {
        set(id, title, color, lines, false);
    }

    /** As above; with {@code only} the quests are left off the screen while the note is there. */
    public static void set(String id, Component title, int color, List<Component> lines, boolean only) {
        NOTES.put(id, new Note(title, color, List.copyOf(lines), only));
        QuestHud.invalidate();
    }

    /** Takes the note under {@code id} away, if there is one. */
    public static void remove(String id) {
        if (NOTES.remove(id) != null) QuestHud.invalidate();
    }

    /** The first note set {@code only}, if any: what the Journal shows instead of its quests. */
    public static java.util.Optional<Note> only() {
        return NOTES.values().stream().filter(Note::only).findFirst();
    }

    /** The notes, in the order they were first set. */
    public static List<Note> all() {
        return new ArrayList<>(NOTES.values());
    }
}
