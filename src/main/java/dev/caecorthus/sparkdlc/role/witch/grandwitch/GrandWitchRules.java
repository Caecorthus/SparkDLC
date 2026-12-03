package dev.caecorthus.sparkdlc.role.witch.grandwitch;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.util.Identifier;

/**
 * Pure rules owned only by the Grand Witch role.
 * 仅由大魔女角色拥有的纯规则，包括仪礼剑、法术和巫毒保护。
 */
public final class GrandWitchRules {
    public static final int CEREMONIAL_SWORD_UNLOCK_TASKS = 2;
    public static final int CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS = GameConstants.getInTicks(0, 30);
    /**
     * A fully charged slash of the Ceremonial Sword on the body-health pool, vanilla points (owner's damage sheet,
     * 2026-11-30: {@code ceremonial_sword.slash = 15}, 150 body points): the sword's attack-damage attribute, read
     * from the stack ({@code health.MeleeAttackDamage}). / 部位血量池上仪礼剑满蓄力的一斩，原版点数（所有者伤害表，
     * 2026-11-30：{@code ceremonial_sword.slash = 15}，即 150 部位点）：即仪礼剑的攻击伤害属性，从物品堆读取
     * （{@code health.MeleeAttackDamage}）。
     */
    public static final float CEREMONIAL_SWORD_SLASH_DAMAGE = 15.0F;
    /**
     * A dash contact of the Ceremonial Sword on the body-health pool, vanilla points (owner's damage sheet,
     * 2026-11-30: {@code ceremonial_sword.dash = 20}, 200 body points). / 部位血量池上仪礼剑的冲刺接触，原版点数（所有者伤害表，
     * 2026-11-30：{@code ceremonial_sword.dash = 20}，即 200 部位点）。
     */
    public static final float CEREMONIAL_SWORD_DASH_DAMAGE = 20.0F;
    public static final double CEREMONIAL_SWORD_ATTACK_SPEED = 2.0;
    public static final double CEREMONIAL_SWORD_MOVEMENT_SPEED_BONUS = 0.4;

    private GrandWitchRules() {
    }

    public static int clampCeremonialSwordTaskProgress(int completedTasks) {
        return Math.max(0, Math.min(CEREMONIAL_SWORD_UNLOCK_TASKS, completedTasks));
    }

    public static boolean isCeremonialSwordUnlocked(int completedTasks) {
        return completedTasks >= CEREMONIAL_SWORD_UNLOCK_TASKS;
    }

    public static boolean shouldGrantCeremonialSword(int previousTasks, int completedTasks) {
        return !isCeremonialSwordUnlocked(previousTasks) && isCeremonialSwordUnlocked(completedTasks);
    }

    public static boolean canAttemptCeremonialSwordKill(int cooldownTicks, boolean strikeInProgress) {
        return cooldownTicks <= 0 && !strikeInProgress;
    }

    /**
     * Blocks only NoellesRoles' Voodoo chain-death reason for Grand Witch.
     * 只阻止 NoellesRoles 巫毒链式死亡对大魔女生效。
     */
    public static boolean shouldBlockVoodooCurse(Role role, Identifier deathReason) {
        return WitchFactionRules.isGrandWitch(role)
                && NoellesRoleIds.VOODOO_CURSE_DEATH_REASON.equals(deathReason);
    }

    /**
     * The same immunity for the head-of-kill guard; Wathe ignores a cancel on a forced kill, so the guard does too.
     * 供击杀开头拦截使用的同一免疫；Wathe 不取消强制击杀，开头拦截保持一致。
     */
    public static boolean cancelsVoodooKill(Role role, Identifier deathReason, boolean force) {
        return !force && shouldBlockVoodooCurse(role, deathReason);
    }

    public enum GrandWitchSpell {
        OBSCURE("sparkdlc_obscure", 80, GameConstants.getInTicks(0, 30), GameConstants.getInTicks(2, 0)),
        BLINDNESS("sparkdlc_blindness", 80, GameConstants.getInTicks(0, 20), GameConstants.getInTicks(3, 0)),
        FEAR("sparkdlc_fear", 50, GameConstants.getInTicks(0, 10), GameConstants.getInTicks(5, 0)),
        HEAVINESS("sparkdlc_heaviness", 60, GameConstants.getInTicks(0, 10), GameConstants.getInTicks(3, 0));

        private final String entryId;
        private final int manaCost;
        private final int durationTicks;
        private final int cooldownTicks;

        GrandWitchSpell(String entryId, int manaCost, int durationTicks, int cooldownTicks) {
            this.entryId = entryId;
            this.manaCost = manaCost;
            this.durationTicks = durationTicks;
            this.cooldownTicks = cooldownTicks;
        }

        public String entryId() {
            return entryId;
        }

        public int manaCost() {
            return manaCost;
        }

        public int durationTicks() {
            return durationTicks;
        }

        public int cooldownTicks() {
            return cooldownTicks;
        }

        public Identifier id() {
            return SparkDLC.id(path());
        }

        public String path() {
            return entryId.substring("sparkdlc_".length());
        }

        public String translationKey() {
            return "shop.sparkdlc." + path();
        }

        /**
         * Player-facing description key for the Grand Witch mana shop.
         * 大魔女魔力商店中展示给玩家看的功能描述翻译键。
         */
        public String descriptionTranslationKey() {
            return translationKey() + ".description";
        }

        public static GrandWitchSpell fromEntryId(String entryId) {
            for (GrandWitchSpell spell : values()) {
                if (spell.entryId.equals(entryId)) {
                    return spell;
                }
            }
            return null;
        }
    }
}
