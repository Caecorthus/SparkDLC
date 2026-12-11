/*
 * Derived from StarRailExpress TomatoHeadClientHandle and TomatoHeadDisguiseRenderer at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.tomatohead;

import java.util.UUID;

/**
 * Pure decisions of how a client shows a player in the Tomato Head's tomato form: what is drawn in place of the
 * player, the motion of the dropped-item look, the shadow, the name label, the forced view and where its camera sits.
 * No Minecraft client class is named here, so the game tests can read it on the test server.
 * 客户端如何呈现处于特码头西红柿形态的玩家的纯判定：以什么代替玩家绘制、掉落物外观的运动、影子、名字标签、强制视角及其镜头位置。
 * 这里不引用任何 Minecraft 客户端类，因此游戏测试可以在测试服务端读取它。
 */
public final class TomatoFormViewRules {
    /** Vanilla {@code ItemEntityRenderer}'s shadow radius. / 原版 {@code ItemEntityRenderer} 的影子半径。 */
    public static final float SHADOW_RADIUS = 0.15F;
    /** Vanilla's dropped-item lift above its own bobbing, times the model's ground scale. / 原版掉落物在浮动之上的抬升量，再乘以模型的地面缩放。 */
    public static final float GROUND_LIFT = 0.25F;
    /**
     * The forced third-person camera turns around a point this high above the tomato's feet instead of its eyes at
     * 0.18: from the eyes the camera would lie on the floor and sink into it as soon as the player looks up.
     * 强制第三人称镜头环绕的点位于西红柿脚上方这么高处，而不是 0.18 高的眼睛：若以眼睛为中心，镜头会贴在地面上，玩家一抬头就陷入地面。
     */
    public static final float CAMERA_PIVOT_HEIGHT = 0.7F;
    /** Distance behind that point (vanilla: 4), closer because a tomato is small. / 镜头在该点后方的距离（原版为 4），因西红柿很小而更近。 */
    public static final float CAMERA_DISTANCE = 3.0F;
    /** The point stays this far under a block above the tomato. / 该点与西红柿上方的方块至少保持这么远。 */
    public static final float CAMERA_CEILING_MARGIN = 0.1F;

    private static final float TAU = (float) (Math.PI * 2.0D);

    private TomatoFormViewRules() {
    }

    /** What stands where the player would be drawn. / 在原本绘制玩家的位置呈现什么。 */
    public enum Look {
        /** Not in the form: the ordinary player render runs. / 不在形态中：照常绘制玩家。 */
        PLAYER,
        /** The dropped Tomato item; no model, armour, held item, feature layer or vanilla name tag. / 掉落的西红柿物品；没有模型、护甲、手持物、附加层与原版名牌。 */
        TOMATO,
        /** In the form but invisible to this viewer: nothing at all. / 处于形态中但对该观察者隐身：什么都不画。 */
        NOTHING
    }

    public static Look look(boolean inForm, boolean invisibleToViewer) {
        if (!inForm) {
            return Look.PLAYER;
        }
        return invisibleToViewer ? Look.NOTHING : Look.TOMATO;
    }

    /**
     * A dropped item starts its bob and spin at a random phase; the tomato takes a stable one from the player's id, so
     * every client and every frame agree. In [0, 2π).
     * 掉落物的浮动与旋转从随机相位开始；西红柿从玩家 id 取一个稳定的相位，使所有客户端、每一帧都一致。范围 [0, 2π)。
     */
    public static float phase(UUID playerId) {
        return (playerId.hashCode() & 0xFFFF) / 65536.0F * TAU;
    }

    /** Vanilla's dropped-item bob at {@code age} ticks: 0 to 0.2 blocks. / 原版掉落物在 {@code age} 刻时的浮动：0 到 0.2 格。 */
    public static float bob(float age, float phase) {
        return (float) Math.sin(age / 10.0F + phase) * 0.1F + 0.1F;
    }

    /** Vanilla's dropped-item spin at {@code age} ticks, in radians. / 原版掉落物在 {@code age} 刻时的旋转，单位弧度。 */
    public static float spin(float age, float phase) {
        return age / 20.0F + phase;
    }

    /**
     * Wathe shows a player's name on the HUD of whoever looks at it from close by; a ground item has none, so a tomato
     * has none either, except for a viewer who may see spectator information.
     * Wathe 会在近距离注视某玩家者的 HUD 上显示其名字；地上的物品没有名字，因此西红柿也没有，可查看旁观信息的观察者除外。
     */
    public static boolean hidesNameTag(boolean inForm, boolean viewerSeesSpectatorInformation) {
        return inForm && !viewerSeesSpectatorInformation;
    }

    /**
     * The local player's view is third person (back) while it is a tomato and the camera is its own. Fail closed on
     * an unconfirmed server.
     * 本地玩家是西红柿且镜头是自己的镜头时，视角为第三人称（背后）。服务端未确认时失败即关闭。
     */
    public static boolean forcesThirdPerson(boolean confirmedServer, boolean localInForm, boolean ownCamera) {
        return confirmedServer && localInForm && ownCamera;
    }

    /**
     * Height above the feet of the point the forced camera turns around: {@link #CAMERA_PIVOT_HEIGHT}, lowered to stay
     * {@link #CAMERA_CEILING_MARGIN} under a block {@code ceilingHeight} above the feet (infinite when there is none),
     * never below the eyes.
     * 强制镜头环绕点在脚上方的高度：{@link #CAMERA_PIVOT_HEIGHT}；上方 {@code ceilingHeight} 处有方块时降低，与其保持
     * {@link #CAMERA_CEILING_MARGIN}（没有方块时为无穷大），但从不低于眼睛。
     */
    public static float cameraPivotHeight(float eyeHeight, double ceilingHeight) {
        double free = Math.min(CAMERA_PIVOT_HEIGHT, ceilingHeight - CAMERA_CEILING_MARGIN);
        return (float) Math.max(eyeHeight, free);
    }
}
