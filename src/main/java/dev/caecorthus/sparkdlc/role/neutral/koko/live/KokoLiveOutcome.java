package dev.caecorthus.sparkdlc.role.neutral.koko.live;

/**
 * State of a minigame: still playing, goal reached, or lost (one chance per stream).
 * 小游戏的状态：进行中、达成目标、或失败（每次直播只有一次机会）。
 */
public enum KokoLiveOutcome {
    RUNNING,
    SUCCESS,
    FAILURE
}
