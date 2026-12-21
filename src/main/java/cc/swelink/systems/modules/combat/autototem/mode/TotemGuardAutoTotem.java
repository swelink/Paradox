package cc.swelink.systems.modules.combat.autototem.mode;

import cc.swelink.systems.modules.combat.autototem.AutoTotemModule;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

public final class TotemGuardAutoTotem extends AutoTotemMode {
    private static final int FIRST = 250;
    private static final int SPREAD = 450;
    private static final int DRAWS = 12;
    private static final int WINDOW = 4;
    private static final double DEVIATION = 80;
    private static final double TRACKED = 2000;
    private final ArrayDeque<Double> intervals = new ArrayDeque<>();
    private volatile long popAt;

    public TotemGuardAutoTotem(AutoTotemModule module) {
        super(module, "TotemGuard");
    }

    public void popped() {
        popAt = System.nanoTime();
    }

    public void recordInterval() {
        long pop = popAt;
        if (pop == 0) return;
        popAt = 0;
        double interval = (System.nanoTime() - pop) / 1_000_000.0;
        if (interval > TRACKED) return;
        intervals.addLast(interval);
        while (intervals.size() > WINDOW) intervals.removeFirst();
    }

    @Override
    public long hoverWait() {
        var random = ThreadLocalRandom.current();
        long pop = popAt;
        double elapsed = pop == 0 ? 0 : (System.nanoTime() - pop) / 1_000_000.0;
        if (pop == 0 || elapsed > TRACKED || intervals.size() < WINDOW) {
            return (long) (random.nextDouble(FIRST) * 1_000_000L);
        }
        double[] draws = new double[DRAWS];
        for (int i = 0; i < draws.length; i++) draws[i] = elapsed + random.nextDouble(SPREAD);
        Arrays.sort(draws);
        double best = draws[0];
        double bestDeviation = -1;
        for (double draw : draws) {
            double deviation = deviationWith(draw);
            if (deviation >= DEVIATION) {
                best = draw;
                break;
            }
            if (deviation > bestDeviation) {
                bestDeviation = deviation;
                best = draw;
            }
        }
        return (long) ((best - elapsed) * 1_000_000L);
    }

    private double deviationWith(double next) {
        double sum = next;
        for (double interval : intervals) sum += interval;
        double mean = sum / (intervals.size() + 1);
        double squares = (next - mean) * (next - mean);
        for (double interval : intervals) squares += (interval - mean) * (interval - mean);
        return Math.sqrt(squares / intervals.size());
    }

    @Override
    public long closeDelayNanos() {
        return 0;
    }

    @Override
    public int pool(int totems) {
        return totems;
    }
}
