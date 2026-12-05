package dev.caecorthus.sparkdlc.client.hud.topleft;

import dev.caecorthus.sparkdlc.client.mixin.hud.MoodRendererTaskRowAccessor;
import dev.doctor4t.wathe.client.gui.MoodRenderer;
import java.util.Collection;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * The bottom of Wathe's top-left task list as the lines appended to it see it, one frame at a time: whether any row is
 * laid out, the animated row offset of the last one and its text. Wathe's own rows give the start ({@link #ofWatheRows});
 * each display-only line drawn under them (the Abyss Listener's 「快离开这里！！！」, then 夏目安安's special tasks) takes
 * {@link #nextOffset}, draws itself there and hands on {@link #then}. Once the last line is drawn,
 * {@link #retargetMood} moves Wathe's {@code moodOffset} and {@code moodTextWidth} from the target Wathe eased them to
 * this frame onto the real bottom, so the mood bar (Wathe layout) or the breakdown warning and the lines pinned under
 * the rows (re-laid layouts) follow every appended line, exactly as they follow a Wathe row.
 * Wathe 左上角任务列表的底部，按追加在其下的各行逐帧所见：是否已有任一行、最后一行的动画行偏移及其文本。起点来自 Wathe
 * 自己的行（{@link #ofWatheRows}）；其下每一条仅显示的行（深渊聆听者的「快离开这里！！！」，之后是夏目安安的特殊任务）取
 * {@link #nextOffset} 绘制自身，再以 {@link #then} 往下传。最后一行画完后，{@link #retargetMood} 把 Wathe 本帧已朝其缓动的
 * {@code moodOffset} 与 {@code moodTextWidth} 目标改到真正的底部，因此理智条（Wathe 布局）或崩溃警告与固定在任务行下方的文本
 * （重排布局）会跟随每一条追加行，与跟随 Wathe 自己的行完全相同。
 */
public record TaskListTail(boolean hasRow, float offset, @Nullable Text lastText) {
    /** Wathe's {@code moodTextWidth} target when no row is laid out. / 没有任何行时 Wathe 的 {@code moodTextWidth} 目标。 */
    public static final float NO_TASK_TEXT_WIDTH = 100.0F;

    /** The last of Wathe's rows (largest animated offset), or no row. / Wathe 行中的最后一行（动画偏移最大），或无行。 */
    public static TaskListTail ofWatheRows(Collection<?> watheRows) {
        boolean hasRow = false;
        float maxOffset = 0.0F;
        Text lastText = null;
        for (Object row : watheRows) {
            MoodRendererTaskRowAccessor access = (MoodRendererTaskRowAccessor) row;
            float offset = access.sparkdlc$getRowOffset();
            if (!hasRow || offset > maxOffset) {
                hasRow = true;
                maxOffset = offset;
                lastText = access.sparkdlc$getRowText();
            }
        }
        return new TaskListTail(hasRow, maxOffset, lastText);
    }

    /** Row offset of the next appended line: under the last row, or row 0. / 下一条追加行的行偏移：最后一行之下，或第 0 行。 */
    public float nextOffset() {
        return hasRow ? offset + 1.0F : 0.0F;
    }

    /** The tail once a line was drawn at {@code lineOffset}. / 在 {@code lineOffset} 画下一行之后的底部。 */
    public TaskListTail then(float lineOffset, Text line) {
        return new TaskListTail(true, lineOffset, line);
    }

    /** Wathe's {@code moodOffset} target for this tail. / 该底部对应的 Wathe {@code moodOffset} 目标。 */
    public float moodOffsetTarget() {
        return hasRow ? offset : 0.0F;
    }

    /** Wathe's {@code moodTextWidth} target for this tail. / 该底部对应的 Wathe {@code moodTextWidth} 目标。 */
    public float moodTextWidthTarget(TextRenderer textRenderer) {
        if (!hasRow) {
            return NO_TASK_TEXT_WIDTH;
        }
        return lastText == null ? 0.0F : textRenderer.getWidth(lastText);
    }

    /**
     * Wathe eased {@code moodOffset} by {@code delta / 8} and {@code moodTextWidth} by {@code delta / 32} toward
     * {@code watheTail}; adding the same step toward the difference makes that frame's easing land on this tail instead.
     * Wathe 已按 {@code delta / 8} 与 {@code delta / 32} 把 {@code moodOffset} 与 {@code moodTextWidth} 朝 {@code watheTail}
     * 缓动；再按同样步长补上两者目标之差，本帧的缓动就改为朝向本底部。
     */
    public void retargetMood(TaskListTail watheTail, float delta, TextRenderer textRenderer) {
        MoodRenderer.moodOffset += delta / 8.0F * (moodOffsetTarget() - watheTail.moodOffsetTarget());
        MoodRenderer.moodTextWidth += delta / 32.0F
                * (moodTextWidthTarget(textRenderer) - watheTail.moodTextWidthTarget(textRenderer));
    }
}
