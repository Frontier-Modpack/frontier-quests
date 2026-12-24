package dev.carb.frontierquests.quest;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.QuestVariant;

public final class QuestText {
    public static final String FIELD_TITLE = "title";
    public static final String FIELD_SUBTITLE = "subtitle";
    public static final String FIELD_HUD = "hud";
    public static final String FIELD_DESCRIPTION = "description";
    public static final String FIELD_CHOICE_LABEL = "choice_label";
    public static final String FIELD_FACT = "fact";
    public static final String FIELD_HINT = "hint";

    private QuestText() {}

    public static String base(ResourceLocation line, String questId) {
        return "quest." + line.getNamespace() + "." + questId.replace('/', '.');
    }

    public static String choiceBase(ResourceLocation line, String choiceId) {
        return base(line, choiceId);
    }

    public static String key(Quest quest, String field) {
        return field(base(quest.line(), quest.id()), field);
    }

    public static String field(String keyBase, String field) {
        return keyBase + "." + field;
    }

    public static String taskKey(String keyBase, int index) {
        return field(keyBase, "task." + index);
    }

    public static String taskHudKey(String keyBase, int index) {
        return field(keyBase, "task." + index + "." + FIELD_HUD);
    }

    public static String variantDescriptionKey(String keyBase, String variant) {
        return field(keyBase, "variant." + variant + "." + FIELD_DESCRIPTION);
    }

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

    public static Optional<MutableComponent> task(Quest quest, int index) {
        return quest.tasks().get(index).title().map(title -> text(taskKey(quest, index), title));
    }

    public static Optional<MutableComponent> task(Quest quest, int index, long count) {
        return quest.tasks().get(index).title().map(title -> title.contains(dev.carb.frontierquests.api.text.Texts.COUNT)
                ? Component.literal(dev.carb.frontierquests.api.text.Texts.withCount(
                        dev.carb.frontierquests.api.text.Texts.translate(taskKey(quest, index), title), count))
                : text(taskKey(quest, index), title));
    }

    public static MutableComponent lineTitle(QuestLine line) {
        return text(lineTitleKey(line.id()), line.title());
    }

    private static MutableComponent text(String key, String english) {
        return Component.translatableWithFallback(key, english.replace("%", "%%"));
    }
}
