package dev.carb.frontierquests.api.text;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.locale.Language;

public final class Texts {
    private static final NumberFormat NUMBERS = NumberFormat.getIntegerInstance(Locale.US);
    private static final NumberFormat DOTTED = NumberFormat.getIntegerInstance(Locale.ITALY);

    public static final String COUNT = "{count}";

    private static volatile java.util.function.Supplier<String> storyLanguage = () -> "en_us";

    private Texts() {}

    public static void storyLanguage(java.util.function.Supplier<String> code) {
        storyLanguage = code;
    }

    public static synchronized String storyNumber(long n) {
        String code = storyLanguage.get();
        return code != null && code.startsWith("it") ? DOTTED.format(n) : NUMBERS.format(n);
    }

    public static String withCount(String text, long count) {
        if (text == null || !text.contains(COUNT))
            return text;
        return text.replace("*" + COUNT, "*" + count).replace(COUNT, storyNumber(count));
    }

    public static String translate(String key, String english) {
        Language language = Language.getInstance();
        return language.has(key) ? language.getOrDefault(key) : english;
    }

    public static synchronized String number(long n) {
        return NUMBERS.format(n);
    }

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
