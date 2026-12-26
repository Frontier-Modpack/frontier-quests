package dev.carb.frontierquests.net;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.JournalActions;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Journal actions are requested on opening a page and revalidated on each click, without tick updates. */
public final class JournalActionPackets {
    private JournalActionPackets() {}

    public record Entry(ResourceLocation provider, JournalActions.Action action) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.of(
                (buf, entry) -> {
                    buf.writeResourceLocation(entry.provider());
                    buf.writeUtf(entry.action().id(), 256);
                    ComponentSerialization.STREAM_CODEC.encode(buf, entry.action().label());
                    buf.writeBoolean(entry.action().enabled());
                    ComponentSerialization.STREAM_CODEC.encode(buf, entry.action().explanation());
                }, buf -> new Entry(buf.readResourceLocation(), new JournalActions.Action(buf.readUtf(256),
                        ComponentSerialization.STREAM_CODEC.decode(buf), buf.readBoolean(),
                        ComponentSerialization.STREAM_CODEC.decode(buf))));
    }

    public record Request(String quest) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(FrontierQuests.id("journal_actions_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeUtf(packet.quest(), 256), buf -> new Request(buf.readUtf(256)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Click(String quest, ResourceLocation provider, String action) implements CustomPacketPayload {
        public static final Type<Click> TYPE = new Type<>(FrontierQuests.id("journal_action_click"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Click> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeUtf(packet.quest(), 256);
                    buf.writeResourceLocation(packet.provider());
                    buf.writeUtf(packet.action(), 256);
                }, buf -> new Click(buf.readUtf(256), buf.readResourceLocation(), buf.readUtf(256)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Response(String quest, List<Entry> actions) implements CustomPacketPayload {
        public static final Type<Response> TYPE = new Type<>(FrontierQuests.id("journal_actions"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Response> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Response::quest,
                Entry.CODEC.apply(ByteBufCodecs.list()), Response::actions,
                Response::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void respond(ServerPlayer player, String questId) {
        var quest = Quests.book().quest(questId);
        List<Entry> actions = new ArrayList<>();
        if (quest != null)
            JournalActions.actions(player, quest).forEach((provider, entries) ->
                    entries.forEach(action -> actions.add(new Entry(provider, action))));
        Net.send(player, new Response(questId, actions));
    }

    public static void click(ServerPlayer player, Click packet) {
        var quest = Quests.book().quest(packet.quest());
        if (quest != null)
            JournalActions.execute(player, quest, packet.provider(), packet.action());
        respond(player, packet.quest());
    }
}
