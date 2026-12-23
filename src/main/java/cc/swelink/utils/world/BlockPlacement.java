package cc.swelink.utils.world;

import cc.swelink.utils.rotation.RotationRaycast;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class BlockPlacement {
    private static final double[] FACE_POINTS = {0, 0.35, -0.35};
    private static final double EDGE_INSET = 0.001;

    public record Target(BlockPos position, BlockHitResult hit, Vec3 aim, Item item, int slot)
            implements BlockInteractionController.BlockTarget {
        public Target(BlockPos position, BlockHitResult hit, Vec3 aim, Item item) {
            this(position, hit, aim, item, -1);
        }

        public Target withSlot(int slot) {
            return new Target(position, hit, aim, item, slot);
        }
    }

    private BlockPlacement() {
    }

    public static Item placeableItem(Inventory inventory) {
        var held = inventory.getSelectedItem();
        if (placeable(held)) return held.getItem();
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (placeable(stack)) return stack.getItem();
        }
        return null;
    }

    public static int stockedSlot(Inventory inventory) {
        int selected = inventory.getSelectedSlot();
        int last = placeable(inventory.getSelectedItem()) ? selected : -1;
        if (last >= 0 && inventory.getSelectedItem().getCount() > 1) return selected;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!placeable(stack)) continue;
            if (stack.getCount() > 1) return slot;
            if (last < 0) last = slot;
        }
        return last;
    }

    public static int hotbarCount(Inventory inventory, Item item) {
        int count = 0;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    public static int hotbarBlocks(Inventory inventory) {
        int blocks = 0;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (placeable(stack)) blocks += stack.getCount();
        }
        return blocks;
    }

    public static boolean placeable(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        var block = item.getBlock();
        return !(block instanceof FallingBlock) && !(block instanceof EntityBlock)
                && block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static List<BlockPos> columns(Vec3 at, double width, int level) {
        double half = width / 2 - EDGE_INSET;
        var columns = new ArrayList<BlockPos>();
        for (int x = Mth.floor(at.x - half); x <= Mth.floor(at.x + half); x++) {
            for (int z = Mth.floor(at.z - half); z <= Mth.floor(at.z + half); z++) {
                columns.add(new BlockPos(x, level, z));
            }
        }
        return columns;
    }

    public static double horizontalDistanceSqr(BlockPos pos, Vec3 at) {
        double dx = pos.getX() + 0.5 - at.x;
        double dz = pos.getZ() + 0.5 - at.z;
        return dx * dx + dz * dz;
    }

    public static boolean open(Minecraft client, BlockPos pos, Item item) {
        var state = ((BlockItem) item).getBlock().defaultBlockState();
        return client.level.getBlockState(pos).canBeReplaced() && client.level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    public static Target findFirst(Minecraft client, List<BlockPos> positions, Item item, boolean target) {
        var eyes = client.player.getEyePosition();
        for (var pos : positions) {
            if (!open(client, pos, item)) continue;
            var found = find(client, pos, item, eyes, target);
            if (found != null) return found;
        }
        return null;
    }

    public static Target find(Minecraft client, BlockPos pos, Item item, Vec3 eyes, boolean target) {
        return find(client, pos, item, eyes, target, support -> true);
    }

    public static Target find(Minecraft client, BlockPos pos, Item item, Vec3 eyes, boolean target, Predicate<BlockPos> allowed) {
        double reach = client.player.blockInteractionRange();
        for (var direction : Direction.values()) {
            var support = pos.relative(direction);
            var state = client.level.getBlockState(support);
            if (!allowed.test(support) || !supports(client, support, state)) continue;
            var center = faceCenter(pos, direction);
            var axis = direction.getAxis();
            for (double first : FACE_POINTS) {
                for (double second : FACE_POINTS) {
                    var aim = center.add(offset(axis, first, second));
                    if (eyes.distanceTo(aim) > reach) continue;
                    var hit = trace(client, eyes, aim.subtract(eyes).normalize(), target ? support : null);
                    if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support)
                            && hit.getBlockPos().relative(hit.getDirection()).equals(pos)) {
                        return new Target(pos, hit, hit.getLocation(), item);
                    }
                }
            }
        }
        return null;
    }

    public static Target facing(Minecraft client, BlockPos pos, Item item, Vec3 eyes) {
        Target best = null;
        double bestFacing = -Double.MAX_VALUE;
        for (var direction : Direction.values()) {
            var support = pos.relative(direction);
            if (!supports(client, support, client.level.getBlockState(support))) continue;
            var face = direction.getOpposite();
            var aim = faceCenter(pos, direction);
            double facing = eyes.subtract(aim).normalize().dot(new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()));
            if (facing <= bestFacing) continue;
            bestFacing = facing;
            best = new Target(pos, new BlockHitResult(aim, face, support, false), aim, item);
        }
        return best;
    }

    private static Vec3 faceCenter(BlockPos pos, Direction direction) {
        return Vec3.atCenterOf(pos).add(direction.getStepX() * 0.5, direction.getStepY() * 0.5, direction.getStepZ() * 0.5);
    }

    public static BlockHitResult trace(Minecraft client, Vec3 eyes, Vec3 direction) {
        return trace(client, eyes, direction, null);
    }

    public static BlockHitResult trace(Minecraft client, Vec3 eyes, Vec3 direction, BlockPos only) {
        var end = eyes.add(direction.scale(client.player.blockInteractionRange()));
        if (only != null) return RotationRaycast.block(eyes, end, only);
        return client.level.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
    }

    public static boolean matches(Target target, BlockHitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(target.hit().getBlockPos())
                && hit.getDirection() == target.hit().getDirection();
    }

    public static boolean places(Target target, BlockHitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().relative(hit.getDirection()).equals(target.position());
    }

    public static boolean supports(Minecraft client, BlockPos pos, BlockState state) {
        return !state.canBeReplaced() && !state.hasBlockEntity() && !state.getShape(client.level, pos).isEmpty();
    }

    private static Vec3 offset(Direction.Axis axis, double first, double second) {
        return switch (axis) {
            case X -> new Vec3(0, first, second);
            case Y -> new Vec3(first, 0, second);
            case Z -> new Vec3(first, second, 0);
        };
    }
}
