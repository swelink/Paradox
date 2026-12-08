package cc.swelink.systems.modules.movement.speed.mode;

import cc.swelink.Paradox;
import cc.swelink.systems.modules.movement.TargetStrafeModule;
import cc.swelink.systems.modules.movement.speed.SpeedModule;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;

import java.util.ArrayList;
import java.util.List;

public final class GrimSpeed extends SpeedMode {
    private static final double REACH = 0.199;
    private final int[] counted = new int[2];
    private int now, thisTick, settle;
    private Vec3 tickStart;

    public GrimSpeed(SpeedModule module) {
        super(module, "Grim");
    }

    @Override
    public Input prepareInput(Minecraft client, Input input) {
        var player = client.player;
        tickStart = null;
        if (settle > 0) settle--;
        if (collision(player) == Team.CollisionRule.ALWAYS) {
            tickStart = player.position();
            now = pushers(player, tickStart, tickStart);
        }
        return input;
    }

    @Override
    public Vec3 movement(Minecraft client, Vec3 direction, Vec3 original) {
        var player = client.player;
        if (player.isUsingItem() || tickStart == null) return original;
        int pushers = settle > 0 ? 0 : Math.max(now, Math.max(counted[0], counted[1]));
        if (pushers == 0) return original;
        double room = 0.08 * pushers - 0.004;
        Vec3 planned = Paradox.MODULES.get(TargetStrafeModule.class).plannedPush(player);
        if (planned != null) return original.add(planned.x * room, 0, planned.z * room);
        Vec3 push = horizontal(client, direction, 1);
        return original.add(push.scale(room / Math.max(Math.abs(push.x), Math.abs(push.z))));
    }

    public record PushWindow(double room, boolean available, boolean lastTick) {
    }

    public PushWindow pushWindow(LocalPlayer player) {
        if (tickStart == null || settle > 0 || player.isUsingItem()) return null;
        int pushers = Math.max(now, Math.max(counted[0], counted[1]));
        return new PushWindow(0.08 * Math.max(1, pushers) - 0.004, pushers > 0, counted[0] > 0);
    }

    public List<AABB> contactBoxes(Entity entity) {
        return possibleBoxes(entity);
    }

    public void afterMove(LocalPlayer player) {
        if (tickStart == null) return;
        thisTick = pushers(player, tickStart, player.position());
        tickStart = null;
    }

    public void sentPosition() {
        counted[1] = counted[0];
        counted[0] = Math.max(now, thisTick);
        now = thisTick = 0;
    }

    public void teleported() {
        counted[0] = counted[1] = 0;
        settle = 3;
    }

    private int pushers(LocalPlayer player, Vec3 from, Vec3 to) {
        if (collision(player) != Team.CollisionRule.ALWAYS) return 0;
        AABB path = box(from).minmax(box(to)).inflate(REACH);
        int count = 0;
        for (Entity entity : player.level().getEntities(player, path.inflate(4), GrimSpeed::pushable)) {
            if (possibleBoxes(entity).stream().allMatch(path::intersects)) count++;
        }
        return count;
    }

    private static List<AABB> possibleBoxes(Entity entity) {
        AABB box = entity.getBoundingBox();
        Vec3 position = entity.position();
        List<AABB> boxes = new ArrayList<>();
        boxes.add(box);
        boxes.add(box.move(entity.oldPosition().subtract(position)));
        var interpolation = entity.getInterpolation();
        if (interpolation != null && interpolation.hasActiveInterpolation() && interpolation.target() != null) {
            boxes.add(box.move(interpolation.target().position().subtract(position)));
        }
        return boxes;
    }

    private static boolean pushable(Entity entity) {
        boolean kind = entity instanceof LivingEntity
                ? !(entity instanceof ArmorStand) && !(entity instanceof Bat) && !(entity instanceof Parrot)
                : entity instanceof AbstractBoat || entity instanceof AbstractMinecart;
        return kind && !entity.isSpectator() && collision(entity) == Team.CollisionRule.ALWAYS;
    }

    private static AABB box(Vec3 position) {
        return new AABB(position.x - 0.3, position.y, position.z - 0.3, position.x + 0.3, position.y + 1.8, position.z + 0.3);
    }

    private static Team.CollisionRule collision(Entity entity) {
        Team team = entity.getTeam();
        return team == null ? Team.CollisionRule.ALWAYS : team.getCollisionRule();
    }
}
