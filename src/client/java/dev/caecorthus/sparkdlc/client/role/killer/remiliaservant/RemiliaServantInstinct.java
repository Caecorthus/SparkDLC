package dev.caecorthus.sparkdlc.client.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.client.instinct.InstinctViewer;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.doctor4t.wathe.api.event.ShouldShowCohort;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client only: what Remilia's Servant learns about the other players ({@link RemiliaServantInstinctRules}).
 * <ul>
 *   <li>{@link #recolor}, called by {@code RemiliaServantInstinctMixin} around Wathe's whole
 *   {@code getInstinctHighlight}: ordinary servants holding the key see passenger green except for Remilia. With
 *   Conscience only Remilia in range gets her role colour. Wathe folds the HEAD answers of the trait and role
 *   hooks (the red of a fellow killer, the Commander's grey, a Morphling's disguise colour, the Impostor's and the
 *   Coroner's colours), every event result and its own killer default into one colour, so only a wrapper around the
 *   whole method can make them all read the same. A target nothing outlines (-1: invisible, vetoed, cloaked,
 *   spectating) stays hidden, and without the key the servant sees exactly what every other player sees.</li>
 *   <li>{@link #cohort}, a Wathe {@code ShouldShowCohort} listener: the red "cohort" line under a name tag, the trait
 *   line's layout and the speaker HUD's cohort colour all ask this event, so a servant gets it for nobody but
 *   Remilia.</li>
 * </ul>
 * <ul>
 *   <li>{@link RemiliaServantInstinctRules#killerInstinctColor}, asked by the trait HEAD ({@code client/mixin/trait/WatheClientMixin}) beside the
 *   Commander: the other killers' held instinct draws a living servant in its role colour instead of the killer red
 *   (owner 2026-12-14), so they know it is a servant.</li>
 * </ul>
 * Reads the local player's synced role and effective alignment; nothing is sent.
 * 仅客户端：大小姐的仆从能得知的其他玩家信息（{@link RemiliaServantInstinctRules}）。
 * <ul>
 *   <li>{@link #recolor} 由 {@code RemiliaServantInstinctMixin} 在 Wathe 的整个 {@code getInstinctHighlight} 外层调用：存活的仆从
 *   按住本能键时，普通仆从眼里除蕾米莉亚外都是乘客绿；有善良时只给范围内的蕾米莉亚改成身份色。Wathe 把词条与职业钩子的 HEAD 结果
 *   （同伙杀手的红色、指挥官的灰色、变形者的伪装色、内鬼与验尸官的颜色）、所有事件结果以及自身的杀手默认逻辑合并成一个颜色，因此只有
 *   包住整个方法的包装才能让它们读起来都一样。没有任何描边的目标（-1：隐身、被否决、被隐蔽、旁观）保持隐藏；不按键时，仆从看到的与
 *   其他玩家完全相同。</li>
 *   <li>{@link #cohort} 是 Wathe {@code ShouldShowCohort} 监听器：名牌下的红色“同伙”行、词条行的排版与语音 HUD 的同伙颜色都询问
 *   这个事件，因此仆从只对蕾米莉亚得到它。</li>
 * </ul>
 * <ul>
 *   <li>{@link RemiliaServantInstinctRules#killerInstinctColor} 由词条 HEAD（{@code client/mixin/trait/WatheClientMixin}）在指挥官之后询问：其他杀手按住本能时，
 *   存活的仆从显示为它的职业色而不是杀手红（所有者 2026-12-14），让他们知道这是仆从。</li>
 * </ul>
 * 读取本地玩家同步的真实职业和有效阵营；不发送任何数据。
 */
public final class RemiliaServantInstinct {
    private static boolean registered;

    private RemiliaServantInstinct() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShouldShowCohort.EVENT.register(RemiliaServantInstinct::cohort);
    }

    /**
     * Whether the local player is held by Remilia's mark, waiting for or answering the servant question (owner
     * 2026-12-12): no instinct at all meanwhile ({@code RemiliaHeldInstinctMixin}). The owner-synced flag alone.
     * 本地玩家是否正被蕾米莉亚的标记固定、等待或答复是否成为仆从（所有者 2026-12-12）：期间完全没有本能
     * （{@code RemiliaHeldInstinctMixin}）。只读取只同步给本人的标记。
     */
    public static boolean isLocalHeld() {
        PlayerEntity player = MinecraftClient.getInstance().player;
        RemiliaServantComponent state = player == null ? null : RemiliaServantComponent.KEY.getNullable(player);
        return state != null && state.held();
    }

    /**
     * The colour the local viewer sees for {@code target}, given the colour Wathe resolved. Cheapest tests first: most
     * entities are not outlined, and almost no viewer is a servant.
     * 给定 Wathe 解析出的颜色，本地观察者看 {@code target} 的颜色。最便宜的判断在前：大多数实体没有描边，几乎没有观察者是仆从。
     */
    public static int recolor(Entity target, int resolvedColor) {
        if (resolvedColor == -1 || !(target instanceof PlayerEntity player)) {
            return resolvedColor;
        }
        InstinctViewer viewer = InstinctViewer.current();
        if (viewer == null || viewer.player() == player || !isLivingServant(viewer)
                // Wathe's keyed gate for this target: false in a cloaked or blackout evaluation and under every key
                // veto, where the answer in hand is a keyless outline that keeps its own colour.
                // Wathe 针对该目标的按键入口：在隐蔽求值、停电求值与所有按键否决下为 false，此时手上的结果是免按键描边，
                // 保留它自己的颜色。
                || !RemiliaServantInstinctRules.replaces(true, WatheClient.isInstinctEnabled(), resolvedColor)) {
            return resolvedColor;
        }
        return RemiliaServantInstinctRules.color(viewer.effectiveKiller(),
                RemiliaRules.isRemilia(viewer.game().getRole(player)), viewer.player().squaredDistanceTo(player),
                resolvedColor);
    }

    private static boolean isLivingServant(InstinctViewer viewer) {
        return RemiliaServantRules.isServant(viewer.role())
                && viewer.playingAndAlive()
                && SparkDlcServerConnection.isConfirmedServer();
    }

    private static ShouldShowCohort.@Nullable CohortResult cohort(@Nullable PlayerEntity viewer,
                                                                  @Nullable PlayerEntity target) {
        if (viewer == null || target == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
        boolean livingServant = RemiliaServantRules.isServant(game.getRole(viewer))
                && SparkDlcServerConnection.isConfirmedServer()
                && GameFunctions.isPlayerPlayingAndAlive(viewer);
        if (!RemiliaServantInstinctRules.hidesCohort(livingServant,
                livingServant && RemiliaRules.isRemilia(game.getRole(target)))) {
            return null;
        }
        return ShouldShowCohort.CohortResult.hide(RemiliaServantInstinctRules.COHORT_HIDE_PRIORITY);
    }
}
