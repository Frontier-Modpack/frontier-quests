package dev.carb.frontierquests.api.text;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.locale.Language;

/** Small text helpers shared by the quest views. */
public final class Texts {
    private static final NumberFormat NUMBERS = NumberFormat.getIntegerInstance(Locale.US);
    /** Thousands with a dot, as Italian writes them: 1.000. */
    private static final NumberFormat DOTTED = NumberFormat.getIntegerInstance(Locale.ITALY);

    /**
     * The quantity a task asks for, written in its title as {@code {count}} (also inside an item tag,
     * {@code <item:minecraft:hay_block*{count}>}) and replaced by the target the counter shows: in a {@code together}
     * quest the shared target, scaled by the colonists.
     */
    public static final String COUNT = "{count}";

    /** The code of the language the stories are read in; the client sets it with {@link #storyLanguage}. */
    private static volatile java.util.function.Supplier<String> storyLanguage = () -> "en_us";

    private Texts() {}

    /** Sets the supplier of the story language code (called by {@code NarrativeItemNames#storyLanguage}). */
    public static void storyLanguage(java.util.function.Supplier<String> code) {
        storyLanguage = code;
    }

    /** A number for a story text: 1,000 in English, 1.000 in Italian. */
    public static synchronized String storyNumber(long n) {
        String code = storyLanguage.get();
        return code != null && code.startsWith("it") ? DOTTED.format(n) : NUMBERS.format(n);
    }

    /**
     * Puts the task's {@code count} in place of {@link #COUNT}: plain digits inside an item tag ({@code *{count}}),
     * the story's own digit grouping in the sentence. A text without the placeholder comes back as it is.
     */
    public static String withCount(String text, long count) {
        if (text == null || !text.contains(COUNT))
            return text;
        return text.replace("*" + COUNT, "*" + count).replace(COUNT, storyNumber(count));
    }

    /**
     * A quest text in the player's language: the translation under {@code key} if there is one (a resource pack,
     * a lang file of another mod), else the English written in the quest. Markup is not applied here.
     */
    public static String translate(String key, String english) {
        Language language = Language.getInstance();
        return language.has(key) ? language.getOrDefault(key) : english;
    }

    /** 1000 as "1,000". */
    public static synchronized String number(long n) {
        return NUMBERS.format(n);
    }

    /** {@code freight/iron_ore} as "Freight Iron Ore": a readable stand-in for an id that has no name. */
    public static String prettify(String id) {
        int colon = id.indexOf(':');
        String path = colon < 0 ? id : id.substring(colon + 1);
        StringBuilder out = new StringBuilder(path.length());
        boolean upper = true;
        for (char c : path.toCharArray()) {
            if (c == '_' || c == '/' || c == '.') {
                out.append(' ');
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }
}
