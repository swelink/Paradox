package cc.swelink.systems.modules.combat;

import cc.swelink.Paradox;
import cc.swelink.events.AttackEvent;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.events.PreTickEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.settings.MillisecondsSetting;
import cc.swelink.settings.ModeSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.combat.Targets;
import cc.swelink.utils.network.CombatLagPackets;
import cc.swelink.utils.network.CombatLagPolicy;
import cc.swelink.utils.network.IncomingPacketDelay;
import cc.swelink.utils.network.ServerEntityTracker;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.time.GameTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.concurrent.ThreadLocalRandom;

public final class BacktrackModule extends Module {
    private final boolean Bypass = true;

    private final ModeSetting targetMode = addSetting(new ModeSetting("Target", "Attack", "Attack", "Range", "Adaptive"));
    private final MillisecondsSetting minDelay = addSetting(new MillisecondsSetting("Min delay", 100, 0, 5000));
    private final MillisecondsSetting maxDelay = addSetting(new MillisecondsSetting("Max delay", 150, 0, 5000));
    private final MillisecondsSetting afterHit = addSetting(new MillisecondsSetting("After hit", 1000, 100, 10000));
    private final IntSetting minRange = addSetting(new IntSetting("Min range", 1, 0, 8));
    private final IntSetting maxRange = addSetting(new IntSetting("Max range", 4, 1, 8));
    private final BooleanSetting flushOnHurt = addSetting(new BooleanSetting("Flush on hurt", true));
    private final BooleanSetting showGhost = addSetting(new BooleanSetting("Show ghost", true));
    private final ModeSetting ghostMode = addSetting(new ModeSetting("Ghost mode", "Ghost", "Ghost", "Box"));
    private final IncomingPacketDelay packets = new IncomingPacketDelay(this::reset, () -> { });
    private final ServerEntityTracker tracker = new ServerEntityTracker(entity -> true);
    private Player target;
    private long lastAttack;
    private long delay;
    private long resumeAt;
    private long holdStart;

    public BacktrackModule() {
        super("Backtrack", "Delays your target's movement", Category.COMBAT);
        afterHit.visibleWhen(() -> targetMode.get().equals("Attack"));
        ghostMode.visibleWhen(showGhost::get);
    }

    public boolean ghostBox() {
        return ghostMode.get().equals("Box");
    }

    public void attacked(Minecraft client, int entityId) {
        if (!isEnabled() || !packets.synchronize(client)) return;
        if (client.level.getEntity(entityId) instanceof Player player && valid(client, player)) {
            select(player);
            lastAttack = GameTime.nanos();
        }
    }

    public Player ghost(Minecraft client) {
        if (!isEnabled() || !showGhost.get() || packets.isEmpty() || !packets.matches(client)
                || !valid(client, target)) return null;
        return target;
    }

    public ServerEntityTracker.Tracked serverState(Entity entity) {
        return isEnabled() ? tracker.get(entity.getId()) : null;
    }

    public Vec3 serverPosition(Entity entity) {
        var tracked = serverState(entity);
        if (tracked != null) return tracked.position();
        return entity.isPassenger() ? entity.position() : entity.getPositionCodec().getBase();
    }

    public AABB serverBox(Entity entity) {
        return entity.getBoundingBox().move(serverPosition(entity).subtract(entity.position()));
    }

    public boolean incoming(ClientPacketListener source, Packet<?> packet) {
        var client = Minecraft.getInstance();
        if (!packets.accepts(client, source)) return false;
        if (CombatLagPackets.changesWorld(packet)) {
            flush();
            target = null;
            return false;
        }
        if (packet instanceof ClientboundDisconnectPacket) {
            packets.disconnect();
            return false;
        }
        if (packet instanceof ClientboundSystemChatPacket || packet instanceof ClientboundDisguisedChatPacket) return false;
        if (CombatLagPackets.correctsPlayer(packet) || flushOnHurt.get() && CombatLagPackets.hurtsPlayer(client, packet)) {
            flush();
            target = null;
            resumeAt = GameTime.nanos() + 150_000_000L;
            return false;
        }
        if (target == null) return false;
        if (packet instanceof ClientboundRemoveEntitiesPacket removed && removed.entityIds().contains(target.getId())) {
            flush();
            target = null;
            return false;
        }
        tracker.track(packets.level(), packet);
        if (packets.isEmpty()) {
            chooseDelay();
            holdStart = GameTime.nanos();
        }
        if (!canDelay(client) || delay == 0) {
            flush();
            return false;
        }
        release();
        var held = packets.passThrough(packet);
        if (held == null) return true;
        if (!packets.offer(held)) {
            flush();
            resumeAt = GameTime.nanos() + 150_000_000L;
            return false;
        }
        return true;
    }

    private void release() {
        packets.release(delay);
        if (packets.isEmpty()) tracker.clear();
    }

    private boolean canDelay(Minecraft client) {
        if (!isEnabled() || !valid(client, target) || client.player.tickCount < 20 || client.isPaused()
                || !Gameplay.focused(client) || client.player.isUsingItem()
                || GameTime.nanos() - resumeAt < 0
                || targetMode.get().equals("Attack") && GameTime.nanos() - lastAttack > afterHit.get() * 1_000_000L) return false;
        var eyes = client.player.getEyePosition();
        var displayed = target.getBoundingBox();
        var actual = displayed.move(serverPosition(target).subtract(target.position()));
        double displayedDistance = Math.sqrt(displayed.distanceToSqr(eyes));
        double serverDistance = Math.sqrt(actual.distanceToSqr(eyes));
        double minimum = Math.min(minRange.get(), maxRange.get());
        double maximum = Math.max(minRange.get(), maxRange.get());
        if (targetMode.get().equals("Adaptive")) {
            return CombatLagPolicy.adaptiveBacktrack(displayedDistance, serverDistance,
                    client.player.entityInteractionRange(), minimum, maximum);
        }
        return CombatLagPolicy.backtrack(displayedDistance, serverDistance, minimum, maximum);
    }

    private boolean valid(Minecraft client, Player player) {
        return client.player != null && client.player.isAlive() && !client.player.isSpectator()
                && Targets.attackable(client, player);
    }

    private void select(Player selected) {
        if (selected == target) return;
        flush();
        target = selected;
        chooseDelay();
    }

    private void chooseDelay() {
        int minimum = Math.min(minDelay.get(), maxDelay.get());
        int maximum = Math.max(minDelay.get(), maxDelay.get());
        delay = ThreadLocalRandom.current().nextInt(minimum, maximum + 1) * 1_000_000L;
    }

    private void reset() {
        target = null;
        lastAttack = 0;
    }

    @Override
    public long delayRemaining() {
        if (!isEnabled() || packets.isEmpty()) return -1;
        long remaining = targetMode.get().equals("Attack")
                ? afterHit.get() * 1_000_000L - (GameTime.nanos() - lastAttack)
                : delay - (GameTime.nanos() - holdStart);
        return Math.clamp((remaining + 999_999) / 1_000_000, 0, delayLimit());
    }

    @Override
    public long delayLimit() {
        int delayLimit = Math.max(minDelay.get(), maxDelay.get());
        return targetMode.get().equals("Attack") ? Math.max(delayLimit, afterHit.get()) : delayLimit;
    }

    public void flushAll() {
        flush();
    }

    private void flush() {
        packets.flush();
        tracker.clear();
    }

    @Override
    protected void onDisable() {
        flush();
        target = null;
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 20)
    private void onPreTick(PreTickEvent event) {
        var client = event.client();
        if (!packets.synchronize(client)) return;
        tracker.tick();
        if (isEnabled() && !targetMode.get().equals("Attack")) {
            Player selected = Paradox.MODULES.get(KillauraModule.class).target(client);
            if (!valid(client, selected)) {
                selected = client.level.players().stream().filter(player -> valid(client, player))
                        .filter(player -> player.getBoundingBox().distanceToSqr(client.player.getEyePosition())
                                <= (double) maxRange.get() * maxRange.get())
                        .min(Comparator.comparingDouble(player -> player.distanceToSqr(client.player))).orElse(null);
            }
            if (selected != target) select(selected);
        }
        if (!canDelay(client)) {
            flush();
            if (!valid(client, target)) target = null;
            return;
        }
        release();
    }

    @EventHandler(priority = 20)
    private void onAttack(AttackEvent event) {
        attacked(event.client(), event.entityId());
    }

    @EventHandler(priority = 30)
    private void onIncomingPacket(IncomingPacketEvent event) {
        if (incoming(event.source(), event.packet())) event.cancel();
    }
}
