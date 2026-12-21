package cc.swelink.systems.modules.combat;

import cc.swelink.events.AttackEvent;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.mixin.ConnectionLagAccess;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.MillisecondsSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.combat.Targets;
import cc.swelink.utils.network.CombatLagPackets;
import cc.swelink.utils.network.CombatLagPolicy;
import cc.swelink.utils.network.TimedPacketQueue;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.time.GameTime;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundSpectatorActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.nio.channels.ClosedChannelException;
import java.util.Comparator;
import java.util.concurrent.ThreadLocalRandom;

public final class FakeLagModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Dynamic", "Dynamic", "Constant"));
    private final MillisecondsSetting minDelay = addSetting(new MillisecondsSetting("Min delay", 200, 0, 1000));
    private final MillisecondsSetting maxDelay = addSetting(new MillisecondsSetting("Max delay", 350, 0, 1000));
    private final MillisecondsSetting recoil = addSetting(new MillisecondsSetting("Cooldown", 150, 0, 1000));
    private final IntSetting range = addSetting(new IntSetting("Range", 6, 1, 10));
    private final BooleanSetting showGhost = addSetting(new BooleanSetting("Show ghost", true));
    private final ModeSetting ghostMode = addSetting(new ModeSetting("Ghost mode", "Ghost", "Ghost", "Box"));
    private final TimedPacketQueue<Outgoing> packets = new TimedPacketQueue<>(2048);
    private ClientPacketListener listener;
    private ClientLevel level;
    private Vec3 serverPosition;
    private Frame serverFrame;
    private Frame previousServerFrame;
    private Vec3 previousServerPosition;
    private long resumeAt;
    private long delay;
    private long tick;
    private boolean releasing;

    public FakeLagModule() {
        super("FakeLag", "Lags you in fights", Category.COMBAT);
        range.visibleWhen(() -> mode.get().equals("Dynamic"));
        ghostMode.visibleWhen(showGhost::get);
    }

    public boolean ghostBox() {
        return ghostMode.get().equals("Box");
    }

    public Vec3 ghostPosition(Minecraft client) {
        if (!isEnabled() || !showGhost.get() || serverPosition == null
                || client.player == null || !client.player.isAlive() || client.level != level
                || client.getConnection() != listener || client.options.getCameraType().isFirstPerson()) return null;
        if (mode.get().equals("Dynamic") && enemyInRange(client, client.player) == null) return null;
        Vec3 previous = previousServerPosition == null ? serverPosition : previousServerPosition;
        return previous.lerp(serverPosition, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    public EntityRenderState ghostState(float partialTick) {
        if (serverFrame == null) return null;
        return serverFrame.blend(previousServerFrame == null ? serverFrame : previousServerFrame, partialTick);
    }

    public boolean outgoing(Connection connection, Packet<?> packet, ChannelFutureListener callback, boolean flush) {
        var client = Minecraft.getInstance();
        if (releasing || !client.isSameThread() || client.getConnection() == null
                || client.getConnection().getConnection() != connection || !synchronize(client)) return false;
        if (packet instanceof ServerboundKeepAlivePacket || packet instanceof ServerboundChatPacket
                || packet instanceof ServerboundChatCommandPacket) return false;
        if (packet.isTerminal() || packet instanceof ServerboundResourcePackPacket
                || packet instanceof ServerboundAttackPacket || packet instanceof ServerboundInteractPacket
                || packet instanceof ServerboundPunchPacket || packet instanceof ServerboundSpectatorActionPacket
                || packet instanceof ServerboundPlayerActionPacket || packet instanceof ServerboundUseItemOnPacket
                || packet instanceof ServerboundUseItemPacket || packet instanceof ServerboundSignUpdatePacket) {
            flush(true);
            return false;
        }
        long now = GameTime.nanos();
        Vec3 position = packet instanceof ServerboundMovePlayerPacket move && move.hasPosition()
                ? new Vec3(move.getX(client.player.getX()), move.getY(client.player.getY()), move.getZ(client.player.getZ())) : null;
        Frame frame = packet instanceof ServerboundMovePlayerPacket && isEnabled() && showGhost.get()
                ? Frame.of(client.getEntityRenderDispatcher().extractEntity(client.player, 1)) : null;
        if (!canQueue(client, now)) {
            flush(!packets.isEmpty());
            sent(position, frame);
            return false;
        }
        if (packets.isEmpty()) delay = nextDelay();
        if (!packets.isEmpty() && packets.age(tick) >= delay && mode.get().equals("Constant") && recoil.get() == 0) {
            flush(true);
            delay = nextDelay();
        }
        if (delay == 0 || !packets.isEmpty() && packets.age(tick) >= delay || !packets.offer(new Outgoing(packet, callback, flush, position, frame), tick)) {
            flush(true);
            sent(position, frame);
            return false;
        }
        return true;
    }

    private void sent(Vec3 position, Frame frame) {
        if (position != null) serverPosition = position;
        if (frame != null) serverFrame = frame;
    }

    private long nextDelay() {
        int minimum = Math.min(minDelay.get(), maxDelay.get());
        int maximum = Math.max(minDelay.get(), maxDelay.get());
        int milliseconds = ThreadLocalRandom.current().nextInt(minimum, maximum + 1);
        return milliseconds == 0 ? 0 : Math.max(1, Math.round(milliseconds / 50f));
    }

    public void beforeAction() {
        if (isEnabled() || !packets.isEmpty()) flush(true);
    }

    public boolean isQueued(Packet<?> packet) {
        return packets.any(outgoing -> outgoing.packet == packet);
    }

    public void incoming(ClientPacketListener source, Packet<?> packet) {
        var client = Minecraft.getInstance();
        if (source != client.getConnection()) return;
        if (CombatLagPackets.changesWorld(packet)) {
            flush(false);
            serverPosition = null;
            serverFrame = null;
            previousServerFrame = null;
            resumeAt = GameTime.nanos() + 500_000_000L;
        } else if (CombatLagPackets.correctsPlayer(packet) || CombatLagPackets.hurtsPlayer(client, packet)) {
            flush(true);
            serverPosition = null;
            serverFrame = null;
            previousServerFrame = null;
        }
    }

    private boolean synchronize(Minecraft client) {
        if (listener != client.getConnection() || level != client.level) {
            if (listener != null && listener == client.getConnection()) flush(false);
            else discard();
            listener = client.getConnection();
            level = client.level;
            serverPosition = client.player == null ? null : client.player.position();
            serverFrame = null;
            previousServerFrame = null;
            resumeAt = GameTime.nanos() + 500_000_000L;
        }
        if (listener == null || !listener.getConnection().isConnected()) {
            discard();
            return false;
        }
        if (client.player == null || level == null) {
            flush(false);
            return false;
        }
        if (serverPosition == null) serverPosition = client.player.position();
        return true;
    }

    private boolean canQueue(Minecraft client, long now) {
        var player = client.player;
        if (!isEnabled() || now - resumeAt < 0 || player == null || player.tickCount < 20 || !player.isAlive()
                || player.isSpectator() || player.isPassenger() || player.isUsingItem() || player.isInWater()
                || client.isPaused() || !Gameplay.focused(client)) return false;
        if (mode.get().equals("Constant")) return true;
        Player enemy = enemyInRange(client, player);
        if (enemy == null) return false;
        var currentBox = player.getBoundingBox();
        var serverBox = currentBox.move(serverPosition.subtract(player.position()));
        var enemyBox = enemy.getBoundingBox();
        return CombatLagPolicy.fakeLag(Math.sqrt(enemyBox.distanceToSqr(currentBox)),
                Math.sqrt(enemyBox.distanceToSqr(serverBox)), enemyBox.intersects(serverBox));
    }

    private Player enemyInRange(Minecraft client, Player player) {
        return client.level.players().stream().filter(other -> Targets.attackable(client, other)
                        && other.distanceToSqr(player) <= (double) range.get() * range.get())
                .min(Comparator.comparingDouble(other -> other.distanceToSqr(player))).orElse(null);
    }

    private void flush(boolean cooldown) {
        if (!connected()) {
            discard();
            return;
        }
        boolean queued = !packets.isEmpty();
        releasing = true;
        try {
            var connection = listener.getConnection();
            packets.drain(outgoing -> {
                ((ConnectionLagAccess) connection).paradox$sendQueuedPacket(outgoing.packet, outgoing.callback, outgoing.flush);
                sent(outgoing.position, outgoing.frame);
            });
            if (queued) connection.flushChannel();
        } finally {
            releasing = false;
        }
        if (cooldown && isEnabled()) resumeAt = GameTime.nanos() + recoil.get() * 1_000_000L;
    }

    private boolean connected() {
        return listener != null && Minecraft.getInstance().getConnection() == listener && listener.getConnection().isConnected();
    }

    private void discard() {
        var channel = listener == null ? null : ((ConnectionLagAccess) listener.getConnection()).paradox$channel();
        packets.drain(outgoing -> {
            if (outgoing.callback != null && channel != null) {
                channel.newFailedFuture(new ClosedChannelException()).addListener(outgoing.callback);
            }
        });
        serverPosition = null;
        serverFrame = null;
        previousServerFrame = null;
    }

    @Override
    protected void onDisable() {
        flush(false);
    }

    private record Outgoing(Packet<?> packet, ChannelFutureListener callback, boolean flush, Vec3 position, Frame frame) {
    }

    private record Frame(EntityRenderState state, float body, float head, float pitch, float walk, float walkSpeed) {
        static Frame of(EntityRenderState state) {
            if (!(state instanceof LivingEntityRenderState living)) return new Frame(state, 0, 0, 0, 0, 0);
            return new Frame(state, living.bodyRot, living.yRot, living.xRot, living.walkAnimationPos, living.walkAnimationSpeed);
        }

        EntityRenderState blend(Frame previous, float partialTick) {
            if (state instanceof LivingEntityRenderState living) {
                living.bodyRot = Mth.rotLerp(partialTick, previous.body, body);
                living.yRot = Mth.lerp(partialTick, previous.head, head);
                living.xRot = Mth.lerp(partialTick, previous.pitch, pitch);
                living.walkAnimationPos = Mth.lerp(partialTick, previous.walk, walk);
                living.walkAnimationSpeed = Mth.lerp(partialTick, previous.walkSpeed, walkSpeed);
            }
            return state;
        }
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 30)
    private void onPreTick(PreTickEvent event) {
        var client = event.client();
        if (!synchronize(client)) return;
        tick++;
        previousServerPosition = serverPosition;
        previousServerFrame = serverFrame;
        long now = GameTime.nanos();
        if (!packets.isEmpty() && (!canQueue(client, now) || packets.age(tick) >= delay)) flush(true);
    }

    @EventHandler(priority = 10)
    private void onAttack(AttackEvent event) {
        beforeAction();
    }

    @EventHandler(priority = 10)
    private void onIncomingPacket(IncomingPacketEvent event) {
        incoming(event.source(), event.packet());
    }
}
