package cc.swelink.systems.modules.client;

import cc.swelink.Paradox;
import cc.swelink.events.AttackEvent;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.events.PacketSentEvent;
import cc.swelink.mixin.EntityEventPacketAccessor;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.systems.modules.render.DynamicIslandModule;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

public final class FlagDetectorModule extends Module {
    private static final int SETTLE_TICKS = 25;
    private static final double MAX_SETBACK = 12;
    private static final float FORCE_ROTATE = 90;
    private static final long PEARL_GRACE = 10_000_000_000L;
    private static final long CHORUS_GRACE = 3_000_000_000L;
    private static final long HIT_GRACE = 450_000_000L;
    private static final byte DEATH = 3;
    private static final byte SHIELD_BLOCK = 29;
    private static final byte SHIELD_BREAK = 30;
    private final BooleanSetting lagbacks = addSetting(new BooleanSetting("LagBack", true));
    private final BooleanSetting forceRotate = addSetting(new BooleanSetting("Force-Rotate", true));
    private final BooleanSetting ghostHits = addSetting(new BooleanSetting("Ghost hits", true));
    private final BooleanSetting invalid = addSetting(new BooleanSetting("Invalid", false));
    private final IntSetting resetAfter = addSetting(new IntSetting("Reset after", 30, 1, 300));
    private final Map<Integer, Long> pendingHits = new HashMap<>();
    private long lastPearl;
    private long lastChorus;
    private long lastFlag;
    private int flags;
    private boolean wasInvalid;

    public FlagDetectorModule() {
        super("FlagDetector", "Alerts you about flags", Category.CLIENT);
    }

    @Override
    protected void onDisable() {
        pendingHits.clear();
        flags = 0;
        wasInvalid = false;
    }

    @EventHandler
    private void onSent(PacketSentEvent event) {
        if (!(event.packet() instanceof ServerboundUseItemPacket use) || event.client().player == null) return;
        var item = event.client().player.getItemInHand(use.hand());
        if (item.is(Items.ENDER_PEARL)) lastPearl = System.nanoTime();
        else if (item.is(Items.CHORUS_FRUIT)) lastChorus = System.nanoTime();
    }

    @EventHandler
    private void onAttack(AttackEvent event) {
        var client = event.client();
        if (!ghostHits.get() || client.level == null || pendingHits.containsKey(event.entityId())) return;
        if (!(client.level.getEntity(event.entityId()) instanceof LivingEntity target) || !target.isAlive()) return;
        if (target.hurtTime > 0 || target.isBlocking() || target.isInvulnerable()) return;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) return;
        pendingHits.put(event.entityId(), System.nanoTime() + HIT_GRACE + latency(client) * 1_000_000L);
    }

    @EventHandler
    private void onPacket(IncomingPacketEvent event) {
        var packet = event.packet();
        if (packet instanceof ClientboundDamageEventPacket damage) {
            pendingHits.remove(damage.entityId());
        } else if (packet instanceof ClientboundHurtAnimationPacket hurt) {
            pendingHits.remove(hurt.id());
        } else if (packet instanceof ClientboundEntityEventPacket entityEvent && registers(entityEvent.getEventId())) {
            pendingHits.remove(((EntityEventPacketAccessor) entityEvent).paradox$entityId());
        } else if (packet instanceof ClientboundRemoveEntitiesPacket removed) {
            for (int id : removed.entityIds()) pendingHits.remove(id);
        } else if (packet instanceof ClientboundPlayerPositionPacket position) {
            teleported(Minecraft.getInstance().player, position);
        }
    }

    @Override
    public void tick(Minecraft client) {
        var player = client.player;
        if (client.level == null || player == null) {
            pendingHits.clear();
            flags = 0;
            return;
        }
        long now = System.nanoTime();
        var iterator = pendingHits.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (now < entry.getValue()) continue;
            iterator.remove();
            if (client.level.getEntity(entry.getKey()) instanceof LivingEntity target && target.isAlive()) {
                flag("Ghost hit", "flag:hit");
            }
        }
        boolean invalidNow = invalid.get() && player.tickCount > SETTLE_TICKS
                && (player.getHealth() <= 0 && player.isAlive() || player.getFoodData().getFoodLevel() <= 0);
        if (invalidNow && !wasInvalid) flag("Invalid", "flag:invalid");
        wasInvalid = invalidNow;
    }

    private void teleported(LocalPlayer player, ClientboundPlayerPositionPacket packet) {
        if (player == null || player.isPassenger() || player.tickCount <= SETTLE_TICKS) return;
        long now = System.nanoTime();
        if (now - lastPearl < PEARL_GRACE || now - lastChorus < CHORUS_GRACE) return;
        var change = packet.change();
        var relatives = packet.relatives();
        var position = change.position();
        double x = relatives.contains(Relative.X) ? player.getX() + position.x : position.x;
        double y = relatives.contains(Relative.Y) ? player.getY() + position.y : position.y;
        double z = relatives.contains(Relative.Z) ? player.getZ() + position.z : position.z;
        if (player.distanceToSqr(x, y, z) > MAX_SETBACK * MAX_SETBACK) return;
        float yaw = relatives.contains(Relative.Y_ROT) ? player.getYRot() + change.yRot() : change.yRot();
        float pitch = relatives.contains(Relative.X_ROT) ? player.getXRot() + change.xRot() : change.xRot();
        boolean rotated = Math.abs(Mth.wrapDegrees(yaw - player.getYRot())) >= FORCE_ROTATE
                || Math.abs(pitch - player.getXRot()) >= FORCE_ROTATE;
        if (rotated && forceRotate.get()) flag("Force-Rotate", "flag:rotate");
        else if (!rotated && lagbacks.get()) flag("LagBack", "flag:lagback");
    }

    private void flag(String reason, String key) {
        long now = System.nanoTime();
        if (now - lastFlag > resetAfter.get() * 1_000_000_000L) flags = 0;
        lastFlag = now;
        flags++;
        Paradox.MODULES.get(DynamicIslandModule.class).alert(key, reason, flags + "x");
    }

    private static boolean registers(byte event) {
        return event == SHIELD_BLOCK || event == SHIELD_BREAK || event == DEATH;
    }

    private static long latency(Minecraft client) {
        var connection = client.getConnection();
        if (connection == null || client.player == null) return 0;
        var info = connection.getPlayerInfo(client.player.getUUID());
        return info == null ? 0 : Math.max(info.getLatency(), 0);
    }
}
