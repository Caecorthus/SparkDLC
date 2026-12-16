package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * What the end screen says after a Rain-Prayer Village round. Wathe names the first winner's role there, which for the
 * souls is the Sack Ghost and reads as a killer win; here the winning side is named, and why it won. Read off the
 * round-end rows, which every client has. Used by the client's end title and by the replay's header. Both sides.
 * 祈雨村对局之后结算画面的文字。Wathe 在那里显示第一名胜者的身份，对怨魂而言就是布袋鬼，会显示成杀手胜利；这里改为显示获胜的阵营及其
 * 获胜原因。由每个客户端都有的结算行得出。供客户端的结算标题与回放头部使用。两端通用。
 */
public final class RainVillageEndText {
    /** The side's id follows: {@code announcement.win.rain_village.<side>}. / 其后接阵营 id。 */
    private static final String TITLE_PREFIX = "announcement.win.rain_village.";
    // Paths after Wathe's "game.win."; the souls' line of a wipe is the Vengeful Spirit's own.
    // Wathe 的“game.win.”之后的路径；怨魂全歼干员时使用怨灵自己的那一句。
    private static final String OPERATORS_PATH = "rain_village.operators";
    private static final String TIME_UP_PATH = "rain_village.time_up";
    private static final String WIPE_PATH = "vengeful_spirit";

    private RainVillageEndText() {
    }

    /** The big title, null when the last round was not one of this mode. / 大标题；上一局不是本模式时为 null。 */
    public static @Nullable Text title(GameRoundEndComponent end) {
        RainVillageSide winner = winner(end);
        return winner == null ? null : Text.translatable(TITLE_PREFIX + winner.id()).withColor(winner.color());
    }

    /** The path of the line under the title, null like {@link #title}. / 标题下方那句话的路径；与 {@link #title} 一样可为 null。 */
    public static @Nullable String linePath(GameRoundEndComponent end) {
        RainVillageSide winner = winner(end);
        if (winner == null) {
            return null;
        }
        if (winner == RainVillageSide.OPERATORS) {
            return OPERATORS_PATH;
        }
        for (GameRoundEndComponent.RoundEndData row : end.getPlayers()) {
            if (isOperator(row) && !row.wasDead()) {
                return TIME_UP_PATH;
            }
        }
        return WIPE_PATH;
    }

    private static @Nullable RainVillageSide winner(GameRoundEndComponent end) {
        if (end.getRoundGameMode() == null || !RainVillageService.MODE_ID.equals(end.getRoundGameMode().identifier)) {
            return null;
        }
        for (GameRoundEndComponent.RoundEndData row : end.getPlayers()) {
            if (row.isWinner()) {
                return isOperator(row) ? RainVillageSide.OPERATORS : RainVillageSide.VENGEFUL_SOULS;
            }
        }
        return null;
    }

    private static boolean isOperator(GameRoundEndComponent.RoundEndData row) {
        return OperatorRole.ROLE.identifier().equals(row.role());
    }
}
