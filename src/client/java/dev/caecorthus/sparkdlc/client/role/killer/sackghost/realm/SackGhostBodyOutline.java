package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import net.minecraft.entity.Entity;

/**
 * Client half of {@link SackGhostBodyOutlineRules}: answers for the lying realm body among the entities Wathe's
 * {@code getInstinctHighlight} is asked about, from the body's own synced flag ({@code isHeldBody}), so nothing here
 * depends on the client's realm countdown. Answered at the method's HEAD by
 * {@code WatheClientSackGhostRealmOutlineMixin}, before the Magician's puppet answer (600), which would otherwise draw
 * the body as its copied player (the realm ghost, whom almost nobody sees). Every wrapper around the method still has
 * the last word, except the Grand Witch's Fear/Obscure veto, which lets this public outline through as it does the
 * Rival Blades glow. Wathe asks per entity per frame, also from Entity Culling's thread: one data-tracker read, no
 * allocation, no client-thread state.
 * {@link SackGhostBodyOutlineRules} 的客户端部分：在 Wathe {@code getInstinctHighlight} 被询问的实体中为躺卧的里世界本体作答，依据是本体
 * 自身同步的标记（{@code isHeldBody}），因此这里不依赖客户端的里世界倒计时。由 {@code WatheClientSackGhostRealmOutlineMixin} 在方法 HEAD
 * 作答，早于魔术师皮套的答复（600）；否则本体会按被复制的玩家（几乎没人能看见的里世界鬼）绘制。方法外层的所有包装仍有最终决定权，只有大魔女的
 * 恐惧/障眼否决像放行对立双刃的发光一样放行这一公开描边。Wathe 每帧对每个实体询问，也会在 Entity Culling 的线程上询问：只读一次数据追踪器，
 * 不分配，不读取仅限客户端线程的状态。
 */
public final class SackGhostBodyOutline {
    private SackGhostBodyOutline() {
    }

    /**
     * The body's outline colour for {@code target}, or {@link SackGhostBodyOutlineRules#NONE} for anything else.
     * {@code target} 为本体时返回其描边颜色，其他实体返回 {@link SackGhostBodyOutlineRules#NONE}。
     */
    public static int color(Entity target) {
        return target instanceof MagicianPlaybackEntity puppet
                ? SackGhostBodyOutlineRules.color(puppet.isHeldBody())
                : SackGhostBodyOutlineRules.NONE;
    }
}
