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
    private float targetCps = Float.NaN;
    private float noise;
    private float fatigue;
    private float phaseBias;
    private int phaseLeft;
    private int warmup;
    private int lastAttackTick;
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
        wait += TICKS_PER_SECOND * nextInterval();
    }

    private float nextInterval() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float low = Math.min(minCps.get(), maxCps.get());
        float high = Math.max(minCps.get(), maxCps.get());
        float range = high - low;
        int idle = countedTick - lastAttackTick;
        lastAttackTick = countedTick;
        if (Float.isNaN(targetCps) || idle > 20 || idle < 0) {
            fatigue = Math.max(0, fatigue - Math.max(idle, 0) * 0.004f);
            targetCps = low + random.nextFloat() * range;
            noise = 0;
            phaseLeft = 0;
            warmup = random.nextInt(1, 4);
        }
        fatigue = Math.min(1, fatigue + 0.005f + random.nextFloat() * 0.004f);
        if (--phaseLeft <= 0) {
            float roll = random.nextFloat();
            if (roll < 0.2f) {
                phaseBias = range * (0.25f + random.nextFloat() * 0.2f);
                phaseLeft = random.nextInt(3, 7);
            } else if (roll < 0.35f) {
                phaseBias = -range * (0.25f + random.nextFloat() * 0.2f);
                phaseLeft = random.nextInt(4, 11);
            } else {
                phaseBias = (float) random.nextGaussian() * range * 0.08f;
                phaseLeft = random.nextInt(6, 17);
            }
        }
        float drift = (low + range / 2 - targetCps) * 0.08f + (float) random.nextGaussian() * range * 0.15f;
        targetCps = Math.clamp(targetCps + drift, low, high);
        float cps = Math.clamp(targetCps + phaseBias - fatigue * range * 0.3f, low, high);
        noise = noise * 0.55f + (float) random.nextGaussian() * 0.2f;
        float interval = (float) Math.exp(noise) / cps;
        if (warmup > 0) {
            interval *= 1.2f + random.nextFloat() * 0.35f;
            warmup--;
        }
        float roll = random.nextFloat();
        if (roll < 0.035f) interval *= 0.45f + random.nextFloat() * 0.2f;
        else if (roll < 0.07f) interval *= 1.5f + random.nextFloat() * 0.9f;
        else if (roll < 0.08f) interval *= 2.6f + random.nextFloat() * 0.6f;
        return interval;
    }

    private boolean cps() {
        return mode.get().equals(CPS);
    }
}
