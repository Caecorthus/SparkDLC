package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;

/**
 * Pure rule of the outline on the Sack Ghost's lying body (owner 2026-12-14: "布袋鬼里世界本体改为可被全场玩家透视吧"):
 * while a realm is open, the body it left behind (a held Magician puppet lying down, copying a Sack Ghost) is outlined
 * through walls for every viewer, in the Sack Ghost's role colour {@link #COLOR}. It takes no viewer input: the answer
 * is the same for every player of every side, the ghost itself and spectators included. No client class is touched
 * here, so a server game test can call it; {@link SackGhostBodyOutline} gathers the inputs.
 *
 * <p>The role colour and not the realm's cyan {@link SackGhostRealmOutline#COLOR}: the cyan is what every living
 * participant is outlined in during a realm, so a cyan body would read as one more player; the role colour marks it as
 * the ghost's body, and names nothing the realm's opening did not already tell everyone.</p>
 *
 * 布袋鬼躺卧本体描边的纯规则（所有者 2026-12-14：“布袋鬼里世界本体改为可被全场玩家透视吧”）：里世界开启期间，它留下的本体（一具躺着、
 * 复制布袋鬼的被持有魔术师皮套）对每名观察者都隔墙描边，颜色为布袋鬼的职业色 {@link #COLOR}。规则不读取观察者：每个阵营的每名玩家、
 * 布袋鬼自己和旁观者得到的答案都相同。这里不触及任何客户端类，因此服务端游戏测试可以直接调用；{@link SackGhostBodyOutline} 负责收集输入。
 *
 * <p>用职业色而不是里世界的青色 {@link SackGhostRealmOutline#COLOR}：青色是里世界期间每名存活参与者的描边色，青色的本体看起来只像又一名
 * 玩家；职业色表明这是布袋鬼的本体，而且不会透露里世界开启时大家还不知道的信息。</p>
 */
public final class SackGhostBodyOutlineRules {
    /** The Sack Ghost's role colour. / 布袋鬼的职业色。 */
    public static final int COLOR = SackGhostRules.ROLE_COLOR;
    /** No outline, as Wathe's {@code getInstinctHighlight} reads it. / 无描边，与 Wathe 的 {@code getInstinctHighlight} 一致。 */
    public static final int NONE = -1;

    private SackGhostBodyOutlineRules() {
    }

    /**
     * The outline colour of a Magician puppet entity, or {@link #NONE}.
     * 魔术师皮套实体的描边颜色，或 {@link #NONE}。
     *
     * @param realmOpen         this client knows an open realm / 本客户端知道有开启中的里世界
     * @param lying             the puppet lies ({@code EntityPose.SLEEPING}: a held body; a playback never lies)
     *                          皮套躺着（{@code EntityPose.SLEEPING}：被持有的身体；回放从不躺下）
     * @param copiesASackGhost  the player it copies has the Sack Ghost role / 它复制的玩家职业是布袋鬼
     */
    public static int color(boolean realmOpen, boolean lying, boolean copiesASackGhost) {
        return realmOpen && lying && copiesASackGhost ? COLOR : NONE;
    }
}
