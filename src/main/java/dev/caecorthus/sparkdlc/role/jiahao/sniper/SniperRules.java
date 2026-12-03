package dev.caecorthus.sparkdlc.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Sniper contract: a Team Jiahao member that shares the Corrupt Cop, Insider and Sphinx Hao co-win
 * ({@code JiahaoTeamWinRules}), blocks killers and passengers while alive, starts with no money and earns the same task
 * pay as a civilian. A drawn or forced Sniper fills the partner seat beside the Corrupt Cop
 * ({@code JiahaoThirdFactionLineup}).
 * 狙击手契约：嘉豪阵营成员，与黑警、内应、狮身豪共同获胜（{@code JiahaoTeamWinRules}），存活时阻止杀手和乘客获胜；开局没有
 * 钱，任务收入与平民相同。自然抽到或强制指定的狙击手都占用阵容中黑警旁的同伴席位（{@code JiahaoThirdFactionLineup}）。
 */
public final class SniperRules {
    public static final Identifier ROLE_ID = SparkDLC.id("sniper");

    /** Pale US Army olive drab, picked to sit apart from the Corrupt Cop's navy and the Insider's mint.
     *  偏淡的二战美军橄榄绿，与黑警的深蓝、内应的薄荷青区分开。 */
    public static final int COLOR = 0xA5B382;

    public static final int INITIAL_MONEY = 0;
    public static final int TASK_MONEY_REWARD = 50;

    public static final int AMMO_PRICE = 25;
    public static final int CROWBAR_PRICE = 25;
    /** Crowbar purchases are capped at one per round; ammunition is not capped. / 撬棍每局限购一件，子弹不限量。 */
    public static final int CROWBAR_STOCK = 1;
    public static final String AMMO_ENTRY_ID = "sparkdlc_sniper_ammo";
    public static final String CROWBAR_ENTRY_ID = "sparkdlc_sniper_crowbar";

    private SniperRules() {
    }

    public static boolean isSniperRole(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }
}
