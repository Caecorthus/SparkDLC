/*
 * Derived from StarRailExpress SackGhostRenderer, SackGhostHandRenderMixin and SackGhostEffigyRenderer (the decisions
 * only) at commit 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;

/**
 * Pure decisions of how a Sack Ghost form ({@link SackGhostFormComponent} flags, synced to everyone) is shown. No
 * client class is touched here, so a server game test can call every method. The renderers
 * ({@link SackGhostFormRenderer}, the three mixins in {@code client.mixin.role.killer.sackghost}) only ask and draw.
 * <ul>
 *     <li>flags 0, or a player who is dead or a spectator: vanilla, untouched;</li>
 *     <li>{@code SHROUD}: nothing of the player is drawn, for every viewer, the player itself in third person
 *     included (as StarRailExpress; there is no spectator exemption);</li>
 *     <li>{@code REALM} / {@code SHADE} without {@code SHROUD}: a black-mist body up to 64 blocks, nothing beyond;</li>
 *     <li>any flag: no name tag (vanilla's and Wathe's), no armour, no held item, own first-person hands hidden.</li>
 * </ul>
 * 布袋鬼形态（{@link SackGhostFormComponent} 的标记位，同步给所有人）如何呈现的纯判定。这里不触碰任何客户端类，因此服务端游戏测试
 * 可以调用每个方法。渲染代码（{@link SackGhostFormRenderer} 与 {@code client.mixin.role.killer.sackghost} 中的三个 mixin）只询问并绘制。
 * 标记为 0，或玩家已死亡 / 处于旁观：原版表现，完全不动；{@code SHROUD}：对所有观察者（包括第三人称下的自己）完全不绘制该玩家
 * （与 StarRailExpress 相同，旁观者也不例外）；{@code REALM} / {@code SHADE} 且没有 {@code SHROUD}：64 格内绘制黑雾身体，更远不绘制；
 * 任一标记：没有名牌（原版与 Wathe 的）、护甲、手持物，自己的第一人称手也隐藏。
 */
public final class SackGhostFormRules {
    /** What is drawn in place of the player. / 用什么代替该玩家绘制。 */
    public enum Look {
        /** The untouched vanilla player. / 不做改动的原版玩家。 */
        VANILLA,
        /** Nothing at all. / 完全不绘制。 */
        HIDDEN,
        /** The black-mist body. / 黑雾身体。 */
        MIST
    }

    /** The mist body is not drawn beyond this many blocks. / 超过此距离（格）不绘制黑雾身体。 */
    public static final double MIST_RANGE = 64.0D;
    /** Beyond this many blocks the mist drops to its plainest detail. / 超过此距离（格）黑雾降为最低细节。 */
    public static final double MIST_DETAIL_RANGE = 32.0D;
    /** The effigy is not drawn beyond this many blocks. / 超过此距离（格）不绘制草人。 */
    public static final double EFFIGY_RANGE = 48.0D;
    /** The effigy's skin starts to open when another player is this near. / 另一名玩家靠近到此距离时草人皮囊开始裂开。 */
    public static final float EFFIGY_SPLIT_START = 3.2F;
    /** The effigy's skin is fully open at this distance. / 到此距离时草人皮囊完全裂开。 */
    public static final float EFFIGY_SPLIT_FULL = 1.4F;

    private static final int MIST_FORMS = SackGhostFormComponent.REALM | SackGhostFormComponent.SHADE;

    private SackGhostFormRules() {
    }

    /**
     * What a viewer {@code distanceSquared} away draws for a player with these flags. {@code playing} is "alive and not
     * a spectator": the server clears the flags of anyone else, and a stale flag must never hide or replace such a
     * player.
     * 距离平方为 {@code distanceSquared} 的观察者对带有这些标记的玩家绘制什么。{@code playing} 指“存活且不是旁观者”：服务端会清除
     * 其他人的标记，残留的标记绝不能隐藏或替换这样的玩家。
     */
    public static Look look(int flags, boolean playing, double distanceSquared) {
        if (flags == 0 || !playing) {
            return Look.VANILLA;
        }
        if ((flags & SackGhostFormComponent.SHROUD) != 0 || (flags & MIST_FORMS) == 0) {
            return Look.HIDDEN;
        }
        return distanceSquared > MIST_RANGE * MIST_RANGE ? Look.HIDDEN : Look.MIST;
    }

    /** Whether the player's own first-person hands and held items are hidden. / 是否隐藏自己的第一人称手与手持物。 */
    public static boolean hidesHands(int flags, boolean playing) {
        return flags != 0 && playing;
    }

    /**
     * Whether the light mist at the lower screen edges shows in first person: the realm ghost and the shade, never
     * under a Shroud. / 第一人称下屏幕下缘的轻雾是否显示：里世界鬼形态与鬼影，隐身期间从不显示。
     */
    public static boolean showsEdgeMist(int flags, boolean playing) {
        return playing && (flags & MIST_FORMS) != 0 && (flags & SackGhostFormComponent.SHROUD) == 0;
    }

    /**
     * Whether name-tag raycasts pass through the player (no vanilla tag, no Wathe label, and the player behind is
     * labelled instead). / 名牌射线是否穿过该玩家（没有原版名牌与 Wathe 标签，改为标注其身后的玩家）。
     */
    public static boolean hidesNameTag(int flags, boolean playing) {
        return flags != 0 && playing;
    }

    /**
     * Detail of the mist body, 0..2: the viewer's particle setting ({@code particleDetail}: 2 all, 1 decreased, 0
     * minimal), and always 0 beyond {@link #MIST_DETAIL_RANGE}.
     * 黑雾身体的细节档 0..2：取观察者的粒子设置（{@code particleDetail}：2 全部、1 减少、0 最少），超过
     * {@link #MIST_DETAIL_RANGE} 时恒为 0。
     */
    public static int mistDetail(double distanceSquared, int particleDetail) {
        if (distanceSquared > MIST_DETAIL_RANGE * MIST_DETAIL_RANGE) {
            return 0;
        }
        return Math.clamp(particleDetail, 0, 2);
    }

    /** Whether an effigy this far (squared) from the camera is drawn. / 距镜头这么远（平方）的草人是否绘制。 */
    public static boolean effigyInRange(double distanceSquared) {
        return distanceSquared <= EFFIGY_RANGE * EFFIGY_RANGE;
    }

    /**
     * How far the effigy's skin is open, 0..1, from the distance to the nearest living, non-spectator player other
     * than its owner: 0 at 3.2 blocks or more, 1 at 1.4 blocks or less.
     * 草人皮囊裂开的程度 0..1，取决于除主人外最近的存活非旁观玩家的距离：3.2 格及以上为 0，1.4 格及以下为 1。
     */
    public static float effigySplit(float nearestOtherPlayerDistance) {
        if (Float.isNaN(nearestOtherPlayerDistance)) {
            return 0.0F;
        }
        return Math.clamp((EFFIGY_SPLIT_START - nearestOtherPlayerDistance) / (EFFIGY_SPLIT_START - EFFIGY_SPLIT_FULL),
                0.0F, 1.0F);
    }
}
