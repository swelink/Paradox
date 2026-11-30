package cc.swelink.utils.player;

import cc.swelink.mixin.ClientLevelPredictionAccess;
import cc.swelink.utils.network.CombatLagPackets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class GrimWebs {
    public static final double[] EYES = {0.4, 1.27, 1.62};
    private static final double JITTER = 30;
    private static final double FAST_BREAK_BUDGET = 650;
    private static final long MAX_HOLD = 2500;
    private static final long HOLD_COOLDOWN = 500;

    private record Held(Packet<?> packet, int ping, long at) {
    }

    private final Minecraft mc = Minecraft.getInstance();
    private final ArrayDeque<int[]> unanswered = new ArrayDeque<>();
    private final Map<BlockPos, int[]> broken = new HashMap<>();
    private final ArrayDeque<Integer> unacked = new ArrayDeque<>();
    private final ArrayDeque<Held> held = new ArrayDeque<>();
    private int pings, answered, pingRun;
    private boolean lastWasPing;
    private BlockPos fbTarget, lastStart, lastCancel;
    private long fbStart, fbLastFinish, lastOwnFinish, holdCooldownUntil;
    private double fbDamage, fbBalance, fbDelayBalance;
    private Direction lastFace;
    private boolean entity, used, dug, sprint, moved, teleport, placed, gOnGround;
    private double gx, gy, gz;
    private float gYaw, gPitch;
    private volatile Set<BlockPos> needed = Set.of();
    private boolean holding;
    private ClientPacketListener holdListener;
    public String lastMiss;

    public synchronized boolean grimAir(BlockPos pos) {
        int[] b = broken.get(pos);
        return b != null && (b[2] < 0 || answered < b[2]);
    }

    public synchronized boolean finishedWithin(long ms) {
        return System.currentTimeMillis() - lastOwnFinish < ms;
    }

    public synchronized boolean actedThisTick() {
        return entity || used;
    }

    public synchronized boolean grimOnGround() {
        return gOnGround;
    }

    public synchronized boolean holding() {
        return holding;
    }

    public void want(Set<BlockPos> webs) {
        needed = webs;
    }

    private boolean miss(String why) {
        lastMiss = why;
        return false;
    }

    private String blocked(LocalPlayer player, BlockPos pos, boolean itemSlowed) {
        if (mc.getConnection() == null || mc.gameMode == null || mc.level == null) return "no world";
        if (player.isUsingItem() || itemSlowed) return "item in use";
        if (mc.gameMode.isDestroying()) return "mining";
        if (entity || used) return "hit or use this tick";
        if (dug) return "dug this tick";
        if (sprint) return "sprint packet first";
        if (teleport || !placed) return "teleport";
        if (lastFace != null) return "cancel face";
        if (broken.containsKey(pos)) return "already air";
        return null;
    }

    public boolean breakWeb(LocalPlayer player, BlockPos pos, boolean itemSlowed) {
        boolean cancel;
        Direction face;
        synchronized (this) {
            String why = blocked(player, pos, itemSlowed);
            if (why != null) return miss(why);
            if (fastBreakBalanceAfter(System.currentTimeMillis()) > FAST_BREAK_BUDGET) return miss("fastbreak");
            face = face(gx, gy, gz, gYaw, gPitch, player.getScale(), player.blockInteractionRange(), pos);
            if (face == null) return miss("not in view");
            cancel = !pos.equals(lastCancel) && !pos.equals(lastStart);
        }
        var net = mc.getConnection();
        if (cancel) net.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.DOWN));
        net.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, pos, face, nextSequence()));
        net.send(ServerboundPunchPacket.INSTANCE);
        synchronized (this) {
            lastOwnFinish = System.currentTimeMillis();
        }
        return true;
    }

    public boolean startWeb(LocalPlayer player, BlockPos pos, int slot, double damage, boolean itemSlowed) {
        Direction face;
        synchronized (this) {
            String why = blocked(player, pos, itemSlowed);
            if (why != null) return miss(why);
            face = face(gx, gy, gz, gYaw, gPitch, player.getScale(), player.blockInteractionRange(), pos);
            if (face == null) return miss("not in view");
        }
        var net = mc.getConnection();
        int current = player.getInventory().getSelectedSlot();
        boolean swap = slot >= 0 && slot != current;
        if (swap) net.send(new ServerboundSetCarriedItemPacket(slot));
        net.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, face, nextSequence()));
        net.send(ServerboundPunchPacket.INSTANCE);
        if (swap) net.send(new ServerboundSetCarriedItemPacket(current));
        synchronized (this) {
            if (pos.equals(fbTarget)) fbDamage = Math.max(fbDamage, damage);
        }
        return true;
    }

    private int nextSequence() {
        var prediction = ((ClientLevelPredictionAccess) mc.level).paradox$predictionHandler().startPredicting();
        int sequence = prediction.currentSequence();
        prediction.close();
        return sequence;
    }

    public synchronized boolean inView(LocalPlayer player, BlockPos pos) {
        return placed && face(gx, gy, gz, gYaw, gPitch, player.getScale(), player.blockInteractionRange(), pos) != null;
    }

    private double fastBreakBalanceAfter(long now) {
        if (fbTarget == null) return 0;
        double missing = Math.ceil(1 / fbDamage) * 50 - (now - fbStart) + JITTER;
        double balance = Mth.clamp(fbBalance, -1000, 1000);
        return missing < 25 ? balance * 0.9 : balance + missing;
    }

    public synchronized BlockPos fastBreakLock() {
        return fbTarget != null && Double.isFinite(fbDamage) ? fbTarget : null;
    }

    public synchronized boolean canRestart(double damage) {
        double delay = System.currentTimeMillis() - fbLastFinish - JITTER;
        double delayBalance = delay >= 275 ? fbDelayBalance * 0.9 : fbDelayBalance + 300 - delay;
        if (delayBalance > FAST_BREAK_BUDGET) return false;
        double missing = Math.ceil(1 / damage) * 50 - 50 + JITTER;
        double balance = Mth.clamp(fbBalance, -1000, 1000);
        return (missing < 25 ? balance * 0.9 : balance + missing) <= FAST_BREAK_BUDGET;
    }

    public static Direction face(double x, double y, double z, float yaw, float pitch, double scale, double reach, BlockPos pos) {
        double lo = y + EYES[0] * scale;
        double hi = y + EYES[2] * scale;
        AABB block = new AABB(pos);
        double range = reach - 0.05;
        double nearest = Double.MAX_VALUE;
        for (double e : EYES) {
            double ey = y + e * scale;
            double dx = Math.max(0, Math.max(block.minX - x, x - block.maxX));
            double dy = Math.max(0, Math.max(block.minY - ey, ey - block.maxY));
            double dz = Math.max(0, Math.max(block.minZ - z, z - block.maxZ));
            nearest = Math.min(nearest, dx * dx + dy * dy + dz * dz);
        }
        if (nearest > range * range) return null;
        double m = 0.001;
        if (x > block.minX + m && x < block.maxX - m && z > block.minZ + m && z < block.maxZ - m
                && hi > block.minY + m && lo < block.maxY - m) return Direction.UP;
        if (!lookHits(x, y, z, yaw, pitch, block, scale, range)) return null;
        if (hi >= block.maxY + m) return Direction.UP;
        if (lo <= block.minY - m) return Direction.DOWN;
        if (x <= block.minX - m) return Direction.WEST;
        if (x >= block.maxX + m) return Direction.EAST;
        if (z <= block.minZ - m) return Direction.NORTH;
        return z >= block.maxZ + m ? Direction.SOUTH : null;
    }

    private static boolean lookHits(double x, double y, double z, float yaw, float pitch, AABB block, double scale, double range) {
        Vec3 dir = Vec3.directionFromRotation(pitch, yaw);
        AABB inner = block.deflate(0.002);
        for (double e : EYES) {
            Vec3 from = new Vec3(x, y + e * scale, z);
            if (inner.clip(from, from.add(dir.scale(range))).isPresent()) return true;
        }
        return false;
    }

    public synchronized void arrived(Packet<?> packet) {
        if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> child : bundle.subPackets()) arrived(child);
            return;
        }
        if (packet instanceof ClientboundPingPacket ping) {
            unanswered.add(new int[]{++pings, ping.getId()});
            lastWasPing = true;
            pingRun++;
            return;
        }
        if (packet instanceof ClientboundBlockChangedAckPacket ack) {
            int confirmed = 0;
            while (!unacked.isEmpty() && unacked.peek() <= ack.sequence()) {
                unacked.poll();
                confirmed++;
            }
            int run = lastWasPing ? Math.min(confirmed, pingRun) : 0;
            int first = run > 0 ? pings - run + 1 : pings;
            for (int[] b : broken.values()) {
                if (b[2] < 0 && b[0] <= ack.sequence()) {
                    b[2] = first;
                    b[3] = pings;
                }
            }
            broken.values().removeIf(b -> b[3] >= 0 && b[3] <= answered);
        } else if (packet instanceof ClientboundLoginPacket || packet instanceof ClientboundRespawnPacket) {
            reset();
        }
        lastWasPing = false;
        pingRun = 0;
    }

    private void reset() {
        broken.clear();
        unacked.clear();
        fbTarget = lastStart = lastCancel = null;
        lastFace = null;
        fbDamage = fbBalance = fbDelayBalance = 0;
        fbStart = fbLastFinish = 0;
        entity = used = dug = sprint = moved = teleport = placed = false;
    }

    private int firstNeededPing() {
        Set<BlockPos> need = needed;
        int first = Integer.MAX_VALUE;
        for (var e : broken.entrySet()) {
            int[] b = e.getValue();
            if (need.contains(e.getKey())) first = Math.min(first, b[2] >= 0 ? b[2] : b[1] + 1);
        }
        return first;
    }

    private int pingIndex(ClientboundPingPacket ping) {
        for (int[] entry : unanswered) {
            if (entry[1] == ping.getId()) return entry[0];
        }
        return 0;
    }

    public boolean hold(ClientPacketListener listener, Packet<?> packet, boolean othersDelay) {
        List<Held> goFirst;
        long now = System.currentTimeMillis();
        synchronized (this) {
            if (holding && listener != holdListener) {
                held.clear();
                holding = false;
            }
            if (packet instanceof ClientboundDisconnectPacket || CombatLagPackets.changesWorld(packet)) {
                held.clear();
                holding = false;
                return false;
            }
            int ping = packet instanceof ClientboundPingPacket p ? pingIndex(p) : 0;
            if (!holding) {
                if (ping > 0 && !needed.isEmpty() && listener == mc.getConnection() && now >= holdCooldownUntil
                        && ping >= firstNeededPing() && !othersDelay) {
                    holding = true;
                    holdListener = listener;
                    held.add(new Held(packet, ping, now));
                    return true;
                }
                return false;
            }
            if (!(packet instanceof ClientboundPlayerPositionPacket)) {
                held.add(new Held(packet, ping, now));
                return true;
            }
            goFirst = new ArrayList<>(held);
            held.clear();
            holding = false;
            holdCooldownUntil = now + HOLD_COOLDOWN;
        }
        for (Held h : goFirst) deliver(listener, h.packet());
        return false;
    }

    public void tickPre() {
        long now = System.currentTimeMillis();
        List<Held> out = new ArrayList<>();
        ClientPacketListener listener;
        synchronized (this) {
            if (!holding) return;
            listener = holdListener;
            Held head = held.peek();
            boolean tooLong = head != null && now - head.at() > MAX_HOLD;
            if (tooLong) holdCooldownUntil = now + HOLD_COOLDOWN;
            boolean all = tooLong || needed.isEmpty();
            int cut = all ? Integer.MAX_VALUE : firstNeededPing();
            while (!held.isEmpty()) {
                Held h = held.peek();
                if (h.ping() > 0 && h.ping() >= cut) break;
                out.add(held.poll());
            }
            if (held.isEmpty()) holding = false;
        }
        for (Held h : out) deliver(listener, h.packet());
    }

    public void releaseAll() {
        List<Held> out;
        ClientPacketListener listener;
        synchronized (this) {
            if (!holding) return;
            listener = holdListener;
            out = new ArrayList<>(held);
            held.clear();
            holding = false;
            holdCooldownUntil = System.currentTimeMillis() + HOLD_COOLDOWN;
        }
        for (Held h : out) deliver(listener, h.packet());
    }

    @SuppressWarnings("unchecked")
    private void deliver(ClientPacketListener listener, Packet<?> packet) {
        if (listener == null || listener != mc.getConnection() || !listener.getConnection().isConnected()) return;
        var typed = (Packet<ClientPacketListener>) packet;
        if (!listener.shouldHandleMessage(typed)) return;
        try {
            typed.handle(listener);
        } catch (Exception exception) {
            listener.onPacketError(typed, exception);
        }
    }

    public synchronized void sent(Packet<?> packet) {
        if (packet instanceof ServerboundPongPacket pong) {
            answer(pong.getId());
        } else if (packet instanceof ServerboundPlayerActionPacket action) {
            if (action.getSequence() > 0) unacked.add(action.getSequence());
            acted(action, System.currentTimeMillis());
        } else if (packet instanceof ServerboundInteractPacket || packet instanceof ServerboundAttackPacket) {
            entity = true;
        } else if (packet instanceof ServerboundUseItemPacket item) {
            if (item.sequence() > 0) unacked.add(item.sequence());
            used = true;
        } else if (packet instanceof ServerboundUseItemOnPacket block) {
            if (block.sequence() > 0) unacked.add(block.sequence());
            used = true;
        } else if (packet instanceof ServerboundPlayerCommandPacket command) {
            if (command.getAction() == ServerboundPlayerCommandPacket.Action.START_SPRINTING
                    || command.getAction() == ServerboundPlayerCommandPacket.Action.STOP_SPRINTING) sprint = true;
        } else if (packet instanceof ServerboundPunchPacket) {
            seen();
        } else if (packet instanceof ServerboundAcceptTeleportationPacket) {
            teleport = true;
        } else if (packet instanceof ServerboundMovePlayerPacket move) {
            if (move.hasPosition()) {
                gx = move.getX(gx);
                gy = move.getY(gy);
                gz = move.getZ(gz);
                placed = true;
            }
            if (move.hasRotation()) {
                gYaw = move.getYRot(gYaw);
                gPitch = move.getXRot(gPitch);
            }
            gOnGround = move.isOnGround();
            seen();
            if (teleport) {
                teleport = false;
            } else {
                tick();
                moved = true;
            }
        } else if (packet instanceof ServerboundClientTickEndPacket) {
            if (!moved) tick();
            moved = false;
        }
    }

    private void tick() {
        entity = used = dug = sprint = false;
    }

    private void seen() {
        if (fbTarget != null) fbDamage = Math.max(fbDamage, damage(fbTarget));
    }

    private double damage(BlockPos pos) {
        var player = mc.player;
        if (grimAir(pos)) return Double.POSITIVE_INFINITY;
        if (player == null || mc.level == null) return 0;
        var state = mc.level.getBlockState(pos);
        return state.isAir() ? Double.POSITIVE_INFINITY : state.getDestroyProgress(player, mc.level, pos);
    }

    private void acted(ServerboundPlayerActionPacket action, long now) {
        BlockPos pos = action.getPos().immutable();
        switch (action.getAction()) {
            case START_DESTROY_BLOCK -> {
                dug = true;
                fbStart = now - (fbTarget == null ? 50 : 0);
                fbTarget = pos;
                fbDamage = damage(pos);
                double delay = now - fbLastFinish;
                fbDelayBalance = delay >= 275 ? fbDelayBalance * 0.9 : fbDelayBalance + 300 - delay;
                fbDelayBalance = Mth.clamp(fbDelayBalance, -1000, 1000);
                lastCancel = null;
                lastStart = pos;
                if (action.getDirection() == lastFace) lastFace = null;
            }
            case STOP_DESTROY_BLOCK -> {
                dug = true;
                if (fbTarget != null) {
                    fbBalance = fastBreakBalanceAfter(now);
                    fbLastFinish = fbStart = now;
                }
                if (mc.level != null) {
                    var state = mc.level.getBlockState(pos);
                    if (!state.isAir() && !state.is(Blocks.WATER) && !state.is(Blocks.LAVA)
                            && state.getDestroySpeed(mc.level, pos) >= 0) {
                        broken.put(pos, new int[]{action.getSequence(), pings, -1, -1});
                    }
                }
            }
            case ABORT_DESTROY_BLOCK -> {
                lastCancel = pos;
                lastStart = null;
                lastFace = action.getDirection() == Direction.DOWN ? null : action.getDirection();
            }
            default -> {
            }
        }
    }

    private void answer(int id) {
        boolean found = false;
        for (int[] entry : unanswered) {
            if (entry[1] == id) {
                found = true;
                break;
            }
        }
        if (!found) return;
        while (!unanswered.isEmpty()) {
            int[] entry = unanswered.poll();
            answered = entry[0];
            if (entry[1] == id) break;
        }
        broken.values().removeIf(b -> b[3] >= 0 && b[3] <= answered);
    }
}
