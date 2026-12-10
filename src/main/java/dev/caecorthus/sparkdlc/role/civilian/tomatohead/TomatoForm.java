package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Side-neutral reads of the tomato form, from the component every client receives. The one predicate
 * {@link #isInForm} is what every seam asks: the small box and eye height, the missing entity pushing, the part
 * hitboxes, the pickup ban, the step-on trip, the input hold ({@code ControlExpertStun.isStunned} answers true while
 * it holds, so the stun's server interaction guards, its payload deny-list, every role's own stun refusal and the
 * owner's client key lock apply; the Rope's and the Noose's precedent) and, on the client, the tomato drawn in place
 * of the player, the forced third person and the instinct gate.
 * 西红柿形态的两端通用读取，来源是每个客户端都会收到的组件。唯一的判定 {@link #isInForm} 供所有接缝询问：小碰撞箱与眼高、不参与实体
 * 推挤、部位判定箱、禁止拾取、踩踏绊倒、输入定身（形态期间 {@code ControlExpertStun.isStunned} 返回 true，因此眩晕的服务端交互拦截、
 * 数据包拦截名单、各职业自身的眩晕拒绝以及本人客户端的按键锁都生效；沿用绳索与套绳的先例），以及客户端上以西红柿代替玩家绘制、强制
 * 第三人称与本能拦截。
 */
public final class TomatoForm {
    private static final EntityDimensions DIMENSIONS = EntityDimensions
            .fixed(TomatoHeadRules.FORM_WIDTH, TomatoHeadRules.FORM_HEIGHT)
            .withEyeHeight(TomatoHeadRules.FORM_EYE_HEIGHT);

    private TomatoForm() {
    }

    /**
     * Both sides: whether {@code player} is a tomato right now, by the clock of its own world. A spectator never is.
     * 两端：按玩家所在世界的时钟，{@code player} 此刻是否是一颗西红柿。旁观者永远不是。
     */
    public static boolean isInForm(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        TomatoHeadComponent state = TomatoHeadComponent.KEY.getNullable(player);
        if (state == null || state.formEndTick() == 0L) {
            return false;
        }
        World world = player.getWorld();
        return world != null && state.isInForm(world.getTime()) && !player.isSpectator();
    }

    /** Both sides: ticks of form left, 0 outside it. / 两端：形态剩余刻数，不在形态中为 0。 */
    public static int ticksLeft(@Nullable PlayerEntity player) {
        if (!isInForm(player)) {
            return 0;
        }
        return TomatoHeadComponent.KEY.get(player).formTicksLeft(player.getWorld().getTime());
    }

    /** The input hold seam of {@code ControlExpertStun.isStunned}. / {@code ControlExpertStun.isStunned} 的输入定身接缝。 */
    public static boolean isHeld(@Nullable PlayerEntity player) {
        return isInForm(player);
    }

    /** The 0.25 × 0.25 box with its eyes at 0.18. / 0.25 × 0.25 的碰撞箱，眼高 0.18。 */
    public static EntityDimensions dimensions() {
        return DIMENSIONS;
    }

    /**
     * Factor on the scale the nine part hitboxes are built with ({@code health.hitbox}): in the form the whole figure
     * shrinks to the tomato's height, so health mode hits a tomato where the tomato is; 1 otherwise.
     * 九个部位判定箱所用缩放的系数（{@code health.hitbox}）：形态中整个人形缩到西红柿的高度，使血量模式在西红柿所在处命中它；否则为 1。
     */
    public static double bodyScale(PlayerEntity player) {
        return isInForm(player) ? TomatoHeadRules.FORM_HEIGHT / TomatoHeadRules.STANDING_HEIGHT : 1.0D;
    }
}
