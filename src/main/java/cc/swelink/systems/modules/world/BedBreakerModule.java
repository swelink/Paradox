package cc.swelink.systems.modules.world;

import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.RaycastSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.combat.AimPointSettings;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.rotation.NearestAim;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationRaycast;
import cc.swelink.utils.rotation.RotationSettings;
import cc.swelink.utils.rotation.RotationUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class BedBreakerModule extends Module {
    private final boolean Bypass = true;

    private static final int PRIORITY = 2;
    private final RaycastSetting raycast = addSetting(new RaycastSetting());
    private final BooleanSetting breakCover = addSetting(new BooleanSetting("Break cover", true));
    private final RotationSettings rotations = new RotationSettings(this::addSetting);
    private final AimPointSettings aim = new AimPointSettings(this::addSetting, false);
    private BlockPos target;
    private BlockPos cover;
    private boolean mining;

    public BedBreakerModule() {
        super("BedBreaker", "Breaks nearby beds", Category.PLAYER);
        breakCover.visibleWhen(() -> !raycast.target());
        aim.setNearest(true);
    }

    @Override
    protected void onEnable() {
        reset();
    }

    @Override
    protected void onDisable() {
        reset();
    }

    @Override
    public void tick(Minecraft client) {
        if (!ready(client)) {
            reset();
            return;
        }
        var found = target == null ? null : aimAt(client, target);
        if (found == null) found = findTarget(client);
        if (found == null) {
            reset();
            return;
        }
        target = ((BlockHitResult) found.hit()).getBlockPos();
        rotations.request(client, rotationTo(client, found), PRIORITY);
    }

    @Override
    public void tickInput(Minecraft client) {
        if (target != null && raycast.target()) pickThroughBlocks(client);
        if (target != null && lookingAtTarget(client)) {
            startMining(client);
        } else {
            stopMining(client);
        }
    }

    private void reset() {
        stopMining(Minecraft.getInstance());
        target = cover = null;
    }

    private void stopMining(Minecraft client) {
        if (!mining) return;
        mining = false;
        var attack = client.options.keyAttack;
        attack.setDown(false);
        if (attack.isDown()) attack.setDown(true);
    }

    private static boolean ready(Minecraft client) {
        return Gameplay.canAct(client) && !client.player.isUsingItem() && !client.player.isHandsBusy();
    }

    private NearestAim findTarget(Minecraft client) {
        cover = null;
        var bed = findBed(client, raycast.target());
        if (bed != null || raycast.target() || !breakCover.get()) return bed;
        var covered = findBed(client, true);
        if (covered == null) return null;
        cover = coverOf(client, covered);
        return cover == null ? null : aimAt(client, cover);
    }

    private NearestAim findBed(Minecraft client, boolean throughBlocks) {
        var center = BlockPos.containing(client.player.getEyePosition());
        int radius = (int) Math.ceil(client.player.blockInteractionRange());
        NearestAim best = null;
        for (var pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            if (!isBed(client, pos)) continue;
            var found = aimAt(client, pos, throughBlocks);
            if (found != null && (best == null || found.angle() < best.angle())) best = found;
        }
        return best;
    }

    private BlockPos coverOf(Minecraft client, NearestAim covered) {
        var rotation = RotationUtils.lookAt(client.player.getEyePosition(), covered.hit().getLocation());
        var hit = RotationRaycast.blocks(rotation, client.player.blockInteractionRange(), ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        var state = client.level.getBlockState(pos);
        return state.getBlock() instanceof BedBlock || state.getDestroySpeed(client.level, pos) < 0 ? null : pos;
    }

    private NearestAim aimAt(Minecraft client, BlockPos pos) {
        return pos.equals(cover) || isBed(client, pos) ? aimAt(client, pos, raycast.target()) : null;
    }

    private NearestAim aimAt(Minecraft client, BlockPos pos, boolean throughBlocks) {
        var shape = client.level.getBlockState(pos).getShape(client.level, pos);
        if (shape.isEmpty()) return null;
        double range = client.player.blockInteractionRange();
        return NearestAim.find(client, rotations.current(client), shape.bounds().move(pos), range,
                rotation -> trace(rotation, range, pos, throughBlocks));
    }

    private static BlockHitResult trace(Rotation rotation, double range, BlockPos pos, boolean throughBlocks) {
        var hit = RotationRaycast.blocks(rotation, range, ClipContext.Fluid.NONE, throughBlocks ? pos.immutable() : null);
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
    }

    private Rotation rotationTo(Minecraft client, NearestAim found) {
        var eyes = client.player.getEyePosition();
        var area = aim.inset(client.level.getBlockState(target).getShape(client.level, target).bounds().move(target));
        var tracked = RotationUtils.lookAt(eyes, aim.track(target, area.getCenter(), area, eyes, rotations.current(client)));
        return trace(tracked, client.player.blockInteractionRange(), target, raycast.target()) != null ? tracked
                : RotationUtils.lookAt(eyes, found.hit().getLocation());
    }

    private static boolean isBed(Minecraft client, BlockPos pos) {
        return client.level.getBlockState(pos).getBlock() instanceof BedBlock;
    }

    private void pickThroughBlocks(Minecraft client) {
        var hit = trace(rotations.current(client), client.player.blockInteractionRange(), target, true);
        if (hit != null) client.hitResult = hit;
    }

    private boolean lookingAtTarget(Minecraft client) {
        return client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(target);
    }

    private void startMining(Minecraft client) {
        var attack = client.options.keyAttack;
        if (attack.isDown()) return;
        attack.setDown(true);
        mining = true;
    }
}
