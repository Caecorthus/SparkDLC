package dev.caecorthus.sparkdlc.client.role.civilian.timekeeper;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.TimekeeperWatchItem;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchComponent;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchModeC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperWatchMode;
import dev.caecorthus.sparkdlc.role.civilian.timekeeper.TimekeeperConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/** 客户端怀表交互：吞掉左键普通攻击，并在按下边沿切换两个刷新模式。 */
public final class TimekeeperWatchClientHooks {
    private static boolean attackHeld;

    private TimekeeperWatchClientHooks() {
    }

    public static void registerTooltip() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!stack.isOf(SparkDlcItems.dyingWatch())) {
                return;
            }

            TimekeeperWatchMode mode = TimekeeperWatchItem.getMode(stack);
            int cost = mode == TimekeeperWatchMode.ITEM_REFRESH
                    ? TimekeeperConstants.ITEM_REFRESH_COST_COINS
                    : TimekeeperConstants.ABILITY_REFRESH_COST_COINS;
            int cooldownTicks = 0;
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player != null) {
                var watch = TimekeeperWatchComponent.KEY.get(player);
                cooldownTicks = mode == TimekeeperWatchMode.ITEM_REFRESH
                        ? watch.getItemRefreshCooldownTicks()
                        : watch.getAbilityRefreshCooldownTicks();
            }
            Text cooldown = cooldownTicks > 0
                    ? Text.translatable("item.sparkdlc.dying_watch.cooldown", (cooldownTicks + 19) / 20)
                    : Text.translatable("item.sparkdlc.dying_watch.cooldown.ready");
            var style = net.minecraft.text.Style.EMPTY.withColor(0xADD8E6).withItalic(false);
            int insertAt = Math.min(1, lines.size());
            lines.add(insertAt, Text.translatable("item.sparkdlc.dying_watch.cost", cost).setStyle(style));
            lines.add(insertAt + 1, cooldown.copy().setStyle(style));
        });
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || !client.options.attackKey.isPressed()) {
            attackHeld = false;
        }
    }

    public static boolean handleAttack(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !isWatchModeSwitchAvailable(player)) {
            attackHeld = false;
            return false;
        }
        if (attackHeld) {
            return true;
        }

        attackHeld = true;
        TimekeeperWatchMode next = TimekeeperWatchMode.fromOrdinal(
                player.getMainHandStack().getOrDefault(SparkDlcDataComponents.TIMEKEEPER_WATCH_MODE, 0)
        ).next();
        player.getMainHandStack().set(SparkDlcDataComponents.TIMEKEEPER_WATCH_MODE, next.ordinal());
        player.sendMessage(
                Text.translatable("message.sparkdlc.dying_watch.mode_changed", next.text())
                        .copy()
                        .setStyle(net.minecraft.text.Style.EMPTY.withColor(
                                net.minecraft.text.TextColor.fromRgb(TimekeeperConstants.ROLE_COLOR)
                        )),
                true
        );
        ClientPlayNetworking.send(new TimekeeperWatchModeC2SPacket(next.ordinal()));
        return true;
    }

    /**
     * Mirrors TimekeeperWatchService#switchMode: a living participant holding the watch in the main hand. The role is
     * never read (owner 2026-11-30: use never reads the role), so the click is swallowed for exactly the players whose
     * mode pick the server accepts.
     * 与 TimekeeperWatchService#switchMode 一致：主手持怀表的存活参与者。从不读取身份（owner 2026-11-30：使用从不读取身份），
     * 因此被吞掉左键的玩家正是服务端接受其模式切换的玩家。
     */
    private static boolean isWatchModeSwitchAvailable(ClientPlayerEntity player) {
        return player.getMainHandStack().isOf(SparkDlcItems.dyingWatch())
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }
}
