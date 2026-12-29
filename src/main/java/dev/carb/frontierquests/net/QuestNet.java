package dev.carb.frontierquests.net;

import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.runtime.Joining;
import dev.carb.frontierquests.runtime.Together;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.view.Pins;
import net.minecraft.network.chat.Component;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.runtime.JournalCounter;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import dev.carb.frontierquests.api.quest.AbandonResult;

/**
 * Wires the quest screens' networking: payload registration, the journal sync hooks and the handler of the
 * journal's buttons. Client and server must run the same {@link #PROTOCOL}.
 */
public final class QuestNet {
    /** Version of the payloads below; bump it when a payload changes. */
    public static final String PROTOCOL = "26";

    private QuestNet() {}

    public static void register(IEventBus modBus) {
        // the handlers only run on the client, so the client classes are never loaded on a dedicated server
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar(PROTOCOL)
                .playToClient(JournalActionPackets.Response.TYPE, JournalActionPackets.Response.CODEC,
                        (packet, ctx) -> dev.carb.frontierquests.client.JournalScreen.receiveActions(packet))
                .playToServer(JournalActionPackets.Request.TYPE, JournalActionPackets.Request.CODEC,
                        (packet, ctx) -> JournalActionPackets.respond((ServerPlayer) ctx.player(), packet.quest()))
                .playToServer(JournalActionPackets.Click.TYPE, JournalActionPackets.Click.CODEC,
                        (packet, ctx) -> JournalActionPackets.click((ServerPlayer) ctx.player(), packet))
                .playToClient(JournalPackets.Sync.TYPE, JournalPackets.Sync.CODEC,
                        (sync, ctx) -> dev.carb.frontierquests.client.ClientJournal.apply(sync))
                .playToClient(JournalPackets.Toast.TYPE, JournalPackets.Toast.CODEC,
                        (toast, ctx) -> dev.carb.frontierquests.client.QuestToast.show(toast))
                .playToClient(JournalPackets.GatherWait.TYPE, JournalPackets.GatherWait.CODEC,
                        (wait, ctx) -> dev.carb.frontierquests.client.ClientJournal.gatherWait(wait))
                .playToClient(JournalPackets.OfferedToast.TYPE, JournalPackets.OfferedToast.CODEC,
                        (toast, ctx) -> dev.carb.frontierquests.client.QuestToast.showOffered(toast))
                .playToClient(JournalPackets.ChapterToast.TYPE, JournalPackets.ChapterToast.CODEC,
                        (toast, ctx) -> dev.carb.frontierquests.client.ChapterCard.queue(toast))
                .playToClient(JournalPackets.SharedQuest.TYPE, JournalPackets.SharedQuest.CODEC,
                        (packet, ctx) -> dev.carb.frontierquests.client.SharedQuestChat.receive(packet))
                .playToServer(JournalPackets.Action.TYPE, JournalPackets.Action.CODEC,
                        (action, ctx) -> onAction((ServerPlayer) ctx.player(), action))
                .playToServer(PinPreference.TYPE, PinPreference.CODEC,
                        (preference, ctx) -> Pins.pinEvery((ServerPlayer) ctx.player(), preference.every())));

        QuestStates.setObserver(JournalSync::markOwner);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerTickEvent.Post.class, e -> {
            JournalSync.tick(e.getServer());
            OfferedToasts.tick(e.getServer());
        });
        // a new chapter of the story: the chapter card on the screen of the player who reached it, if online; no chat line
        bus.addListener(dev.carb.frontierquests.api.event.ChapterOpenedEvent.class, e -> {
            ServerPlayer player = e.getServer().getPlayerList().getPlayer(e.getOwner());
            if (player != null && e.getChapter() != null && Net.canReceive(player))
                Net.send(player, new JournalPackets.ChapterToast(e.getNumber(),
                        dev.carb.frontierquests.story.Stories.chapterKey(e.getChapter().id()), e.getChapter().title()));
        });
        bus.addListener(QuestOfferedEvent.class, e -> {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null)
                return;
            OfferedToasts.onOffered(server, e.getOwner(), e.getQuest());
            if (e.getQuest().giver().filter(Givers::inJournal).isPresent())     // the journal shows its offers
                JournalSync.markOwner(server, e.getOwner());
        });
        bus.addListener(QuestAcceptedEvent.class, e -> JoinNotices.onAccepted(e.getPlayer().server, e.getOwner(), e.getQuest()));
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player)
                JournalSync.onLogin(player);
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                JournalSync.onLogout(player);
                Pins.forget(player.getUUID());
                QuestSharing.logout(player.getUUID());
            }
        });
        // a /reload replaces the quest book: every journal is sent again
        bus.addListener(OnDatapackSyncEvent.class, e -> e.getRelevantPlayers().forEach(JournalSync::markDirty));
        bus.addListener(ServerStoppedEvent.class, e -> {
            JournalSync.reset();
            OfferedToasts.clear();
            dev.carb.frontierquests.runtime.SiteNeeds.clear();
            QuestSharing.reset();
        });
    }

    /** A journal button. Everything is checked again here; the client only asks. */
    public static void onAction(ServerPlayer player, JournalPackets.Action action) {
        if (action.kind() == JournalPackets.ActionKind.REFRESH) {
            JournalSync.markDirty(player);
            return;
        }
        Quest quest = Quests.book().quest(action.quest());
        if (quest == null)
            return;
        switch (action.kind()) {
            case PIN -> {
                if (!Pins.pin(player, quest.id()))
                    player.displayClientMessage(Component.translatable("frontier_quests.message.pin_failed"), true);
            }
            case UNPIN -> Pins.unpin(player, quest.id());
            case ABANDON -> {
                AbandonResult result = QuestStates.abandon(player, quest.id());
                if (result != AbandonResult.OK)
                    player.displayClientMessage(Component.translatable("frontier_quests.command.result." + result.name().toLowerCase(java.util.Locale.ROOT)), true);
                else
                    Pins.unpin(player, quest.id());
            }
            case CHECKMARK -> dev.carb.frontierquests.runtime.WorldActionTasks.checkmark(player, quest.id(), action.task());
            case SHARE -> {
                QuestSharing.Result result = QuestSharing.share(player, quest.id());
                if (result == QuestSharing.Result.SENT)
                    player.displayClientMessage(Component.translatable("frontier_quests.command.share.sent"), true);
                else
                    player.displayClientMessage(Component.translatable("frontier_quests.command.share." + result.name().toLowerCase(java.util.Locale.ROOT)), true);
            }
            case ACCEPT -> {
                if (!JournalCounter.accept(player, quest))
                    JournalSync.markDirty(player);      // the page was behind the times
            }
            case JOIN -> {
                if (!Joining.join(player, quest))
                    JournalSync.markDirty(player);
            }
            case GO_AHEAD -> {
                if (!Together.goAhead(player, quest))
                    JournalSync.markDirty(player);
            }
            case DELIVER -> {
                if (!JournalCounter.deliver(player, quest))
                    JournalSync.markDirty(player);
            }
            case REFRESH -> { }     // answered above
        }
    }

    /** The toast for a quest the player accepted or completed. */
    public static void toast(ServerPlayer player, JournalPackets.ToastKind kind, Quest quest) {
        if (!Net.canReceive(player))
            return;
        Net.send(player, new JournalPackets.Toast(kind, quest.icon().map(spec -> spec.toStack(1)).orElse(net.minecraft.world.item.ItemStack.EMPTY),
                QuestText.titleKey(quest), quest.title(), QuestStates.isMission(player, quest)));
    }

    /** The toast for a shared quest a companion took, which the player can now join. */
    static void joinToast(ServerPlayer player, String companion, Quest quest) {
        Net.send(player, new JournalPackets.Toast(JournalPackets.ToastKind.JOIN,
                quest.icon().map(spec -> spec.toStack(1)).orElse(net.minecraft.world.item.ItemStack.EMPTY),
                QuestText.titleKey(quest), quest.title(), QuestStates.isMission(player, quest), companion));
    }

    /** A task done while its quest goes on: its short label, with the quest UI's own keys, else the quest's title. */
    public static void taskToast(ServerPlayer player, Quest quest, int index) {
        if (!Net.canReceive(player))
            return;
        var task = quest.tasks().get(index);
        String base = QuestText.base(quest.line(), quest.id());
        String key = task.hud().isPresent() ? QuestText.taskHudKey(base, index)
                : task.title().isPresent() ? QuestText.taskKey(base, index) : QuestText.titleKey(quest);
        String title = task.hud().or(() -> task.title()).orElse(quest.title());
        var icon = task.icon().filter(spec -> !task.secret()).or(quest::icon);
        Net.send(player, new JournalPackets.Toast(
                task.def().aboutPlace() ? JournalPackets.ToastKind.PLACE : JournalPackets.ToastKind.TASK,
                icon.map(spec -> spec.toStack(1)).orElse(net.minecraft.world.item.ItemStack.EMPTY),
                key, title, QuestStates.isMission(player, quest)));
    }
}
