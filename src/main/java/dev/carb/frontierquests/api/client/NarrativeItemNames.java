package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.api.text.Markup;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class NarrativeItemNames {
    private static volatile Supplier<String> storyLanguage = () -> "en_us";

    private NarrativeItemNames() {}

    public static void storyLanguage(Supplier<String> code) {
        storyLanguage = code;
        dev.carb.frontierquests.api.text.Texts.storyLanguage(code);
    }

    public static Component name(ItemStack stack) {
        return stack.getHoverName();
    }

    public static boolean authoredWords() {
        String story = storyLanguage.get();
        return story != null && story.equalsIgnoreCase(Minecraft.getInstance().getLanguageManager().getSelected());
    }

    public static final Markup.Context CONTEXT = new Markup.Context() {
        @Override
        public Component itemName(ItemStack stack) {
            return name(stack);
        }

        @Override
        public boolean authoredWords() {
            return NarrativeItemNames.authoredWords();
        }
    };
}
