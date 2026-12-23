package cc.swelink.systems.modules.movement;

import cc.swelink.events.EventHandler;
import cc.swelink.events.InputEvent;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.Gameplay;

import net.minecraft.world.entity.player.Input;

public final class SprintModule extends Module {
    private final boolean Bypass = true;

    public SprintModule() {
        super("Sprint", "Holds the sprint key for you", Category.MOVEMENT);
    }

    @EventHandler(priority = 1)
    private void onInput(InputEvent event) {
        var input = event.input();
        if (input.sprint() || !Gameplay.canAct(event.client())) return;
        event.input(new Input(input.forward(), input.backward(), input.left(), input.right(),
                input.jump(), input.shift(), true));
    }
}
