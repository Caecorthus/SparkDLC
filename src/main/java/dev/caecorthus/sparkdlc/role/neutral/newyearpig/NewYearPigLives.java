package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Only the New Year Pig NPC has spare lives. Wathe fires AFTER only for the last one.
 * 只有年猪 NPC 有额外的命。Wathe 只在最后一条命用完时触发 AFTER。
 */
public final class NewYearPigLives {
    private NewYearPigLives() {
    }

    public static void register() {
        BodyDamageService.registerWoundListener((hit, lost) -> {
            if (hit.victim() instanceof NewYearPigPlayer pig && hit.killer() != null) {
                pig.fleeFrom(hit.killer());
            }
        });
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (victim instanceof NewYearPigPlayer pig) {
                NewYearPigService.died(pig);
            }
        });
    }

    /** True cancels the death before Wathe marks the pig dead. / 返回 true 时，在 Wathe 标记年猪死亡前取消击杀。 */
    public static boolean onDeathCommit(ServerPlayerEntity victim, Identifier reason) {
        if (!(victim instanceof NewYearPigPlayer pig)) {
            return false;
        }
        pig.fleeFrom(DeathCause.of(pig, reason).attacker());
        if (!pig.spendLife()) {
            return false;
        }
        // Cancelling skips Wathe's poison reset and the health reset on AFTER. Don't credit the next life to this poisoner.
        // 取消会跳过 Wathe 的清毒和 AFTER 的血量重置。下条命的死亡也不能归给这次的下毒者。
        PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(pig);
        poison.poisoner = null;
        poison.reset();
        pig.setHealth(pig.getMaxHealth());
        BodyHealthComponent.KEY.get(pig).restoreAll();
        BodyConditions.clearAll(pig);
        return true;
    }
}
