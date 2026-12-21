package cc.swelink.settings;

import java.awt.Color;
import java.util.Locale;
import java.util.function.BooleanSupplier;

public class ColorSetting extends Setting<Integer> {
    private static final long RAINBOW_NANOS = 4_000_000_000L;

    private final float[][] colors = new float[2][3];
    private final boolean[] rainbow = new boolean[2];
    private BooleanSupplier dual = () -> false;
    private int editing;

    public ColorSetting(String name, int color) {
        this(name, color, color);
    }

    public ColorSetting(String name, int first, int second) {
        super(name, first | 0xFF000000);
        restoreSecond(second);
        restoreFirst(first);
    }

    public ColorSetting dualWhen(BooleanSupplier condition) {
        dual = condition;
        return this;
    }

    public boolean dual() {
        return dual.getAsBoolean();
    }

    public int editing() {
        return dual() ? editing : 0;
    }

    public void edit(int index) {
        editing = Math.clamp(index, 0, 1);
    }

    public int second() {
        return rgb(colors[1][0], colors[1][1], colors[1][2]);
    }

    public int color(int index) {
        float[] color = colors[index];
        if (!rainbow[index]) return rgb(color[0], color[1], color[2]);
        float phase = (System.nanoTime() % RAINBOW_NANOS) / (float) RAINBOW_NANOS;
        return rgb((color[0] + phase) % 1, color[1], color[2]);
    }

    public boolean rainbow(int index) {
        return rainbow[index];
    }

    public void toggleRainbow() {
        rainbow[editing()] = !rainbow[editing()];
    }

    public int rainbowMask() {
        return (rainbow[0] ? 1 : 0) | (rainbow[1] ? 2 : 0);
    }

    public void restoreRainbow(int mask) {
        rainbow[0] = (mask & 1) != 0;
        rainbow[1] = (mask & 2) != 0;
    }

    public float hue() {
        return colors[editing()][0];
    }

    public float saturation() {
        return colors[editing()][1];
    }

    public float brightness() {
        return colors[editing()][2];
    }

    public void select(float hue, float saturation, float brightness) {
        store(editing(), hue, saturation, brightness);
    }

    public void selectRgb(int color) {
        restore(editing(), color);
    }

    public void restoreFirst(int color) {
        restore(0, color);
    }

    public void restoreSecond(int color) {
        restore(1, color);
    }

    public static int rgb(float hue, float saturation, float brightness) {
        return Color.HSBtoRGB(hue, saturation, brightness);
    }

    @Override
    public void cycle() {
    }

    @Override
    public String displayValue() {
        float[] color = colors[editing()];
        return String.format(Locale.ROOT, "#%06X", rgb(color[0], color[1], color[2]) & 0xFFFFFF);
    }

    private void restore(int index, int color) {
        float[] hsv = Color.RGBtoHSB((color >> 16) & 255, (color >> 8) & 255, color & 255, null);
        store(index, hsv[0], hsv[1], hsv[2]);
    }

    private void store(int index, float hue, float saturation, float brightness) {
        float[] color = colors[index];
        color[0] = Math.clamp(hue, 0, 1);
        color[1] = Math.clamp(saturation, 0, 1);
        color[2] = Math.clamp(brightness, 0, 1);
        if (index == 0) set(rgb(color[0], color[1], color[2]));
    }
}
