package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;

/**
 * Pure rule of the outline on the Sack Ghost's lying body (owner 2026-12-14: "布袋鬼里世界本体改为可被全场玩家透视吧"):
 * the body an open realm leaves behind is outlined through walls for every viewer, in the Sack Ghost's role colour
 * {@link #COLOR}. The server says which entity is a body: {@code MagicianPlaybackEntity.isHeldBody()}, a synced flag
 * that only {@code MagicianPlaybackManager.spawnHeldPuppet} sets (the realm body is the one held puppet; a Magician's
 * playback never has it, whatever it copies or records), and the body exists only while its realm is open. So the
 * outline lasts exactly as long as the body, through a paused realm clock and for any number of ghosts. It takes no
 * viewer input: every side, the ghost itself and spectators get the same answer. No client class is touched here, so
 * a server game test can call it; {@link SackGhostBodyOutline} applies it.
 *
 * <p>The role colour and not the realm's cyan {@link SackGhostRealmOutline#COLOR}: the cyan is what every living
 * participant is outlined in during a realm, so a cyan body would read as one more player; the role colour marks it as
 * the ghost's body, and names nothing the realm's opening did not already tell everyone.</p>
 *
 * 布袋鬼躺卧本体描边的纯规则（所有者 2026-12-14：“布袋鬼里世界本体改为可被全场玩家透视吧”）：开启中的里世界留下的本体对每名观察者都
 * 隔墙描边，颜色为布袋鬼的职业色 {@link #COLOR}。哪个实体是本体由服务端告知：{@code MagicianPlaybackEntity.isHeldBody()}，一个只有
 * {@code MagicianPlaybackManager.spawnHeldPuppet} 会设置的同步标记（里世界本体是唯一被持有的皮套；魔术师的回放无论复制谁、录下什么
 * 都不会有它），而本体只在其里世界开启期间存在。因此描边与本体同生同灭，里世界时钟暂停时、同时有多名布袋鬼时都一样。规则不读取观察者：
 * 每个阵营、布袋鬼自己和旁观者得到的答案都相同。这里不触及任何客户端类，因此服务端游戏测试可以直接调用；{@link SackGhostBodyOutline}
 * 负责应用。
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
     * @param heldBody the server's synced flag: the puppet is a held body / 服务端同步的标记：该皮套是被持有的身体
     */
    public static int color(boolean heldBody) {
        return heldBody ? COLOR : NONE;
    }
}
