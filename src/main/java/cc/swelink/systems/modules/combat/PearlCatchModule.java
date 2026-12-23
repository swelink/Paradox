package cc.swelink.systems.modules.combat;

import cc.swelink.Paradox;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.combat.AimPointSettings;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.InventoryUtils;
import cc.swelink.utils.player.ItemUse;
import cc.swelink.utils.player.SlotSelection;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationSettings;
import cc.swelink.utils.rotation.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

public final class PearlCatchModule extends Module {
    private final boolean Bypass = true;

    private static final double ABOVE = 10;
    private static final double SPREAD = 0.087;
    private static final int TIMEOUT = 2400;
    private final IntSetting switchDelay = addSetting(new IntSetting("Switch delay", 1, 0, 20));
    private final IntSetting throwDelay = addSetting(new IntSetting("Throw delay", 1, 0, 20));
    private final IntSetting swapBackDelay = addSetting(new IntSetting("Swap back delay", 1, 1, 20));
    private final BooleanSetting silentSwap = addSetting(new BooleanSetting("Silent swap", false));
    private final RotationSettings rotations = new RotationSettings(this::addSetting);
    private final AimPointSettings aim = new AimPointSettings(this::addSetting, false);
    private int originalSlot = -1;
    private int selectedSlot = -1;
    private int ticks;
    private int switchedAt;
    private int readyAt = -1;
    private int thrownAt;
    private boolean windCharge;
    private boolean switchPending;
    private boolean finished;
    private float yaw;

    public PearlCatchModule() {
        super("PearlCatch", "Pearls up then wind charges", Category.COMBAT);
    }

    @Override
    protected void onEnable() {
        var player = Minecraft.getInstance().player;
        originalSlot = selectedSlot = readyAt = -1;
        ticks = switchedAt = thrownAt = 0;
        windCharge = switchPending = finished = false;
        if (!ItemUse.canUse(player) || InventoryUtils.findHotbar(player.getInventory(), Items.ENDER_PEARL) < 0
                || InventoryUtils.findHotbar(player.getInventory(), Items.WIND_CHARGE) < 0) {
            setEnabled(false);
            return;
        }
        yaw = player.getYRot();
    }

    @Override
    protected void onDisable() {
        var client = Minecraft.getInstance();
        var player = client.player;
        boolean restore = originalSlot >= 0 && player != null && SlotSelection.owns(this, player.getInventory())
                && player.getInventory().getSelectedSlot() == selectedSlot;
        SlotSelection.complete(this, restore ? originalSlot : -1);
        if (restore) SlotSelection.syncCarriedItem(client);
        originalSlot = selectedSlot = -1;
    }

    @Override
    public void tick(Minecraft client) {
        if (waitingForScreen(client)) return;
        if (!valid(client) || ++ticks > TIMEOUT) {
            setEnabled(false);
            return;
        }
        var player = client.player;
        if (originalSlot >= 0 && !finished) rotations.request(client, aim.trackVertical(player, player.getEyePosition(), above(player), yaw,
                rotations.current(client)), 10);
    }

    @Override
    public void tickInput(Minecraft client) {
        if (waitingForScreen(client)) return;
        if (!valid(client) || finished && ticks - thrownAt >= swapBackDelay.get()) {
            setEnabled(false);
            return;
        }
        if (finished) return;
        var player = client.player;
        var inventory = player.getInventory();
        if (originalSlot < 0) {
            if (!SlotSelection.begin(this, inventory, silentSwap.get())) return;
            originalSlot = inventory.getSelectedSlot();
            if (!select(client, Items.ENDER_PEARL)) setEnabled(false);
            return;
        }
        if (switchPending) {
            switchPending = false;
            if (!select(client, Items.WIND_CHARGE)) setEnabled(false);
            return;
        }
        if (!SlotSelection.owns(this, inventory) || inventory.getSelectedSlot() != selectedSlot
                || !player.getMainHandItem().is(windCharge ? Items.WIND_CHARGE : Items.ENDER_PEARL)) {
            setEnabled(false);
            return;
        }
        if (!aimedUp(client, player) || ticks - switchedAt < switchDelay.get()) {
            readyAt = -1;
            return;
        }
        if (readyAt < 0) readyAt = ticks;
        if (ticks - readyAt < throwDelay.get() || player.getCooldowns().isOnCooldown(player.getMainHandItem())) return;
        throwHeld(client, player);
    }

    private void throwHeld(Minecraft client, LocalPlayer player) {
        if (!ItemUse.useHeld(client, InteractionHand.MAIN_HAND)) {
            setEnabled(false);
            return;
        }
        readyAt = -1;
        if (windCharge) {
            finished = true;
            thrownAt = ticks;
        } else {
            windCharge = switchPending = true;
        }
    }

    private boolean aimedUp(Minecraft client, LocalPlayer player) {
        var server = Paradox.ROTATIONS.serverRotation();
        var packet = Paradox.ROTATIONS.packetRotation();
        return up(player, rotations.current(client)) && server != null && up(player, server)
                && (packet == null || up(player, packet));
    }

    private AABB above(LocalPlayer player) {
        var eyes = player.getEyePosition();
        return new AABB(eyes.x - SPREAD, eyes.y + ABOVE, eyes.z - SPREAD, eyes.x + SPREAD, eyes.y + ABOVE, eyes.z + SPREAD);
    }

    private boolean up(LocalPlayer player, Rotation rotation) {
        return RotationUtils.hits(player.getEyePosition(), rotation, above(player).inflate(0.01), ABOVE * 2);
    }

    private boolean select(Minecraft client, Item item) {
        var inventory = client.player.getInventory();
        int slot = InventoryUtils.findHotbar(inventory, item);
        if (slot < 0 || !SlotSelection.select(this, inventory, slot)) return false;
        SlotSelection.syncCarriedItem(client);
        selectedSlot = slot;
        switchedAt = ticks;
        return true;
    }

    private boolean waitingForScreen(Minecraft client) {
        return originalSlot < 0 && Gameplay.screen(client) != null && ItemUse.canUse(client.player);
    }

    private boolean valid(Minecraft client) {
        return ItemUse.canUse(client.player) && Gameplay.focused(client);
    }

}
