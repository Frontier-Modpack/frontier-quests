package dev.carb.frontierquests.client;

import dev.carb.frontierquests.net.JournalPackets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Local chat links refer only to snapshots received from the server, never to commands. */
public final class SharedQuestChat {
    private static final String PREFIX = "frontier-share:";
    private static final Map<String, JournalPackets.SharedQuest> LINKS = new LinkedHashMap<>();

    private SharedQuestChat() {}

    public static void receive(JournalPackets.SharedQuest packet) {
        String token = PREFIX + UUID.randomUUID();
        LINKS.put(token, packet);
        while (LINKS.size() > 256)
            LINKS.remove(LINKS.keySet().iterator().next());
        var info = packet.view().info();
        var ctx = ClientJournal.CONTEXT;
        Component title = info.titleText(ctx);
        var hover = Component.empty().append(title.copy().withStyle(ChatFormatting.GOLD));
        if (info.giver().isPresent())
            hover.append("\n").append(packet.giverName().copy().withStyle(ChatFormatting.GRAY));
        String description = info.descriptionText(ctx).getString().replaceAll("\\s+", " ").strip();
        if (!description.isEmpty())
            hover.append("\n").append(Component.literal(description.length() > 180
                    ? description.substring(0, 177) + "..." : description).withStyle(ChatFormatting.GRAY));
        int shown = info.shownTasks(packet.view().dyn());   // what the sender may read: not the tasks kept for their turn
        for (int i = 0; i < Math.min(5, shown); i++) {
            long target = info.tasks().get(i).target();
            long have = packet.view().dyn().status() == dev.carb.frontierquests.api.quest.QuestStatus.COMPLETED
                    ? target : Math.min(target, packet.view().dyn().progress(i));
            hover.append("\n").append(info.taskLabel(i, ctx)).append(" " + have + "/" + target);
        }
        if (shown > 5 || shown < info.tasks().size())
            hover.append("\n...");
        var link = Component.literal("[" + title.getString() + "]").withStyle(style -> style
                .withColor(ChatFormatting.GOLD).withUnderlined(true)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover))
                .withClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, token)));
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable(
                "frontier_quests.chat.shared", packet.sender(), link));
    }

    public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 0 || !(event.getScreen() instanceof ChatScreen))
            return;
        var style = Minecraft.getInstance().gui.getChat().getClickedComponentStyleAt(event.getMouseX(), event.getMouseY());
        ClickEvent click = style == null ? null : style.getClickEvent();
        if (click == null || click.getAction() != ClickEvent.Action.CHANGE_PAGE || !click.getValue().startsWith(PREFIX))
            return;
        event.setCanceled(true);
        var packet = LINKS.get(click.getValue());
        if (packet != null)
            JournalScreen.openShared(packet.view(), packet.sender());
    }

    public static void clear() {
        LINKS.clear();
    }
}
