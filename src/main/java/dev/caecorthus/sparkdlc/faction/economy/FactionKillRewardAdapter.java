package dev.caecorthus.sparkdlc.faction.economy;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Adapts Wathe kill hooks into the faction core's custom kill-reward compensation.
 * 将 Wathe 击杀钩子适配到阵营核心的自定义击杀奖励补偿。
 */
public final class FactionKillRewardAdapter {
    private FactionKillRewardAdapter() {
    }

    /**
     * Called inside the kill, once the death is committed. A death a {@code KillRewardExemption} names pays nothing.
     * 在击杀之内、死亡落定之后调用。{@code KillRewardExemption} 指明的死亡不发钱。
     */
    public static void applyCustomKillReward(ServerPlayerEntity victim, @Nullable ServerPlayerEntity directKiller,
                                             Identifier deathReason) {
        ServerPlayerEntity moneyRecipient = rewardRecipient(victim, directKiller);
        if (moneyRecipient == null || FactionEconomyRules.paysNoKillReward(victim, deathReason)) {
            return;
        }

        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(moneyRecipient.getWorld());
        if (FactionEconomyRules.receivesCustomKillReward(moneyRecipient, gameComponent)) {
            PlayerShopComponent.KEY.get(moneyRecipient).addToBalance(GameConstants.MONEY_PER_KILL);
        }
    }

    private static @Nullable ServerPlayerEntity rewardRecipient(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity directKiller
    ) {
        if (directKiller != null) {
            return directKiller;
        }

        PlayerPoisonComponent poisonComponent = PlayerPoisonComponent.KEY.get(victim);
        MinecraftServer server = victim.getServer();
        if (poisonComponent.poisoner == null || server == null) {
            return null;
        }
        return server.getPlayerManager().getPlayer(poisonComponent.poisoner);
    }
}
