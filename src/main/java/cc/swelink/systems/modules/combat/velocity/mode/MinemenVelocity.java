package cc.swelink.systems.modules.combat.velocity.mode;

import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.combat.velocity.VelocityModule;

import net.minecraft.client.Minecraft;

import java.util.Locale;

public final class MinemenVelocity extends VelocityMode {
    private static final double STRONGEST = 0.01;

    private final IntSetting strength = add(new IntSetting("Strength", 100, 0, 100) {
        @Override
        protected String formatValue(int value) {
            return String.format(Locale.ROOT, "%.2f", value / 100.0);
        }
    });

    public MinemenVelocity(VelocityModule module) {
        super(module, "Minemen");
    }

    @Override
    public void preTick(Minecraft client) {
        var player = client.player;
        if (player != null && player.hurtTime > 0 && !player.onGround()) {
            double scale = 1 - strength.get() / 100.0 * (1 - STRONGEST);
            player.setDeltaMovement(player.getDeltaMovement().multiply(scale, 1, scale));
        }
    }
}
