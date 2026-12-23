package cc.swelink.utils.player;

import cc.swelink.gui.screens.ClickGuiScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class Gameplay {
    private Gameplay() {
    }

    public static boolean focused(Minecraft client) {
        return !inMenu(client) && client.getWindow().isFocused();
    }

    public static boolean inMenu(Minecraft client) {
        return screen(client) != null || InventoryActions.blocksActions();
    }

    public static Screen screen(Minecraft client) {
        var screen = client.gui.screen();
        return screen instanceof ClickGuiScreen gui ? gui.hosted() : screen;
    }

    public static boolean canAct(Minecraft client) {
        var player = client.player;
        return player != null && client.level != null && player.isAlive() && !player.isSpectator() && focused(client);
    }
}
