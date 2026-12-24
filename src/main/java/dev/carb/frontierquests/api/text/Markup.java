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

public final class Markup {
    public static final int HIGHLIGHT = 0xF0C040;
    public static final int ITEM_COLOR = 0x8FD0FF;
    public static final int NPC_COLOR = 0xF2A65A;
    public static final int POS_COLOR = 0x9AE6A0;
    public static final int QUEST_COLOR = 0xC0A8FF;
    public static final String QUEST_LINK = "quest:";
    public static final String IMAGE_MARKER = "quest-image:";
    public static final ResourceLocation ICON_FONT = ResourceLocation.fromNamespaceAndPath("frontier_quests", "icon");
    public static final String ICON_GLYPH = "\uE000";
    public static final int ICON_WIDTH = 10;
    public static final ResourceLocation MARKS_FONT = ResourceLocation.fromNamespaceAndPath("frontier_quests", "marks");
    public static final String TOGETHER_GLYPH = "\uE100";

    public interface Context {
        Context NONE = new Context() {};

        @Nullable
        default Component npc(String id) {
            return null;
        }

        @Nullable
        default Component player() {
            return null;
        }

        @Nullable
        default Component questTitle(String id) {
            return null;
        }

        default boolean images() {
            return false;
        }

        default boolean icons() {
            return false;
        }

        @Nullable
        default Component itemName(ItemStack stack) {
            return null;
        }

        default boolean authoredWords() {
            return false;
        }
    }
    @FunctionalInterface
    public interface ZoneLinks {
        ZoneLinks NONE = (id, size) -> null;

        @Nullable
        ClickEvent click(String id, String size);
    }

    private static volatile ZoneLinks zoneLinks = ZoneLinks.NONE;

    public static void setZoneLinks(@Nullable ZoneLinks links) {
        zoneLinks = links == null ? ZoneLinks.NONE : links;
    }

    public static final net.minecraft.network.chat.TextColor ZONE_LINK_COLOR = net.minecraft.network.chat.TextColor.fromRgb(0x4FD6D0);

    public static final List<String> ZONE_SIZES = List.of("small", "medium", "large");

    private Markup() {}
    static ZoneLinks zoneLinks() {
        return zoneLinks;
    }

    public static MutableComponent parse(String text) {
        return parse(text, Context.NONE);
    }

    public static MutableComponent parse(String text, Context ctx) {
        return MarkupParser.parse(text, ctx);
    }

    public static MutableComponent parse(Component text, Context ctx) {
        MutableComponent out = Component.empty();
        text.visit((style, part) -> {
            out.append(Component.empty().withStyle(style).append(parse(part, ctx)));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    public static String strip(String text) {
        return parse(text, Context.NONE).getString();
    }

    public static Component itemName(ItemStack stack, int count) {
        return itemName(stack, count, false);
    }

    public static Component itemName(ItemStack stack, int count, boolean icon) {
        return MarkupLeaves.itemName(stack, count, icon, stack.getHoverName());
    }

    public static Component itemName(ItemStack stack, int count, Context ctx) {
        Component canonical = ctx.itemName(stack);
        return MarkupLeaves.itemName(stack, count, ctx.icons(), canonical == null ? stack.getHoverName() : canonical);
    }

    public static Component icon(ItemStack stack) {
        return Component.literal(ICON_GLYPH).withStyle(Style.EMPTY.withFont(ICON_FONT)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
    }

    public static boolean hasIcon(Component text) {
        return text.visit((style, part) -> ICON_FONT.equals(style.getFont()) && part.contains(ICON_GLYPH)
                ? Optional.of(Boolean.TRUE) : Optional.empty(), Style.EMPTY).isPresent();
    }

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
                continue;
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
