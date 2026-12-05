package dev.caecorthus.sparkdlc.voice.hud;

import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

/**
 * Identification is deliberately more conservative than audible proximity voice. Shared by the server, which decides
 * what it sends, and the client, which re-checks it before drawing.
 * 识别规则有意比“能听见近距离语音”更保守。服务端据此决定发送什么，客户端在绘制前再次校验。
 */
public final class SpeakerHudRules {
    public static final int NEUTRAL_COLOR = 0xE6E6E6;
    public static final int KILLER_COHORT_COLOR = 0x990000;
    private static final double IDENTIFICATION_FRACTION = 0.85;

    private SpeakerHudRules() {
    }

    public static boolean activePlayer(boolean activeRound, boolean playingAndAlive, boolean spectator, boolean creative) {
        return activeRound && playingAndAlive && !spectator && !creative;
    }

    /**
     * The input is an already-authorised relationship colour, never a target's concrete role colour.
     * 传入的是观察者本就有权看到的关系颜色，绝不是目标的具体职业颜色。
     */
    public static int nameColor(boolean disguised, int relationshipColor) {
        return !disguised && relationshipColor >= 0 ? relationshipColor & 0xFFFFFF : NEUTRAL_COLOR;
    }

    public static boolean withinIdentificationRange(double squaredDistance, double audibleDistance) {
        if (!Double.isFinite(squaredDistance) || !Double.isFinite(audibleDistance)
                || squaredDistance < 0 || audibleDistance <= 0) return false;
        double radius = audibleDistance * IDENTIFICATION_FRACTION;
        return squaredDistance < radius * radius;
    }

    /**
     * Wathe scrambles the name tag of a player in psycho mode and dresses it in the psycho skin, so no speaker in psycho
     * mode is ever named, whoever listens.
     * Wathe 会打乱疯魔中玩家的名牌并换上疯魔皮肤，因此疯魔中的说话者对任何听者都不显示。
     */
    public static boolean identityMasked(PlayerEntity speaker) {
        return PlayerPsychoComponent.KEY.get(speaker).getPsychoTicks() > 0;
    }

    /**
     * Wathe's {@code RoleNameRenderer} draws no name tag while the viewer's eyes are dark (block light below 3 and sky
     * light below 10, e.g. a blackout); nobody is recognised by sight there, so this HUD names no one by sight either.
     * Wathe 的 {@code RoleNameRenderer} 在观察者眼部黑暗（方块光低于 3 且天空光低于 10，例如熄灯）时不绘制名牌；
     * 此时无法凭视线认人，本列表同样不凭视线显示任何人。
     */
    public static boolean tooDarkToRecognise(World world, Vec3d eye) {
        BlockPos pos = BlockPos.ofFloored(eye);
        return world.getLightLevel(LightType.BLOCK, pos) < 3 && world.getLightLevel(LightType.SKY, pos) < 10;
    }
}
