package cc.swelink.gui.screens;

import cc.swelink.renderer.SpringAnimation;

final class ModuleAnimation {
    final SpringAnimation hoverMotion = new SpringAnimation();
    final SpringAnimation enabledMotion;
    final SpringAnimation openMotion = new SpringAnimation();
    final SpringAnimation shownMotion = new SpringAnimation(1);
    float open;
    float enabled;
    float hover;
    float shown = 1;

    ModuleAnimation(boolean enabled) {
        this.enabled = enabled ? 1 : 0;
        enabledMotion = new SpringAnimation(this.enabled);
    }
}
