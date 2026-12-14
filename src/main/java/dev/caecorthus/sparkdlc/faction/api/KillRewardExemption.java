package dev.caecorthus.sparkdlc.faction.api;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Names a death that pays its killer no direct kill reward: neither Wathe's own kill money for a killer
 * ({@code GameConstants.MONEY_PER_KILL}) nor the faction core's same amount for a custom faction with
 * {@code receivesKillRewards}. Asked inside the kill with the reason handed to Wathe, so a rule that judges by weapon
 * reads {@code DeathCause.of(victim, deathReason).weapon()} and covers the bleed-out of that weapon's wound as well.
 * The living teammates' share, the civilian-death pool and every bounty paid after the kill are not asked.
 * Register with {@link SparkFactionApi#registerKillRewardExemption}; the first rule that says so wins.
 * 指明一次不给击杀者直接击杀奖励的死亡：既不发 Wathe 给杀手的击杀奖金（{@code GameConstants.MONEY_PER_KILL}），也不发阵营核心
 * 给带 {@code receivesKillRewards} 的自定义阵营的同额奖励。在击杀之内以传给 Wathe 的死因询问，因此按武器评判的规则读取
 * {@code DeathCause.of(victim, deathReason).weapon()}，同样覆盖该武器伤口造成的流血致死。存活队友的分成、平民死亡奖池与击杀之后
 * 发放的各种赏金都不询问。经 {@link SparkFactionApi#registerKillRewardExemption} 注册；任一规则认定即生效。
 */
@FunctionalInterface
public interface KillRewardExemption {
    boolean paysNoKillReward(ServerPlayerEntity victim, Identifier deathReason);
}
