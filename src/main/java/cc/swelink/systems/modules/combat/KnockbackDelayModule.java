package cc.swelink.systems.modules.combat;

import cc.swelink.utils.time.GameTime;
import cc.swelink.events.AttackEvent;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.Paradox;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.MillisecondsSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.network.CombatLagPackets;
import cc.swelink.utils.network.IncomingPacketDelay;
import cc.swelink.utils.network.ServerEntityTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class KnockbackDelayModule extends Module {
    private final boolean Bypass = true;

    private static final long PLAYER_HIT_WINDOW = 150_000_000L;
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Always", "Always", "Range", "Attack"));
    private final IntSetting range = addSetting(new IntSetting("Range", 6, 1, 6));
    private final MillisecondsSetting minDelay = addSetting(new MillisecondsSetting("Min delay", 250, 0, 10000));
    private final MillisecondsSetting maxDelay = addSetting(new MillisecondsSetting("Max delay", 400, 0, 10000));
    private final MillisecondsSetting releaseTime = addSetting(new MillisecondsSetting("Release time", 300, 0, 2000));
    private final MillisecondsSetting cooldown = addSetting(new MillisecondsSetting("Cooldown", 500, 0, 5000));
    private final BooleanSetting showGhost = addSetting(new BooleanSetting("Show ghost", true));
    private final ModeSetting ghostMode = addSetting(new ModeSetting("Ghost mode", "Ghost", "Ghost", "Box"));
    private final ServerEntityTracker tracker = new ServerEntityTracker(entity -> entity instanceof Player player
            && player != Minecraft.getInstance().player);
    private final IncomingPacketDelay packets = new IncomingPacketDelay(this::reset,
            () -> resumeAt = GameTime.nanos() + cooldown.get() * 1_000_000L);
    private long attack;
    private long delay;
    private long resumeAt;
    private long releaseStart;

    public KnockbackDelayModule() {
        super("KBDelay", "Delays knockback", Category.COMBAT);
        range.visibleWhen(() -> mode.get().equals("Range"));
        ghostMode.visibleWhen(showGhost::get);
    }

    public boolean ghostBox() {
        return ghostMode.get().equals("Box");
    }

    public boolean incoming(ClientPacketListener source, Packet<?> packet) {
        var client = Minecraft.getInstance();
        if (!packets.accepts(client, source)) return false;
        if (packet instanceof ClientboundDisconnectPacket) {
            packets.disconnect();
            return false;
        }
        if (CombatLagPackets.changesWorld(packet) || CombatLagPackets.correctsPlayer(packet)) {
            flush();
            return false;
        }
        if (packet instanceof ClientboundSystemChatPacket || packet instanceof ClientboundDisguisedChatPacket) return false;
        if (packets.isEmpty() && (!isEnabled() || !triggered(client) || !canStart(client))) return false;
        var held = packets.passThrough(packet);
        if (held == null) return true;
        if (packets.isEmpty()) {
            Paradox.MODULES.get(BacktrackModule.class).flushAll();
            int minimum = Math.min(minDelay.get(), maxDelay.get());
            int maximum = Math.max(minDelay.get(), maxDelay.get());
            attack = 0;
            delay = ThreadLocalRandom.current().nextInt(minimum, maximum + 1) * 1_000_000L;
            if (delay == 0) return false;
        }
        if (!packets.offer(held)) {
            flush();
            return false;
        }
        tracker.track(packets.level(), held);
        return true;
    }

    public Map<Player, ServerEntityTracker.Tracked> ghosts(Minecraft client) {
        var ghosts = new HashMap<Player, ServerEntityTracker.Tracked>();
        if (!isEnabled() || !showGhost.get() || packets.isEmpty() || !packets.matches(client)) return ghosts;
        tracker.forEach((id, tracked) -> {
            if (client.level.getEntity(id) instanceof Player player && player != client.player
                    && player.isAlive() && !player.isRemoved()) {
                ghosts.put(player, tracked);
            }
        });
        return ghosts;
    }

    public Vec3 serverPosition(int entityId) {
        if (packets.isEmpty()) return null;
        var tracked = tracker.get(entityId);
        return tracked == null ? null : tracked.position();
    }

    private boolean triggered(Minecraft client) {
        return switch (mode.get()) {
            case "Range" -> playerInRange(client);
            case "Attack" -> attack != 0 && GameTime.nanos() - attack <= PLAYER_HIT_WINDOW;
            default -> true;
        };
    }

    private boolean playerInRange(Minecraft client) {
        var player = client.player;
        double limit = (double) range.get() * range.get();
        for (var other : client.level.players()) {
            if (other != player && other.isAlive() && !other.isSpectator() && other.distanceToSqr(player) <= limit
                    && !Paradox.MODULES.get(AntiBotModule.class).isBot(other)) return true;
        }
        return false;
    }

    private void attacked(Minecraft client, int entityId) {
        if (client.level != null && client.level.getEntity(entityId) instanceof Player target && target != client.player
                && !Paradox.MODULES.get(AntiBotModule.class).isBot(target)) {
            attack = GameTime.nanos();
        }
    }

    private boolean canStart(Minecraft client) {
        var player = client.player;
        return player.tickCount >= 20 && player.isAlive() && !player.isSpectator() && !client.isPaused()
                && GameTime.nanos() - resumeAt >= 0;
    }

    @Override
    public long delayRemaining() {
        if (!isEnabled() || packets.isEmpty()) return -1;
        long now = GameTime.nanos();
        long release = releaseTime.get() * 1_000_000L;
        long remaining = releaseStart != 0 ? release - (now - releaseStart) : Math.max(0, delay - packets.age(now)) + release;
        return Math.clamp((remaining + 999_999) / 1_000_000, 0, delayLimit());
    }

    @Override
    public long delayLimit() {
        return Math.max(minDelay.get(), maxDelay.get()) + releaseTime.get();
    }

    private void reset() {
        tracker.clear();
        attack = 0;
    }

    private void flush() {
        releaseStart = 0;
        tracker.clear();
        packets.flush();
    }

    @Override
    protected void onDisable() {
        flush();
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 40)
    private void onPreTick(PreTickEvent event) {
        var client = event.client();
        if (!packets.synchronize(client)) return;
        tracker.tick();
        if (packets.isEmpty()) {
            releaseStart = 0;
            return;
        }
        long now = GameTime.nanos();
        if (!isEnabled() || client.player.isDeadOrDying()) {
            flush();
            return;
        }
        if (releaseStart == 0 && packets.age(now) < delay) return;
        long spread = releaseTime.get() * 1_000_000L;
        if (releaseStart == 0) releaseStart = now;
        long elapsed = now - releaseStart;
        if (elapsed >= spread) {
            flush();
            return;
        }
        packets.release(delay - delay * elapsed / spread);
        if (packets.isEmpty()) {
            releaseStart = 0;
            resumeAt = GameTime.nanos() + cooldown.get() * 1_000_000L;
        }
    }

    @EventHandler(priority = 60)
    private void onAttack(AttackEvent event) {
        attacked(event.client(), event.entityId());
    }

    @EventHandler(priority = 20)
    private void onIncomingPacket(IncomingPacketEvent event) {
        if (incoming(event.source(), event.packet())) event.cancel();
    }
}
