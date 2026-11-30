package dev.caecorthus.sparkdlc.client.role.neutral.vulture;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.neutral.vulture.SkateboardRideComponent;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSkateboardRules;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.text.Text;

/**
 * The Vulture's skateboard state line, drawn one line above NoellesRoles' own bottom-right Vulture line in the same
 * style and colour. Ride time and the cooldown (ride + rest, or the round-start lock) both come from the synced ride
 * component, read on {@link VultureClock}, the clock the Super Curse line uses too.
 * 秃鹫滑板状态行，以相同风格与颜色绘制在 NoellesRoles 右下角秃鹫提示的上一行。滑行剩余时间与冷却（滑行 + 冷却，
 * 或开局锁）都来自同步的滑行组件，并按 {@link VultureClock} 读取，超级骂一行也用这个时钟。
 *
 * <p>Owner 2026-11-30: use never reads the role, so neither does this line. Any living player who holds a board sees
 * it, on the same row and in the same colour, because the server lets any holder ride and syncs the lock to them.
 * 所有者 2026-11-30：使用从不读取身份，这一行同样不读取。任何持有滑板的存活玩家都会看到它（同一行、同一颜色），因为
 * 服务端允许任何持有者使用，并把锁同步给持有者。</p>
 */
public final class SkateboardHud {
    /** NoellesRoles' Vulture role colour, the board's line colour for every holder. / NoellesRoles 秃鹫职业颜色，所有持有者的滑板行都用它。 */
    private static final int VULTURE_COLOR = 0xB56700;

    private SkateboardHud() {
    }

    public static void render(TextRenderer renderer, ClientPlayerEntity player, DrawContext context) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        Item board = SparkDlcItems.skateboard();
        if (!player.getInventory().contains(stack -> stack.isOf(board))) {
            return;
        }

        SkateboardRideComponent ride = SkateboardRideComponent.KEY.get(player);
        Text text;
        if (ride.isRiding()) {
            // Never show 0 while the server still reports the ride. / 服务端仍报告滑行时绝不显示 0。
            text = Text.translatable("tip.sparkdlc.skateboard.riding", Math.max(1, seconds(ride.remainingTicks())));
        } else {
            // The synced lock on the shared Vulture clock; never "ready" while the server still reports the lock. Only
            // a cooldown that is not ours (no lock window) falls back to the vanilla entry.
            // 按秃鹫共用时钟读取同步的锁；服务端仍报告有锁时绝不显示“就绪”。只有不属于本模组的冷却（无锁区间）才回退到原版条目。
            int cooldownTicks = SkateboardRideComponent.KEY.get(player).hasLock()
                    ? Math.max(1, SkateboardCooldownClient.lockRemaining(player))
                    : ExactItemCooldowns.remainingTicks(player.getItemCooldownManager(), board);
            text = cooldownTicks > 0
                    ? Text.translatable("tip.sparkdlc.skateboard.cooldown", seconds(cooldownTicks))
                    : Text.translatable("tip.sparkdlc.skateboard.ready");
        }
        int x = context.getScaledWindowWidth() - renderer.getWidth(text);
        int y = context.getScaledWindowHeight() - renderer.fontHeight * 2;
        context.drawTextWithShadow(renderer, text, x, y, VULTURE_COLOR);
    }

    private static int seconds(int ticks) {
        return VultureSkateboardRules.displaySeconds(ticks);
    }
}
