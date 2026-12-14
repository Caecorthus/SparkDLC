package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostRealmClientState;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;

import java.util.UUID;

/**
 * Client half of {@link SackGhostBodyOutlineRules}: recognises the open realm's lying body among the entities Wathe's
 * {@code getInstinctHighlight} is asked about, from what every client has: the realm payload
 * ({@link SackGhostRealmClientState}), the puppet's synced pose and copied player, and the synced roles. Answered at
 * the method's HEAD by {@code WatheClientSackGhostRealmOutlineMixin}, before the Magician's puppet answer (600), which
 * would otherwise draw the body as its copied player (the realm ghost, whom almost nobody sees). Every wrapper around
 * the method still has the last word, except the Grand Witch's Fear/Obscure veto, which lets this public outline
 * through as it does the Rival Blades glow. Wathe asks per entity per frame, also from Entity Culling's thread: only
 * synced reads, no allocation but the role lookup's.
 * {@link SackGhostBodyOutlineRules} 的客户端部分：从每个客户端都有的信息中，在 Wathe {@code getInstinctHighlight} 被询问的实体里认出
 * 开启中里世界的躺卧本体：里世界数据包（{@link SackGhostRealmClientState}）、皮套同步的姿势与被复制玩家，以及同步的职业。由
 * {@code WatheClientSackGhostRealmOutlineMixin} 在方法 HEAD 作答，早于魔术师皮套的答复（600）；否则本体会按被复制的玩家（几乎没人能看见的
 * 里世界鬼）绘制。方法外层的所有包装仍有最终决定权，只有大魔女的恐惧/障眼否决像放行对立双刃的发光一样放行这一公开描边。Wathe 每帧对每个
 * 实体询问，也会在 Entity Culling 的线程上询问：只做同步数据读取，除职业查询外不分配。
 */
public final class SackGhostBodyOutline {
    private SackGhostBodyOutline() {
    }

    /**
     * The body's outline colour for {@code target}, or {@link SackGhostBodyOutlineRules#NONE} for anything else.
     * The first test is one static read, so outside a realm this path leaves at once.
     * {@code target} 为本体时返回其描边颜色，其他实体返回 {@link SackGhostBodyOutlineRules#NONE}。第一个判断只是一次静态读取，因此没有
     * 里世界时这条路径立即返回。
     */
    public static int color(Entity target) {
        if (!SackGhostRealmClientState.open() || !(target instanceof MagicianPlaybackEntity puppet)) {
            return SackGhostBodyOutlineRules.NONE;
        }
        UUID copied = puppet.disguise();
        boolean copiesASackGhost = copied != null
                && SackGhostRules.isSackGhost(GameWorldComponent.KEY.get(puppet.getWorld()).getRole(copied));
        return SackGhostBodyOutlineRules.color(true, puppet.isInPose(EntityPose.SLEEPING), copiesASackGhost);
    }
}
