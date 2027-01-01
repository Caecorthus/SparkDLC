package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/** One roll per round, in the Chinese civil calendar. / 每局按北京时间的日期抽一次。 */
public final class NewYearPigRules {
    public static final Identifier ROLE_ID = SparkDLC.id("new_year_pig");
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    static final int LIVES = 3;
    static final int FLEE_TICKS = 6 * 20;
    private static final int FIRST_YEAR = 2000;
    // Day of year of lunar 1/1, ten years per row (Foundation Chinese calendar, UTC+8). Dedicated servers lack ICU.
    // 正月初一在公历中的年内序号，每行十年（Foundation 中国历，东八区）。独立服务端不带 ICU。
    private static final int[] SPRING_FESTIVAL = {
            36, 24, 43, 32, 22, 40, 29, 49, 38, 26,
            45, 34, 23, 41, 31, 50, 39, 28, 47, 36,
            25, 43, 32, 22, 41, 29, 48, 37, 26, 44,
            34, 23, 42, 31, 50, 39, 28, 46, 35, 24,
            43, 32, 22, 41, 30, 48, 37, 26, 45, 33,
            23, 42, 32, 50, 39, 28, 46, 35, 24, 43,
            33, 21, 40, 29, 48, 36, 26, 45, 34, 23,
            42, 31, 50, 38, 27, 46, 36, 24, 43, 33,
            22, 40, 29, 48, 37, 26, 45, 34, 24, 41,
            30, 49, 38, 27, 46, 36, 25, 43, 32, 21, 40
    };

    private NewYearPigRules() {
    }

    public static boolean isNewYearPig(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    static boolean spawns(LocalDate day, int roll) {
        int year = day.getYear();
        int index = year - FIRST_YEAR;
        boolean festive = near(day, LocalDate.of(year, 1, 1)) || near(day, LocalDate.of(year + 1, 1, 1))
                || index >= 0 && index < SPRING_FESTIVAL.length && near(day, LocalDate.ofYearDay(year, SPRING_FESTIVAL[index]));
        return roll < (festive ? 75 : 10);
    }

    private static boolean near(LocalDate day, LocalDate holiday) {
        LocalDate monday = holiday.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return !day.isBefore(monday.minusWeeks(1)) && day.isBefore(monday.plusWeeks(2));
    }
}
