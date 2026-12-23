package cc.swelink.systems.modules.combat.autototem.mode;

import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.combat.autototem.AutoTotemModule;
import cc.swelink.utils.player.InventoryActionSettings;

public final class NormalAutoTotem extends AutoTotemMode {
    public static final String NAME = "Normal";
    private final InventoryActionSettings inventory;
    private final IntSetting candidates;

    public NormalAutoTotem(AutoTotemModule module, InventoryActionSettings inventory) {
        super(module, NAME);
        this.inventory = inventory;
        candidates = add(new IntSetting("Candidates", 4, 1, 9), () -> !inventory.silent());
    }

    @Override
    public long hoverWait() {
        return inventory.hoverWait();
    }

    @Override
    public long closeDelayNanos() {
        return inventory.closeDelayNanos();
    }

    @Override
    public int pool(int totems) {
        return Math.min(candidates.get(), totems);
    }

    @Override
    public boolean mouseMovement() {
        return inventory.mouseMovement();
    }

    @Override
    public boolean lockMouse() {
        return inventory.lockMouse();
    }
}
