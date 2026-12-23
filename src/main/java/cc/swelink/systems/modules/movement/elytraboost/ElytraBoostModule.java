package cc.swelink.systems.modules.movement.elytraboost;

import cc.swelink.mixin.FireworkRocketAccessor;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;

import java.util.Locale;

public final class ElytraBoostModule extends Module {
    private final boolean Bypass = true;

    private static final double VANILLA_ROCKET_SPEED = 1.5;
    private final IntSetting speed = addSetting(new IntSetting("Speed", 15, 1, 30) {
        @Override
        protected String formatValue(int value) {
            return String.format(Locale.ROOT, "%d b/s", value * 2);
        }
    });

    public ElytraBoostModule() {
        super("ElytraBoost", "Faster elytra with fireworks", Category.MOVEMENT);
    }

    public double rocketScale(LocalPlayer player) {
        return isEnabled() && player.isFallFlying() ? speed.get() / 10.0 / VANILLA_ROCKET_SPEED : 1;
    }

    public static boolean hasRocket(LocalPlayer player) {
        return !player.level().getEntitiesOfClass(FireworkRocketEntity.class, player.getBoundingBox().inflate(4),
                rocket -> ((FireworkRocketAccessor) rocket).paradox$attachedToEntity() == player && !rocket.isRemoved()).isEmpty();
    }
}
