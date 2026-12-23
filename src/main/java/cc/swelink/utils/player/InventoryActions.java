package cc.swelink.utils.player;

import cc.swelink.events.EventHandler;
import cc.swelink.events.InputEvent;
import cc.swelink.events.OverlayRenderEvent;
import cc.swelink.events.PacketSentEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.mixin.AbstractContainerScreenInvoker;
import cc.swelink.mixin.MouseHandlerAccessor;
import cc.swelink.renderer.FrameClock;
import cc.swelink.utils.time.GameTime;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import org.lwjgl.sdl.SDLMouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

public final class InventoryActions {
    private static final int SLOT_CENTER = 8;
    private static InventoryActions current;
    private static LocalPlayer tracked;
    private static boolean closedThisTick;
    private static boolean closeSent;
    private static boolean sentSprint;
    private static Input sentInput = Input.EMPTY;
    private final Timing timing;
    private final boolean urgent;
    private final FrameClock clock = new FrameClock();
    private InventoryScreen screen;
    private boolean opened;
    private boolean silentOpen;
    private boolean clicked;
    private boolean releasedKeys;
    private boolean grimHold;
    private boolean arrived;
    private Slot target;
    private int button = -1;
    private long wait;
    private long hoverStarted;
    private long swapped;
    private double cursorX = Double.NaN;
    private double cursorY = Double.NaN;

    public InventoryActions(Timing timing, boolean urgent) {
        this.timing = timing;
        this.urgent = urgent;
    }

    public interface Timing {
        boolean silent();

        boolean grim();

        boolean guarded();

        long hoverWait();

        long closeDelayNanos();

        int pool(int count);

        boolean mouseMovement();

        boolean lockMouse();

        int mouseSpeed();
    }

    public static boolean holdsInput() {
        return current != null && current.holding();
    }

    public static boolean silentBusy() {
        return current != null && current.silentOpen && !current.timing.grim();
    }

    public static boolean blocksActions() {
        return silentBusy() || closedThisTick;
    }

    public static boolean locksMouse() {
        return silentBusy() || current != null && current.steering();
    }

    public static List<Slot> stored(LocalPlayer player, Predicate<ItemStack> matches) {
        return player.inventoryMenu.slots.stream().filter(slot -> {
            int index = slot.getContainerSlot();
            return slot.container == player.getInventory() && index >= Inventory.getSelectionSize()
                    && index < Inventory.INVENTORY_SIZE && matches.test(slot.getItem());
        }).toList();
    }

    public boolean active() {
        return screen != null || silentOpen;
    }

    public boolean free(Minecraft client) {
        return Gameplay.screen(client) == null || Gameplay.screen(client) == screen;
    }

    public boolean update(Minecraft client, List<Slot> sources, int button) {
        return update(client, sources, button, ContainerInput.SWAP);
    }

    public boolean update(Minecraft client, List<Slot> sources, int button, ContainerInput input) {
        if (current != this && (sources.isEmpty() || !claim(client))) return false;
        if (!available(client) || screen != null && client.gui.screen() != screen) {
            reset();
            return false;
        }
        if (silentOpen && !uninterrupted(client)) {
            closeSilent(client);
            return false;
        }
        if (swapped != 0) {
            if (GameTime.nanos() - swapped >= timing.closeDelayNanos()) finish(client);
            return false;
        }
        if (sources.isEmpty()) {
            finish(client);
            return false;
        }
        if (!active() && (closeSent || !open(client))) return false;
        aim(client, sources, button);
        if (!ready(client)) return false;
        click(client, input);
        return true;
    }

    public void cancel(Minecraft client) {
        if (current != this) return;
        if (client.player == null || screen != null && client.gui.screen() != screen) reset();
        else finish(client);
    }

    private boolean claim(Minecraft client) {
        if (current == null) return true;
        if (!urgent || current.clicked) return false;
        current.cancel(client);
        return true;
    }

    private static boolean available(Minecraft client) {
        var player = client.player;
        return player != null && client.gameMode != null && player.isAlive() && !player.isSpectator()
                && !player.isCreative() && !client.gameMode.isServerControlledInventory();
    }

    private static boolean uninterrupted(Minecraft client) {
        return Gameplay.screen(client) == null && client.player.containerMenu == client.player.inventoryMenu;
    }

    private boolean open(Minecraft client) {
        if (!client.getWindow().isFocused()) return false;
        var player = client.player;
        if (player.isUsingItem()) client.gameMode.releaseUsingItem(player);
        if (timing.silent() && uninterrupted(client)) {
            silentOpen = true;
            if (!timing.grim()) releaseKeys(player);
        } else if (client.gui.screen() instanceof InventoryScreen existing) {
            screen = existing;
        } else if (client.gui.screen() == null) {
            screen = new InventoryScreen(player);
            opened = true;
            client.gui.setScreen(screen);
        } else {
            return false;
        }
        current = this;
        readCursor(client);
        clock.reset();
        return true;
    }

    private void releaseKeys(LocalPlayer player) {
        releasedKeys = true;
        KeyMapping.releaseAll();
        if (player.isSprinting()) player.setSprinting(false);
    }

    private void aim(Minecraft client, List<Slot> sources, int button) {
        if (button == this.button && sources.contains(target)) return;
        this.button = button;
        target = pick(client, sources);
        hoverStarted = 0;
        arrived = false;
    }

    private Slot pick(Minecraft client, List<Slot> sources) {
        var ordered = new ArrayList<>(sources);
        if (!silentOpen) {
            double mouseX = ((MouseHandlerAccessor) client.mouseHandler).paradox$xpos();
            double mouseY = ((MouseHandlerAccessor) client.mouseHandler).paradox$ypos();
            ordered.sort(Comparator.comparingDouble(slot -> {
                double dx = slotX(client, slot) - mouseX;
                double dy = slotY(client, slot) - mouseY;
                return dx * dx + dy * dy;
            }));
        }
        return ordered.get(ThreadLocalRandom.current().nextInt(silentOpen ? ordered.size() : timing.pool(ordered.size())));
    }

    private boolean ready(Minecraft client) {
        if (!client.player.inventoryMenu.getCarried().isEmpty() || !silentOpen && timing.mouseMovement() && !arrived) {
            hoverStarted = 0;
            return false;
        }
        long now = GameTime.nanos();
        if (hoverStarted == 0) {
            hoverStarted = now;
            wait = timing.hoverWait();
        }
        if (now - hoverStarted < wait) return false;
        if (silentOpen && timing.grim()) grimHold = true;
        return still();
    }

    private void click(Minecraft client, ContainerInput input) {
        var player = client.player;
        client.gameMode.handleContainerInput(player.inventoryMenu.containerId, target.index, button, input, player);
        clicked = true;
        swapped = GameTime.nanos();
        if (silentOpen && timing.grim()) closeSilent(client);
    }

    private static boolean still() {
        return !sentSprint && !sentInput.forward() && !sentInput.backward() && !sentInput.left() && !sentInput.right()
                && !sentInput.jump() && !sentInput.shift();
    }

    private void finish(Minecraft client) {
        if (silentOpen) {
            closeSilent(client);
            return;
        }
        if (opened) {
            if (clicked && timing.guarded()) closedThisTick = true;
            client.player.closeContainer();
        }
        reset();
    }

    private void closeSilent(Minecraft client) {
        if (clicked && client.getConnection() != null) {
            client.getConnection().send(new ServerboundContainerClosePacket(client.player.inventoryMenu.containerId));
            if (timing.guarded()) closedThisTick = true;
        }
        boolean restore = releasedKeys && Gameplay.screen(client) == null;
        reset();
        if (restore) KeyMapping.setAll();
    }

    private boolean holding() {
        return screen != null && (swapped == 0 || timing.guarded() && clicked) || silentOpen && (!timing.grim() || grimHold);
    }

    private boolean steering() {
        return timing.lockMouse() && timing.mouseMovement() && screen != null && target != null && swapped == 0
                && !Double.isNaN(cursorX);
    }

    private void moveMouse(Minecraft client) {
        if (!timing.mouseMovement() || screen == null || target == null || swapped != 0 || client.gui.screen() != screen) return;
        double goalX = slotX(client, target);
        double goalY = slotY(client, target);
        float delta = clock.nextDelta();
        double nextX = FrameClock.approach((float) cursorX, (float) goalX, timing.mouseSpeed(), delta);
        double nextY = FrameClock.approach((float) cursorY, (float) goalY, timing.mouseSpeed(), delta);
        if (Math.abs(nextX - goalX) < 0.5 && Math.abs(nextY - goalY) < 0.5) {
            nextX = goalX;
            nextY = goalY;
            arrived = true;
        }
        if (nextX == cursorX && nextY == cursorY && !locksMouse()) return;
        cursorX = nextX;
        cursorY = nextY;
        SDLMouse.SDL_WarpMouseInWindow(client.getWindow().handle(), (float) cursorX, (float) cursorY);
        var mouse = (MouseHandlerAccessor) client.mouseHandler;
        mouse.paradox$setXpos(cursorX);
        mouse.paradox$setYpos(cursorY);
    }

    private double slotX(Minecraft client, Slot slot) {
        var window = client.getWindow();
        return (((AbstractContainerScreenInvoker) screen).paradox$leftPos() + slot.x + SLOT_CENTER)
                * ((double) window.getScreenWidth() / window.getGuiScaledWidth());
    }

    private double slotY(Minecraft client, Slot slot) {
        var window = client.getWindow();
        return (((AbstractContainerScreenInvoker) screen).paradox$topPos() + slot.y + SLOT_CENTER)
                * ((double) window.getScreenHeight() / window.getGuiScaledHeight());
    }

    private void readCursor(Minecraft client) {
        cursorX = ((MouseHandlerAccessor) client.mouseHandler).paradox$xpos();
        cursorY = ((MouseHandlerAccessor) client.mouseHandler).paradox$ypos();
    }

    private void reset() {
        if (current == this) current = null;
        screen = null;
        opened = silentOpen = clicked = releasedKeys = grimHold = arrived = false;
        target = null;
        button = -1;
        hoverStarted = swapped = 0;
        cursorX = cursorY = Double.NaN;
    }

    public static final class Listener {
        @EventHandler(priority = Integer.MAX_VALUE)
        private void onInput(InputEvent event) {
            if (!holdsInput()) return;
            event.input(Input.EMPTY);
            var player = event.client().player;
            if (player != null && player.isSprinting()) player.setSprinting(false);
        }

        @EventHandler
        private void onOverlayRender(OverlayRenderEvent event) {
            if (current != null) current.moveMouse(event.client());
        }

        @EventHandler(priority = Integer.MAX_VALUE)
        private void onPreTick(PreTickEvent event) {
            var player = event.client().player;
            if (player == tracked) return;
            tracked = player;
            sentSprint = false;
            sentInput = Input.EMPTY;
            closedThisTick = false;
            closeSent = false;
            if (player == null && current != null) current.reset();
        }

        @EventHandler
        private void onPacketSent(PacketSentEvent event) {
            if (event.packet() instanceof ServerboundClientTickEndPacket) {
                closedThisTick = false;
                closeSent = false;
            } else if (event.packet() instanceof ServerboundContainerClosePacket) {
                closeSent = true;
            } else if (event.packet() instanceof ServerboundPlayerInputPacket input) {
                sentInput = input.input();
            } else if (event.packet() instanceof ServerboundPlayerCommandPacket command) {
                if (command.getAction() == ServerboundPlayerCommandPacket.Action.START_SPRINTING) sentSprint = true;
                if (command.getAction() == ServerboundPlayerCommandPacket.Action.STOP_SPRINTING) sentSprint = false;
            }
        }
    }
}
