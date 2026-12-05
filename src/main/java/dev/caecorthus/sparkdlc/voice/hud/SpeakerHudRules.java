package dev.caecorthus.sparkdlc.voice.hud;

/** Identification is deliberately more conservative than audible proximity voice. */
public final class SpeakerHudRules {
    public static final int NEUTRAL_COLOR = 0xE6E6E6;
    public static final int KILLER_COHORT_COLOR = 0x990000;
    private static final double IDENTIFICATION_FRACTION = 0.85;

    private SpeakerHudRules() {
    }

    public static boolean activePlayer(boolean activeRound, boolean playingAndAlive, boolean spectator, boolean creative) {
        return activeRound && playingAndAlive && !spectator && !creative;
    }

    /** The input is an already-authorised relationship colour, never a target's concrete role colour. */
    public static int nameColor(boolean disguised, int relationshipColor) {
        return !disguised && relationshipColor >= 0 ? relationshipColor & 0xFFFFFF : NEUTRAL_COLOR;
    }

    public static boolean withinIdentificationRange(double squaredDistance, double audibleDistance) {
        if (!Double.isFinite(squaredDistance) || !Double.isFinite(audibleDistance)
                || squaredDistance < 0 || audibleDistance <= 0) return false;
        double radius = audibleDistance * IDENTIFICATION_FRACTION;
        return squaredDistance < radius * radius;
    }
}
