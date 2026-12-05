package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The one body-existence test of the ferry: whether the corpse the Charon actually ferried is still on the field. Owner
 * rule 2026-12-06, "设定上应该是存在于场上且被摆渡的尸体才能复活": the 怜悯 mark proves a body was ferried, never that it
 * is still there, so the Soul Moment asks here before it offers and again before it raises a soul. The check is by
 * entity id and owner, so a fake corpse, another body of the same player or an already consumed body never passes.
 * 摆渡唯一的「遗体还在不在」判定：卡戎真正摆渡过的那具遗体是否仍在场上。所有者 2026-12-06 的规则
 * 「设定上应该是存在于场上且被摆渡的尸体才能复活」：怜悯标记只证明摆渡过一具遗体，从不证明它还在，因此亡魂时刻在邀约之前
 * 与复活之前都在这里询问。判定按实体 id 与主人进行，因此假尸体、同一玩家的另一具遗体、已被消耗的遗体都不会通过。
 */
public final class FerrymanBodies {
    private FerrymanBodies() {
    }

    /**
     * Whether {@code bodyEntity} is a live, non-fake corpse of {@code owner} in this world. A body in another dimension,
     * a removed one, one whose owner changed and a fake corpse all answer false; so does a mark that carries no body id
     * at all, which fails closed by design (no legacy path: every new mark names its corpse).
     * {@code bodyEntity} 是否为本世界中属于 {@code owner} 的、仍在场且非假的遗体。另一维度的、已移除的、主人已变的以及
     * 假遗体一律为 false；没有记录尸体 id 的标记同样为 false，这是刻意失败关闭（不保留旧路径：新标记一律记下自己的尸体）。
     */
    static boolean isFerriedBodyOnField(ServerWorld world, @Nullable UUID bodyEntity, @Nullable UUID owner) {
        if (world == null || bodyEntity == null || owner == null) {
            return false;
        }
        Entity entity = world.getEntity(bodyEntity);
        if (!(entity instanceof PlayerBodyEntity body) || body.isRemoved()) {
            return false;
        }
        return owner.equals(body.getPlayerUuid()) && !FerrymanFerryService.isFakeBody(body);
    }
}
