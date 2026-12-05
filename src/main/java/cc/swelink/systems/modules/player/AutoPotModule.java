package cc.swelink.systems.modules.player;

import cc.swelink.Paradox;
import cc.swelink.events.EventHandler;
import cc.swelink.events.PreTickEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.HeartsSetting;
import cc.swelink.settings.IntSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.combat.AimPointSettings;
import cc.swelink.utils.player.Gameplay;
import cc.swelink.utils.player.InventoryUtils;
import cc.swelink.utils.player.SlotSelection;
import cc.swelink.utils.rotation.Rotation;
import cc.swelink.utils.rotation.RotationSettings;
import cc.swelink.utils.rotation.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

public final class AutoPotModule extends Module {
    private static final int PRIORITY = 7;
    private static final double REACH = 4;
    private static final int HEAL_TIMEOUT = 20;
    private static final int BUFF_SETTLE = 40;
    private static final int REFRESH = 40;
    private final BooleanSetting health = addSetting(new BooleanSetting("Health", true));
    private final HeartsSetting minHealth = addSetting(new HeartsSetting("Min health", 10, 1, 40));
    private final BooleanSetting buffs = addSetting(new BooleanSetting("Buffs", true));
    private final IntSetting switchDelay = addSetting(new IntSetting("Switch delay", 1, 0, 20));
    private final IntSetting throwDelay = addSetting(new IntSetting("Throw delay", 2, 1, 20));
    private final IntSetting swapBackDelay = addSetting(new IntSetting("Swap back delay", 2, 1, 20));
    private final RotationSettings rotations = new RotationSettings(this::addSetting);
    private final AimPointSettings aim = new AimPointSettings(this::addSetting, false);
    private final Map<Holder<MobEffect>, Integer> pending = new HashMap<>();
    private InteractionHand hand;
    private int originalSlot = -1;
    private int selectedSlot = -1;
    private int ticks;
    private int switchedAt;
    private int thrownAt = Integer.MIN_VALUE / 2;
    private int healedAt = Integer.MIN_VALUE / 2;
    private float pendingHeal;
    private float lastHealth;
    private int finishedAt = -1;

    public AutoPotModule() {
        super("AutoPot", "Throws splash potions to heal and buff you", Category.PLAYER);
        minHealth.visibleWhen(health::get);
    }

    @Override
    protected void onEnable() {
        hand = null;
        originalSlot = selectedSlot = -1;
        finishedAt = -1;
        healedAt = Integer.MIN_VALUE / 2;
        pendingHeal = 0;
        pending.clear();
    }

    public void beforeTick(Minecraft client) {
        ticks++;
        if (client.player != null) {
            float current = client.player.getHealth();
            if (current > lastHealth + 1 || ticks - healedAt >= HEAL_TIMEOUT) pendingHeal = 0;
            lastHealth = current;
        }
        if (hand == null) return;
        if (!ready(client) || Paradox.ROTATIONS.hasHigherPriority(PRIORITY) || !wanted(client.player)) finish();
        if (finishedAt >= 0 && ticks - finishedAt >= swapBackDelay.get()) release(client);
    }

    @Override
    public void tick(Minecraft client) {
        if (hand == null || finishedAt >= 0 || !ready(client)) return;
        var player = client.player;
        rotations.request(client, aim.trackVertical(player, player.getEyePosition(), AimPointSettings.below(player),
                player.getYRot(), rotations.current(client)), PRIORITY);
    }

    @Override
    public void tickInput(Minecraft client) {
        if (!ready(client)) return;
        var player = client.player;
        if (hand == null) {
            if (finishedAt < 0 && !Paradox.ROTATIONS.hasHigherPriority(PRIORITY) && wanted(player)) start(client);
            return;
        }
        if (finishedAt >= 0) return;
        var inventory = player.getInventory();
        if (hand == InteractionHand.MAIN_HAND && (!SlotSelection.owns(this, inventory)
                || inventory.getSelectedSlot() != selectedSlot)) {
            hand = null;
            originalSlot = selectedSlot = -1;
            return;
        }
        var stack = player.getItemInHand(hand);
        if (!needed(player, stack)) {
            int slot = hand == InteractionHand.MAIN_HAND ? InventoryUtils.findHotbar(inventory, s -> needed(player, s)) : -1;
            if (slot < 0 || !SlotSelection.select(this, inventory, slot)) {
                finish();
                return;
            }
            SlotSelection.syncCarriedItem(client);
            selectedSlot = slot;
            switchedAt = ticks;
            return;
        }
        var current = rotations.current(client);
        var server = Paradox.ROTATIONS.serverRotation();
        var packet = Paradox.ROTATIONS.packetRotation();
        if (!down(player, current) || rotations.silent() && (server == null || !down(player, server)
                || packet != null && !down(player, packet))
                || ticks - switchedAt < switchDelay.get() || ticks - thrownAt < throwDelay.get()) {
            return;
        }
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        var animation = stack.getInteractAnimation();
        var result = client.gameMode.useItem(player, hand);
        if (!(result instanceof InteractionResult.Success success)) return;
        thrownAt = ticks;
        if (contents != null) {
            for (MobEffectInstance effect : contents.getAllEffects()) {
                if (effect.is(MobEffects.INSTANT_HEALTH)) {
                    healedAt = ticks;
                    pendingHeal += 4 << effect.getAmplifier();
                }
                pending.put(effect.getEffect(), ticks);
            }
        }
        if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) player.swing(hand, animation, false);
    }

    private boolean needed(LocalPlayer player, ItemStack stack) {
        if (!stack.is(Items.SPLASH_POTION)) return false;
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        float heal = 0;
        boolean buff = false;
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (!effect.getEffect().value().isBeneficial()) return false;
            if (effect.is(MobEffects.INSTANT_HEALTH)) heal += 4 << effect.getAmplifier();
            else if (missing(player, effect.getEffect())) buff = true;
        }
        return heal > 0 && hurt(player) || buff && buffs.get();
    }

    private boolean hurt(LocalPlayer player) {
        return health.get() && (hand != null || player.getHealth() <= minHealth.get())
                && player.getHealth() + pendingHeal < player.getMaxHealth();
    }

    private boolean missing(LocalPlayer player, Holder<MobEffect> effect) {
        if (ticks - pending.getOrDefault(effect, Integer.MIN_VALUE / 2) < BUFF_SETTLE) return false;
        var active = player.getEffect(effect);
        return active == null || active.endsWithin(REFRESH);
    }

    private boolean wanted(LocalPlayer player) {
        if (!health.get() && !buffs.get()) return false;
        if (needed(player, player.getOffhandItem())) return true;
        return InventoryUtils.findHotbar(player.getInventory(), stack -> needed(player, stack)) >= 0;
    }

    private static boolean down(LocalPlayer player, Rotation rotation) {
        return RotationUtils.hits(player.getEyePosition(), rotation, AimPointSettings.below(player).inflate(0.01), REACH);
    }

    private void start(Minecraft client) {
        var player = client.player;
        if (needed(player, player.getOffhandItem())) {
            hand = InteractionHand.OFF_HAND;
            switchedAt = ticks - switchDelay.get();
            return;
        }
        var inventory = player.getInventory();
        int slot = InventoryUtils.findHotbar(inventory, stack -> needed(player, stack));
        if (slot < 0 || !SlotSelection.begin(this, inventory)) return;
        originalSlot = inventory.getSelectedSlot();
        if (!SlotSelection.select(this, inventory, slot)) {
            SlotSelection.complete(this, -1);
            originalSlot = -1;
            return;
        }
        SlotSelection.syncCarriedItem(client);
        selectedSlot = slot;
        hand = InteractionHand.MAIN_HAND;
        switchedAt = slot == originalSlot ? ticks - switchDelay.get() : ticks;
    }

    private void finish() {
        if (finishedAt < 0) finishedAt = ticks;
    }

    private void release(Minecraft client) {
        var player = client.player;
        if (hand == InteractionHand.MAIN_HAND) {
            boolean restore = player != null && SlotSelection.owns(this, player.getInventory())
                    && player.getInventory().getSelectedSlot() == selectedSlot;
            SlotSelection.complete(this, restore ? originalSlot : -1);
            if (restore) SlotSelection.syncCarriedItem(client);
        }
        hand = null;
        originalSlot = selectedSlot = -1;
        finishedAt = -1;
    }

    private static boolean ready(Minecraft client) {
        var player = client.player;
        return Gameplay.canAct(client) && client.gameMode != null
                && !player.isUsingItem() && !player.isHandsBusy() && !player.isPassenger()
                && player.containerMenu == player.inventoryMenu;
    }

    @Override
    protected void onDisable() {
        if (hand != null) release(Minecraft.getInstance());
    }

    @Override
    protected boolean alwaysListening() {
        return true;
    }

    @EventHandler(priority = 70)
    private void onPreTick(PreTickEvent event) {
        beforeTick(event.client());
    }
}
