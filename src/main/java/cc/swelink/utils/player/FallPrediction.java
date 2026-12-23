package cc.swelink.utils.player;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class FallPrediction {
    public enum Kind {
        GROUND, LIQUID, VOID, UNKNOWN
    }

    public record Result(Kind kind, BlockPos position, double top, double fall) {
    }

    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final double HORIZONTAL_DRAG = 0.91;
    private static final double VERTICAL_DRAG = 0.98;
    private static final double SLOW_FALLING_GRAVITY = 0.01;
    private static final double EDGE_INSET = 0.001;
    private static final int MAX_PROTECTION = 20;
    private static final float PROTECTION_DIVISOR = 25;
    private static final int FEATHER_FALLING_POINTS = 3;
    private static final float RESISTANCE_PER_LEVEL = 0.2f;

    private FallPrediction() {
    }

    public static boolean airborne(LocalPlayer player) {
        return !player.onGround() && !player.isInWater() && !player.isInLava() && !player.isPassenger()
                && !player.isFallFlying() && !player.onClimbable() && !player.getAbilities().flying
                && !player.getAbilities().invulnerable && !player.hasEffect(MobEffects.LEVITATION);
    }

    public static Result predict(ClientLevel level, LocalPlayer player, int maxTicks) {
        return predict(level, player, maxTicks, Vec3.ZERO, EDGE_INSET, false);
    }

    public static Result predict(ClientLevel level, LocalPlayer player, int maxTicks, Vec3 push, double inset, boolean walls) {
        var position = player.position();
        var velocity = player.getDeltaMovement();
        var slowFalling = player.getEffect(MobEffects.SLOW_FALLING);
        double half = player.getBbWidth() / 2 - inset;
        double[][] offsets = {{0, 0}, {-half, -half}, {-half, half}, {half, -half}, {half, half}};
        double fall = player.fallDistance;
        var cursor = new BlockPos.MutableBlockPos();
        for (int tick = 1; tick <= maxTicks; tick++) {
            boolean slowed = slowFalling != null && (slowFalling.isInfiniteDuration() || slowFalling.getDuration() >= tick);
            if (slowed) fall = 0;
            velocity = velocity.add(push);
            if (walls) velocity = slide(player, position, velocity);
            var next = position.add(velocity);
            for (int y = Mth.floor(position.y); y >= Mth.floor(next.y); y--) {
                if (y < level.getMinY()) return new Result(Kind.VOID, null, 0, fall);
                for (double[] offset : offsets) {
                    cursor.set(Mth.floor(next.x + offset[0]), y, Mth.floor(next.z + offset[1]));
                    var state = level.getBlockState(cursor);
                    if (!state.getFluidState().isEmpty()) {
                        return new Result(Kind.LIQUID, cursor.immutable(), y + 1, fall);
                    }
                    var shape = state.getCollisionShape(level, cursor);
                    if (shape.isEmpty()) continue;
                    double top = y + shape.max(Direction.Axis.Y);
                    if (top <= position.y && top >= next.y) {
                        return new Result(Kind.GROUND, cursor.immutable(), top, fall + position.y - top);
                    }
                }
            }
            fall += Math.max(position.y - next.y, 0);
            position = next;
            double gravity = slowed ? Math.min(player.getGravity(), SLOW_FALLING_GRAVITY) : player.getGravity();
            velocity = new Vec3(velocity.x * HORIZONTAL_DRAG, (velocity.y - gravity) * VERTICAL_DRAG,
                    velocity.z * HORIZONTAL_DRAG);
        }
        return new Result(Kind.UNKNOWN, null, 0, fall);
    }

    public static Vec3 positionAfter(LocalPlayer player, int ticks) {
        return path(player, Vec3.ZERO, ticks, false).getLast();
    }

    public static List<Vec3> path(LocalPlayer player, Vec3 push, int ticks, boolean walls) {
        var path = new ArrayList<Vec3>();
        var position = player.position();
        var velocity = player.getDeltaMovement();
        double gravity = player.getGravity();
        path.add(position);
        for (int tick = 0; tick < ticks; tick++) {
            velocity = velocity.add(push);
            if (walls) velocity = slide(player, position, velocity);
            position = position.add(velocity);
            path.add(position);
            velocity = new Vec3(velocity.x * HORIZONTAL_DRAG, (velocity.y - gravity) * VERTICAL_DRAG,
                    velocity.z * HORIZONTAL_DRAG);
        }
        return path;
    }

    private static Vec3 slide(LocalPlayer player, Vec3 position, Vec3 velocity) {
        var box = player.getBoundingBox().move(position.subtract(player.position())).move(0, Math.max(velocity.y, 0), 0)
                .deflate(EDGE_INSET);
        double x = player.level().noCollision(player, box.move(velocity.x, 0, 0)) ? velocity.x : 0;
        double z = player.level().noCollision(player, box.move(x, 0, velocity.z)) ? velocity.z : 0;
        return new Vec3(x, velocity.y, z);
    }

    public static Vec3 descendingTo(LocalPlayer player, double height, int maxTicks) {
        var position = player.position();
        var velocity = player.getDeltaMovement();
        double gravity = player.getGravity();
        for (int tick = 0; tick < maxTicks; tick++) {
            var next = position.add(velocity);
            if (velocity.y < 0 && next.y <= height) {
                double t = (position.y - height) / (position.y - next.y);
                return position.lerp(next, Math.clamp(t, 0, 1));
            }
            position = next;
            velocity = new Vec3(velocity.x * HORIZONTAL_DRAG, (velocity.y - gravity) * VERTICAL_DRAG,
                    velocity.z * HORIZONTAL_DRAG);
        }
        return null;
    }

    public static boolean exceeds(Minecraft client, double fall, float maxDamage) {
        var player = client.player;
        float damage = damage(client, fall);
        return damage > maxDamage || damage > 0 && damage >= player.getHealth() + player.getAbsorptionAmount();
    }

    public static float damage(Minecraft client, double fall) {
        var player = client.player;
        double raw = (fall - player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE))
                * player.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER);
        if (raw <= 0) return 0;
        int protection = 0;
        for (var slot : ARMOR_SLOTS) {
            var armor = player.getItemBySlot(slot);
            protection += enchantment(client, armor, Enchantments.PROTECTION)
                    + enchantment(client, armor, Enchantments.FEATHER_FALLING) * FEATHER_FALLING_POINTS;
        }
        float damage = (float) Math.ceil(raw) * (1 - Math.min(protection, MAX_PROTECTION) / PROTECTION_DIVISOR);
        var resistance = player.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) {
            damage *= Math.max(1 - RESISTANCE_PER_LEVEL * (resistance.getAmplifier() + 1), 0);
        }
        return damage;
    }

    private static int enchantment(Minecraft client, ItemStack stack, ResourceKey<Enchantment> key) {
        var enchantment = client.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        return enchantment.map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack)).orElse(0);
    }
}
