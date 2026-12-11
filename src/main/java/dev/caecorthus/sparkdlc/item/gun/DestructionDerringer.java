/*
 * Derived from StarRailExpress RevolverItem (getGunTarget, which its DerringerItem shares) and GameMode (killPlayer,
 * the derringer refill) at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * The derringer the Devil's Sister's shop sells (owner 2026-12-11: "对照残月代码修", her derringer must reach 20 blocks
 * and get its round back on a hit or a kill): Wathe's own {@code wathe:derringer}, its model, input path and ammo
 * rule, marked with {@link SparkDlcDataComponents#DESTRUCTION_DERRINGER}. An item of no role: the mark alone decides,
 * for whoever holds the stack; the role only sells it. What the mark changes, both StarRailExpress's derringer:
 * <ul>
 *     <li>the reach, {@link #RANGE} blocks where Wathe's derringer has 7 (StarRailExpress aims its derringer with the
 *     revolver's {@code getTarget(user, GUN, 20f)}). Only the client aim and the crosshair hint know a derringer's
 *     reach; Wathe's receiver accepts any living target under 65 blocks, so the server needs nothing;</li>
 *     <li>the refill on a hit: a shot that reached a player gives the round back unless the shot was voided, so also
 *     when a shield took it or it only wounded (StarRailExpress refills at the entry of its kill procedure, after the
 *     vetoes and before armour and death prevention). The refill on a kill stays Wathe's own, for every derringer.</li>
 * </ul>
 * A miss, and a shot an immunity voids (hers at Remilia or the Maid Sakuya), leave it spent.
 *
 * 恶魔之妹商店出售的德林加（所有者 2026-12-11：“对照残月代码修”，她的德林加必须有 20 格射程，并在命中或击杀时恢复子弹）：就是
 * Wathe 自己的 {@code wathe:derringer}，外观、操作与弹药规则不变，只多一个标记
 * {@link SparkDlcDataComponents#DESTRUCTION_DERRINGER}。不属于任何职业的物品：只看标记，谁持有谁生效；职业只负责出售。标记改变的
 * 两点都来自残月的德林加：射程为 {@link #RANGE} 格（Wathe 的德林加为 7 格；残月的德林加沿用左轮的 20 格瞄准）——只有客户端的瞄准与
 * 准星提示知道德林加的射程，Wathe 的接收器接受 65 格内的任何存活目标，服务端无需改动；命中即补弹——打中玩家的一枪只要没有被判无效就
 * 返还子弹，被护盾接下或只造成伤势时也一样（残月在击杀流程入口补弹，位于各项否决之后、护甲与免死之前）。击杀补弹仍是 Wathe 自己的
 * 规则，对所有德林加生效。打空，以及被免疫判为无效的一枪（她射向蕾米莉亚或女仆长咲夜），不补弹。
 */
public final class DestructionDerringer {
    /** StarRailExpress's gun reach ({@code RevolverItem.getGunTarget}: 20 blocks). / 残月的枪械射程：20 格。 */
    public static final double RANGE = 20.0;
    /** The one tooltip line that tells a marked derringer from a plain one. / 用来区分带标记与普通德林加的那一行提示。 */
    public static final String TOOLTIP_KEY = "item.sparkdlc.destruction_derringer.tooltip";

    private DestructionDerringer() {
    }

    /** A loaded marked derringer, as the shop sells it. / 一把已装填的带标记德林加，即商店出售的样子。 */
    public static ItemStack stack() {
        ItemStack stack = WatheItems.DERRINGER.getDefaultStack();
        stack.set(SparkDlcDataComponents.DESTRUCTION_DERRINGER, true);
        // The name stays Wathe's; the lore line says what differs.
        // 名称保持 Wathe 的；由这一行说明文字讲清区别。
        stack.set(DataComponentTypes.LORE, new LoreComponent(List.of(Text.translatable(TOOLTIP_KEY)
                .styled(style -> style.withItalic(false).withColor(Formatting.GRAY)))));
        return stack;
    }

    /** Reads the stack only, never its holder. / 只读取物品堆，从不读取持有者。 */
    public static boolean is(ItemStack stack) {
        return stack.isOf(WatheItems.DERRINGER)
                && Boolean.TRUE.equals(stack.get(SparkDlcDataComponents.DESTRUCTION_DERRINGER));
    }

    /**
     * The reach of {@code held} before any trait: {@link #RANGE} for a marked derringer, otherwise {@code normal}. The
     * crosshair hint asks this, and the Marksman trait then scales what it is handed.
     * {@code held} 在词条生效之前的射程：带标记的德林加为 {@link #RANGE}，否则为 {@code normal}。准星提示查询它，精确枪手词条随后
     * 按拿到的数值缩放。
     */
    public static double range(ItemStack held, double normal) {
        return is(held) ? RANGE : normal;
    }

    /**
     * The reach {@code user} aims a marked derringer with, the police gun traits included as they apply to every
     * derringer: Niko's fixed range while sneaking, otherwise {@link #RANGE} times the Marksman multiplier. Safe on
     * both sides.
     * {@code user} 用带标记的德林加瞄准时的射程，并按所有德林加通用的方式计入警用枪械词条：潜行时为 Niko 的固定射程，否则为
     * {@link #RANGE} 乘以精确枪手倍率。两端可用。
     */
    public static double aimRange(PlayerEntity user) {
        double niko = SparkTraitsApi.getServerGunTargetRange(user, WatheItems.DERRINGER, RANGE);
        return niko > RANGE ? niko : RANGE * SparkTraitsApi.getMarksmanRangeMultiplier(user);
    }

    /**
     * Whether a shot with this outcome gives the round back: everything but a voided shot (an immunity said it does
     * nothing, or the victim was not there to be hit).
     * 这一结局的射击是否返还子弹：除被判无效（免疫判定它什么都不做，或受害者不在场）之外的一切结局。
     */
    public static boolean refillsOn(AttackOutcome outcome) {
        return outcome != AttackOutcome.VOIDED;
    }

    /**
     * Declares the refill on a Wathe gun shot ({@code mixin.trait.GunShootPayloadMixin}): when {@code gun}, Wathe's
     * {@code mainHandStack} of the shot, is a marked derringer, the shot's final outcome reloads it
     * ({@link #refillsOn}). Told once per shot in both damage modes; a stack Wathe's own kill refill already reloaded
     * is left alone, so the reload sound plays once.
     * 在 Wathe 枪击（{@code mixin.trait.GunShootPayloadMixin}）上声明补弹：{@code gun}（Wathe 本次射击的 {@code mainHandStack}）
     * 是带标记的德林加时，由这一枪的最终结局为它装填（{@link #refillsOn}）。两种伤害模式下每一枪只告知一次；已被 Wathe 自己的击杀
     * 补弹装填过的物品堆不再处理，因此装填音效只播放一次。
     */
    public static void declareHitRefill(BodyHit.Builder shot, ServerPlayerEntity shooter, ItemStack gun) {
        if (!is(gun)) {
            return;
        }
        shot.onOutcome(outcome -> {
            if (refillsOn(outcome)) {
                reload(shooter, gun);
            }
        });
    }

    private static void reload(ServerPlayerEntity shooter, ItemStack gun) {
        if (!Boolean.TRUE.equals(gun.get(WatheDataComponentTypes.USED))) {
            return;
        }
        gun.set(WatheDataComponentTypes.USED, false);
        shooter.playSoundToPlayer(WatheSounds.ITEM_DERRINGER_RELOAD, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }
}
