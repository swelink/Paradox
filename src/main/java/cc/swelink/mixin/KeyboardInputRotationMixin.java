package cc.swelink.mixin;

import cc.swelink.systems.modules.combat.autototem.AutoTotemModule;
import cc.swelink.Paradox;
import cc.swelink.events.InputEvent;
import cc.swelink.systems.modules.movement.TargetStrafeModule;
import cc.swelink.utils.rotation.MoveFix;
import cc.swelink.utils.rotation.SilentMoveFix;
import cc.swelink.utils.rotation.SpoofMoveFix;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.entity.player.Input;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputRotationMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void paradox$correctInput(CallbackInfo ci) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || player.input != (Object) this) {
            return;
        }
        Input original = keyPresses;
        keyPresses = Paradox.EVENTS.post(new InputEvent(client, keyPresses)).input();
        Input movement = keyPresses;
        MoveFix correction = Paradox.ROTATIONS.movementCorrection();
        if (correction.silent()) {
            keyPresses = SilentMoveFix.correct(keyPresses, player, Paradox.ROTATIONS.movementYaw(player.getYRot()));
        } else {
            SilentMoveFix.reset();
        }
        Input strafe = Paradox.MODULES.get(TargetStrafeModule.class).remap(client, movement);
        if (strafe != null) keyPresses = strafe;
        boolean held = Paradox.MODULES.get(AutoTotemModule.class).holdsInput();
        if (held) keyPresses = Input.EMPTY;
        if (correction == MoveFix.SPOOF && strafe == null && !held) SpoofMoveFix.aim(movement, player.getYRot(), keyPresses,
                Paradox.ROTATIONS.movementYaw(player.getYRot()));
        boolean changed = keyPresses.forward() != original.forward() || keyPresses.backward() != original.backward()
                || keyPresses.left() != original.left() || keyPresses.right() != original.right();
        if (changed || strafe != null || correction.silent()) {
            float forward = (keyPresses.forward() ? 1 : 0) - (keyPresses.backward() ? 1 : 0);
            float sideways = (keyPresses.left() ? 1 : 0) - (keyPresses.right() ? 1 : 0);
            moveVector = new Vec2(sideways, forward).normalized();
        }
    }
}
