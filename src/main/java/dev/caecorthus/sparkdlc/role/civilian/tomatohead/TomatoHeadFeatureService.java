package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Tomato Head registration hub: the single line in RoleEvents. The order of the services below is behaviour.
 * 特码头注册中心：RoleEvents 中唯一的一行。下列服务的顺序即行为。
 */
public final class TomatoHeadFeatureService {
    /** The dropped tomato appears this far above the dead player's feet. / 掉落的西红柿出现在死者脚上方这么高处。 */
    public static final double DEATH_DROP_Y_OFFSET = 0.2D;
    private static boolean registered;

    private TomatoHeadFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles (owner 2026-12-09). / 在 listRoles 中列于【联动-残月】（所有者 2026-12-09）。
        RoleListCategories.assign(TomatoHeadRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Health mode hits a tomato where the tomato is: in the form the player is hit through one volume, its own
        // 0.25 box (both sides, synced state only). / 血量模式在西红柿所在处命中它：形态中玩家只通过一个体积被命中，即它自己的
        // 0.25 碰撞箱（两端，只读同步状态）。
        BodyHitboxes.registerWholeBody(TomatoHeadRules.ROLE_ID, TomatoForm::isInForm);
        // The transform: payload, replay line, the form's lifecycle and tick. Its KillPlayer.AFTER listener ends the
        // form of a dead player, so it comes before the death drop below.
        // 变身：数据包、回放文案、形态的生命周期与每刻处理。其 KillPlayer.AFTER 监听器会结束死者的形态，因此排在下面的死亡掉落之前。
        TomatoHeadTransformService.register();
        // The left-click knockback, in its own AttackEntityCallback phase after the default one: every weapon's own
        // listener answers first, wherever it registers. / 左键击退，位于默认阶段之后自己的 AttackEntityCallback 阶段：
        // 无论注册于何处，所有武器自己的监听器都先行作答。
        TomatoHeadPunchService.register();
        // "死亡后掉落一颗西红柿": a death of a Tomato Head in an ACTIVE round that is final, whatever killed it, in the
        // form or not. KillPlayer.AFTER also runs for a death Last Stand intercepts (the player stands up again and
        // may die for real later), so that one drops nothing: one Tomato Head, one tomato. A ground item, not an
        // inventory stack, so no death deletion or drop guard touches it; Wathe discards every item entity when the
        // round stops.
        // “死亡后掉落一颗西红柿”：ACTIVE 回合中特码头的最终死亡，无论死因、是否在形态中。KillPlayer.AFTER 对被背水一战拦截的死亡同样
        // 会运行（该玩家会重新站起，之后可能真正死亡），那一次不掉落：一名特码头只掉一颗西红柿。它是掉落物而非背包物品，因此死亡删除
        // 与丢弃拦截都碰不到它；回合停止时 Wathe 会清除所有掉落物实体。
        KillPlayer.AFTER.register(TomatoHeadFeatureService::afterDeath);
    }

    private static void afterDeath(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !TomatoHeadRules.isTomatoHead(game.getRole(victim))
                || SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            return;
        }
        TomatoThrows.spawnGroundDrop(victim.getServerWorld(), victim.getPos().add(0.0, DEATH_DROP_Y_OFFSET, 0.0),
                Vec3d.ZERO, victim);
        if (GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)
                && FirePokerFallAttributionService.creditedWeaponOfSettlingFall() == Items.AIR) {
            InnocentKillPunishment.afterDeath(killer, victim);
        }
    }
}
