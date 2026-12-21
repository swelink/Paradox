package cc.swelink.systems.modules.movement;

import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;

public final class NoJumpDelayModule extends Module {
    private final boolean Bypass = true;

    public NoJumpDelayModule() {
        super("NoJumpDelay", "Removes the jump delay", Category.MOVEMENT);
    }
}
