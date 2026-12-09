package dev.caecorthus.sparkdlc.client.role.civilian.blind;

import dev.caecorthus.sparkdlc.role.civilian.blind.BlindComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Remaining-tick view of the Attune skill in the owner-synced {@code sparkdlc:blind} component, for the HUD and the
 * Attune ducking. The cooldown counts until the skill is ready again and includes its active window (C2). Computed
 * from the client's own world time, so the numbers count down between syncs; presentation belongs to the HUD owner.
 * The component also syncs the White Cane's timers; no client presentation reads them (owner 2026-12-09: an item's
 * cooldown is shown on its hotbar slot, never in the bottom-right corner).
 * 面向 HUD 与凝神压低音量的视图：仅本人同步的 {@code sparkdlc:blind} 组件中凝神技能的剩余刻数。冷却表示距再次可用的
 * 刻数，包含持续窗口（C2）。依据客户端自己的世界时间计算，因此两次同步之间也会倒数；如何展示由 HUD 负责方决定。
 * 组件同样会同步盲杖的计时，但客户端展示不读取它们（所有者 2026-12-09：物品的冷却显示在它的快捷栏格子上，从不显示在
 * 右下角）。
 */
public record BlindClientStatus(int attuneCooldownTicks, int attuneActiveTicks) {
    public static final BlindClientStatus NONE = new BlindClientStatus(0, 0);

    public static BlindClientStatus of(@Nullable PlayerEntity player) {
        if (player == null) {
            return NONE;
        }
        BlindComponent component = BlindComponent.KEY.get(player);
        long now = player.getWorld().getTime();
        return new BlindClientStatus(
                component.attuneCooldownRemaining(now),
                component.attuneActiveRemaining(now));
    }

    public boolean attuneActive() {
        return attuneActiveTicks > 0;
    }
}
