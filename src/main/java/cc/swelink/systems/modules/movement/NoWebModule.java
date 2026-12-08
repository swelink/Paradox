package cc.swelink.systems.modules.movement;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.events.InputEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.mixin.EntityStuckAccess;
import cc.swelink.mixin.LivingEntityJumpDelayAccess;
import cc.swelink.mixin.LocalPlayerInputAccess;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.combat.SafeAnchorModule;
import cc.swelink.utils.player.GrimWebs;
import cc.swelink.utils.rotation.MoveFix;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class NoWebModule extends Module {
    private static final double WEB_STEP = 0.32;
    private static final int PRIORITY = -2;
    private static final int[] ALL = {0, 1, -1, 2, -2, 3, -3, 4};
    private static final int[] FORWARD = {0, 1, -1};
    private static final int[] STRAIGHT = {0};
    private static final int[] NO_FORWARD = {2, -2, 3, -3, 4};
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Custom", "Custom", "Grim"));
    private final GrimWebs webs = new GrimWebs();
    private final Set<BlockPos> touched = new LinkedHashSet<>();
    private boolean otherStuck;
    private boolean webTick;
    private long lastWeb;
    private long lastWebTouch;
    private long lastMoving;
    private long lastRestart;

    public NoWebModule() {
        super("NoWeb", "No slowdown in cobwebs", Category.MOVEMENT);
    }

    public GrimWebs webs() {
        return webs;
    }

    public boolean stuck() {
        return isEnabled() && mode.get().equals("Custom");
    }

    private boolean grim() {
        return isEnabled() && mode.get().equals("Grim");
    }

    public boolean recentlyInWebs() {
        long now = System.currentTimeMillis();
        return now - lastWeb < 1500 || now - lastWebTouch < 1500;
    }

    public void touchedWeb(LocalPlayer player, BlockPos pos) {
        if (player != Minecraft.getInstance().player) return;
        lastWebTouch = System.currentTimeMillis();
        touched.add(pos.immutable());
    }

    public void slowedByOther(LocalPlayer player) {
        if (player == Minecraft.getInstance().player) otherStuck = true;
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @Override
    protected void onDisable() {
        webs.want(Set.of());
        webs.releaseAll();
        touched.clear();
        webTick = false;
    }

    @EventHandler(priority = 5)
    private void onIncomingPacket(IncomingPacketEvent event) {
        if (webs.hold(event.source(), event.packet(), othersDelay())) event.cancel();
    }

    @EventHandler(priority = 45)
    private void onPreTick(PreTickEvent event) {
        if (!grim()) webs.want(Set.of());
        webs.tickPre();
    }

    @EventHandler(priority = 10)
    private void onInput(InputEvent event) {
        var client = event.client();
        var player = client.player;
        touched.clear();
        otherStuck = false;
        if (!grim() || player == null) return;
        Input in = event.input();
        if (webTick) in = keepToWebStep(player, in);
        in = planLook(client, player, in);
        event.input(in);
    }

    private boolean othersDelay() {
        for (Module module : Paradox.MODULES.modules()) {
            if (module != this && module.delayRemaining() >= 0) return true;
        }
        return false;
    }

    private boolean itemSlowed() {
        return Paradox.MODULES.get(NoSlowModule.class).tracker().grimSlowed();
    }

    private Input keepToWebStep(LocalPlayer player, Input in) {
        double v = player.getDeltaMovement().horizontalDistance();
        boolean keys = in.forward() || in.backward() || in.left() || in.right();
        if (keys && v + accel(player) > WEB_STEP) {
            if (player.isSprinting()) {
                player.setSprinting(false);
                ((LocalPlayerInputAccess) player).paradox$setSprintTriggerTime(0);
            }
            in = new Input(false, false, false, false, in.jump(), in.shift(), false);
        }
        if (in.jump() && player.onGround() && (player.isSprinting() || in.sprint())) {
            in = new Input(in.forward(), in.backward(), in.left(), in.right(), false, in.shift(), in.sprint());
        }
        return in;
    }

    private Input planLook(Minecraft client, LocalPlayer player, Input keys) {
        if (Paradox.ROTATIONS.hasHigherPriority(PRIORITY) || player.isPassenger() || player.isFallFlying()
                || player.isSwimming() || player.isUsingItem() || player.getAbilities().flying
                || client.gui.screen() != null || client.options.keyAttack.isDown() || client.options.keyUse.isDown()
                || Paradox.MODULES.get(SafeAnchorModule.class).isEnabled() || webs.actedThisTick() || itemSlowed()) {
            return keys;
        }
        int f = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
        int s = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
        float camYaw = player.getYRot();
        float camPitch = player.getXRot();
        boolean walking = f != 0 || s != 0;
        float desired = camYaw + (float) Math.toDegrees(Math.atan2(-s, f));
        Vec3 end = predictEnd(player, walking, desired);
        double scale = player.getScale();
        double reach = player.blockInteractionRange();
        BlockPos web = urgent(player, end, walking ? desired : Float.NaN);
        BlockPos lock = webs.fastBreakLock();
        if (lock != null && player.level().getBlockState(lock).is(Blocks.COBWEB) && !webs.grimAir(lock)
                && lock.distToCenterSqr(end) < 9) {
            web = lock;
        }
        if (web == null || GrimWebs.face(end.x, end.y, end.z, camYaw, camPitch, scale, reach, web) != null) return keys;
        int[] slots = walking ? slots(player, keys, f) : STRAIGHT;
        Rotation server = Paradox.ROTATIONS.serverRotation();
        Rotation from = server != null ? server : new Rotation(camYaw, camPitch);
        double best = Double.MAX_VALUE;
        Rotation bestRotation = null;
        int bestSlot = 0;
        for (int slot : slots) {
            float yaw = walking ? desired - 45f * slot : yawTo(end, web);
            Float pitch = pitchFor(end, yaw, web, scale, reach);
            if (pitch == null) continue;
            Rotation snapped = RotationUtils.snapToSensitivity(new Rotation(yaw, pitch), from);
            if (GrimWebs.face(end.x, end.y, end.z, snapped.yaw(), snapped.pitch(), scale, reach, web) == null) continue;
            double cost = Math.abs(Mth.wrapDegrees(snapped.yaw() - camYaw)) + Math.abs(snapped.pitch() - camPitch) * 0.3;
            if (cost < best) {
                best = cost;
                bestRotation = snapped;
                bestSlot = slot;
            }
        }
        if (bestRotation == null) return keys;
        Paradox.ROTATIONS.requestExact(bestRotation, PRIORITY, MoveFix.SILENT);
        Paradox.ROTATIONS.apply(client);
        if (walking && Math.abs(bestSlot) > 1 && f > 0) ((LocalPlayerInputAccess) player).paradox$setSprintTriggerTime(0);
        return keys;
    }

    private static int[] slots(LocalPlayer player, Input keys, int f) {
        if (!player.isSprinting()) return ALL;
        if (f <= 0) return NO_FORWARD;
        boolean jumpNow = keys.jump() && player.onGround() && ((LivingEntityJumpDelayAccess) player).paradox$noJumpDelay() == 0;
        return jumpNow ? STRAIGHT : FORWARD;
    }

    private static Vec3 predictEnd(LocalPlayer player, boolean walking, float desired) {
        Vec3 v = player.getDeltaMovement();
        double vx = v.x;
        double vz = v.z;
        if (walking) {
            double accel = accel(player);
            vx += -Mth.sin(desired * Mth.DEG_TO_RAD) * accel;
            vz += Mth.cos(desired * Mth.DEG_TO_RAD) * accel;
        }
        Vec3 stuck = ((EntityStuckAccess) player).paradox$stuckSpeedMultiplier();
        if (stuck.lengthSqr() > 1.0E-7) {
            vx *= stuck.x;
            vz *= stuck.z;
        }
        return player.position().add(vx, 0, vz);
    }

    private static double accel(LocalPlayer player) {
        if (player.onGround()) {
            float slip = player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction();
            return player.getSpeed() * (0.21600002f / (slip * slip * slip));
        }
        return player.isSprinting() ? 0.026 : 0.02;
    }

    private static Iterable<BlockPos> blocks(AABB box) {
        return BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ));
    }

    private BlockPos urgent(LocalPlayer player, Vec3 end, float heading) {
        var level = player.level();
        AABB box = player.getDimensions(player.getPose()).makeBoundingBox(end);
        double ahead = 0.6 + 2 * player.getDeltaMovement().horizontalDistance();
        AABB region = box.inflate(ahead, 0, ahead).expandTowards(0, -1, 0).expandTowards(0, 0.5, 0);
        double hx = Float.isNaN(heading) ? 0 : -Mth.sin(heading * Mth.DEG_TO_RAD);
        double hz = Float.isNaN(heading) ? 0 : Mth.cos(heading * Mth.DEG_TO_RAD);
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos pos : blocks(region)) {
            if (!level.getBlockState(pos).is(Blocks.COBWEB) || webs.grimAir(pos)) continue;
            double gap = gap(box, new AABB(pos));
            if (gap > 0) {
                double dx = pos.getX() + 0.5 - end.x;
                double dz = pos.getZ() + 0.5 - end.z;
                if (Float.isNaN(heading) || dx * hx + dz * hz <= 0) continue;
            }
            if (gap < bestScore) {
                bestScore = gap;
                best = pos.immutable();
            }
        }
        return best;
    }

    private static double gap(AABB a, AABB b) {
        double dx = Math.max(0, Math.max(b.minX - a.maxX, a.minX - b.maxX));
        double dy = Math.max(0, Math.max(b.minY - a.maxY, a.minY - b.maxY));
        double dz = Math.max(0, Math.max(b.minZ - a.maxZ, a.minZ - b.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float yawTo(Vec3 from, BlockPos pos) {
        double dx = pos.getX() + 0.5 - from.x;
        double dz = pos.getZ() + 0.5 - from.z;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static Float pitchFor(Vec3 end, float yaw, BlockPos web, double scale, double reach) {
        double dx = -Mth.sin(yaw * Mth.DEG_TO_RAD);
        double dz = Mth.cos(yaw * Mth.DEG_TO_RAD);
        AABB box = new AABB(web).deflate(0.05);
        double tMin = 0;
        double tMax = Double.MAX_VALUE;
        double[][] axes = {{end.x, dx, box.minX, box.maxX}, {end.z, dz, box.minZ, box.maxZ}};
        for (double[] a : axes) {
            if (Math.abs(a[1]) < 1.0E-9) {
                if (a[0] < a[2] || a[0] > a[3]) return null;
            } else {
                double t1 = (a[2] - a[0]) / a[1];
                double t2 = (a[3] - a[0]) / a[1];
                tMin = Math.max(tMin, Math.min(t1, t2));
                tMax = Math.min(tMax, Math.max(t1, t2));
            }
        }
        if (tMin > tMax) return null;
        double[] along = {(tMin + tMax) / 2, tMin + (tMax - tMin) * 0.25, tMin + (tMax - tMin) * 0.75};
        double[] heights = {0.5, 0.25, 0.75};
        for (double t : along) {
            for (double h : heights) {
                for (double e : GrimWebs.EYES) {
                    double rise = web.getY() + h - (end.y + e * scale);
                    float pitch = (float) -Math.toDegrees(Math.atan2(rise, Math.max(t, 0.001)));
                    if (GrimWebs.face(end.x, end.y, end.z, yaw, pitch, scale, reach, web) != null) return pitch;
                }
            }
        }
        return null;
    }

    public void beforeMovementPacket(LocalPlayer player) {
        if (player != Minecraft.getInstance().player) return;
        boolean other = otherStuck;
        List<BlockPos> inside = new ArrayList<>(touched);
        touched.clear();
        otherStuck = false;
        webTick = false;
        if (!grim() || player.isPassenger()) {
            webs.want(Set.of());
            return;
        }
        boolean moving = moving(player);
        long now = System.currentTimeMillis();
        if (!inside.isEmpty()) lastWeb = now;
        if (moving) lastMoving = now;
        webs.want(moving || now - lastMoving < 400 ? needed(player, inside) : Set.of());
        List<BlockPos> left = new ArrayList<>();
        for (BlockPos pos : inside) {
            if (!webs.grimAir(pos)) left.add(pos);
        }
        if (moving && unlockFastBreak(player)) {
            if (left.isEmpty() && !inside.isEmpty() && !other) free(player);
            return;
        }
        if (inside.isEmpty() || left.isEmpty()) {
            if (moving) ahead(player);
            if (inside.isEmpty()) return;
        }
        if (other) return;
        if (!left.isEmpty()) {
            if (!moving || !serverAllows(player)) return;
            BlockPos pick = left.getFirst();
            for (BlockPos pos : left) {
                if (webs.inView(player, pos)) {
                    pick = pos;
                    break;
                }
            }
            if (!webs.breakWeb(player, pick, itemSlowed()) || left.size() > 1) return;
        }
        free(player);
    }

    private void free(LocalPlayer player) {
        ((EntityStuckAccess) player).paradox$setStuckSpeedMultiplier(Vec3.ZERO);
        webTick = true;
    }

    private boolean websNear(LocalPlayer player) {
        double reach = 0.4 + 2 * player.getDeltaMovement().horizontalDistance();
        for (BlockPos pos : blocks(player.getBoundingBox().inflate(reach, 0.6, reach))) {
            if (player.level().getBlockState(pos).is(Blocks.COBWEB)) return true;
        }
        return false;
    }

    private boolean unlockFastBreak(LocalPlayer player) {
        BlockPos lock = webs.fastBreakLock();
        if (lock == null) return false;
        var level = player.level();
        if (level.getBlockState(lock).is(Blocks.COBWEB) && !webs.grimAir(lock) && webs.inView(player, lock)) {
            return webs.breakWeb(player, lock, itemSlowed());
        }
        long now = System.currentTimeMillis();
        if (now - lastRestart < 600 || !websNear(player)) return false;
        BlockPos best = null;
        double bestGap = Double.MAX_VALUE;
        AABB box = player.getBoundingBox();
        double reach = 0.6 + 2 * player.getDeltaMovement().horizontalDistance();
        for (BlockPos pos : blocks(box.inflate(reach, 0.5, reach))) {
            if (level.getBlockState(pos).is(Blocks.COBWEB) && !webs.grimAir(pos) && webs.inView(player, pos)) {
                double gap = gap(box, new AABB(pos));
                if (gap < bestGap) {
                    bestGap = gap;
                    best = pos.immutable();
                }
            }
        }
        if (best == null || !player.onGround() || !webs.grimOnGround() || player.isUsingItem()
                || Minecraft.getInstance().gui.screen() != null) return false;
        int slot = -1;
        var state = level.getBlockState(best);
        double damage = state.getDestroyProgress(player, level, best);
        if (damage < 0.05) {
            var inventory = player.getInventory();
            int current = inventory.getSelectedSlot();
            for (int i = 0; i < 9; i++) {
                if (i == current || inventory.getItem(i).isEmpty()) continue;
                inventory.setSelectedSlot(i);
                double d = state.getDestroyProgress(player, level, best);
                if (d > damage) {
                    damage = d;
                    slot = i;
                }
            }
            inventory.setSelectedSlot(current);
        }
        if (damage < 0.05 || !webs.canRestart(damage) || !webs.startWeb(player, best, slot, damage, itemSlowed())) return false;
        lastRestart = now;
        return true;
    }

    private void ahead(LocalPlayer player) {
        var level = player.level();
        Vec3 v = player.getDeltaMovement();
        double reach = 0.6 + 3 * v.horizontalDistance();
        AABB region = player.getBoundingBox().inflate(reach, 0, reach).expandTowards(0, -1, 0).expandTowards(0, 0.5, 0);
        BlockPos best = null;
        double bestGap = Double.MAX_VALUE;
        for (BlockPos pos : blocks(region)) {
            if (!level.getBlockState(pos).is(Blocks.COBWEB) || webs.grimAir(pos)) continue;
            double dx = pos.getX() + 0.5 - player.getX();
            double dz = pos.getZ() + 0.5 - player.getZ();
            if (v.horizontalDistanceSqr() > 1.0E-6 && dx * v.x + dz * v.z <= 0) continue;
            double gap = gap(player.getBoundingBox(), new AABB(pos));
            if (gap < bestGap && webs.inView(player, pos)) {
                bestGap = gap;
                best = pos.immutable();
            }
        }
        if (best != null && serverAllows(player)) webs.breakWeb(player, best, itemSlowed());
    }

    private static Set<BlockPos> needed(LocalPlayer player, List<BlockPos> inside) {
        Set<BlockPos> out = new HashSet<>(inside);
        double reach = 0.6 + 3 * player.getDeltaMovement().horizontalDistance();
        for (BlockPos pos : blocks(player.getBoundingBox().inflate(reach, 0.5, reach))) {
            if (player.level().getBlockState(pos).is(Blocks.COBWEB)) out.add(pos.immutable());
        }
        return out.isEmpty() ? Set.of() : out;
    }

    private static boolean moving(LocalPlayer player) {
        Input in = player.input.keyPresses;
        return in.forward() || in.backward() || in.left() || in.right() || in.jump() || !player.onGround()
                || player.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4;
    }

    private static boolean serverAllows(LocalPlayer player) {
        return player.getDeltaMovement().horizontalDistance() + accel(player) <= WEB_STEP;
    }

    public boolean holdsMining(BlockPos pos) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (!grim() || player == null || client.level == null || player.isShiftKeyDown()) return false;
        if (webs.finishedWithin(350) || recentlyInWebs() || webs.holding()) return true;
        var state = client.level.getBlockState(pos);
        if (state.is(Blocks.COBWEB)) return true;
        if (state.getDestroyProgress(player, client.level, pos) >= 0.15 || hotbarCutsWebs(player)) return false;
        var origin = player.blockPosition();
        for (BlockPos near : BlockPos.betweenClosed(origin.offset(-8, -4, -8), origin.offset(8, 4, 8))) {
            if (client.level.getBlockState(near).is(Blocks.COBWEB)) return true;
        }
        return false;
    }

    private static boolean hotbarCutsWebs(LocalPlayer player) {
        var web = Blocks.COBWEB.defaultBlockState();
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).getDestroySpeed(web) > 1.5f) return true;
        }
        return false;
    }
}
