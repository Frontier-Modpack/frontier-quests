package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.api.text.Markup;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Item names for {@code <item>} references in narrative text (quests, journal, dialogue): the name in Minecraft's
 * language of the client, as in the inventory. The authored {@code |words} are shown instead only when Minecraft's
 * language is the language the story text is read in.
 */
public final class NarrativeItemNames {
    /** The code of the language the stories are read in ({@code en_us}, {@code it_it}); the content's mod sets it. */
    private static volatile Supplier<String> storyLanguage = () -> "en_us";

    private NarrativeItemNames() {}

    /** Sets the supplier of the story language code; the host mod calls it once at client setup. */
    public static void storyLanguage(Supplier<String> code) {
        storyLanguage = code;
        dev.carb.frontierquests.api.text.Texts.storyLanguage(code);
    }

    /** The display name of an item for narrative text. */
    public static Component name(ItemStack stack) {
        return stack.getHoverName();
    }

    /** True when Minecraft's language and the story language are the same, so {@code |words} read naturally. */
    public static boolean authoredWords() {
        String story = storyLanguage.get();
        return story != null && story.equalsIgnoreCase(Minecraft.getInstance().getLanguageManager().getSelected());
    }

    /** A narrative context with no other tags: names in the client's language, words by {@link #authoredWords()}. */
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
