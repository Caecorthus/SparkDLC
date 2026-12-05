package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheAttributes;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Arrays;
import java.util.EnumSet;

/**
 * The server half of the leg, foot and stomach penalties (owner 2026-12-01), applied from
 * {@link BodyConditionService#tick} for a player the pool covers and taken off ({@link #remove}) for anyone else, on
 * reset and on a committed death. They are attribute modifiers with fixed ids, written only when the wanted value
 * differs from what the player has:
 * <ul>
 *     <li>impaired legs (fractured or destroyed), not sedated: {@code generic.movement_speed} ×0.4 with one, ×0.15 with
 *     two ({@link #LEG_SPEED_MODIFIER_ID}, {@code ADD_MULTIPLIED_TOTAL}; Wathe's in-round speed override keeps the
 *     ratio of the attribute value to its base, so the factor survives it).</li>
 *     <li>impaired feet (the feet came 2026-12-01), not sedated: {@code generic.movement_speed} ×0.6 with one, ×0.4
 *     with two, a second {@code ADD_MULTIPLIED_TOTAL} modifier ({@link #FOOT_SPEED_MODIFIER_ID}); vanilla multiplies
 *     the two, so a leg and a foot give 0.4 × 0.6 ({@link BodyConditionRules#speedMultiplier}).</li>
 *     <li>any impaired leg or foot, not sedated ({@link BodyConditionRules#grounded}): {@code generic.jump_strength} ×0
 *     ({@link #LEG_JUMP_MODIFIER_ID}, one modifier for both, kept under its first id; Wathe's own
 *     {@code wathe:disable_jump_modifier} is another id and is left alone). Sprinting is refused by
 *     {@code mixin.health.PlayerEntityBrokenLegSprintMixin} on both sides.</li>
 *     <li>sedated with a fractured or destroyed leg: every
 *     {@link BodyConditionRules#SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS} ticks of sprinting (accumulated across
 *     sprints) each fractured leg takes {@link BodyConditionRules#SEDATED_SPRINT_LEG_STRAIN_POINTS}, contained
 *     ({@link BodyConditions#strain}); each destroyed leg, which has nothing left to lose, passes the same points on
 *     to every part that still has health, as any damage on a part at zero overflows (owner 2026-12-05: a destroyed
 *     leg hurts like a fractured one when sprinting sedated), still as condition damage. A fractured foot likewise, on
 *     a count of its own: every
 *     {@link BodyConditionRules#SEDATED_SPRINT_FOOT_STRAIN_INTERVAL_TICKS} ticks
 *     {@link BodyConditionRules#SEDATED_SPRINT_FOOT_STRAIN_POINTS} on each fractured foot.</li>
 *     <li>sedated, each jump ({@link #onJump}, from {@code mixin.health.LivingEntityFracturedJumpStrainMixin}):
 *     {@link BodyConditionRules#SEDATED_JUMP_STRAIN_POINTS} on each fractured leg and each fractured foot, contained.</li>
 *     <li>destroyed stomach, not sedated, finite stamina: Wathe's {@code MAX_SPRINT_TIME} ×0.6
 *     ({@link #STOMACH_STAMINA_MODIFIER_ID}, {@code ADD_MULTIPLIED_TOTAL}, so it multiplies with Depression's -20 % and
 *     any other modifier instead of replacing it); the slower regeneration is
 *     {@code mixin.health.PlayerEntityDestroyedStomachStaminaMixin}.</li>
 * </ul>
 * The modifiers are temporary (never saved): the next tick puts back whatever is due.
 *
 * 腿部、脚部与胃部惩罚的服务端部分（所有者 2026-12-01），由 {@link BodyConditionService#tick} 对血量池覆盖的玩家施加，对其他人、
 * 重置时与真正落定的死亡时移除（{@link #remove}）。它们都是固定 id 的属性修饰符，只在期望值与玩家现有值不同时写入：
 * <ul>
 *     <li>腿部受损（骨折或损毁）且未镇静：{@code generic.movement_speed} 一条腿 ×0.4、两条腿 ×0.15（{@link #LEG_SPEED_MODIFIER_ID}，
 *     {@code ADD_MULTIPLIED_TOTAL}；Wathe 局内速度覆盖保留属性值与基础值之比，因此该倍率在覆盖后依然有效）。</li>
 *     <li>脚部受损（双脚于 2026-12-01 加入）且未镇静：{@code generic.movement_speed} 一只脚 ×0.6、两只脚 ×0.4，是第二个
 *     {@code ADD_MULTIPLIED_TOTAL} 修饰符（{@link #FOOT_SPEED_MODIFIER_ID}）；原版把两者相乘，因此一条腿加一只脚为 0.4 × 0.6
 *     （{@link BodyConditionRules#speedMultiplier}）。</li>
 *     <li>任一腿或脚受损且未镇静（{@link BodyConditionRules#grounded}）：{@code generic.jump_strength} ×0（{@link #LEG_JUMP_MODIFIER_ID}，
 *     两者共用一个修饰符，沿用原来的 id；Wathe 自己的 {@code wathe:disable_jump_modifier} 是另一个 id，不受影响）。疾跑由
 *     {@code mixin.health.PlayerEntityBrokenLegSprintMixin} 在两端拒绝。</li>
 *     <li>镇静且有骨折或损毁的腿：每疾跑 {@link BodyConditionRules#SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS} 刻（跨多次疾跑
 *     累计），每条骨折腿受到 {@link BodyConditionRules#SEDATED_SPRINT_LEG_STRAIN_POINTS} 点受限伤害（{@link BodyConditions#strain}）；
 *     每条损毁的腿已无可失去，便把同样的点数传给所有仍有血量的部位，与落在已归零部位上的任何伤害一样溢出（所有者 2026-12-05：
 *     镇静疾跑时损毁的腿与骨折的腿一样会受伤），仍算作伤病状态伤害。骨折的脚同理，单独计数：每 {@link BodyConditionRules#SEDATED_SPRINT_FOOT_STRAIN_INTERVAL_TICKS} 刻每只骨折的
 *     脚受到 {@link BodyConditionRules#SEDATED_SPRINT_FOOT_STRAIN_POINTS} 点。</li>
 *     <li>镇静时每次跳跃（{@link #onJump}，由 {@code mixin.health.LivingEntityFracturedJumpStrainMixin} 调用）：每条骨折的腿与每只
 *     骨折的脚受到 {@link BodyConditionRules#SEDATED_JUMP_STRAIN_POINTS} 点受限伤害。</li>
 *     <li>胃部损毁、未镇静、体力有限：Wathe 的 {@code MAX_SPRINT_TIME} ×0.6（{@link #STOMACH_STAMINA_MODIFIER_ID}，
 *     {@code ADD_MULTIPLIED_TOTAL}，因此与抑郁的 -20% 及其他修饰符相乘而非替换）；恢复变慢见
 *     {@code mixin.health.PlayerEntityDestroyedStomachStaminaMixin}。</li>
 * </ul>
 * 修饰符都是临时的（从不保存）：下一刻会补回应有的一切。
 */
public final class BodyConditionPenalties {
    public static final Identifier LEG_SPEED_MODIFIER_ID = SparkDLC.id("broken_leg_speed");
    /** The jump modifier of any impaired leg or foot; the id predates the feet. / 任一受损腿或脚的跳跃修饰符；id 早于双脚。 */
    public static final Identifier LEG_JUMP_MODIFIER_ID = SparkDLC.id("broken_leg_jump");
    public static final Identifier FOOT_SPEED_MODIFIER_ID = SparkDLC.id("broken_foot_speed");
    public static final Identifier STOMACH_STAMINA_MODIFIER_ID = SparkDLC.id("destroyed_stomach_stamina");
    /** No jumping at all with an impaired leg or foot. / 腿或脚受损时完全不能跳跃。 */
    private static final double LEG_JUMP_MODIFIER_VALUE = -1.0;
    private static final BodyPart[] LEGS = {BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG};
    private static final BodyPart[] FEET = {BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT};
    /** What a jump strains: every leg and foot. / 跳跃劳损的部位：每条腿与每只脚。 */
    private static final BodyPart[] LEGS_AND_FEET = {
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT
    };

    private BodyConditionPenalties() {
    }

    /**
     * One tick of the penalties of a player the pool covers; {@code impairedLegs}, {@code impairedFeet} and
     * {@code sedated} as {@link BodyConditionService#tick} computed them. / 血量池覆盖的玩家的惩罚走过一刻；
     * {@code impairedLegs}、{@code impairedFeet} 与 {@code sedated} 取自 {@link BodyConditionService#tick} 的计算结果。
     */
    static void tick(ServerPlayerEntity player, BodyConditionComponent condition, int impairedLegs, int impairedFeet,
                     boolean sedated) {
        double legSpeed = sedated ? 0.0 : BodyConditionRules.legSpeedMultiplier(impairedLegs) - 1.0;
        double footSpeed = sedated ? 0.0 : BodyConditionRules.footSpeedMultiplier(impairedFeet) - 1.0;
        set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, LEG_SPEED_MODIFIER_ID, legSpeed);
        set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, FOOT_SPEED_MODIFIER_ID, footSpeed);
        set(player, EntityAttributes.GENERIC_JUMP_STRENGTH, LEG_JUMP_MODIFIER_ID,
                BodyConditionRules.grounded(impairedLegs, impairedFeet, sedated) ? LEG_JUMP_MODIFIER_VALUE : 0.0);
        if (sedated && player.isSprinting()) {
            BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
            if (hasStrainedLeg(condition, body) && condition.advanceSedatedSprintTicks()
                    >= BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS) {
                condition.resetSedatedSprintTicks();
                strainLegs(player, condition, body, BodyConditionRules.SEDATED_SPRINT_LEG_STRAIN_POINTS);
            }
            if (hasFractured(condition, FEET) && condition.advanceSedatedFootSprintTicks()
                    >= BodyConditionRules.SEDATED_SPRINT_FOOT_STRAIN_INTERVAL_TICKS) {
                condition.resetSedatedFootSprintTicks();
                strainFractured(player, condition, FEET, BodyConditionRules.SEDATED_SPRINT_FOOT_STRAIN_POINTS);
            }
        }
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        boolean stomachHurts = !sedated && !stamina.isInfiniteStamina() && BodyConditions.isStomachDestroyed(player);
        setStamina(player, stamina, stomachHurts
                ? BodyConditionRules.DESTROYED_STOMACH_MAX_STAMINA_MULTIPLIER - 1.0 : 0.0);
    }

    /**
     * A jump of {@code player} on the server, from {@code mixin.health.LivingEntityFracturedJumpStrainMixin} (vanilla's
     * move handler calls {@code jump()} when a grounded player moves up, and Wathe's map gate has let the jump through):
     * for a player the pool covers and sedated, {@link BodyConditionRules#SEDATED_JUMP_STRAIN_POINTS} on each fractured
     * leg and each fractured foot, contained (a destroyed one loses nothing). Unsedated, an impaired leg or foot cannot
     * jump at all (jump strength ×0), so nothing is due. Returns whether any part was strained.
     * {@code player} 在服务端的一次跳跃，由 {@code mixin.health.LivingEntityFracturedJumpStrainMixin} 调用（原版移动处理在着地的
     * 玩家向上移动时调用 {@code jump()}，且 Wathe 的地图门槛已放行这次跳跃）：对血量池覆盖且处于镇静的玩家，每条骨折的腿与每只
     * 骨折的脚受到 {@link BodyConditionRules#SEDATED_JUMP_STRAIN_POINTS} 点受限伤害（已损毁的不再失去）。未镇静时受损的腿或脚
     * 根本无法跳跃（跳跃力度 ×0），因此无需处理。返回是否有部位受到劳损。
     */
    public static boolean onJump(ServerPlayerEntity player) {
        if (!BodyDamageService.applies(player) || !BodyConditions.isSedated(player)) {
            return false;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        if (!hasFractured(condition, LEGS_AND_FEET)) {
            return false;
        }
        strainFractured(player, condition, LEGS_AND_FEET, BodyConditionRules.SEDATED_JUMP_STRAIN_POINTS);
        return true;
    }

    /** Takes every penalty modifier off, touching only what is there. / 移除所有惩罚修饰符，只动已存在的。 */
    static void remove(ServerPlayerEntity player) {
        set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, LEG_SPEED_MODIFIER_ID, 0.0);
        set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, FOOT_SPEED_MODIFIER_ID, 0.0);
        set(player, EntityAttributes.GENERIC_JUMP_STRENGTH, LEG_JUMP_MODIFIER_ID, 0.0);
        EntityAttributeInstance max = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        if (max != null && max.hasModifier(STOMACH_STAMINA_MODIFIER_ID)) {
            setStamina(player, PlayerStaminaComponent.KEY.get(player), 0.0);
        }
    }

    /**
     * The slower regeneration of a destroyed stomach, from {@code mixin.health.PlayerEntityDestroyedStomachStaminaMixin}
     * at the end of {@code tickMovement}: the stamina gained since {@code previousSprintingTicks} (read before Wathe's
     * sprint tick) is scaled by {@link BodyConditionRules#regeneratedStamina}. Nothing for a player the pool does not
     * cover, sedated, with a stomach that still works, or with infinite stamina.
     * 胃部损毁时更慢的体力恢复，由 {@code mixin.health.PlayerEntityDestroyedStomachStaminaMixin} 在 {@code tickMovement} 末尾
     * 调用：自 {@code previousSprintingTicks}（在 Wathe 疾跑刻之前读取）以来获得的体力按 {@link BodyConditionRules#regeneratedStamina}
     * 缩放。血量池不覆盖的玩家、镇静中、胃部完好或体力无限时不做任何事。
     */
    public static void slowStaminaRegeneration(ServerPlayerEntity player, float previousSprintingTicks) {
        if (!BodyDamageService.applies(player) || BodyConditions.isSedated(player)
                || !BodyConditions.isStomachDestroyed(player)) {
            return;
        }
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        if (stamina.isInfiniteStamina()) {
            return;
        }
        float now = stamina.getSprintingTicks();
        float slowed = BodyConditionRules.regeneratedStamina(previousSprintingTicks, now);
        if (slowed != now) {
            stamina.setSprintingTicks(slowed);
        }
    }

    /** A fractured or destroyed leg. / 骨折或损毁的腿。 */
    private static boolean hasStrainedLeg(BodyConditionComponent condition, BodyHealthComponent body) {
        for (BodyPart leg : LEGS) {
            if (body.health(leg) <= 0 || condition.isFractured(leg)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The sedated sprint's strain of the legs, both read before the first: {@code points} contained on a fractured
     * leg; on a destroyed one (fractured or not) the same points overflow to every part that still has health, by the
     * pool's own rule for damage on a part at zero ({@link BodyDamageRules#apply}, unarmoured), dealt as condition
     * damage (no rule asked, no wound, vanilla's hurt shown; a lethal pool kills as any strain does).
     * 镇静疾跑对双腿的劳损，两条腿的状态都在第一次劳损之前读取：骨折的腿受到 {@code points} 点受限伤害；损毁的腿（无论是否骨折）把
     * 同样的点数按血量池对落在已归零部位上的伤害的规则（{@link BodyDamageRules#apply}，不计护甲）溢出到所有仍有血量的部位，以伤病
     * 状态伤害的方式造成（不询问规则、不算伤口、表现原版受击；血量池致死时与任何劳损一样击杀）。
     */
    private static void strainLegs(ServerPlayerEntity player, BodyConditionComponent condition,
                                   BodyHealthComponent body, int points) {
        boolean[] destroyed = new boolean[LEGS.length];
        boolean[] fractured = new boolean[LEGS.length];
        for (int i = 0; i < LEGS.length; i++) {
            destroyed[i] = body.health(LEGS[i]) <= 0;
            fractured[i] = condition.isFractured(LEGS[i]);
        }
        for (int i = 0; i < LEGS.length; i++) {
            if (destroyed[i]) {
                overflowFromDestroyed(player, body, LEGS[i], points);
            } else if (fractured[i]) {
                BodyConditions.strain(player, LEGS[i], points);
            }
        }
    }

    /**
     * {@code points} landing on the destroyed {@code part}: where the pool would send them (every part that still has
     * health, by its maximum), as condition damage. / 落在已损毁的 {@code part} 上的 {@code points}：按血量池会送去的位置（所有
     * 仍有血量的部位，按其上限）以伤病状态伤害造成。
     */
    private static void overflowFromDestroyed(ServerPlayerEntity player, BodyHealthComponent body, BodyPart part,
                                              int points) {
        if (!BodyDamageService.applies(player)) {
            return;
        }
        int[] before = body.snapshot();
        int[] after = before.clone();
        float[] unarmoured = new float[before.length];
        Arrays.fill(unarmoured, 1.0F);
        BodyDamageRules.apply(after, body.maxSnapshot(), EnumSet.of(part), points, unarmoured);
        int[] spread = new int[before.length];
        boolean any = false;
        for (int i = 0; i < before.length; i++) {
            spread[i] = Math.max(0, before[i] - after[i]);
            any |= spread[i] > 0;
        }
        if (any) {
            BodyDamageService.damageByCondition(player, spread, null, GameConstants.DeathReasons.GENERIC);
        }
    }

    private static boolean hasFractured(BodyConditionComponent condition, BodyPart[] parts) {
        for (BodyPart part : parts) {
            if (condition.isFractured(part)) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code points} on each fractured part of {@code parts}, contained; the fractures are read before the first
     * strain. / 对 {@code parts} 中每个骨折的部位造成 {@code points} 点受限伤害；骨折状态在第一次劳损之前读取。
     */
    private static void strainFractured(ServerPlayerEntity player, BodyConditionComponent condition, BodyPart[] parts,
                                        int points) {
        boolean[] fractured = new boolean[parts.length];
        for (int i = 0; i < parts.length; i++) {
            fractured[i] = condition.isFractured(parts[i]);
        }
        for (int i = 0; i < parts.length; i++) {
            if (fractured[i]) {
                BodyConditions.strain(player, parts[i], points);
            }
        }
    }

    /**
     * The stamina modifier, then Wathe's stamina state synced so the bar shows the new maximum at once (Wathe clamps
     * the stamina left to a lowered maximum in its next sprint tick). / 体力修饰符，随后同步 Wathe 的体力状态，使体力条立即
     * 显示新上限（上限降低时，Wathe 在下一个疾跑刻把剩余体力限制到新上限）。
     */
    private static void setStamina(ServerPlayerEntity player, PlayerStaminaComponent stamina, double value) {
        if (set(player, WatheAttributes.MAX_SPRINT_TIME, STOMACH_STAMINA_MODIFIER_ID, value)) {
            stamina.sync();
        }
    }

    /**
     * Makes the {@code ADD_MULTIPLIED_TOTAL} modifier {@code id} on {@code attribute} equal {@code value} (0: absent);
     * returns whether anything changed. / 使 {@code attribute} 上 id 为 {@code id} 的 {@code ADD_MULTIPLIED_TOTAL} 修饰符等于
     * {@code value}（0 表示不存在）；返回是否有变化。
     */
    private static boolean set(ServerPlayerEntity player, RegistryEntry<EntityAttribute> attribute, Identifier id,
                               double value) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) {
            return false;
        }
        EntityAttributeModifier current = instance.getModifier(id);
        if (value == 0.0) {
            if (current == null) {
                return false;
            }
            instance.removeModifier(id);
            return true;
        }
        if (current != null && current.value() == value
                && current.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
            return false;
        }
        if (current != null) {
            instance.removeModifier(id);
        }
        instance.addTemporaryModifier(new EntityAttributeModifier(id, value,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        return true;
    }
}
