package cc.swelink.systems.modules.movement.elytraboost.mode;

import cc.swelink.systems.modules.movement.elytraboost.ElytraBoostModule;

public final class BoostElytraBoost extends ElytraBoostMode {
    private static final double VANILLA_ROCKET_SPEED = 1.5;

    public BoostElytraBoost(ElytraBoostModule module) {
        super(module, "Boost");
    }

    @Override
    public double rocketScale() {
        return module.speed() / 10.0 / VANILLA_ROCKET_SPEED;
    }
}
