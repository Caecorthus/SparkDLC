package dev.caecorthus.sparkdlc.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.net.policy.GeneratedPayloadPolicy;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Side-neutral input-lock rules for the Control Expert stun.
 * 控场专家眩晕输入锁的两端通用规则。
 */
public final class ControlExpertStunRules {
    /**
     * Simple Voice Chat's key category. Push-to-talk reads raw input anyway; this keeps its toggle keys usable.
     * Simple Voice Chat 的按键分类。按键通话本就读取原始输入；此项让其开关类按键仍可使用。
     */
    public static final String EXEMPT_KEY_CATEGORY = "key.categories.voicechat";

    /**
     * Owner switch: false lets the camera rotate during the stun; true also freezes mouse look.
     * 所有者开关：false 时眩晕期间视角仍可转动；true 时同时冻结鼠标视角。
     */
    public static final boolean LOCK_CAMERA = false;

    /** Vanilla {@code KeyBinding.MULTIPLAYER_CATEGORY}, kept as text: this class is side-neutral. / 原版“多人游戏”按键分类，以文本保存：本类两端通用。 */
    static final String LIGHT_HOLD_MULTIPLAYER_CATEGORY = "key.categories.multiplayer";
    /** Vanilla {@code KeyBinding.MISC_CATEGORY}. / 原版“杂项”按键分类。 */
    static final String LIGHT_HOLD_MISC_CATEGORY = "key.categories.misc";
    /** Vanilla's perspective toggle, the one miscellaneous key a light hold keeps locked. / 原版视角切换键：轻定身下唯一仍锁定的杂项按键。 */
    static final String LIGHT_HOLD_PERSPECTIVE_KEY = "key.togglePerspective";

    /**
     * Stable contract: C2S payloads dropped while the sender is stunned — lethal Wathe actions, the shop, and every
     * known role-skill payload. Kept as plain ids so no payload class is loaded. UI-only payloads (notes, map
     * vote, walkie channel, grenade cancel, tablet chat/snapshot/channel, detective case notes, the Timekeeper's
     * watch-mode pick, whose use is an item use the stun already denies) stay allowed.
     * A new skill payload must be classified deliberately, as a complete row of the canonical table (below).
     * 稳定契约：发送者处于眩晕时丢弃的 C2S 数据包——Wathe 致命行为、商店以及所有已知职业技能包。
     * 以纯 id 保存，不加载任何数据包类。仅界面用途的数据包（笔记、地图投票、对讲频道、手雷取消、
     * 平板聊天/快照/频道、侦探案件笔记、计时员怀表模式切换——其使用是眩晕已拒绝的物品使用）仍然放行。
     * 新增技能包必须作为规范表中完整的一行有意识地归类（见下）。
     */
    // Generated STUN column of config/payload-policy/actions.tsv: edit that table and
    // rerun tools/payload_policy.py, never list ids here; per-id reasons are in its note column.
    // 生成的 STUN 列（config/payload-policy/actions.tsv）：请修改该表并重新运行
    // tools/payload_policy.py，不要在此列出 id；各 id 的理由见其 note 列。
    public static final Set<Identifier> BLOCKED_PAYLOADS = GeneratedPayloadPolicy.STUN;

    private ControlExpertStunRules() {
    }

    public static boolean isBlockedPayload(@Nullable Identifier payloadId) {
        return payloadId != null && BLOCKED_PAYLOADS.contains(payloadId);
    }

    public static boolean isExemptKeyCategory(@Nullable String category) {
        return EXEMPT_KEY_CATEGORY.equals(category);
    }

    /**
     * Whether a key stays usable under a light hold ({@link ControlExpertStun#isLightHold}, the tomato form): one
     * that forbids only moving, using items, the inventory and skills. Judged by vanilla's key category and the key's
     * own translation key, so nothing is listed per mod: the voice category as under every stun; vanilla's multiplayer
     * category (chat, command, player list, social interactions); vanilla's miscellaneous category (screenshot,
     * fullscreen, cinematic camera, advancements ...) except the perspective toggle, because the form forces its own
     * view. Everything else stays locked: movement (walk, jump, sneak, sprint), gameplay (attack, use, pick block),
     * inventory (inventory, drop, swap hands, the hotbar keys, which also carry the hotbar wheel's picks), creative,
     * and every mod category, Wathe's included (the ability keys, the hotbar wheel key, the guidebook ...).
     * 轻定身（{@link ControlExpertStun#isLightHold}，即西红柿形态：只禁止移动、使用物品、背包与技能）下某个按键是否仍可使用。按原版
     * 按键分类与按键自身的翻译键判断，因此无需按模组逐个列举：语音分类（与所有眩晕相同）；原版“多人游戏”分类（聊天、命令、玩家
     * 列表、社交互动）；原版“杂项”分类（截图、全屏、电影视角、进度……），但视角切换键除外，因为形态强制使用自己的视角。其余一律
     * 保持锁定：移动（行走、跳跃、潜行、疾跑）、游戏内容（攻击、使用、选取方块）、物品栏（背包、丢弃、交换副手、快捷栏数字键——
     * 快捷栏轮盘的选择也经由它们）、创造模式，以及所有模组分类，包括 Wathe 的（技能键、快捷栏轮盘键、指南书……）。
     */
    public static boolean isLightHoldExemptKey(@Nullable String category, @Nullable String translationKey) {
        if (isExemptKeyCategory(category) || LIGHT_HOLD_MULTIPLAYER_CATEGORY.equals(category)) {
            return true;
        }
        return LIGHT_HOLD_MISC_CATEGORY.equals(category) && !LIGHT_HOLD_PERSPECTIVE_KEY.equals(translationKey);
    }
}
