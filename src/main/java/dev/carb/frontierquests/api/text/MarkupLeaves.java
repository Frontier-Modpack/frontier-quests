package dev.carb.frontierquests.api.text;

import static dev.carb.frontierquests.api.text.Markup.HIGHLIGHT;
import static dev.carb.frontierquests.api.text.Markup.ICON_FONT;
import static dev.carb.frontierquests.api.text.Markup.ICON_GLYPH;
import static dev.carb.frontierquests.api.text.Markup.ITEM_COLOR;
import static dev.carb.frontierquests.api.text.Markup.NPC_COLOR;
import static dev.carb.frontierquests.api.text.Markup.POS_COLOR;
import static dev.carb.frontierquests.api.text.Markup.QUEST_COLOR;
import static dev.carb.frontierquests.api.text.Markup.QUEST_LINK;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * The markup tags that produce a piece of text of their own (items, tags, names, positions, keys, quest links,
 * measurements), used by {@link MarkupParser}. Each returns null when its argument is malformed, which leaves the tag
 * as plain text.
 */
final class MarkupLeaves {
    private MarkupLeaves() {}

    @Nullable
    static Component leaf(String tag, String arg, Markup.Context ctx) {
        return switch (tag) {
            case "weight" -> {
                try {
                    int ounces = Integer.parseInt(arg);
                    yield ounces < 0 ? null : Component.translatableWithFallback("measurement.frontier.weight", "%s oz", ounces);
                } catch (NumberFormatException invalid) {
                    yield null;
                }
            }
            case "area" -> {
                try {
                    long squareBlocks = Long.parseLong(arg);
                    yield squareBlocks < 0 ? null : Component.translatableWithFallback("measurement.frontier.area", "%s m²", squareBlocks);
                } catch (NumberFormatException invalid) {
                    yield null;
                }
            }
            case "item" -> item(arg, ctx);
            case "tag" -> itemTag(arg, ctx);
            case "npc" -> {
                Component name = ctx.npc(arg);
                yield (name == null ? Component.literal(arg) : name.copy()).withStyle(Style.EMPTY.withColor(NPC_COLOR));
            }
            case "pos" -> pos(arg);
            case "key" -> Component.keybind(arg).withStyle(Style.EMPTY.withColor(HIGHLIGHT));
            case "quest" -> {
                Component title = ctx.questTitle(arg);
                yield (title == null ? Component.literal(arg) : title.copy()).withStyle(Style.EMPTY.withColor(QUEST_COLOR).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, QUEST_LINK + arg)));
            }
            default -> null;
        };
    }

    /** {@code ns:id} or {@code ns:id*8}, optionally followed by {@code |words} shown in place of the name. */
    @Nullable
    private static Component item(String arg, Markup.Context ctx) {
        String label = null;
        int bar = arg.indexOf('|');
        if (bar >= 0) {
            label = arg.substring(bar + 1);
            arg = arg.substring(0, bar).trim();
            if (label.isBlank())
                return null;
        }
        int count = 1;
        int star = arg.indexOf('*');
        String id = star < 0 ? arg : arg.substring(0, star);
        if (star >= 0) {
            try {
                count = Integer.parseInt(arg.substring(star + 1).trim());
            } catch (NumberFormatException e) {
                return null;
            }
            if (count < 1 || count > 99999)
                return null;
        }
        ResourceLocation key = ResourceLocation.tryParse(id.trim());
        Optional<Holder.Reference<Item>> holder = key == null ? Optional.empty() : BuiltInRegistries.ITEM.getHolder(key);
        if (holder.isEmpty() || holder.get().value() == Items.AIR) // a mod missing: the words alone, if there are any
            return label == null ? null : Component.literal(count > 1 ? count + " " + label : label);
        ItemStack stack = new ItemStack(holder.get());
        Component canonical = ctx.itemName(stack);
        if (canonical != null && (label == null || !ctx.authoredWords()))
            return itemName(stack, count, ctx.icons(), canonical);
        return label == null ? itemName(stack, count, ctx.icons(), stack.getHoverName()) : itemName(stack, count, ctx.icons(), Component.literal(label));
    }

    /** {@code #ns:path} (the '#' is optional): the first item of the tag. */
    @Nullable
    private static Component itemTag(String arg, Markup.Context ctx) {
        ResourceLocation key = ResourceLocation.tryParse(arg.startsWith("#") ? arg.substring(1) : arg);
        if (key == null)
            return null;
        TagKey<Item> tag = TagKey.create(Registries.ITEM, key);
        Optional<Holder<Item>> first = BuiltInRegistries.ITEM.getTag(tag).flatMap(set -> set.stream().findFirst());
        return first.map(h -> {
            ItemStack stack = new ItemStack(h);
            Component canonical = ctx.itemName(stack);
            return itemName(stack, 1, ctx.icons(), canonical == null ? stack.getHoverName() : canonical);
        }).orElse(null);
    }

    /** An item's name, with a count in front if more than one, coloured, with the item as its hover; {@code icon}: with the icon placeholder in front. */
    static Component itemName(ItemStack stack, int count, boolean icon, Component shown) {
        MutableComponent name = Component.empty();
        if (count > 1)
            name.append(Component.literal(count + " "));
        if (icon)
            name.append(Component.literal(ICON_GLYPH).withStyle(style -> style.withFont(ICON_FONT)));
        name.append(shown.copy().withStyle(style -> style.withItalic(false)));
        return name.withStyle(Style.EMPTY.withColor(ITEM_COLOR)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
    }

    /** {@code x,y,z}: shown as "x, y, z"; a click copies "x y z". */
    @Nullable
    private static Component pos(String arg) {
        String[] parts = arg.split(",");
        if (parts.length != 3)
            return null;
        try {
            int x = Integer.parseInt(parts[0].trim());
            int y = Integer.parseInt(parts[1].trim());
            int z = Integer.parseInt(parts[2].trim());
            return Component.literal(x + ", " + y + ", " + z).withStyle(Style.EMPTY.withColor(POS_COLOR)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, x + " " + y + " " + z))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("frontier_quests.markup.copy_pos"))));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
