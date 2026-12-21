package cc.swelink.systems.modules.movement.noslow.mode;

import cc.swelink.settings.PercentSetting;
import cc.swelink.systems.modules.movement.noslow.NoSlowModule;

public final class CustomNoSlow extends NoSlowMode {
    private final PercentSetting speed = add(new PercentSetting("Speed", 100));

    public CustomNoSlow(NoSlowModule module) {
        super(module, "Custom");
    }

    @Override
    public float speedMultiplier(float original) {
        return speed.get() / 100f;
    }
}
