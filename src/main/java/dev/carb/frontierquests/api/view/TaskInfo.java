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

    public TaskInfo withOrNpc(Optional<String> second) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, iconName, second.orElse(""));
    }

    public TaskInfo withIcon(ItemStack icon) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, Optional.empty(), orNpc);
    }

    public TaskInfo withIconName(Component name) {
        return new TaskInfo(kind, target, title, icon, subject, npc, pos, mode, match, hud, pooled, Optional.of(name), orNpc);
    }

    public TaskInfo hidingItem() {
        return new TaskInfo(kind, target, title, ItemStack.EMPTY, Component.empty(), npc, pos, mode, match, hud, pooled, Optional.empty(), orNpc);
    }

    public enum Kind {
        JOIN(false), TALK(false), LOCATION(false), USE_BLOCK(false), ENTITY_AT(false), KILL(true), ITEM(true),
        DELIVER(true), TRIGGER(false), COUNTER(false), QUESTS(false), BREAK_BLOCK(true), PLACE_BLOCK(true),
        CRAFT(true), REGION(false), BUY(true), SELL(true), CHECKMARK(false), RESTORE(false), SITE(false), BIOME(false),
        STRUCTURE(false), DIMENSION(false), ADVANCEMENT(false), STAT(false), OTHER(false);

        public final boolean counted;

        Kind(boolean counted) {
            this.counted = counted;
        }

        public String key() {
            return "frontier_quests.task." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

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

    public Component autoLabel(Markup.Context ctx) {
        Component named = namedSubject(ctx);
        if (ctx.icons() && !icon.isEmpty() && iconName.isEmpty() && !Markup.hasIcon(named))
            named = Component.empty().append(Markup.icon(icon)).append(named);
        Component what = counted() ? Component.literal(Texts.number(target) + " ").append(named) : named;
        return switch (kind) {
            case TALK -> Component.translatable(kind.key(), npcName(ctx));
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

    public Optional<Component> requiredItem(boolean withIcon) {
        boolean aboutItems = switch (kind) {
            case ITEM, DELIVER, CRAFT, BUY, SELL, PLACE_BLOCK, BREAK_BLOCK -> true;
            default -> false;
        };
        if (!aboutItems || icon.isEmpty())
            return Optional.empty();
        if (iconName.isEmpty())
            return Optional.of(Markup.itemName(icon, 1, withIcon));
        return Optional.of(withIcon ? Component.empty().append(Markup.icon(icon)).append(iconName.get()) : iconName.get());
    }

    private Component namedSubject(Markup.Context ctx) {
        if (!icon.isEmpty() && iconName.isEmpty() && kind != Kind.KILL && kind != Kind.ENTITY_AT
                && (match.isEmpty() || !match.get().item().isTag()) && ctx.itemName(icon) != null)
            return Markup.itemName(icon, 1, ctx);
        return subject;
    }

    private boolean counted() {
        return kind.counted && target > 1;
    }

    private Component npcName(Markup.Context ctx) {
        return eitherNpc(id -> npcName(ctx, id));
    }

    public Component eitherNpc(Function<String, Component> name) {
        return orNpc.isEmpty() ? name.apply(npc)
                : Component.translatableWithFallback("frontier_quests.gui.npc_or", "%s or %s", name.apply(npc), name.apply(orNpc));
    }

    private static Component npcName(Markup.Context ctx, String npc) {
        Component name = ctx.npc(npc);
        return (name == null ? Component.literal(npc) : name.copy()).withStyle(style -> style.withColor(Markup.NPC_COLOR));
    }

    public boolean showsCount() {
        return target > 1;
    }
}
