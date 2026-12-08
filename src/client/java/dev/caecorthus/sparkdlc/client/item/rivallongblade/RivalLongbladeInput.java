/*
 * Derived from StarRailExpress MinecraftRivalBladeInputMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.rivallongblade;

import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesClashInputC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Hand;

/**
 * The attack and use keys of the Rival Longblade, client side.
 *
 * <ul>
 * <li>In a blade clash (the local player's synced {@code inClash()}, whatever is in hand: the server only holds a
 * clash between two blades) every press of the attack key sends clash input A and every press of the use key input B,
 * and vanilla's attack, item use and block breaking do nothing. Presses are taken where {@code handleInputEvents}
 * reads them, one per press, in both of its branches (an item in use only drains them), so a held key repeats
 * nothing; the server rate-limits.</li>
 * <li>Otherwise, with an awakened blade in the main hand while DUELING, a left click that vanilla will turn into an
 * attack or air swing at attack strength ≥ 0.85 starts the optimistic swing of the step the server will play
 * (its synced next combo step, or the first step once the combo window has run out), and a right click the predicted
 * guard. Both are pictures only: the server's CombatFx and item use decide.</li>
 * </ul>
 *
 * 对立长刀的攻击键与使用键（客户端）。
 *
 * <ul>
 * <li>拼刀中（本机同步的 {@code inClash()}，与手中物品无关：服务端只在两把刀之间维持拼刀）每按一次攻击键发送拼刀输入 A，每按一次
 * 使用键发送输入 B，原版的攻击、物品使用与挖掘都不执行。按键在 {@code handleInputEvents} 读取处取得，每次按下一次，两个分支都会读取
 * （使用物品时只是取走），因此按住不会重复；服务端限速。</li>
 * <li>否则，主手持觉醒长刀且处于决斗中时，原版将化为攻击或空挥、且攻击强度 ≥ 0.85 的左键会开始服务端即将播放那一段的乐观挥刀
 * （其同步的下一连招段；连招窗口已过则为第一段），右键开始预判格挡。两者都只是画面：由服务端的 CombatFx 与物品使用决定。</li>
 * </ul>
 */
public final class RivalLongbladeInput {
    private static final float SWING_MIN_STRENGTH = 0.85F;

    private RivalLongbladeInput() {
    }

    /** Whether the local player is in a clash. / 本机玩家是否处于拼刀。 */
    public static boolean inClash(MinecraftClient client) {
        return client.player != null && RivalLongbladePoses.inClash(client.player);
    }

    /**
     * At a read of a key in {@code handleInputEvents}: a press of the attack or use key in a clash is sent as clash
     * input A or B. 在 {@code handleInputEvents} 读取按键时：拼刀中攻击键或使用键的按下作为拼刀输入 A 或 B 发出。
     */
    public static void onKeyRead(MinecraftClient client, KeyBinding key, boolean pressed) {
        if (!pressed || !inClash(client)) {
            return;
        }
        if (key == client.options.attackKey) {
            ClientPlayNetworking.send(new RivalBladesClashInputC2SPayload(RivalBladesRules.CLASH_INPUT_A));
        } else if (key == client.options.useKey) {
            ClientPlayNetworking.send(new RivalBladesClashInputC2SPayload(RivalBladesRules.CLASH_INPUT_B));
        }
    }

    /**
     * {@code doAttack} HEAD: true swallows the attack (a clash). Otherwise starts the optimistic swing when vanilla is
     * about to swing ({@code attackCooldown}, vanilla's miss penalty, is 0).
     * {@code doAttack} HEAD：返回 true 吞掉攻击（拼刀中）。否则在原版即将挥手时（未处于原版落空惩罚 {@code attackCooldown}）开始乐观挥刀。
     */
    public static boolean onAttack(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return false;
        }
        if (RivalLongbladePoses.inClash(player)) {
            return true;
        }
        if (client.attackCooldown <= 0 && !player.isUsingItem() && !player.isSpectator()
                && RivalLongbladeItem.isAwakened(player.getMainHandStack())
                && RivalDuelWorldComponent.isDueling(player)
                && player.getAttackCooldownProgress(0.5F) >= SWING_MIN_STRENGTH) {
            RivalBladesPlayerComponent combat = RivalBladesPlayerComponent.KEY.getNullable(player);
            long now = player.getWorld().getTime();
            if (combat != null && !combat.staggered(now)) {
                RivalLongbladeAnimations.startOptimisticSwing(player.getUuid(), predictedStep(combat, now));
            }
        }
        return false;
    }

    /**
     * {@code doItemUse} HEAD: true swallows the use (a clash, including vanilla's repeat while the key is held).
     * Otherwise starts the predicted guard.
     * {@code doItemUse} HEAD：返回 true 吞掉使用（拼刀中，包括按住按键时原版的重复使用）。否则开始预判格挡。
     */
    public static boolean onUse(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return false;
        }
        if (RivalLongbladePoses.inClash(player)) {
            return true;
        }
        if (!player.isSpectator() && RivalLongbladePoses.awakenedIn(player, Hand.MAIN_HAND)
                && RivalDuelWorldComponent.isDueling(player)) {
            RivalBladesPlayerComponent combat = RivalBladesPlayerComponent.KEY.getNullable(player);
            long now = player.getWorld().getTime();
            // A press the server would refuse on cooldown raises nothing; it buffers the last few ticks of it and
            // extends an open window.
            // 服务端会因冷却拒绝的按下不抬手；冷却的最后几刻会被缓冲，窗口打开时会延长。
            boolean accepted = combat != null && !combat.staggered(now)
                    && (combat.parrying(now)
                    || now >= combat.parryCooldownUntil() - RivalBladesRules.PARRY_INPUT_BUFFER_TICKS);
            if (accepted) {
                RivalLongbladeAnimations.startPredictedGuard();
            }
        }
        return false;
    }

    /** {@code handleBlockBreaking} HEAD: true cancels it (a clash). / 拼刀中取消挖掘。 */
    public static boolean cancelsBlockBreaking(MinecraftClient client) {
        return inClash(client);
    }

    /**
     * The step the server will play: its synced next step, or the first once the combo window is over (the owner's
     * copy of the component carries both).
     * 服务端即将播放的段：同步的下一段；连招窗口已过则为第一段（本人的组件副本包含两者）。
     */
    private static int predictedStep(RivalBladesPlayerComponent combat, long now) {
        if (now > combat.comboResetAt()) {
            return RivalLongbladeMoves.MOVE_SWEEP;
        }
        return Math.floorMod(combat.comboStep(), RivalBladesRules.COMBO_STEPS);
    }
}
