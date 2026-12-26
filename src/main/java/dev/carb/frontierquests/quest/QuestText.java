package dev.carb.frontierquests.quest;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.QuestVariant;

/**
 * Localizable quest text. The English is written in the quest itself; every text also has an automatic
 * translation key, {@code quest.<line namespace>.<quest id>.<field>} with slashes turned into dots (quest ids
 * are unique across the whole book, so the line is not part of it; for line {@code frontier:farmer}, quest
 * {@code farmer/seed_hunting}: {@code quest.frontier.farmer.seed_hunting.title}; also {@code subtitle}, {@code description} and
 * {@code task.<n>} for the custom title of task n, counting from 0, {@code task.<n>.hud} for its pinned line and
 * {@code variant.<variant id>.description} for a description variant). A resource pack or lang file that has the
 * key wins; otherwise the English is shown. The markup tags ({@code <hl>}, {@code <item:...>}) stay in the
 * raw string and are applied later, after the translation.
 */
public final class QuestText {
    public static final String FIELD_TITLE = "title";
    public static final String FIELD_SUBTITLE = "subtitle";
    /** The very short line shown for the quest in the pinned list (the HUD). */
    public static final String FIELD_HUD = "hud";
    public static final String FIELD_DESCRIPTION = "description";
    /** The answer that takes a quest of a choice ({@code choice_label}). */
    public static final String FIELD_CHOICE_LABEL = "choice_label";
    /** The curiosity the keeper of a collection tells about a piece on its shelf. */
    public static final String FIELD_FACT = "fact";
    /** Where the keeper of a collection says to look for a piece still missing from its shelf. */
    public static final String FIELD_HINT = "hint";

    private QuestText() {}

    /** The key prefix of a quest: {@code quest.<line namespace>.<quest id>}. */
    public static String base(ResourceLocation line, String questId) {
        return "quest." + line.getNamespace() + "." + questId.replace('/', '.');
    }

    /**
     * The key prefix of a choice ({@link dev.carb.frontierquests.api.quest.QuestChoice}): built like a quest's, from the
     * choice id ({@code smith/how_to_help} in line {@code mypack:wedding}: {@code quest.mypack.smith.how_to_help}),
     * with the fields {@code title}, {@code subtitle} and {@code description}.
     */
    public static String choiceBase(ResourceLocation line, String choiceId) {
        return base(line, choiceId);
    }

    public static String key(Quest quest, String field) {
        return field(base(quest.line(), quest.id()), field);
    }

    /** A field key under a key base (the client only has the base): {@code <base>.<field>}. */
    public static String field(String keyBase, String field) {
        return keyBase + "." + field;
    }

    /** The key of the custom title of task {@code index} under a key base. */
    public static String taskKey(String keyBase, int index) {
        return field(keyBase, "task." + index);
    }

    /** The key of the pinned-list line of task {@code index} under a key base. */
    public static String taskHudKey(String keyBase, int index) {
        return field(keyBase, "task." + index + "." + FIELD_HUD);
    }

    /** The key of the description of variant {@code variant} under a key base. */
    public static String variantDescriptionKey(String keyBase, String variant) {
        return field(keyBase, "variant." + variant + "." + FIELD_DESCRIPTION);
    }

    /**
     * Every automatic translation key of a quest with its English, in key order: title, subtitle, description
     * and the custom task titles and lines, the description variants; empty or absent fields are left out. A
     * resource pack can translate these keys.
     */
    public static java.util.SortedMap<String, String> translations(Quest quest) {
        java.util.SortedMap<String, String> out = new java.util.TreeMap<>();
        put(out, titleKey(quest), quest.title());
        put(out, subtitleKey(quest), quest.subtitle());
        put(out, descriptionKey(quest), quest.description());
        put(out, key(quest, FIELD_HUD), quest.hud());
        put(out, key(quest, FIELD_CHOICE_LABEL), quest.choiceLabel());
        put(out, key(quest, FIELD_FACT), quest.fact());
        put(out, key(quest, FIELD_HINT), quest.hint());
        for (QuestVariant variant : quest.variants())
            put(out, variantDescriptionKey(base(quest.line(), quest.id()), variant.id()), variant.description());
        for (int i = 0; i < quest.tasks().size(); i++) {
            int index = i;
            quest.tasks().get(i).title().ifPresent(t -> put(out, taskKey(quest, index), t));
            quest.tasks().get(i).hud().ifPresent(t -> put(out, taskHudKey(base(quest.line(), quest.id()), index), t));
        }
        return out;
    }

    private static void put(java.util.Map<String, String> out, String key, String english) {
        if (english != null && !english.isEmpty())
            out.put(key, english);
    }

    public static String titleKey(Quest quest) {
        return key(quest, FIELD_TITLE);
    }

    public static String subtitleKey(Quest quest) {
        return key(quest, FIELD_SUBTITLE);
    }

    public static String descriptionKey(Quest quest) {
        return key(quest, FIELD_DESCRIPTION);
    }

    public static String taskKey(Quest quest, int index) {
        return taskKey(base(quest.line(), quest.id()), index);
    }

    public static String lineTitleKey(ResourceLocation line) {
        return "questline." + line.getNamespace() + "." + line.getPath().replace('/', '.') + ".title";
    }

    public static MutableComponent title(Quest quest) {
        return text(titleKey(quest), quest.title());
    }

    public static MutableComponent subtitle(Quest quest) {
        return text(subtitleKey(quest), quest.subtitle());
    }

    public static MutableComponent description(Quest quest) {
        return text(descriptionKey(quest), quest.description());
    }

    /** The custom title of a task, if it has one. */
    public static Optional<MutableComponent> task(Quest quest, int index) {
        return quest.tasks().get(index).title().map(title -> text(taskKey(quest, index), title));
    }

    /** The custom title of a task with its {@code {count}} filled in, in the server's language (for commands). */
    public static Optional<MutableComponent> task(Quest quest, int index, long count) {
        return quest.tasks().get(index).title().map(title -> title.contains(dev.carb.frontierquests.api.text.Texts.COUNT)
                ? Component.literal(dev.carb.frontierquests.api.text.Texts.withCount(
                        dev.carb.frontierquests.api.text.Texts.translate(taskKey(quest, index), title), count))
                : text(taskKey(quest, index), title));
    }

    public static MutableComponent lineTitle(QuestLine line) {
        return text(lineTitleKey(line.id()), line.title());
    }

    /** The fallback is formatted like a translation, so a literal '%' is doubled. */
    private static MutableComponent text(String key, String english) {
        return Component.translatableWithFallback(key, english.replace("%", "%%"));
    }
}
