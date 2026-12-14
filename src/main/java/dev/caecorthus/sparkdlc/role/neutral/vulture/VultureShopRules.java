package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.doctor4t.wathe.api.Role;
import net.minecraft.entity.effect.StatusEffectInstance;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Vulture's economy and shop (owner 2026-12-13: "秃鹫现在有经济系统", "制式左轮子弹（75金币）", "一层护盾（75金币，持续60s，
 * 可叠加，30s购买冷却）"). The only income is the every-third-body bonus ({@link VultureEatRules}); no task pay, the
 * balance starts at Wathe's 0. Pure: no player, no world.
 * 秃鹫的经济与商店（所有者 2026-12-13：“秃鹫现在有经济系统”“制式左轮子弹（75金币）”“一层护盾（75金币，持续60s，可叠加，30s购买
 * 冷却）”）。唯一收入是每吃三具尸体的奖励（{@link VultureEatRules}）；做任务不给钱，余额从 Wathe 的 0 开始。纯函数：没有玩家，
 * 也没有世界。
 */
public final class VultureShopRules {
    public static final String ROUND_ENTRY_ID = "sparkdlc_vulture_revolver_round";
    public static final String SHIELD_ENTRY_ID = "sparkdlc_vulture_shield";
    /** One Standard Revolver round (the gun holds 6). / 一发制式左轮子弹（枪最多装 6 发）。 */
    public static final int ROUND_PRICE = 75;
    /** One whiskey shield layer. / 一层威士忌护盾。 */
    public static final int SHIELD_PRICE = 75;
    /** 30 s between two shield purchases. / 两次购买护盾之间 30 秒。 */
    public static final int SHIELD_COOLDOWN_TICKS = 600;
    /** A bought layer lasts 60 s. / 购买的一层持续 60 秒。 */
    public static final int SHIELD_DURATION_TICKS = 1200;

    private VultureShopRules() {
    }

    /** Shop order: the round, then the shield. / 商店顺序：子弹，然后护盾。 */
    public static List<String> shopEntryIds() {
        return List.of(ROUND_ENTRY_ID, SHIELD_ENTRY_ID);
    }

    /**
     * Money visibility for the exact Vulture role (Pathogen's contract): {@code TRUE} (ALLOW) while not dead,
     * {@code FALSE} (DENY) once dead, {@code null} (no answer) for every other role. No running-state check.
     * 精确秃鹫身份的金币可见性（沿用病原体的约定）：未死亡为 {@code TRUE}（ALLOW），死亡后为 {@code FALSE}（DENY），其他身份为
     * {@code null}（不作答）。不检查对局运行状态。
     */
    public static @Nullable Boolean moneyVisible(@Nullable Role role, boolean dead) {
        if (!VultureSkateboardRules.isVulture(role)) {
            return null;
        }
        return !dead;
    }

    /**
     * The duration of the whiskey stack after a bought layer: {@code max(remaining, 60 s)}; an infinite stack stays
     * infinite. {@code remaining} is ignored without a stack.
     * 购买一层后整叠威士忌护盾的时长：{@code max(剩余, 60 秒)}；无限时长的整叠保持无限。没有整叠时忽略 {@code remaining}。
     */
    public static int shieldDuration(boolean hadStack, int remaining) {
        if (!hadStack) {
            return SHIELD_DURATION_TICKS;
        }
        if (remaining == StatusEffectInstance.INFINITE) {
            return StatusEffectInstance.INFINITE;
        }
        return Math.max(remaining, SHIELD_DURATION_TICKS);
    }
}
