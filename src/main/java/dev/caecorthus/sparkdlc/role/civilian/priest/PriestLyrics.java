/*
 * Derived from StarRailExpress PriestLyrics at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import java.util.regex.Pattern;

/**
 * The Priest's chant, line by line (StarRailExpress {@code PriestLyrics}). The server checks a typed line against the
 * originals of three languages instead of a translation key, so a player types what their own client shows: the lang
 * values {@code screen.sparkdlc.priest.lyric.N} of zh_cn and en_us are exactly {@link #ZH} and {@link #EN}. Leading
 * and trailing blanks are dropped and runs of whitespace count as one space; the English line ignores case. Safe on
 * both sides (the chant screen checks before it sends).
 * 神父的咏诵台词，逐句（StarRailExpress {@code PriestLyrics}）。服务端按三种语言的原文校验打出的台词，而不是翻译键，因此玩家打出
 * 自己客户端显示的内容即可：zh_cn 与 en_us 的语言值 {@code screen.sparkdlc.priest.lyric.N} 恰为 {@link #ZH} 与 {@link #EN}。首尾
 * 空白被去掉，连续空白算作一个空格；英文台词不区分大小写。两端可用（咏诵界面在发送前先行校验）。
 */
public final class PriestLyrics {
    public static final int COUNT = 15;
    public static final String KEY_PREFIX = "screen.sparkdlc.priest.lyric.";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    public static final String[] ZH = {
            "螺旋阶梯",
            "独角仙",
            "废墟街道",
            "无花果塔",
            "独角仙",
            "苦伤道",
            "独角仙",
            "特异点",
            "乔托",
            "天使",
            "绣球花",
            "独角仙",
            "特异点",
            "秘密皇帝",
            "时间要开始加速了 made in heaven"
    };

    public static final String[] TW = {
            "螺旋階梯",
            "獨角仙",
            "廢墟街道",
            "無花果塔",
            "獨角仙",
            "苦傷道",
            "獨角仙",
            "特異點",
            "喬托",
            "天使",
            "繡球花",
            "獨角仙",
            "特異點",
            "秘密皇帝",
            "時間要開始加速了 made in heaven"
    };

    public static final String[] EN = {
            "Spiral Staircase",
            "Rhinoceros Beetle",
            "Desolation Row",
            "Fig Tart",
            "Rhinoceros Beetle",
            "Via Dolorosa",
            "Rhinoceros Beetle",
            "Singularity Point",
            "Giotto",
            "Angel",
            "Hydrangea",
            "Rhinoceros Beetle",
            "Singularity Point",
            "Secret Emperor",
            "Time is about to accelerate Made in Heaven"
    };

    private PriestLyrics() {
    }

    /** {@code screen.sparkdlc.priest.lyric.<index>}. */
    public static String translationKey(int index) {
        return KEY_PREFIX + index;
    }

    /** Whether {@code input} is line {@code index} in one of the three languages. / 输入是否为三种语言之一的第 index 句。 */
    public static boolean matches(int index, String input) {
        if (input == null || index < 0 || index >= COUNT) {
            return false;
        }
        String text = normalize(input);
        if (text.isEmpty()) {
            return false;
        }
        return text.equals(normalize(ZH[index]))
                || text.equals(normalize(TW[index]))
                || text.equalsIgnoreCase(normalize(EN[index]));
    }

    private static String normalize(String text) {
        return WHITESPACE.matcher(text.trim()).replaceAll(" ");
    }
}
