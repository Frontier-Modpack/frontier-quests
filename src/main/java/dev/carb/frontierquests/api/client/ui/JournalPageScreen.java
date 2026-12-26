package dev.carb.frontierquests.api.client.ui;

import dev.carb.frontierquests.config.QuestsConfig;
import net.minecraft.network.chat.Component;

/**
 * A page of the journal (quests, Collections, library, holdings): drawn at the journal's own text size, by default one
 * GUI Scale step smaller than the rest of the game; {@code journalTextSize} in the client config.
 * See {@link ScaledScreen} for how the page is laid out and drawn.
 */
public abstract class JournalPageScreen extends ScaledScreen {
    protected JournalPageScreen(Component title) {
        super(title);
    }

    @Override
    protected final TextSize textSize() {
        return QuestsConfig.journalTextSize();
    }
}
