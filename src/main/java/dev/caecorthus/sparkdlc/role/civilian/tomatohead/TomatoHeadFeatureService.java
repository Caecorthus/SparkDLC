package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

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
        // Health mode hits a tomato where the tomato is: the part hitboxes shrink with the form (both sides, synced
        // state only). / 血量模式在西红柿所在处命中它：部位判定箱随形态缩小（两端，只读同步状态）。
        BodyHitboxes.registerBodyScale(TomatoHeadRules.ROLE_ID, TomatoForm::bodyScale);
        // The transform: payload, replay line, the form's lifecycle and tick. Its KillPlayer.AFTER listener ends the
        // form of a dead player, so it comes before the death drop below.
        // 变身：数据包、回放文案、形态的生命周期与每刻处理。其 KillPlayer.AFTER 监听器会结束死者的形态，因此排在下面的死亡掉落之前。
        TomatoHeadTransformService.register();
        // The left-click knockback: appended after every weapon's own attack listener.
        // 左键击退：追加在所有武器自己的攻击监听器之后。
        TomatoHeadPunchService.register();
        // "死亡后掉落一颗西红柿": a real death (KillPlayer.AFTER runs only for a committed one) of a Tomato Head in an
        // ACTIVE round, whatever killed it, in the form or not. A ground item, not an inventory stack, so no death
        // deletion or drop guard touches it; Wathe discards every item entity when the round stops.
        // “死亡后掉落一颗西红柿”：ACTIVE 回合中特码头的真实死亡（KillPlayer.AFTER 只在死亡生效后运行），无论死因、是否在形态中。
        // 它是掉落物而非背包物品，因此死亡删除与丢弃拦截都碰不到它；回合停止时 Wathe 会清除所有掉落物实体。
        KillPlayer.AFTER.register((victim, killer, reason) -> dropTomato(victim));
    }

    private static void dropTomato(ServerPlayerEntity victim) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !TomatoHeadRules.isTomatoHead(game.getRole(victim))) {
            return;
        }
        TomatoThrows.spawnGroundDrop(victim.getServerWorld(), victim.getPos().add(0.0, DEATH_DROP_Y_OFFSET, 0.0),
                Vec3d.ZERO, victim);
    }
}
