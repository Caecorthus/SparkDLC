package dev.caecorthus.sparkdlc.gamemode;

import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The one flag for a preview of Wathe's role draw: a game mode that lets its players pick before the round runs the
 * draw once ahead of the start, to see who would get which role, and takes everything back in the same call. While
 * {@link #isPreviewing()} is true the draw's hand-out steps (RoleAssigned, role history, committing traits) must not
 * run. The dual-select preview looks at the roles only; the self-select preview also wants the round's trait plan
 * ({@link #plansTraits()}), which the trait feature then makes ahead of the round and hands over through
 * {@link #keepPlannedTraits}. Server thread only; a preview runs inside one call.
 * <p>
 * Wathe 身份抽取“预览”的唯一标记：让玩家在开局前自选的模式会在开局之前先运行一次抽取，看谁会拿到哪个身份，并在同一次调用内把一切
 * 收回。{@link #isPreviewing()} 为真期间，抽取的发放步骤（RoleAssigned、身份历史、提交词条）不得运行。双选预览只看身份；自选预览
 * 还需要本局的词条方案（{@link #plansTraits()}），此时词条功能会提前制定方案，并通过 {@link #keepPlannedTraits} 交出。仅服务器
 * 线程；一次预览在一次调用内完成。
 */
public final class DrawPreview {
    private static boolean previewing;
    private static boolean plansTraits;
    private static @Nullable PlannedRoundTraits plannedTraits;

    private DrawPreview() {
    }

    /**
     * Whether the role draw now running is a preview, whose hand-out steps must not run. Read by the draw's seams in
     * Wathe and by the trait plan.
     * 当前运行的身份抽取是否为预览（其发放步骤不得运行）。由 Wathe 抽取中的接缝与词条规划读取。
     */
    public static boolean isPreviewing() {
        return previewing;
    }

    /**
     * Whether the running preview wants the round's traits planned (ahead of the round, nothing committed).
     * 正在运行的预览是否需要规划本局词条（提前制定，不提交任何东西）。
     */
    public static boolean plansTraits() {
        return previewing && plansTraits;
    }

    /** The trait feature hands the plan it made for the running preview. / 词条功能交出它为正在运行的预览制定的方案。 */
    public static void keepPlannedTraits(PlannedRoundTraits plan) {
        if (plansTraits()) {
            plannedTraits = plan;
        }
    }

    /** Inside a preview that plans traits: the plan, once the draw has reached the trait step. / 在规划词条的预览内部：抽取到达词条步骤之后的方案。 */
    public static @Nullable PlannedRoundTraits plannedTraits() {
        return plannedTraits;
    }

    /**
     * Runs {@code preview} with the flag up. The caller restores what the draw wrote (role map, game profiles, forced
     * roles) before it returns from {@code preview} or right after this call.
     * 在标记开启期间运行 {@code preview}。调用方负责在 {@code preview} 返回之前或本调用结束后立即恢复抽取写入的内容（身份表、
     * 对局档案、强制身份）。
     */
    public static <T> T run(boolean withTraitPlan, Supplier<T> preview) {
        if (previewing) {
            throw new IllegalStateException("A preview draw is already running");
        }
        previewing = true;
        plansTraits = withTraitPlan;
        plannedTraits = null;
        try {
            return preview.get();
        } finally {
            previewing = false;
            plansTraits = false;
            plannedTraits = null;
        }
    }
}
