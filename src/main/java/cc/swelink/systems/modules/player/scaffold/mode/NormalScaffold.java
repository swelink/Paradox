package cc.swelink.systems.modules.player.scaffold.mode;

import cc.swelink.systems.modules.player.scaffold.ScaffoldModule;

public final class NormalScaffold extends ScaffoldMode {
    public NormalScaffold(ScaffoldModule module) {
        super(module, "Normal");
    }

    @Override
    public float pitch(float yaw) {
        return bridgePitch(yaw);
    }
}
