package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.health.BodyPartStatusLines;
import dev.caecorthus.sparkdlc.client.hud.moodle.Moodle;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Which body-condition effects belong to which body part, for the 装备 panel's portrait (an icon per effect on its
 * part) and the part's tooltip (a line per effect, through {@link BodyPartStatusLines}). Owner decision 2026-12-01:
 * a status shows on the part it concerns, and the states of the whole player sit on the head.
 * <ul>
 * <li>A bleeding part shows the effect of its own bleeding tier
 * ({@link BodyConditions#bleedingTier(PlayerEntity, BodyPart)}; bleeding is per part), so its tooltip line names that
 * part's tier.</li>
 * <li>A fractured limb or foot ({@link BodyConditions#isFractured}) shows {@code broken_bone}, each on its own part. A
 * destroyed limb or foot that is not fractured shows nothing: the portrait already greys it out.</li>
 * <li>The head also shows the states: {@code last_stand}, {@code fear}, {@code bloodlust}, {@code sedation} (the owner
 * named these four), the medical items' {@code vigor} (owner revision 2026-12-01), then {@code pain} and
 * {@code tremor}, which belong to no single part either. The medical items' hidden regeneration fatigue and the
 * vanilla effects are not marks.</li>
 * </ul>
 * Reads only what the client is synced: for the local player its own per-part bleeding tiers, fractures and effects;
 * for another player on a spectator's client (the spectator health card) the bleeding tiers and fractures, and never
 * the states, whose effects vanilla does not send for other players. With health mode off the bleeding and fracture
 * reads answer nothing. Display only.
 * 哪些伤病效果属于哪个部位，供“装备”面板正面像（在所属部位上画每个效果的图标）与部位提示框（经 {@link BodyPartStatusLines}
 * 每个效果一行）使用。所有者决定（2026-12-01）：状态显示在它所涉及的部位上，关于整个人的状态放在头部。
 * <ul>
 * <li>出血部位显示其自身出血等级的效果（{@link BodyConditions#bleedingTier(PlayerEntity, BodyPart)}；出血按部位计），因此其
 * 提示行写出该部位的等级。</li>
 * <li>骨折的肢体或脚（{@link BodyConditions#isFractured}）各自在其部位上显示 {@code broken_bone}。损毁但未骨折的肢体或脚
 * 不显示：正面像已将其置灰。</li>
 * <li>头部另外显示状态：{@code last_stand}、{@code fear}、{@code bloodlust}、{@code sedation}（所有者点名的四个），医疗物品的
 * {@code vigor}（所有者修订 2026-12-01），然后是同样不属于单一部位的 {@code pain} 与 {@code tremor}。医疗物品隐藏的再生疲劳与
 * 原版效果不作为标记。</li>
 * </ul>
 * 只读取同步给本客户端的内容：对本地玩家为其自己各部位的出血等级、骨折与效果；对旁观者客户端上的其他玩家（旁观者血量卡）为出血等级
 * 与骨折，而从不包括各状态，因为原版不会发送其他玩家的效果。血量模式关闭时出血与骨折的读取不返回任何内容。仅用于展示。
 */
public final class BodyConditionMarks {
    private static final BodyPart[] PARTS = BodyPart.values();
    private static boolean registered;

    private BodyConditionMarks() {
    }

    /** Adds the tooltip lines (from {@link BodyConditionClient}). / 注册提示框状态行（由 {@link BodyConditionClient} 调用）。 */
    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BodyPartStatusLines.register(BodyConditionMarks::lines);
    }

    /**
     * Count the owner's synced injuries once per part. Different tiers can coexist; even a destroyed limb can still
     * be fractured. The sync carries no wound ages, so these badges have no countdown.
     * 逐部位统计本人同步到的伤情。不同出血档位可并存，肢体损毁后仍可骨折。同步数据不含伤口时长，故不显示倒计时。
     */
    public static void addMoodles(PlayerEntity player, List<Moodle> moodles) {
        if (!BodyConditions.applies(player)) {
            return;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        int[] bleeding = new int[BodyConditionRules.MAX_BLEEDING_TIER + 1];
        int fractures = 0;
        for (BodyPart part : PARTS) {
            bleeding[condition.bleedingTier(part)]++;
            if (condition.isFractured(part)) {
                fractures++;
            }
        }
        for (int tier = 1; tier < bleeding.length; tier++) {
            if (bleeding[tier] > 0) {
                moodles.add(Moodle.injury(BodyConditionEffects.bleeding(tier), tier, bleeding[tier]));
            }
        }
        if (fractures > 0) {
            moodles.add(Moodle.injury(BodyConditionEffects.brokenBone(), 1, fractures));
        }
    }

    /**
     * The effects shown on {@code part} of {@code player}, in drawing order: the part's bleeding, its fracture, then
     * (head only) the states. / {@code player} 的 {@code part} 上显示的效果，按绘制顺序：该部位的出血、骨折，然后（仅头部）各状态。
     */
    public static List<RegistryEntry<StatusEffect>> on(PlayerEntity player, BodyPart part) {
        List<RegistryEntry<StatusEffect>> marks = new ArrayList<>();
        int tier = BodyConditions.bleedingTier(player, part);
        if (tier > 0) {
            marks.add(BodyConditionEffects.bleeding(tier));
        }
        if (BodyConditions.isFractured(player, part)) {
            marks.add(BodyConditionEffects.brokenBone());
        }
        if (part == BodyPart.HEAD) {
            for (RegistryEntry<StatusEffect> state : List.of(BodyConditionEffects.lastStand(),
                    BodyConditionEffects.fear(), BodyConditionEffects.bloodlust(), BodyConditionEffects.sedation(),
                    MedicalEffects.vigor(), BodyConditionEffects.pain(), BodyConditionEffects.tremor())) {
                if (player.hasStatusEffect(state)) {
                    marks.add(state);
                }
            }
        }
        return marks;
    }

    /**
     * One tooltip line per mark: the effect's name, coloured by its category (harmful {@code ALERT_TEXT}, beneficial
     * {@code READY_TEXT}, neutral {@code ACTIVE_TEXT}), with the time left as vanilla writes it when the effect runs
     * out (the mirror effects never do).
     * 每个标记一行提示：效果名，按类别着色（有害 {@code ALERT_TEXT}、有益 {@code READY_TEXT}、中性 {@code ACTIVE_TEXT}），效果会到期时
     * 按原版格式附上剩余时间（镜像效果永不到期）。
     */
    private static List<Text> lines(PlayerEntity player, BodyPart part) {
        List<RegistryEntry<StatusEffect>> marks = on(player, part);
        if (marks.isEmpty()) {
            return List.of();
        }
        List<Text> lines = new ArrayList<>(marks.size());
        for (RegistryEntry<StatusEffect> effect : marks) {
            MutableText line = Text.translatable(effect.value().getTranslationKey());
            StatusEffectInstance instance = BodyConditionEffects.isInjuryIcon(effect) ? null : player.getStatusEffect(effect);
            if (instance != null && !instance.isInfinite()) {
                line.append(" (").append(StatusEffectUtil.getDurationText(instance, 1.0F,
                        player.getWorld().getTickManager().getTickRate())).append(")");
            }
            int color = switch (effect.value().getCategory()) {
                case HARMFUL -> InventoryCardPaint.ALERT_TEXT;
                case BENEFICIAL -> InventoryCardPaint.READY_TEXT;
                case NEUTRAL -> InventoryCardPaint.ACTIVE_TEXT;
            };
            lines.add(line.withColor(color & 0xFFFFFF));
        }
        return lines;
    }
}
