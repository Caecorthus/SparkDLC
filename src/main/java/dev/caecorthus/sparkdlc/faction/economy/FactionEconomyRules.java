package dev.caecorthus.sparkdlc.faction.economy;

import dev.caecorthus.sparkdlc.faction.api.FactionEconomyPolicy;
import dev.caecorthus.sparkdlc.faction.api.KillRewardExemption;
import dev.caecorthus.sparkdlc.faction.capability.FactionCapabilityLookup;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

public final class FactionEconomyRules {
    // Owns economy policy registration and ordering: registration order is evaluation order. Copy-on-write, so an
    // evaluation iterates a snapshot and a policy registered mid-pass neither throws nor joins that pass.
    // 持有经济策略的注册与顺序：注册顺序即评估顺序。写时复制，评估遍历快照，评估中途注册的策略既不抛异常也不加入本轮。
    private static final List<FactionEconomyPolicy> ECONOMY_POLICIES = new CopyOnWriteArrayList<>();
    /** Deaths that pay no direct kill reward; any rule decides. / 不给直接击杀奖励的死亡；任一规则即可认定。 */
    private static final List<KillRewardExemption> KILL_REWARD_EXEMPTIONS = new CopyOnWriteArrayList<>();

    private FactionEconomyRules() {
    }

    public static void register(FactionEconomyPolicy policy) {
        ECONOMY_POLICIES.add(policy);
    }

    public static void register(KillRewardExemption exemption) {
        KILL_REWARD_EXEMPTIONS.add(Objects.requireNonNull(exemption, "exemption"));
    }

    /**
     * True when the death of {@code victim} by {@code deathReason}, whose kill runs now, pays its killer no direct
     * kill reward, native or custom (see {@link KillRewardExemption}).
     * 此刻正在执行其击杀、因 {@code deathReason} 而死的 {@code victim} 不给击杀者任何直接击杀奖励（原生与自定义皆然）时为 true
     * （见 {@link KillRewardExemption}）。
     */
    public static boolean paysNoKillReward(ServerPlayerEntity victim, Identifier deathReason) {
        for (KillRewardExemption exemption : KILL_REWARD_EXEMPTIONS) {
            if (exemption.paysNoKillReward(victim, deathReason)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Prevents passive-money add-ons from double-paying native or trait-adjusted killers.
     * 防止追加被动金钱时重复支付原生杀手或词条已调整过的杀手。
     */
    public static boolean receivesCustomKillerPassiveMoney(PlayerEntity player, GameWorldComponent gameComponent) {
        Identifier factionId = FactionCapabilityLookup.effectiveFaction(player, gameComponent);
        return FactionCapabilityLookup.isCustomFaction(factionId)
                && !gameComponent.canUseKillerFeatures(player)
                && passiveMoneyDecision(player, gameComponent, factionId);
    }

    /**
     * Restricts direct kill reward compensation to custom factions skipped by Wathe's native path.
     * 将直接击杀奖励补偿限制在 wathe 原生路径跳过的自定义阵营上。
     */
    public static boolean receivesCustomKillReward(PlayerEntity player, GameWorldComponent gameComponent) {
        Identifier factionId = FactionCapabilityLookup.effectiveFaction(player, gameComponent);
        return FactionCapabilityLookup.isCustomFaction(factionId)
                && !gameComponent.canUseKillerFeatures(player)
                && killRewardDecision(player, gameComponent, factionId);
    }

    private static boolean passiveMoneyDecision(
            PlayerEntity player,
            GameWorldComponent gameComponent,
            Identifier effectiveFaction
    ) {
        return economyDecision(
                player,
                FactionEconomyPolicy.RewardKind.PASSIVE,
                gameComponent,
                FactionCapabilityLookup.capabilitiesForFaction(effectiveFaction).receivesKillerPassiveMoney()
        );
    }

    private static boolean killRewardDecision(
            PlayerEntity player,
            GameWorldComponent gameComponent,
            Identifier effectiveFaction
    ) {
        return economyDecision(
                player,
                FactionEconomyPolicy.RewardKind.DIRECT_KILL,
                gameComponent,
                FactionCapabilityLookup.capabilitiesForFaction(effectiveFaction).receivesKillRewards()
        );
    }

    private static boolean economyDecision(
            PlayerEntity player,
            FactionEconomyPolicy.RewardKind rewardKind,
            GameWorldComponent gameComponent,
            boolean fallback
    ) {
        Boolean policyResult = firstEconomyPolicyResult(player, rewardKind, gameComponent);
        return policyResult == null ? fallback : policyResult;
    }

    private static @Nullable Boolean firstEconomyPolicyResult(
            PlayerEntity player,
            FactionEconomyPolicy.RewardKind rewardKind,
            GameWorldComponent gameComponent
    ) {
        for (FactionEconomyPolicy policy : ECONOMY_POLICIES) {
            Boolean result = policy.shouldReceiveReward(player, rewardKind, gameComponent);
            if (result != null) {
                return result;
            }
        }
        return null;
    }
}
