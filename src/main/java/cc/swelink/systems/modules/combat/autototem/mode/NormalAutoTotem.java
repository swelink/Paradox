package cc.swelink.systems.modules.combat.autototem.mode;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.MillisecondsSetting;
import cc.swelink.systems.modules.combat.autototem.AutoTotemModule;

public final class NormalAutoTotem extends AutoTotemMode {
    private final IntSetting delay = add(new IntSetting("Delay (ms)", 100, 0, 1000), () -> true);
    private final IntSetting mouseSpeed = add(new IntSetting("Mouse speed", 12, 1, 30), this::mouseMovement);
    private final MillisecondsSetting closeDelay = add(new MillisecondsSetting("Close delay", 150, 0, 1000),
            () -> !module.grimSilent());
    private final IntSetting candidates = add(new IntSetting("Candidates", 4, 1, 9), () -> !module.silent());
    private final BooleanSetting mouseMovement = add(new BooleanSetting("Mouse movement", true), () -> !module.silent());
    private final BooleanSetting lockMouse = add(new BooleanSetting("Lock mouse", true), this::mouseMovement);

    public NormalAutoTotem(AutoTotemModule module) {
        super(module, "Normal");
    }

    public int mouseSpeed() {
        return mouseSpeed.get();
    }

    @Override
    public long hoverWait() {
        return delay.get() * 1_000_000L;
    }

    @Override
    public long closeDelayNanos() {
        return closeDelay.get() * 1_000_000L;
    }

    @Override
    public int pool(int totems) {
        return module.silent() ? totems : Math.min(candidates.get(), totems);
    }

    @Override
    public boolean mouseMovement() {
        return !module.silent() && mouseMovement.get();
    }

    @Override
    public boolean lockMouse() {
        return lockMouse.get();
    }
}
