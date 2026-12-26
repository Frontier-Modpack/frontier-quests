package dev.carb.frontierquests.api.text;

import static dev.carb.frontierquests.api.text.Markup.HIGHLIGHT;
import static dev.carb.frontierquests.api.text.Markup.IMAGE_MARKER;
import static dev.carb.frontierquests.api.text.Markup.MARKS_FONT;
import static dev.carb.frontierquests.api.text.Markup.TOGETHER_GLYPH;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The scanner behind {@link Markup#parse}: walks the text, keeps the stack of open formatting tags and appends styled
 * runs to the output. Formatting tags ({@code hl b i u color zone}) live here; the tags that produce a piece of text
 * of their own ({@code item tag npc pos key quest weight area}) are built by {@link MarkupLeaves}.
 * Never throws: anything that is not a well formed known tag stays plain text.
 */
final class MarkupParser {
    private static final int MAX_TAG = 120;

    /** An open formatting tag; a zone carries its click (null when the map does not know it). */
    private record Open(String name, @Nullable TextColor color, @Nullable ClickEvent click) {
        Open(String name, @Nullable TextColor color) {
            this(name, color, null);
        }
    }

    private final Markup.Context ctx;
    private final MutableComponent out = Component.empty();
    private final List<Open> open = new ArrayList<>();
    private final StringBuilder plain = new StringBuilder();

    private MarkupParser(Markup.Context ctx) {
        this.ctx = ctx;
    }

    static MutableComponent parse(String text, Markup.Context ctx) {
        MarkupParser parser = new MarkupParser(ctx);
        if (text != null && !text.isEmpty())
            parser.scan(text);
        return parser.out;
    }

    private void scan(String text) {
        int i = 0;
        int n = text.length();
        while (i < n) {
            int lt = text.indexOf('<', i);
            if (lt < 0) {
                plain.append(text, i, n);
                break;
            }
            plain.append(text, i, lt);
            int gt = text.indexOf('>', lt + 1);
            int next = text.indexOf('<', lt + 1);
            if (gt < 0 || gt - lt > MAX_TAG || (next >= 0 && next < gt)) {
                plain.append('<');
                i = lt + 1;
                continue;
            }
            String body = text.substring(lt + 1, gt);
            if (applyTag(body)) {
                i = gt + 1;
            } else {
                plain.append('<');
                i = lt + 1;
            }
        }
        flush();
    }

    /** Handles the text between '<' and '>'; false if it is not a well formed known tag (it then stays plain text). */
    private boolean applyTag(String body) {
        if (body.isEmpty())
            return false;
        if (body.charAt(0) == '/')
            return closeTag(body.substring(1));
        int colon = body.indexOf(':');
        String name = colon < 0 ? body : body.substring(0, colon);
        String arg = colon < 0 ? null : body.substring(colon + 1);
        switch (name) {
            case "hl" -> {
                return arg == null && openTag("hl", TextColor.fromRgb(HIGHLIGHT));
            }
            case "b", "i", "u" -> {
                return arg == null && openTag(name, null);
            }
            case "color" -> {
                TextColor color = arg == null ? null : TextColor.parseColor(arg).result().orElse(null);
                return color != null && openTag("color", color);
            }
            case "zone" -> {
                return arg != null && openZone(arg);
            }
            case "image" -> {
                return image(arg);
            }
            case "together" -> {
                if (arg != null)
                    return false;
                flush();
                out.append(Component.literal(TOGETHER_GLYPH).withStyle(Style.EMPTY.withFont(MARKS_FONT)));
                return true;
            }
            case "player" -> {
                if (arg != null)
                    return false;
                Component who = ctx.player();
                flush();
                out.append(Component.empty().withStyle(base()).append(who == null ? Component.literal("friend") : who.copy()));
                return true;
            }
            case "item", "tag", "npc", "pos", "key", "quest", "weight", "area" -> {
                if (arg == null || arg.isBlank())
                    return false;
                Component leaf = MarkupLeaves.leaf(name, arg.trim(), ctx);
                if (leaf == null)
                    return false;
                flush();
                out.append(Component.empty().withStyle(base()).append(leaf));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean closeTag(String name) {
        for (int k = open.size() - 1; k >= 0; k--)
            if (open.get(k).name().equals(name)) {
                flush();
                open.remove(k);
                return true;
            }
        return false;
    }

    private boolean openTag(String name, @Nullable TextColor color) {
        flush();
        open.add(new Open(name, color));
        return true;
    }

    /** {@code <zone:id>} or {@code <zone:id:size>}: bold words whose click the installed {@link Markup.ZoneLinks} gives. */
    private boolean openZone(String arg) {
        String id = arg.strip(), size = "medium";
        int last = id.lastIndexOf(':');
        if (last >= 0 && Markup.ZONE_SIZES.contains(id.substring(last + 1))) {
            size = id.substring(last + 1);
            id = id.substring(0, last);
        }
        if (id.isEmpty() || id.chars().anyMatch(Character::isWhitespace) || dev.carb.frontierquests.api.DefaultNamespace.tryParse(id) == null)
            return false;
        ClickEvent click;
        try {
            click = Markup.zoneLinks().click(id, size);
        } catch (RuntimeException e) { // a broken link loses its click, never the text
            click = null;
        }
        flush();
        open.add(new Open("zone", null, click));
        return true;
    }

    /** {@code <image:ns:textures/...png>}: an object marker the illustrated renderer reads, only when the context wants images. */
    private boolean image(@Nullable String arg) {
        ResourceLocation location = arg == null ? null : ResourceLocation.tryParse(arg);
        if (location == null || !location.getPath().startsWith("textures/")
                || !location.getPath().endsWith(".png") || location.getPath().contains(".."))
            return false;
        flush();
        if (ctx.images())
            out.append(Component.literal("\uFFFC").withStyle(Style.EMPTY.withInsertion(IMAGE_MARKER + location)));
        return true;
    }

    /** The style of the open formatting tags: bold/italic/underline add up, the innermost colour wins. */
    private Style base() {
        Style style = Style.EMPTY;
        for (Open o : open)
            switch (o.name()) {
                case "b" -> style = style.withBold(true);
                case "i" -> style = style.withItalic(true);
                case "u" -> style = style.withUnderlined(true);
                case "zone" -> {
                    style = style.withBold(true);
                    if (o.click() != null)      // a link: its own colour and an underline, so it is not mistaken for a <b>
                        style = style.withColor(Markup.ZONE_LINK_COLOR).withUnderlined(true).withClickEvent(o.click()).withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("frontier_quests.markup.zone")));
                }
                default -> style = style.withColor(o.color());
            }
        return style;
    }

    private void flush() {
        if (plain.isEmpty())
            return;
        out.append(Component.literal(plain.toString()).withStyle(base()));
        plain.setLength(0);
    }
}
