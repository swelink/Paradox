package cc.swelink.gui.screens;

import cc.swelink.renderer.SpringAnimation;
import cc.swelink.systems.modules.Category;

final class Panel {
    final Category category;
    float x;
    float y;
    float scroll;
    float targetX;
    float targetY;
    float amount = 1;
    final MomentumScroll scrolling = new MomentumScroll();
    final SpringAnimation amountMotion = new SpringAnimation(1);
    final SpringAnimation pinMotion = new SpringAnimation();
    final SpringAnimation scrollbarMotion = new SpringAnimation();
    final SpringAnimation scrollbarHover = new SpringAnimation();
    final SpringAnimation settleMotion = new SpringAnimation(1);
    float settle = 1;
    boolean open = true;
    boolean pinned;
    float pin;

    Panel(Category category, float x, float y) {
        this.category = category;
        this.x = this.targetX = x;
        this.y = this.targetY = y;
    }
}
