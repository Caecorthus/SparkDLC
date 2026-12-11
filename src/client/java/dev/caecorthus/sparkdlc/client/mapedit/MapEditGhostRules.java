package dev.caecorthus.sparkdlc.client.mapedit;

/**
 * Distance policy of the spawn-point mannequins. The glowing silhouette converges with distance: it exists only
 * inside the same ranges the labels already use — up to 48 blocks for an ordinary point, up to 128 for the focused
 * one — because past that range even the much cheaper label is gone and the editor falls back to the wireframe
 * marker alone, which never fades. The rule is pure so the boundary behaviour is pinned by tests.
 * 落点人偶的距离策略。发光剪影随距离收敛：只存在于标签已经在用的同一组距离内——普通点 48 格内、聚焦点 128 格内——
 * 因为超出这个范围连便宜得多的标签都已消失，编辑器退回永不衰减的线框标记。规则是纯逻辑，因此边界行为由测试固定。
 */
public final class MapEditGhostRules {
    /** Ordinary silhouette range in blocks, matching the ordinary label range. / 普通剪影范围（格），与普通标签一致。 */
    public static final double RANGE = 48.0;
    /** Focused silhouette range in blocks, matching the focused label range. / 聚焦剪影范围（格），与聚焦标签一致。 */
    public static final double FOCUSED_RANGE = 128.0;
    /** Eye-to-mannequin proximity in blocks: inside it the model would fill the view, so it is suppressed. / 眼部至人偶的近距抑制半径（格）。 */
    public static final double EYE_SUPPRESS = 1.5;
    /** Feet-to-mannequin proximity in blocks, the secondary suppression. / 脚下至人偶的近距抑制半径（格）。 */
    public static final double FEET_SUPPRESS = 0.8;

    private MapEditGhostRules() {
    }

    /** Squared silhouette range for the focus state; distances are compared squared, so no sqrt is ever needed. / 按聚焦状态取范围平方。 */
    public static double silhouetteRangeSq(boolean focused) {
        double range = focused ? FOCUSED_RANGE : RANGE;
        return range * range;
    }

    /** Whether a mannequin exists at this squared distance. / 该距离平方处是否存在人偶。 */
    public static boolean silhouetteVisible(boolean focused, double distanceSq) {
        return distanceSq <= silhouetteRangeSq(focused);
    }

    /**
     * Proximity suppression: the mannequin is a full-size player model, so a camera inside its head — exactly what
     * the editing entry point produces when the editor view and a spawn point coincide — fills the entire screen
     * with one face and buries the world behind it. Within {@link #EYE_SUPPRESS} blocks of the eye or
     * {@link #FEET_SUPPRESS} blocks of the feet the model step is skipped entirely; the ground arrow, the label
     * and the wireframe-free preview continue to mark the point, which is all a player standing on it can use.
     * 近距抑制：人偶是全尺寸玩家模型，相机进入其头部时——编辑入口视角与落点重合时恰恰如此——一张脸会铺满整个屏幕，
     * 把世界完全埋在后面。距离眼部 {@link #EYE_SUPPRESS} 格内或脚下 {@link #FEET_SUPPRESS} 格内时整个模型步骤跳过；
     * 贴地箭头、标签与无线框的预览继续标记点位——站在点上的人能用的也只有这些。
     */
    public static boolean silhouetteSuppressed(double eyeDistanceSq, double feetDistanceSq) {
        return eyeDistanceSq < EYE_SUPPRESS * EYE_SUPPRESS || feetDistanceSq < FEET_SUPPRESS * FEET_SUPPRESS;
    }
}
