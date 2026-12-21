package cc.swelink.systems.modules.player;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.InteractionEvent;
import cc.swelink.events.TargetRefreshEvent;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.EntityHitResult;

public final class SpinbotModule extends Module {
    private final boolean Bypass = true;

    private final RotationSettings rotations = new RotationSettings(this::addSetting);
    private LocalPlayer spinningPlayer;
    private float yawOffset;

    public SpinbotModule() {
        super("SpinBot", "Spin the botnet", Category.PLAYER);
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (!Gameplay.canAct(client)) {
            return;
        }

        if (spinningPlayer != player) {
            spinningPlayer = player;
            yawOffset = 0;
        }
        float step = rotations.degreesPerTick();
        yawOffset = Mth.wrapDegrees(yawOffset + step);
        float yaw = player.getYRot() + (rotations.silent() ? yawOffset : step);
        rotations.request(client, new Rotation(Mth.wrapDegrees(yaw), 90), -1);
    }

    public boolean holdsLocalView() {
        return isEnabled() && rotations.silent();
    }

    public void beforeInteraction(Minecraft client) {
        if (holdsLocalView() && client.player != null && client.level != null && !Paradox.ROTATIONS.hasHigherPriority(-1)) {
            rotations.holdLocalRotation(client);
        }
    }

    public void refreshLocalTarget(Minecraft client) {
        if (!holdsLocalView() || client.player == null || client.level == null || Paradox.ROTATIONS.hasHigherPriority(-1)) {
            return;
        }
        client.hitResult = client.player.raycastHitResult(1, client.player);
        client.crosshairPickEntity = client.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
    }

    @Override
    protected void onDisable() {
        spinningPlayer = null;
        Paradox.ROTATIONS.clear();
    }

    @EventHandler(priority = 10)
    private void onInteraction(InteractionEvent event) {
        beforeInteraction(event.client());
    }

    @EventHandler(priority = 10)
    private void onTargetRefresh(TargetRefreshEvent event) {
        refreshLocalTarget(event.client());
    }
}
