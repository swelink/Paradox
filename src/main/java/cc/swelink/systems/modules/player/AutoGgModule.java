package cc.swelink.systems.modules.player;

import cc.swelink.events.AttackEvent;
import cc.swelink.events.EventHandler;
import cc.swelink.events.IncomingPacketEvent;
import cc.swelink.settings.BooleanSetting;
import cc.swelink.settings.MillisecondsSetting;
import cc.swelink.systems.modules.Category;
import cc.swelink.systems.modules.Module;
import cc.swelink.utils.player.InventoryActions;
import cc.swelink.utils.time.GameTime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.entity.player.Player;

public final class AutoGgModule extends Module {
    private final boolean Bypass = true;

    private static final String MESSAGE = "gg";
    private static final long NANOS = 1_000_000L;
    private static final long KILL_WINDOW = 5_000 * NANOS;

    private final BooleanSetting silent = addSetting(new BooleanSetting("Silent", true));
    private final MillisecondsSetting delay = addSetting(new MillisecondsSetting("Delay", 500, 0, 5000));

    private Player target;
    private long hitAt;
    private long killedAt;
    private Screen chat;

    public AutoGgModule() {
        super("AutoGG", "Says gg after a kill", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        reset();
    }

    @Override
    protected void onDisable() {
        reset();
    }

    @Override
    public void tick(Minecraft client) {
        if (target == null) return;
        if (target.level() != client.level) {
            reset();
            return;
        }
        if (killed() && GameTime.nanos() - killedAt >= delay.get() * NANOS) say(client);
    }

    @EventHandler
    private void onAttack(AttackEvent event) {
        hit(event.client(), event.entityId());
    }

    @EventHandler
    private void onIncomingPacket(IncomingPacketEvent event) {
        var client = Minecraft.getInstance();
        if (event.packet() instanceof ClientboundDamageEventPacket damage && client.player != null
                && damage.sourceCauseId() == client.player.getId()) hit(client, damage.entityId());
    }

    private void hit(Minecraft client, int entityId) {
        if (killedAt != 0 || client.level == null || !(client.level.getEntity(entityId) instanceof Player player)
                || player == client.player || !player.isAlive()) return;
        target = player;
        hitAt = GameTime.nanos();
    }

    private boolean killed() {
        long now = GameTime.nanos();
        if (killedAt == 0 && target.isDeadOrDying() && now - hitAt <= KILL_WINDOW) killedAt = now;
        return killedAt != 0;
    }

    private void say(Minecraft client) {
        if (chat == null) {
            open(client);
            return;
        }
        if (client.gui.screen() == chat) {
            if (InventoryActions.still()) client.getConnection().sendChat(MESSAGE);
            client.gui.setScreen(null);
        }
        reset();
    }

    private void open(Minecraft client) {
        if (client.gui.screen() != null || !client.player.chatAbilities().canSendMessages()) {
            reset();
            return;
        }
        chat = silent.get() ? new HiddenChat() : new ChatScreen(MESSAGE, false);
        client.gui.setScreen(chat);
    }

    private void reset() {
        target = null;
        hitAt = killedAt = 0;
        chat = null;
    }

    private static final class HiddenChat extends Screen {
        private HiddenChat() {
            super(Component.empty());
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics) {
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
