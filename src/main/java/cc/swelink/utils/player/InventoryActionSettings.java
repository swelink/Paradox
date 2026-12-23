package cc.swelink.utils.player;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.MillisecondsSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.Setting;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class InventoryActionSettings implements InventoryActions.Timing {
    public static final String NORMAL = "Normal";
    public static final String GRIM = "Grim";
    private static final long NANOS = 1_000_000L;
    private static final int TICK_MILLISECONDS = 50;
    private final boolean cursor;
    private final BooleanSetting silent;
    private final ModeSetting silentMode;
    private final MillisecondsSetting delay;
    private final IntSetting mouseSpeed = new IntSetting("Mouse speed", 12, 1, 30);
    private final MillisecondsSetting closeDelay = new MillisecondsSetting("Close delay", 150, 0, 1000);
    private final BooleanSetting mouseMovement = new BooleanSetting("Mouse movement", true);
    private final BooleanSetting lockMouse = new BooleanSetting("Lock mouse", true);

    public InventoryActionSettings(Consumer<Setting<?>> register, String silentName, boolean silentDefault, String silentModeDefault,
                                   int delayDefault, boolean cursor, BooleanSupplier adjustable) {
        this.cursor = cursor;
        silent = new BooleanSetting(silentName, silentDefault);
        silentMode = new ModeSetting("Silent mode", silentModeDefault, NORMAL, GRIM);
        delay = new MillisecondsSetting("Delay", delayDefault, 0, 1000);
        silentMode.visibleWhen(this::silent);
        delay.visibleWhen(adjustable);
        closeDelay.visibleWhen(() -> adjustable.getAsBoolean() && !(silent() && grim()));
        mouseMovement.visibleWhen(() -> adjustable.getAsBoolean() && !silent());
        mouseSpeed.visibleWhen(() -> adjustable.getAsBoolean() && mouseMovement());
        lockMouse.visibleWhen(() -> adjustable.getAsBoolean() && mouseMovement());
        List.of(silent, silentMode, delay, closeDelay).forEach(register);
        if (cursor) List.of(mouseMovement, mouseSpeed, lockMouse).forEach(register);
    }

    public int ticks() {
        int milliseconds = delay.get() + (silent() && grim() ? 0 : closeDelay.get());
        return 1 + Math.ceilDiv(milliseconds, TICK_MILLISECONDS);
    }

    @Override
    public boolean silent() {
        return silent.get();
    }

    @Override
    public boolean grim() {
        return silentMode.get().equals(GRIM);
    }

    @Override
    public boolean guarded() {
        return true;
    }

    @Override
    public long hoverWait() {
        return delay.get() * NANOS;
    }

    @Override
    public long closeDelayNanos() {
        return closeDelay.get() * NANOS;
    }

    @Override
    public int pool(int count) {
        return silent() ? count : 1;
    }

    @Override
    public boolean mouseMovement() {
        return cursor && !silent() && mouseMovement.get();
    }

    @Override
    public boolean lockMouse() {
        return lockMouse.get();
    }

    @Override
    public int mouseSpeed() {
        return mouseSpeed.get();
    }
}
