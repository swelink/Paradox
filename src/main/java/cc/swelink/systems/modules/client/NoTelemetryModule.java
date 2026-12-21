package cc.swelink.systems.modules.client;

import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;

public final class NoTelemetryModule extends Module {
    private final boolean Bypass = true;

    public NoTelemetryModule() {
        super("NoTelemetry", "Stops Minecraft from collecting telemetry", Category.CLIENT);
    }
}
