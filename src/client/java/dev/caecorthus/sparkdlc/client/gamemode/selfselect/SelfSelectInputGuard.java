package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Frame;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Row;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps an input of the self-select opening screen on what the player saw: the board is followed before every frame
 * and every input, so a sync can land between the frame the player is looking at and the click or key that answers
 * it. Pure state (no client class), so the game tests run it on the server.
 * <p>
 * Two things are remembered from the frame last drawn. The deal ({@link Deal}): a sync that changes it makes every
 * input stale until the next frame. And the row the "pick this" button was drawn enabled for: a pick is sent only for
 * that row, so a button drawn disabled ("picked") never fires because the server's record changed a moment before the
 * click, and a row moved to with a key is not picked before its button was drawn. A sync that changes neither (a
 * faction member's pick, the countdown) swallows nothing, however often it arrives; every frame brings both up to
 * date, so nothing stays swallowed past the next frame.
 * <p>
 * 让自选开局界面上的输入只作用于玩家看到的内容：每帧绘制与每次输入之前都会跟上告示板，因此一次同步可能落在玩家眼前这一帧与回应它的
 * 点击或按键之间。纯状态（不含客户端类），游戏测试可在服务端运行。从上一帧记下两样东西：发牌内容（{@link Deal}）——改变它的同步
 * 会让所有输入在下一帧之前失效；以及“选这个”按钮绘制为可用时所对应的那一行——只为那一行发送选择，因此绘制为不可用（“已选”）的
 * 按钮不会因为服务端记录在点击前一刻变了而生效，用按键移到的行在其按钮绘制之前也不会被选。两者都不改变的同步（阵营成员的选择、
 * 倒计时）无论来得多频繁都不会吞掉任何输入；每一帧都会把两者更新，因此被吞掉的状态不会持续到下一帧之后。
 */
public final class SelfSelectInputGuard {
    /**
     * What decides the meaning of a click or a key: the rows, the one being read, whether picks are open, who the
     * chat reaches, and where everything is.
     * 决定一次点击或按键含义的内容：各行、正在阅读的行、选择是否开放、聊天能到达的范围，以及各区域的位置。
     */
    public record Deal(List<Row> rows, int selected, boolean picking, @Nullable SelfSelectChatLog.Group group,
                       @Nullable Frame frame) {
    }

    // Counts the syncs that changed the deal; the frame last drawn remembers the count it showed.
    // 累计改变了发牌内容的同步次数；上次绘制的那一帧记下它所显示的次数。
    private int dealStamp;
    private int drawnStamp = -1;
    // The row whose pick button the last frame drew enabled; null when it drew none or a disabled one.
    // 上一帧把“选这个”按钮绘制为可用时所对应的行；没有按钮或按钮不可用时为 null。
    private @Nullable Row drawnPick;

    /**
     * The board was followed: {@code before} is the deal the screen held, {@code after} the one it holds now.
     * Returns whether they differ (inputs are then stale until the next frame).
     * 已跟上告示板：{@code before} 为界面此前的发牌内容，{@code after} 为现在的。返回两者是否不同（不同则输入在下一帧之前失效）。
     */
    public boolean synced(Deal before, Deal after) {
        if (after.equals(before)) {
            return false;
        }
        dealStamp++;
        return true;
    }

    /**
     * A frame was drawn. {@code pickable} is the row its pick button was drawn enabled for, null when the button was
     * absent or drawn disabled.
     * 绘制了一帧。{@code pickable} 为该帧“选这个”按钮绘制为可用时所对应的行；没有按钮或绘制为不可用时为 null。
     */
    public void drawn(@Nullable Row pickable) {
        drawnStamp = dealStamp;
        drawnPick = pickable;
    }

    /**
     * Whether a sync changed the deal since the frame the player is looking at was drawn. An input for which this
     * holds is swallowed: Enter must not pick a role of a seat the player has not seen yet, and a click must not land
     * on a row of an offer that was never drawn.
     * 自玩家眼前这一帧绘制以来，是否有同步改变了发牌内容。此时到达的输入会被吞掉：回车不能替玩家选一个他还没看到的分组里的身份，
     * 点击也不能落在一份从未绘制过的名单的某一行上。
     */
    public boolean stale() {
        return dealStamp != drawnStamp;
    }

    /**
     * Whether a pick input (the button, or Enter) may send {@code row} now: the deal is the one drawn, the row can
     * be picked now ({@code pickableNow}), and the last frame drew the button enabled for this very row.
     * 一次选择输入（按钮或回车）此刻是否可以发送 {@code row}：发牌内容就是所绘制的那一份、该行此刻可选（{@code pickableNow}），
     * 且上一帧正是为这一行把按钮绘制为可用。
     */
    public boolean mayPick(@Nullable Row row, boolean pickableNow) {
        return !stale() && pickableNow && row != null && row.equals(drawnPick);
    }
}
