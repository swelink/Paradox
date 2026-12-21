package cc.swelink.utils.combat;

import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.PercentSetting;
import cc.swelink.settings.Setting;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public final class AttackTimingSettings {
    private static final String CPS = "CPS";
    private static final float TICKS_PER_SECOND = 20;

    private final ModeSetting mode = new ModeSetting("Attack mode", "Cooldown", "Cooldown", CPS);
    private final PercentSetting swordCooldown = new PercentSetting("Sword cooldown", 90);
    private final PercentSetting itemCooldown = new PercentSetting("Item cooldown", 100);
    private final IntSetting minCps = new IntSetting("Min CPS", 8, 1, 20);
    private final IntSetting maxCps = new IntSetting("Max CPS", 12, 1, 20);
    private float wait;
    private int countedTick = -1;

    public AttackTimingSettings(Consumer<Setting<?>> register) {
        swordCooldown.visibleWhen(() -> !cps());
        itemCooldown.visibleWhen(() -> !cps());
        minCps.visibleWhen(this::cps);
        maxCps.visibleWhen(this::cps);
        register.accept(mode);
        register.accept(swordCooldown);
        register.accept(itemCooldown);
        register.accept(minCps);
        register.accept(maxCps);
    }

    public boolean ready(Player player) {
        if (cps()) {
            if (player.tickCount != countedTick) {
                countedTick = player.tickCount;
                wait = wait <= 0 ? 0 : wait - 1;
            }
            return wait <= 0;
        }
        int cooldown = player.getMainHandItem().is(ItemTags.SWORDS) ? swordCooldown.get() : itemCooldown.get();
        return player.getAttackStrengthScale(0) >= cooldown / 100f;
    }

    public void attacked() {
        wait += TICKS_PER_SECOND / nextCps();
    }

    private float nextCps() {
        float low = Math.min(minCps.get(), maxCps.get());
        float high = Math.max(minCps.get(), maxCps.get());
        return low + ThreadLocalRandom.current().nextFloat() * (high - low);
    }

    private boolean cps() {
        return mode.get().equals(CPS);
    }
}
