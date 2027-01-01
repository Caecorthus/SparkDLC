package dev.caecorthus.sparkdlc.client.role.killer.commander;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderPackets;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

/**
 * Client half of the Commander: the threat menu, the status receiver, and the killer-instinct colours (threats orange,
 * the Commander grey). {@link #instinctColor} is only asked for a viewer that already sees by killer instinct.
 * 指挥官的客户端部分：威胁菜单、状态接收与杀手本能颜色（威胁为橙色，指挥官为灰色）。{@link #instinctColor} 只会为已通过杀手
 * 本能观察的查看者调用。
 */
public final class CommanderClient {
    private CommanderClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CommanderPackets.Menu.ID,
                (packet, context) -> context.client().setScreen(new TargetScreen(packet)));
        ClientPlayNetworking.registerGlobalReceiver(CommanderPackets.Status.ID,
                (packet, context) -> receiveStatus(context.client(), packet));
        ClientPlayNetworking.registerGlobalReceiver(CommanderPackets.Cooldown.ID,
                (packet, context) -> CommanderRole.setClientCooldownSeconds(packet.seconds()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            CommanderRole.setClientStatus(CommanderPackets.Status.EMPTY);
            CommanderRole.setClientCooldownSeconds(0);
        });
    }

    private static void receiveStatus(MinecraftClient client, CommanderPackets.Status status) {
        boolean changed = client.player != null && CommanderRole.lastKillerUnlocked(client.player) != status.lastKiller();
        CommanderRole.setClientStatus(status);
        // Wathe builds its purchase buttons only in init. Threat changes alone leave the open shop untouched.
        // Wathe 只在初始化界面时创建购买按钮。仅威胁名单变化时不重建商店。
        if (changed && client.currentScreen instanceof LimitedInventoryScreen screen) {
            screen.resize(client, screen.width, screen.height);
        }
    }

    public static void renderHud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        var player = client.player;
        if (!SparkDlcServerConnection.isConfirmedServer() || client.options.hudHidden || player == null
                || player.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(player)) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !CommanderRole.isCommander(game.getRole(player))) return;
        int seconds = CommanderRole.clientCooldownSeconds();
        Text key = SparkDLCClient.abilityKeyText();
        Text line = seconds > 0 ? Text.translatable("hud.sparkdlc.commander.cooldown", key, seconds)
                : Text.translatable("hud.sparkdlc.commander.ready", key);
        // The shared bottom-right row (Fiend Dash layout): lifted above the hotbar when it would reach it.
        // 共享的右下角行（魔人疾驰布局）：会伸入快捷栏时抬升到其上方。
        int width = context.getScaledWindowWidth();
        int textWidth = client.textRenderer.getWidth(line);
        int y = FiendDashHudRules.rowY(width, context.getScaledWindowHeight(), textWidth,
                client.textRenderer.fontHeight, false);
        context.drawTextWithShadow(client.textRenderer, line, FiendDashHudRules.rowX(width, textWidth), y,
                seconds > 0 ? 0xA0A0A0 : 0xFF9B36);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    public static Integer instinctColor(PlayerEntity viewer, PlayerEntity target, GameWorldComponent game) {
        if (target == viewer || !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || !GameFunctions.isPlayerPlayingAndAlive(target)) return null;
        if (CommanderRole.isClientThreat(target.getUuid())) return CommanderRole.THREAT_COLOR;
        return CommanderRole.isCommander(game.getRole(target)) ? CommanderRole.COLOR : null;
    }

    public static void requestMenu() {
        if (ClientPlayNetworking.canSend(CommanderPackets.Request.ID)) {
            ClientPlayNetworking.send(new CommanderPackets.Request());
        }
    }

    private static final class TargetScreen extends Screen {
        private static final int CELL = 36;
        private final CommanderPackets.Menu menu;
        private int page;

        TargetScreen(CommanderPackets.Menu menu) {
            super(Text.translatable("screen.sparkdlc.commander.title"));
            this.menu = menu;
        }

        @Override
        protected void init() {
            int columns = Math.clamp((width - 16) / CELL, 1, 8);
            int pageSize = columns * Math.max(1, (height - 70) / CELL);
            int size = Math.min(menu.targets().size(), menu.names().size());
            int lastPage = Math.max(0, (size - 1) / pageSize);
            page = Math.min(page, lastPage);
            int first = page * pageSize;
            int last = Math.min(first + pageSize, size);
            int left = (width - Math.min(columns, last - first) * CELL) / 2 + 3;
            for (int i = first; i < last; i++) {
                var target = menu.targets().get(i);
                var name = menu.names().get(i);
                int x = left + (i - first) % columns * CELL;
                int y = 30 + (i - first) / columns * CELL;
                addDrawableChild(new CommanderTargetButton(x, y, target, name, button -> {
                    ClientPlayNetworking.send(new CommanderPackets.Select(target, menu.token()));
                    close();
                }));
            }
            if (lastPage > 0) {
                addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> movePage(-1))
                        .dimensions(width / 2 - 38, height - 30, 30, 20).build()).active = page > 0;
                addDrawableChild(ButtonWidget.builder(Text.literal(">"), button -> movePage(1))
                        .dimensions(width / 2 + 8, height - 30, 30, 20).build()).active = page < lastPage;
            }
        }

        private void movePage(int delta) {
            page += delta;
            clearAndInit();
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }
}
