package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.util.Identifier;

/**
 * Wathe takes the first non-null answer. Each feature installs its own phase at its original start-up step;
 * only the ordering belongs here. Fabric uses the explicit edges, not enum ordinals or registration order.
 * Wathe 采用首个非空答复。各功能仍在自己的启动步骤安装阶段，此处只管先后关系。Fabric 按显式约束排序，不按枚举序号或注册顺序。
 */
public enum RoleWinPhase {
    PRIEST("priest_heaven_win"),
    REFUGEE("last_stand_lone_walker_win"),
    DUAL_FACED("dual_faced_win"),
    FIEND("fiend_moment_win"),
    FERRYMAN("ferryman_moment_win"),
    KOKO("koko_stream_win"),
    CRIMINAL_REASONER("criminal_reasoner_win"),
    LONE_WALKER("lone_walker_win"),
    FURANDORU("furandoru_win");

    private final Identifier id;

    RoleWinPhase(String path) {
        id = SparkDLC.id(path);
    }

    public Identifier id() {
        return id;
    }

    public void register(CheckWinCondition listener) {
        order();
        CheckWinCondition.EVENT.register(id, listener);
    }

    /** Koko retains a phase without a solo-win listener. / 可可保留排序阶段，不注册独胜监听器。 */
    public void order() {
        switch (this) {
            case PRIEST -> before(DUAL_FACED);
            case REFUGEE -> {
                // The passenger win sits between these two phases; Dual-Faced already precedes the default phase.
                // 乘客胜利夹在这两个阶段之间；双面怜人已经排在默认阶段之前。
                PRIEST.before(this);
                before(DUAL_FACED);
                return;
            }
            case DUAL_FACED -> before(FIEND);
            case FIEND -> { }
            case FERRYMAN -> after(FIEND);
            case KOKO -> after(FIEND, FERRYMAN);
            case CRIMINAL_REASONER -> after(FIEND, FERRYMAN, KOKO);
            case LONE_WALKER -> after(FIEND, FERRYMAN, KOKO, CRIMINAL_REASONER);
            case FURANDORU -> after(LONE_WALKER);
        }
        CheckWinCondition.EVENT.addPhaseOrdering(id, Event.DEFAULT_PHASE);
    }

    private void before(RoleWinPhase later) {
        CheckWinCondition.EVENT.addPhaseOrdering(id, later.id);
    }

    private void after(RoleWinPhase... earlier) {
        for (RoleWinPhase phase : earlier) {
            phase.before(this);
        }
    }
}
