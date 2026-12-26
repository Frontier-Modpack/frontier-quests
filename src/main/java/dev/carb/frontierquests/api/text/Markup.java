package dev.carb.frontierquests.api.text;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The text markup of quests: a small tag language turned into {@link Component}s. Applied <em>after</em> the
 * translation, on the client (the server does not know the player's language), so it works on translated texts
 * too; on the server (chat, logs) the English text is parsed directly.
 * <p>
 * Supported tags (each with an example):
 * <ul>
 * <li>{@code <hl>text</hl>}: accent colour.</li>
 * <li>{@code <b>text</b>}, {@code <i>text</i>}, {@code <u>text</u>}: bold, italic, underline; they add up.</li>
 * <li>{@code <color:#c08040>text</color>}: any colour name or hex value; the innermost colour wins.</li>
 * <li>{@code <item:minecraft:carrot>}, {@code <item:minecraft:carrot*8>}: the item's name (with a count); hovering
 * shows the item.</li>
 * <li>{@code <item:minecraft:carrot|carrots>}: the same with other words in place of the name (plurals...); just the
 *     words if the item is missing (a mod not installed).</li>
 * <li>{@code <tag:#c:ingots/iron>}: the first item of the tag, shown like an item.</li>
 * <li>{@code <npc:giver_id>}: the quest giver's display name (from the {@link Context}).</li>
 * <li>{@code <player>}: the reader's own name, so a townsfolk can call the player by name ("friend" if unknown).</li>
 * <li>{@code <pos:10,64,-20>}: coordinates; a click copies them.</li>
 * <li>{@code <key:key.sneak>}: the key as the player set it.</li>
 * <li>{@code <weight:16>}: a catch weight in ounces, shown in the reader's chosen units.</li>
 * <li>{@code <area:5000>}: a land area in square blocks, shown in the reader's chosen units.</li>
 * <li>{@code <quest:quest_id>}: the quest's title; a click opens it in the journal.</li>
 * <li>{@code <image:frontier_quests:textures/quests/name.png>}: a block illustration in descriptions (omitted in
 * plain text).</li>
 * <li>{@code <together>}: the journal's badge of a quest done all together, inline ({@link #MARKS_FONT}).</li>
 * <li>{@code <zone:id>words</zone>}, {@code <zone:id:large>words</zone>}: bold words that open the map on an area
 *     (size {@code small}, {@code medium} or {@code large}; see {@link ZoneLinks}).</li>
 * </ul>
 * Anything that is not a well formed known tag (unknown names, unknown items, a stray closing tag, a '&lt;' with
 * no '&gt;') stays plain text; the parser never throws. Tags left open are closed at the end.
 * <p>
 * Items carry a {@code SHOW_ITEM} hover (our screens turn a click into the recipe viewer); quest links carry a
 * {@code CHANGE_PAGE} click whose value starts with {@link #QUEST_LINK} (inert anywhere that does not know it).
 * Zones carry whatever click the installed {@link ZoneLinks} gives (none by default: then they are only bold).
 * <p>
 * The scanner is {@link MarkupParser}; the tags that make a piece of text of their own are in {@link MarkupLeaves}.
 */
public final class Markup {
    /** Colour of highlighted words. */
    public static final int HIGHLIGHT = 0xF0C040;
    /** Colour of item names. */
    public static final int ITEM_COLOR = 0x8FD0FF;
    /** Colour of character names. */
    public static final int NPC_COLOR = 0xF2A65A;
    /** Colour of places. */
    public static final int POS_COLOR = 0x9AE6A0;
    /** Colour of quest names. */
    public static final int QUEST_COLOR = 0xC0A8FF;
    /** Prefix of the {@code CHANGE_PAGE} click value of a quest link; the quest id follows. */
    public static final String QUEST_LINK = "quest:";
    /** Internal marker consumed by the illustrated description renderer. */
    public static final String IMAGE_MARKER = "quest-image:";
    /** The font of the icon placeholder: one invisible glyph, {@link #ICON_WIDTH} px wide ({@code assets/frontier_quests/font/icon.json}). */
    public static final ResourceLocation ICON_FONT = ResourceLocation.fromNamespaceAndPath("frontier_quests", "icon");
    /** Private-use glyph reserved for an item icon. */
    public static final String ICON_GLYPH = "\uE000";
    /** Width in pixels of an icon glyph. */
    public static final int ICON_WIDTH = 10;
    /**
     * The font of the inline badges: the journal's sprites as glyphs ({@code assets/frontier_quests/font/marks.json}), so a
     * text can show the same mark the journal draws.
     */
    public static final ResourceLocation MARKS_FONT = ResourceLocation.fromNamespaceAndPath("frontier_quests", "marks");
    /** Private-use glyph for the shared-quest mark. */
    public static final String TOGETHER_GLYPH = "\uE100";

    /** What the markup needs to know that is not in the text. */
    public interface Context {
        /** No names known: ids are shown as they are. */
        Context NONE = new Context() {};

        /** The display name of a quest giver, or null if unknown. */
        @Nullable
        default Component npc(String id) {
            return null;
        }

        /** The name of the player reading the text, or null if unknown (server side, logs). */
        @Nullable
        default Component player() {
            return null;
        }

        /** The title of a quest, or null if unknown. */
        @Nullable
        default Component questTitle(String id) {
            return null;
        }

        /** Description renderers consume image markers; chat, HUD and logs omit illustrations. */
        default boolean images() {
            return false;
        }

        /**
         * Whether an {@code <item>} gets an icon placeholder before its name (a space {@link #ICON_FONT} glyph the
         * screen draws the item over); only the quest pages of the client ask for it, anything that reads the text
         * as a string must not.
         */
        default boolean icons() {
            return false;
        }

        /**
         * Item name for narrative references (the client's Minecraft name); null keeps the ordinary name or the
         * authored {@code |words}.
         */
        @Nullable
        default Component itemName(ItemStack stack) {
            return null;
        }

        /**
         * With an {@link #itemName} policy: whether the authored {@code |words} win over that name. The words are
         * written in the language of the story text, so a narrative context shows them only when Minecraft's
         * language is that same language (otherwise the reader would get words of one language inside a name list
         * of another).
         */
        default boolean authoredWords() {
            return false;
        }
    }
    /**
     * Where a {@code <zone>} leads. Frontier Quests knows no map: a mod that does
     * installs one with {@link #setZoneLinks}; without it, or when it answers null (no such zone), the words are only
     * bold. Called on whatever thread parses the text (the server thread too, in singleplayer).
     */
    @FunctionalInterface
    public interface ZoneLinks {
        ZoneLinks NONE = (id, size) -> null;

        /** The click for the zone with this id at this size ({@code small}, {@code medium} or {@code large}), or null. */
        @Nullable
        ClickEvent click(String id, String size);
    }

    private static volatile ZoneLinks zoneLinks = ZoneLinks.NONE;

    /** Installs the map behind {@code <zone>} tags; null puts back {@link ZoneLinks#NONE}. */
    public static void setZoneLinks(@Nullable ZoneLinks links) {
        zoneLinks = links == null ? ZoneLinks.NONE : links;
    }

    /** Words of a zone link that opens the map: bright teal, readable on the dark diary, the chat and the dialogue window. */
    public static final net.minecraft.network.chat.TextColor ZONE_LINK_COLOR = net.minecraft.network.chat.TextColor.fromRgb(0x4FD6D0);

    /** The sizes a {@code <zone:id:size>} can ask for; {@code medium} when none is written. */
    public static final List<String> ZONE_SIZES = List.of("small", "medium", "large");

    private Markup() {}
    /** The installed zone links, for the parser. */
    static ZoneLinks zoneLinks() {
        return zoneLinks;
    }

    /** Parses a text with {@link Context#NONE}. */
    /** Parses markup text into a styled component, resolving tags through the context. */
    public static MutableComponent parse(String text) {
        return parse(text, Context.NONE);
    }

    /** Parses markup text into a styled component, resolving tags through the context. */
    public static MutableComponent parse(String text, Context ctx) {
        return MarkupParser.parse(text, ctx);
    }

    /** Resolves translated component segments before parsing their markup, keeping existing styles and hovers. */
    /** Parses markup text into a styled component, resolving tags through the context. */
    public static MutableComponent parse(Component text, Context ctx) {
        MutableComponent out = Component.empty();
        text.visit((style, part) -> {
            out.append(Component.empty().withStyle(style).append(parse(part, ctx)));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** The text without its tags, as the plain string the markup reads as. */
    public static String strip(String text) {
        return parse(text, Context.NONE).getString();
    }

    /** An item's name, with a count in front if more than one, coloured, with the item as its hover. */
    public static Component itemName(ItemStack stack, int count) {
        return itemName(stack, count, false);
    }

    /** As {@link #itemName(ItemStack, int)}; {@code icon}: with the placeholder glyph for the item's icon in front. */
    public static Component itemName(ItemStack stack, int count, boolean icon) {
        return MarkupLeaves.itemName(stack, count, icon, stack.getHoverName());
    }

    /** An item reference using the narrative context's canonical name, when provided. */
    public static Component itemName(ItemStack stack, int count, Context ctx) {
        Component canonical = ctx.itemName(stack);
        return MarkupLeaves.itemName(stack, count, ctx.icons(), canonical == null ? stack.getHoverName() : canonical);
    }

    /** The icon placeholder alone, carrying its item (the screens that draw icons put the item over it). */
    public static Component icon(ItemStack stack) {
        return Component.literal(ICON_GLYPH).withStyle(Style.EMPTY.withFont(ICON_FONT)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
    }

    /** Whether a text has an icon placeholder somewhere. */
    public static boolean hasIcon(Component text) {
        return text.visit((style, part) -> ICON_FONT.equals(style.getFont()) && part.contains(ICON_GLYPH)
                ? Optional.of(Boolean.TRUE) : Optional.empty(), Style.EMPTY).isPresent();
    }

    /**
     * The first plain mention of an item's name in a raw text, turned into an {@code <item>} tag so it gets its icon:
     * "Bring the farmer 16 carrots you grew" with Carrot becomes "Bring the farmer 16 &lt;item:minecraft:carrot|carrots&gt; you
     * grew". Case does not matter and the rest of the word comes along (plurals). Null if the name is not there, outside
     * the tags, or if the text already has an {@code <item>} of its own.
     */
    @Nullable
    public static String markMention(String raw, ItemStack stack) {
        if (stack.isEmpty() || raw.contains("<item:"))
            return null;
        String name = stack.getHoverName().getString().toLowerCase(java.util.Locale.ROOT);
        if (name.isBlank())
            return null;
        String lower = raw.toLowerCase(java.util.Locale.ROOT);
        for (int at = lower.indexOf(name); at >= 0; at = lower.indexOf(name, at + 1)) {
            if (at > 0 && Character.isLetterOrDigit(lower.charAt(at - 1)))
                continue;
            if (raw.lastIndexOf('<', at) > raw.lastIndexOf('>', at))
                continue; // inside a tag
            int end = at + name.length();
            while (end < raw.length() && Character.isLetter(raw.charAt(end)))
                end++;
            String words = raw.substring(at, end);
            if (words.indexOf('<') >= 0 || words.indexOf('>') >= 0 || words.indexOf('|') >= 0)
                return null;
            return raw.substring(0, at) + "<item:" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + words + ">" + raw.substring(end);
        }
        return null;
    }
}
