package dev.carb.frontierquests.api.client.ui;

import dev.carb.frontierquests.config.QuestsConfig;
import net.minecraft.network.chat.Component;

public abstract class JournalPageScreen extends ScaledScreen {
    protected JournalPageScreen(Component title) {
        super(title);
    }

    @Override
    protected final TextSize textSize() {
        return QuestsConfig.journalTextSize();
    }
}
