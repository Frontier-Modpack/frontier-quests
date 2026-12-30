package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.quest.JournalGiver;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * One task as the screens show it. The server sends the structure, not the sentence: the client builds the
 * automatic description from {@link Kind} and the names, so it follows the player's language and the current
 * name of a giver ({@link #npc}). A task with its own {@code title} shows that instead (translated and run
 * through the {@link Markup}).
 *
 * @param subject  the name of what the task is about (an item, a block, an entity, a place), already a
 *                 translatable component; items carry a hover with the item
 * @param icon     an item to draw next to it, or empty
 * @param npc      the giver the player talks to or delivers to ({@code talk}, deliveries); "" otherwise
 * @param orNpc    a second giver the player may go to just as well ({@code or_giver}); "" otherwise
 * @param pos      the place of a location task (or the middle of an entity_at area)
 * @param mode     for items handed to the giver: whether it takes them or only looks
 * @param match    for item and deliver tasks: which stacks count (an id or a tag, with its components), so the
 *                 client can tell a quest item from its tooltip; empty for the other tasks
 * @param hud      the task's own very short line for the pinned list, or empty
 * @param iconName what the journal shows when the icon is hovered, if not the item's own tooltip: the name of a tag
 *                 ("Any log") or of a creature whose icon is a spawn egg; empty for an ordinary item
 */
public record TaskInfo(Kind kind, long target, Optional<String> title, ItemStack icon, Component subject, String npc,
                       Optional<BlockPos> pos, DeliverMode mode, Optional<ItemMatcher> match, Optional<String> hud, boolean pooled,
                       Optional<Component> iconName, String orNpc) {

    public TaskInfo(Kind kind, long target, Optional<String> title, ItemStack icon, Component subject, String npc,
                    Optional<BlockPos> pos, DeliverMode mode, Optional<ItemMatcher> match, Optional<String> hud, boolean pooled,
                    Optional<Component> iconName) {
        this(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, iconName, "");
    }

    public TaskInfo(Kind kind, long target, Optional<String> title, ItemStack icon, Component subject, String npc,
                    Optional<BlockPos> pos, DeliverMode mode, Optional<ItemMatcher> match, Optional<String> hud, boolean pooled) {
        this(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, Optional.empty());
    }

    public TaskInfo(Kind kind, long target, Optional<String> title, ItemStack icon, Component subject, String npc,
                    Optional<BlockPos> pos, DeliverMode mode, Optional<ItemMatcher> match, Optional<String> hud) {
        this(kind, target, title, icon, subject, npc, pos, mode, match, hud, false);
    }

    public TaskInfo withPool(long target) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, true, iconName, orNpc);
    }

    public TaskInfo(Kind kind, long target, Optional<String> title, ItemStack icon, Component subject, String npc,
                    Optional<BlockPos> pos, DeliverMode mode, Optional<ItemMatcher> match) {
        this(kind, target, title, icon, subject, npc, pos, mode, match, Optional.empty());
    }

    public TaskInfo(Kind kind, long target, Optional<String> title, ItemStack icon, Component subject, String npc,
                    Optional<BlockPos> pos, DeliverMode mode) {
        this(kind, target, title, icon, subject, npc, pos, mode, Optional.empty());
    }

    public TaskInfo withHud(Optional<String> hud) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, iconName, orNpc);
    }

    /** This task with a second giver ({@code or_giver}), or without one. */
    public TaskInfo withOrNpc(Optional<String> second) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, iconName, second.orElse(""));
    }

    /** This icon (a task type that has none of its own) with its item tooltip on hover. */
    public TaskInfo withIcon(ItemStack icon) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, Optional.empty(), orNpc);
    }

    /** This task with a name for the hover of its icon (a tag, a creature) instead of the item's tooltip. */
    public TaskInfo withIconName(Component name) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, Optional.of(name), orNpc);
    }

    /** This task without the icon and the name of its item: what a secret task shows before the find is made. */
    public TaskInfo hidingItem() {
        return new TaskInfo(kind, target, title, ItemStack.EMPTY, Component.empty(), npc, pos, mode, match, hud, pooled, Optional.empty(), orNpc);
    }

    /** The automatic description of each kind of task: {@code frontier_quests.task.<name>}. */
    public enum Kind {
        JOIN(false), TALK(false), LOCATION(false), USE_BLOCK(false), ENTITY_AT(false), KILL(true), ITEM(true),
        DELIVER(true), TRIGGER(false), COUNTER(false), QUESTS(false), BREAK_BLOCK(true), PLACE_BLOCK(true),
        CRAFT(true), REGION(false), BUY(true), SELL(true), CHECKMARK(false), RESTORE(false), SITE(false), BIOME(false),
        STRUCTURE(false), DIMENSION(false), ADVANCEMENT(false), STAT(false), OTHER(false);

        /** Whether the target is a count that goes in front of the subject ("8 Wheat Seeds"). */
        public final boolean counted;

        Kind(boolean counted) {
            this.counted = counted;
        }

        public String key() {
            return "frontier_quests.task." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What the giver does with the items of a delivery task. */
    public enum DeliverMode { NONE, TAKEN, SHOWN }

    public static final StreamCodec<RegistryFriendlyByteBuf, TaskInfo> CODEC = StreamCodec.of(
            (buf, t) -> {
                buf.writeByte(t.kind.ordinal());
                buf.writeVarLong(t.target);
                ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).encode(buf, t.title);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, t.icon);
                ComponentSerialization.STREAM_CODEC.encode(buf, t.subject);
                buf.writeUtf(t.npc);
                ByteBufCodecs.optional(BlockPos.STREAM_CODEC).encode(buf, t.pos);
                buf.writeByte(t.mode.ordinal());
                ByteBufCodecs.optional(ItemMatcher.STREAM_CODEC).encode(buf, t.match);
                ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).encode(buf, t.hud);
                buf.writeBoolean(t.pooled);
                ByteBufCodecs.optional(ComponentSerialization.STREAM_CODEC).encode(buf, t.iconName);
                buf.writeUtf(t.orNpc);
            },
            buf -> new TaskInfo(Kind.values()[Math.min(buf.readByte(), Kind.values().length - 1)], buf.readVarLong(),
                    ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    ComponentSerialization.STREAM_CODEC.decode(buf), buf.readUtf(),
                    ByteBufCodecs.optional(BlockPos.STREAM_CODEC).decode(buf),
                    DeliverMode.values()[Math.min(buf.readByte(), DeliverMode.values().length - 1)],
                    ByteBufCodecs.optional(ItemMatcher.STREAM_CODEC).decode(buf),
                    ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).decode(buf), buf.readBoolean(),
                    ByteBufCodecs.optional(ComponentSerialization.STREAM_CODEC).decode(buf), buf.readUtf()));

    /**
     * The task's own title if it has one, with {@link Texts#COUNT} replaced by {@link #target} (the shared target of a
     * pooled task), else the automatic description. Where the context draws icons, the item
     * the task is about gets its icon before its name: in the automatic description always, in a title where the
     * title names it ({@link Markup#markMention}).
     */
    public Component label(String keyBase, int index, Markup.Context ctx) {
        if (title.isPresent()) {
            String raw = Texts.withCount(Texts.translate(dev.carb.frontierquests.quest.QuestText.taskKey(keyBase, index), title.get()), target);
            if (ctx.icons() && iconName.isEmpty()) {
                String marked = Markup.markMention(raw, icon);
                if (marked != null)
                    raw = marked;
            }
            return Markup.parse(raw, ctx);
        }
        return autoLabel(ctx);
    }

    /** The automatic description ("Bring 8 Wheat Seeds to the farmer"). */
    public Component autoLabel(Markup.Context ctx) {
        Component named = namedSubject(ctx);
        if (ctx.icons() && !icon.isEmpty() && iconName.isEmpty() && !Markup.hasIcon(named))
            named = Component.empty().append(Markup.icon(icon)).append(named);
        Component what = counted() ? Component.literal(Texts.number(target) + " ").append(named) : named;
        return switch (kind) {
            case TALK -> Component.translatable(kind.key(), npcName(ctx));
            // the built-in journal is no place to bring things to; a giver a datapack names ("the Notice Board") is
            case DELIVER -> npc.equals(JournalGiver.DEFAULT.id()) ? Component.translatable(kind.key() + ".journal", what)
                    : Component.translatable(kind.key(), what, npcName(ctx));
            case LOCATION, ENTITY_AT -> pos.isPresent()
                    ? Component.translatable(kind.key() + ".at", what, pos.get().getX(), pos.get().getY(), pos.get().getZ())
                    : Component.translatable(kind.key(), what);
            case USE_BLOCK -> pos.isPresent()
                    ? Component.translatable(kind.key() + ".at", what, pos.get().getX(), pos.get().getY(), pos.get().getZ())
                    : Component.translatable(kind.key(), what);
            case JOIN, CHECKMARK, RESTORE, SITE -> Component.translatable(kind.key());
            case QUESTS -> Component.translatable(kind.key(), Texts.number(target));
            default -> Component.translatable(kind.key(), what);
        };
    }

    /**
     * The very short line of the pinned list while this is the task to do, without counts or icons (the list draws
     * those): the task's own {@code hud}, else for a task about a thing a few words around its name ("Wheat Flour for
     * the cook"), else the label.
     */
    public Component hudLabel(String keyBase, int index, Markup.Context ctx) {
        if (hud.isPresent())
            return Markup.parse(Texts.withCount(Texts.translate(dev.carb.frontierquests.quest.QuestText.taskHudKey(keyBase, index), hud.get()), target), ctx);
        Component name = namedSubject(ctx);
        return switch (kind) {
            case DELIVER -> npc.equals(JournalGiver.DEFAULT.id()) ? Component.translatable(kind.key() + ".journal", name)
                    : Component.translatable(mode == DeliverMode.SHOWN ? "frontier_quests.hud.show" : "frontier_quests.hud.deliver",
                    name, npcName(ctx));
            case ITEM -> name;
            case BIOME, STRUCTURE, DIMENSION, ADVANCEMENT, STAT -> title.isPresent() ? label(keyBase, index, ctx) : subject;
            case CRAFT, BUY, SELL, KILL, BREAK_BLOCK, PLACE_BLOCK ->
                    Component.translatable("frontier_quests.hud." + kind.name().toLowerCase(java.util.Locale.ROOT), name);
            default -> label(keyBase, index, ctx);
        };
    }

    /**
     * The exact thing the task asks for, by the name Minecraft gives it in the player's language, coloured and with the
     * item on hover; a tag or a group by its own name.
     * Empty for tasks about no item and for those that keep it secret ({@link #hidingItem}).
     */
    public Optional<Component> requiredItem(boolean withIcon) {
        boolean aboutItems = switch (kind) {
            case ITEM, DELIVER, CRAFT, BUY, SELL, PLACE_BLOCK, BREAK_BLOCK -> true;
            default -> false;
        };
        if (!aboutItems || icon.isEmpty())
            return Optional.empty();
        if (iconName.isEmpty())
            return Optional.of(match.isEmpty() || match.get().predicates().isEmpty() ? Markup.itemName(icon, 1, withIcon)
                    : withIcon ? Component.empty().append(Markup.icon(icon)).append(described(Markup.itemName(icon, 1, false)))
                    : described(Markup.itemName(icon, 1, false)));
        return Optional.of(withIcon ? Component.empty().append(Markup.icon(icon)).append(iconName.get()) : iconName.get());
    }

    private Component namedSubject(Markup.Context ctx) {
        // Tag objectives keep their group name; spawn eggs stand for creatures, not item references.
        if (!icon.isEmpty() && iconName.isEmpty() && kind != Kind.KILL && kind != Kind.ENTITY_AT
                && (match.isEmpty() || !match.get().item().isTag()) && ctx.itemName(icon) != null)
            return described(Markup.itemName(icon, 1, ctx));
        return described(subject);
    }

    /** With what the task asks of the item beyond its kind ("Large Trout"). */
    private Component described(Component name) {
        return match.isEmpty() ? name : match.get().describe(name);
    }

    private boolean counted() {
        return kind.counted && target > 1;
    }

    private Component npcName(Markup.Context ctx) {
        return eitherNpc(id -> npcName(ctx, id));
    }

    /** The name of the giver, or "A or B" with a second one; {@code name} gives the name of an id. */
    public Component eitherNpc(Function<String, Component> name) {
        return orNpc.isEmpty() ? name.apply(npc)
                : Component.translatableWithFallback("frontier_quests.gui.npc_or", "%s or %s", name.apply(npc), name.apply(orNpc));
    }

    private static Component npcName(Markup.Context ctx, String npc) {
        Component name = ctx.npc(npc);
        return (name == null ? Component.literal(npc) : name.copy()).withStyle(style -> style.withColor(Markup.NPC_COLOR));
    }

    /** Whether the progress is worth a "3 / 8" next to the line (a count, not a yes/no step). */
    public boolean showsCount() {
        return target > 1;
    }
}
