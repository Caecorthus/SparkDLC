package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.hud.topleft.TaskListTail;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.Arrays;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * 夏目安安's special tasks (watch a body, knife hits, stay alone, poison) as rows of Wathe's top-left task list (owner
 * 2026-12-05: "like Wathe's, in the top left"; they used to be a separate list above the bottom-left corner). They are
 * drawn under Wathe's rows and the Abyss Listener's pseudo line ({@code MoodRendererTaskTailMixin}), in the light
 * purple they always had, at Wathe's row pitch, and each fades in and out like a Wathe row. Display only: the
 * owner-synced {@link NatsumeComponent} (active task mask, knife hits) decides what is shown; none of them is ever put
 * into Wathe's task map. Their {@code hud.sparkdlc.natsume.task.*} keys keep them readable under the hypnosis HUD
 * garble, as before.
 * The fades are static client state: {@link #settleFrame} drops a row's fade after any frame Wathe's layout skipped
 * while that task is not active, and {@link #reset} drops them all on every disconnect and join, so a stale fade never
 * flashes a row in a new round or on another server.
 * 夏目安安的特殊任务（观察尸体、持刀击打、远离他人、下毒）作为 Wathe 左上角任务列表中的行（所有者 2026-12-05：“和 Wathe 一样
 * 放到左上角”；此前是左下角上方单独的一列）。它们绘制在 Wathe 各行与深渊聆听者临时任务行之下（{@code MoodRendererTaskTailMixin}），
 * 保持一贯的淡紫色，行距与 Wathe 相同，并像 Wathe 的行一样逐行淡入淡出。仅用于显示：显示哪些由仅同步给本人的
 * {@link NatsumeComponent}（当前任务掩码、持刀击打数）决定，任何一项都不会进入 Wathe 任务表。它们的
 * {@code hud.sparkdlc.natsume.task.*} 键让其在催眠 HUD 乱码下仍可读，与此前相同。
 * 淡入淡出是静态客户端状态：某任务未激活时，只要某一帧跳过了 Wathe 布局，{@link #settleFrame} 就丢弃该行的淡入淡出；每次断开或
 * 加入连接时 {@link #reset} 全部丢弃，因此过期的淡入淡出永远不会让某行在新一局或其他服务器上闪现。
 */
public final class NatsumeTaskRows {
    /** Task keys in {@link NatsumeComponent#activeTaskMask()} bit order. / 按当前任务掩码位序排列的任务键。 */
    private static final String[] TASKS = {"watch", "knife", "alone", "poison"};
    private static final String KEY_PREFIX = "hud.sparkdlc.natsume.task.";
    /** Formatting.LIGHT_PURPLE, the colour these tasks always had. / Formatting.LIGHT_PURPLE，这些任务一贯的颜色。 */
    private static final int RGB = 0xFF55FF;
    /** Wathe's row fade: {@code alpha} eases by {@code delta / 16}; under this cutoff a row leaves the layout. / Wathe 的行淡入淡出：每帧按 {@code delta / 16} 缓动；低于该阈值的行离开布局。 */
    private static final float FADE_DIVISOR = 16.0F;
    private static final float ALPHA_CUTOFF = 0.075F;

    private static final float[] ALPHA = new float[TASKS.length];
    /** Wathe's layout path reached the rows since the last {@link #settleFrame}. / 自上次结算以来 Wathe 布局是否运行过这些行。 */
    private static boolean laidOut;

    private NatsumeTaskRows() {
    }

    /**
     * The local player's active special tasks, on a confirmed SparkDLC server while she is 夏目安安, else 0.
     * 已确认的 SparkDLC 服务端上、本地玩家为夏目安安时其当前特殊任务掩码，否则为 0。
     */
    private static int activeMask(@Nullable PlayerEntity player) {
        if (player == null || !SparkDlcServerConnection.isConfirmedServer()
                || !NatsumeClientState.isNatsume(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return 0;
        }
        return NatsumeComponent.KEY.get(player).activeTaskMask();
    }

    /**
     * Whether any row occupies the list this frame (active or still fading), which keeps Wathe's mood bar visible like
     * any task row does.
     * 本帧是否有任一行占据列表（激活中或仍在淡出），与其他任务行一样让 Wathe 的理智条保持可见。
     */
    public static boolean occupiesRow(@Nullable PlayerEntity player) {
        int mask = activeMask(player);
        for (int index = 0; index < TASKS.length; index++) {
            if ((mask & (1 << index)) != 0 || inLayout(ALPHA[index])) {
                return true;
            }
        }
        return false;
    }

    /**
     * Once per HUD frame from a path that always runs ({@code HudRenderCallback}): drops the fade of every inactive task
     * when Wathe's layout path did not reach the rows since the previous frame (death, spectating, round over, psycho
     * mode, train HUD off).
     * 每个 HUD 帧从一条总会执行的路径调用一次（{@code HudRenderCallback}）：若自上一帧以来 Wathe 布局未运行这些行（死亡、旁观、
     * 对局结束、疯魔模式、列车 HUD 关闭），则丢弃所有未激活任务的淡入淡出。
     */
    public static void settleFrame(@Nullable PlayerEntity player) {
        if (!laidOut) {
            int mask = activeMask(player);
            for (int index = 0; index < TASKS.length; index++) {
                if ((mask & (1 << index)) == 0) {
                    ALPHA[index] = 0.0F;
                }
            }
        }
        laidOut = false;
    }

    /** Disconnect or join: no fade survives a connection. / 断开或加入连接：淡入淡出状态不跨连接保留。 */
    public static void reset() {
        Arrays.fill(ALPHA, 0.0F);
        laidOut = false;
    }

    /**
     * Fades every row and draws the ones in the layout under {@code tail}, in task order, one row apart; each counts as
     * a shown row for the task-list header and the lines pinned under the rows, and as a drawn row for a feature laid out
     * beside the list. Returns the new bottom.
     * 更新每行的淡入淡出，并按任务顺序、逐行在 {@code tail} 之下绘制处于布局中的行；每行都计为已显示的任务行，供任务清单标题与
     * 固定在任务行下方的文本使用，也计为已绘制的任务行，供排在列表旁的功能避让。返回新的底部。
     */
    public static TaskListTail renderAfterLayout(
            PlayerEntity player,
            TextRenderer textRenderer,
            DrawContext context,
            float delta,
            TaskListTail tail
    ) {
        laidOut = true;
        int mask = activeMask(player);
        int knifeHits = NatsumeComponent.KEY.get(player).knifeHits();
        TopLeftHudLayout layout = TopLeftHud.layout();
        for (int index = 0; index < TASKS.length; index++) {
            boolean active = (mask & (1 << index)) != 0;
            ALPHA[index] += delta / FADE_DIVISOR * ((active ? 1.0F : 0.0F) - ALPHA[index]);
            if (!inLayout(ALPHA[index])) {
                continue;
            }
            Text line = Text.translatable(KEY_PREFIX + TASKS[index], knifeHits);
            float lineOffset = tail.nextOffset();
            context.getMatrices().push();
            context.getMatrices().translate(0.0F, TopLeftHudLayout.ROW_PITCH * lineOffset, 0.0F);
            int right = context.drawTextWithShadow(textRenderer, line, layout.taskX(), layout.firstTaskY(),
                    RGB | ((int) (ALPHA[index] * 255.0F) << 24));
            context.getMatrices().pop();
            TopLeftHud.rowShown(ALPHA[index]);
            // A feature laid out beside the list (task navigation) clears these rows too. / 排在列表旁的功能（任务导航）同样避开这些行。
            TopLeftHud.rowDrawn(right);
            tail = tail.then(lineOffset, line);
        }
        return tail;
    }

    /**
     * Wathe keeps a row while its alpha is at least the cutoff and the text would not be fully transparent (vanilla
     * skips text whose alpha bits are all below 4).
     * Wathe 在 alpha 不低于阈值且文字不会完全透明时保留该行（原版会跳过 alpha 高位全部低于 4 的文字）。
     */
    private static boolean inLayout(float alpha) {
        return alpha >= ALPHA_CUTOFF && ((((int) (alpha * 255.0F)) << 24) & 0xFC000000) != 0;
    }
}
