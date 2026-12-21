package cc.swelink.systems.modules.render;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.PacketSentEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.network.ServerEntityTracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class RotationsModule extends Module {
    private final boolean Bypass = true;

    private static final int BROADCAST_INTERVAL = 2;
    private final BooleanSetting serverSide = addSetting(new BooleanSetting("Server side", false));
    private LocalPlayer trackedPlayer;
    private float previousBodyYaw;
    private float bodyYaw;
    private float previousHeadYaw;
    private float headYaw;
    private float previousPitch;
    private float pitch;
    private boolean silent;
    private boolean wasSilent;
    private ServerEntityTracker.Tracked server;
    private Vec3 sentPosition;
    private float sentYaw;
    private float sentPitch;
    private Vec3 broadcastPosition;
    private byte broadcastYaw;
    private byte broadcastPitch;
    private byte broadcastHead;
    private int broadcastTicks;

    public RotationsModule() {
        super("Rotations", "Shows silent rotations", Category.RENDER);
    }

    public void capture(Minecraft client) {
        var player = client.player;
        if (!isEnabled() || player == null || client.level == null) {
            trackedPlayer = null;
            silent = wasSilent = false;
            server = null;
            return;
        }
        if (trackedPlayer != player) {
            trackedPlayer = player;
            bodyYaw = player.yBodyRotO;
            headYaw = player.yHeadRotO;
            pitch = player.xRotO;
            silent = false;
            server = null;
        }
        if (serverSide.get()) broadcast(player);
        else server = null;
        previousBodyYaw = bodyYaw;
        previousHeadYaw = headYaw;
        previousPitch = pitch;
        wasSilent = silent;
        var rotation = Paradox.ROTATIONS.packetRotation();
        silent = rotation != null;
        bodyYaw = silent ? rotation.yaw() : player.yBodyRot;
        headYaw = silent ? rotation.yaw() : player.yHeadRot;
        pitch = silent ? rotation.pitch() : player.getXRot();
    }

    private void broadcast(LocalPlayer player) {
        if (server == null) startBroadcast(player);
        if (++broadcastTicks % BROADCAST_INTERVAL == 0) sendMovement();
        byte head = Mth.packDegrees(sentYaw);
        if (head != broadcastHead) {
            broadcastHead = head;
            server.turnHead(Mth.unpackDegrees(head));
        }
        server.tick();
    }

    private void startBroadcast(LocalPlayer player) {
        server = ServerEntityTracker.Tracked.of(player);
        sentPosition = broadcastPosition = player.position();
        sentYaw = player.getYRot();
        sentPitch = player.getXRot();
        broadcastYaw = broadcastHead = Mth.packDegrees(sentYaw);
        broadcastPitch = Mth.packDegrees(sentPitch);
        broadcastTicks = 0;
    }

    private void sendMovement() {
        if (!sentPosition.equals(broadcastPosition)) {
            broadcastPosition = sentPosition;
            server.moveTo(sentPosition);
        }
        byte packedYaw = Mth.packDegrees(sentYaw);
        byte packedPitch = Mth.packDegrees(sentPitch);
        if (packedYaw == broadcastYaw && packedPitch == broadcastPitch) return;
        broadcastYaw = packedYaw;
        broadcastPitch = packedPitch;
        server.rotate(Mth.unpackDegrees(packedYaw), Mth.unpackDegrees(packedPitch));
    }

    @EventHandler
    private void onPacketSent(PacketSentEvent event) {
        if (!(event.packet() instanceof ServerboundMovePlayerPacket move) || sentPosition == null) return;
        sentPosition = new Vec3(move.getX(sentPosition.x), move.getY(sentPosition.y), move.getZ(sentPosition.z));
        sentYaw = move.getYRot(sentYaw);
        sentPitch = move.getXRot(sentPitch);
    }

    public void applyRenderState(LivingEntity entity, LivingEntityRenderState state, float tickDelta) {
        if (!isEnabled()) {
            return;
        }
        var client = Minecraft.getInstance();
        if (entity != client.player || entity != trackedPlayer || client.options.getCameraType().isFirstPerson()) {
            return;
        }
        float amount = Math.clamp(tickDelta, 0, 1);
        if (server != null) {
            applyServer(state, amount);
            return;
        }
        if (!silent && !wasSilent) {
            return;
        }
        state.bodyRot = Mth.rotLerp(amount, previousBodyYaw, bodyYaw);
        float head = Mth.rotLerp(amount, previousHeadYaw, headYaw);
        float renderedPitch = Mth.lerp(amount, previousPitch, pitch);
        float direction = state.isUpsideDown ? -1 : 1;
        state.yRot = Mth.wrapDegrees(head - state.bodyRot) * direction;
        state.xRot = renderedPitch * direction;
    }

    private void applyServer(LivingEntityRenderState state, float amount) {
        state.bodyRot = server.bodyRot(amount);
        float direction = state.isUpsideDown ? -1 : 1;
        state.yRot = Mth.wrapDegrees(server.headYaw(amount) - state.bodyRot) * direction;
        state.xRot = server.xRot(amount) * direction;
    }
}
