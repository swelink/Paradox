package cc.swelink.gui.screens;

import cc.swelink.renderer.SpringAnimation;

import java.util.ArrayList;
import java.util.List;

final class ModuleAnimation {
    static final class Ripple {
        final float x;
        final float y;
        final boolean on;
        float progress;

        Ripple(float x, float y, boolean on) {
            this.x = x;
            this.y = y;
            this.on = on;
        }
    }

    final SpringAnimation hoverMotion = new SpringAnimation();
    final SpringAnimation enabledMotion;
    final SpringAnimation openMotion = new SpringAnimation();
    final SpringAnimation shownMotion = new SpringAnimation(1);
    final List<Ripple> ripples = new ArrayList<>();
    float open;
    float enabled;
    float hover;
    float shown = 1;
    float rippleX = 0.5f;
    float rippleY = 0.5f;
    boolean fillOn;

    ModuleAnimation(boolean enabled) {
        this.enabled = enabled ? 1 : 0;
        fillOn = enabled;
        enabledMotion = new SpringAnimation(this.enabled);
    }

    void updateRipples(boolean enabled, float step) {
        boolean target = ripples.isEmpty() ? fillOn : ripples.getLast().on;
        if (target != enabled) ripples.add(new Ripple(rippleX, rippleY, enabled));
        for (Ripple ripple : ripples) ripple.progress = Math.min(1, ripple.progress + step);
        for (int i = ripples.size() - 1; i >= 0; i--) {
            if (ripples.get(i).progress < 1) continue;
            fillOn = ripples.get(i).on;
            ripples.subList(0, i + 1).clear();
            return;
        }
    }
}
