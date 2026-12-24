package dev.caecorthus.sparkdlc.client.item.handcuffs;

/**
 * The pure decisions of the wearer's hand lock on their own client (owner 2026-12-16: "该玩家的所有物品将无法使用，无法切换
 * 快捷栏物品，无法左右键进行互动"): which keys read as released and what holding use does instead. Prediction and
 * comfort only: the server refuses every locked action itself. No client class, so the test server can load it.
 * 佩戴者在自己客户端上的双手锁的纯判断（所有者 2026-12-16）：哪些按键读作未按下，以及按下使用键时改为做什么。仅为预测与手感：
 * 服务端自己会拒绝每个被锁的动作。不含客户端类，测试服务端可以加载。
 */
public final class HandcuffsInputRules {
    /** The hint returns at most once a second. / 提示最多每秒出现一次。 */
    public static final int HINT_INTERVAL_TICKS = 20;

    private HandcuffsInputRules() {
    }

    /** The keys the lock tells apart; every key it does not name is {@link #OTHER}. / 双手锁区分的按键；未列出的按键都是 {@link #OTHER}。 */
    public enum Key {
        ATTACK,
        USE,
        HOTBAR,
        PICK_ITEM,
        SWAP_HANDS,
        DROP,
        OTHER
    }

    /** What a press of the use key does for a cuffed player. / 被铐玩家按下使用键时做什么。 */
    public enum UsePress {
        NOTHING,
        ESCAPE,
        HINT
    }

    /**
     * Whether a cuffed player's key of this kind reads as released: the two hands and everything that changes what
     * they hold. Walking, sneaking, jumping, sprinting, chat, the inventory key and the role skill keys stay.
     * 被铐玩家的此类按键是否读作未按下：双手以及一切改变手中物品的按键。行走、潜行、跳跃、疾跑、聊天、背包键与职业技能键保留。
     */
    public static boolean releases(Key key) {
        return key != Key.OTHER;
    }

    /** Sustained use counts even if sneak came second. / 先按住使用键再蹲下也能挣脱。 */
    public static UsePress usePress(boolean held, boolean screenOpen, boolean sneaking, boolean showHint) {
        if (screenOpen) {
            return UsePress.NOTHING;
        }
        if (sneaking && held) {
            return UsePress.ESCAPE;
        }
        return showHint ? UsePress.HINT : UsePress.NOTHING;
    }
}
