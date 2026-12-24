package cc.swelink.systems.modules.combat;

import cc.swelink.Paradox;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.settings.RaycastSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.player.multiactions.MultiActionsModule;
import cc.swelink.utils.combat.AimPointSettings;
import cc.swelink.utils.combat.AttackTimingSettings;
import cc.swelink.utils.combat.AttackUtils;
import cc.swelink.utils.combat.CriticalHitTiming;
import cc.swelink.utils.combat.EnemyRaycast;
import cc.swelink.utils.combat.TargetFinder;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.SlotSelection;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationRaycast;
import cc.swelink.utils.rotation.RotationSettings;
import cc.swelink.utils.rotation.RotationUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class KillauraModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting critMode = addSetting(new ModeSetting("Crit mode", "Off", "Off", "Smart", "Strict"));
    private final AttackTimingSettings timing = new AttackTimingSettings(this::addSetting);
    private final IntSetting range = addSetting(new IntSetting("Range", 3, 1, 6));
    private final IntSetting fov = addSetting(new IntSetting("FOV", 360, 10, 360));
    private final RaycastSetting raycast = addSetting(new RaycastSetting());
    private final RotationSettings rotations = new RotationSettings(this::addSetting);
    private final AimPointSettings aim = new AimPointSettings(this::addSetting);

    public KillauraModule() {
        super("KillAura", "Hits players around you", Category.COMBAT);
    }

    @Override
    protected void onDisable() {
        Paradox.ROTATIONS.clear();
        CriticalHitTiming.resetSprint();
    }

    @Override
    public void tick(Minecraft client) {
        if (Paradox.MODULES.get(AutoTrapModule.class).trapping(client)) return;
        var target = target(client);
        if (target == null) return;
        Paradox.TARGETS.report(target);
        var eyes = client.player.getEyePosition();
        rotations.request(client, RotationUtils.lookAt(eyes, aim.trackVisible(target, eyes, rotations.current(client))), 1);
    }

    @Override
    public void tickInput(Minecraft client) {
        if (Paradox.MODULES.get(AutoTrapModule.class).trapping(client)) return;
        if (!Gameplay.canAct(client) || client.gameMode == null || client.player.isHandsBusy() || SlotSelection.isOwned()) {
            return;
        }
        var rotation = RotationRaycast.interactionRotation(client, 1);
        var enemy = raycast.target() ? target(client) : null;
        attack(client, enemy != null ? EnemyRaycast.trace(client, enemy, rotation) : client.hitResult);
        if (timing.cps()) swingOutOfReach(client, rotation);
    }

    public Player target(Minecraft client) {
        if (!isEnabled() || !Gameplay.canAct(client)) return null;
        var player = client.player;
        var eyes = player.getEyePosition();
        double maxDistance = range.get() * range.get();
        return TargetFinder.nearest(client, raycast.target(), target -> {
            if (target == player || TargetFinder.hitboxDistanceSqr(eyes, target) > maxDistance) return false;
            var point = aim.base(target, eyes);
            return eyes.distanceToSqr(point) >= 1.0e-8 && Math.abs(RotationUtils.yawDifference(
                    player.getYRot(), RotationUtils.lookAt(eyes, point).yaw())) <= fov.get() / 2f;
        }, target -> TargetFinder.hitboxDistanceSqr(eyes, target));
    }

    private void attack(Minecraft client, HitResult targetHit) {
        var player = client.player;
        if (!(targetHit instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player target)
                || !TargetFinder.eligible(client, target, true) || !AttackUtils.isInRange(player, hit)) {
            return;
        }
        var multiActions = Paradox.MODULES.get(MultiActionsModule.class);
        if (player.isUsingItem() && !multiActions.isEnabled()) return;
        Paradox.TARGETS.report(target);

        if (!timing.ready(player)) return;

        if (!critMode.get().equals("Off")) {
            boolean strict = critMode.get().equals("Strict");
            if (!CriticalHitTiming.canAttack(client, strict, true)) return;
            if (CriticalHitTiming.wouldCritical(player, true)) CriticalHitTiming.stopSprint();
            if (!CriticalHitTiming.canAttack(client, strict, false)) return;
        }

        var stack = player.getMainHandItem();
        if (!stack.isItemEnabled(client.level.enabledFeatures()) || player.cannotAttackWithItem(stack, 0)) return;
        if (player.isUsingItem() && multiActions.attackWhileUsing(client, () -> strike(client, target))) return;
        if (player.isUsingItem() && !multiActions.holdsWhileAttacking(player)) return;
        strike(client, target);
    }

    private void swingOutOfReach(Minecraft client, Rotation rotation) {
        var player = client.player;
        var target = target(client);
        if (target == null || player.isUsingItem() || EnemyRaycast.trace(client, target, rotation) != null) return;
        var hit = RotationRaycast.trace(rotation, range.get(), range.get(), ClipContext.Fluid.NONE, entity -> entity == target);
        if (!(hit instanceof EntityHitResult) || !timing.ready(player)) return;
        var stack = player.getMainHandItem();
        if (stack.has(DataComponents.PIERCING_WEAPON) || !stack.isItemEnabled(client.level.enabledFeatures())
                || player.cannotAttackWithItem(stack, 0)) return;
        AttackUtils.miss(player);
        timing.attacked();
    }

    private void strike(Minecraft client, Player target) {
        if (AttackUtils.attack(client, target)) timing.attacked();
    }
}
