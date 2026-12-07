package dev.caecorthus.sparkdlc.role.civilian.judge;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

public final class JudgeRules {
    public static final Identifier ROLE_ID = SparkDLC.id("judge");
    public static final Identifier VIGILANTE_ID = Identifier.of("wathe", "vigilante");
    public static final int ROLE_COLOR = 0xDFA94F;
    public static final int OUTLINE_COLOR = 0xFF7043;
    /** The outline of a condemned player (死囚), seen by everyone for the rest of the round. / 死囚的轮廓色，本局剩余时间所有人可见。 */
    public static final int CONDEMNED_COLOR = 0xD01818;
    public static final int JUDGMENT_COST = 50;
    /** The longest timed sentence part (reveal or kill ban); bounds the synced remaining ticks. / 最长的限时刑罚（透视或禁杀），用于约束同步的剩余刻数。 */
    public static final int MAX_TIMED_TICKS = 30 * 20;
    public static final int SELECTION_TICKS = 30 * 20;
    public static final int MAX_SELECTION_TARGETS = 512;
    public static final int INITIAL_MONEY = 0;
    public static final int TASK_MONEY_REWARD = 50;

    private JudgeRules() {
    }

    public static boolean isJudge(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * True only when Wathe's gun path asks about the native Vigilante and the shooter is a Judge,
     * so police gun exemptions apply without changing any other role's answer.
     * 仅当 Wathe 枪械路径询问原生义警且射手是大法官时为真，从而获得警用枪械豁免而不改变其他职业的结果。
     */
    public static boolean countsAsNativeVigilanteForGun(@Nullable Role queried, @Nullable Role actual) {
        return queried != null && VIGILANTE_ID.equals(queried.identifier()) && isJudge(actual);
    }

    /**
     * What a judgment does to a defendant with {@code kills} kills this round (owner's 2026-12-07 rework): none clears
     * them; 1 reveals them to everyone for 10 s; 2–3 for 20 s, unable to kill for 5 s; 4–7 for 30 s, unable to kill for
     * 30 s; 8 and more condemns them (死囚): revealed to everyone until the round ends, and the Judge receives a rifle
     * that hits only the condemned.
     * 被告本局击杀数为 {@code kills} 时审判的结果（所有者 2026-12-07 重做）：0 次无罪；1 次全场透视 10 秒；2–3 次透视 20 秒、5 秒内
     * 无法击杀；4–7 次透视 30 秒、30 秒内无法击杀；8 次及以上判为死囚：本局剩余时间全场透视，法官得到一把只能击中死囚的步枪。
     */
    public static Sentence sentenceFor(int kills) {
        if (kills <= 0) return Sentence.ACQUITTED;
        if (kills == 1) return Sentence.LIGHT;
        if (kills <= 3) return Sentence.MEDIUM;
        if (kills <= 7) return Sentence.HEAVY;
        return Sentence.DEATH;
    }

    /**
     * One sentence tier: how long everyone sees the defendant through walls and how long the defendant cannot kill, in
     * ticks; {@link #DEATH} is permanent instead.
     * 一档刑罚：全场透视被告的时长与被告无法击杀的时长（刻）；{@link #DEATH} 则为永久。
     */
    public enum Sentence {
        ACQUITTED(0, 0),
        LIGHT(10 * 20, 0),
        MEDIUM(20 * 20, 5 * 20),
        HEAVY(30 * 20, 30 * 20),
        DEATH(0, 0);

        private final int revealTicks;
        private final int banTicks;

        Sentence(int revealTicks, int banTicks) {
            this.revealTicks = revealTicks;
            this.banTicks = banTicks;
        }

        public int revealTicks() {
            return revealTicks;
        }

        public int banTicks() {
            return banTicks;
        }

        public boolean guilty() {
            return this != ACQUITTED;
        }

        public boolean condemns() {
            return this == DEATH;
        }
    }
}
