package dev.caecorthus.sparkdlc.client.item.blade;

import dev.caecorthus.sparkdlc.client.mixin.input.SelectedSlotFlushInvoker;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

/**
 * The attack key of a raised blade (client intent only; the server validates every stab and drops, without an
 * answer, any it does not accept). While a blade is raised ({@link BladeStanceClient#raisedBlade}: the one in the
 * hand the mechanic reads, main or off, owner 2026-12-01), a press of the attack key belongs to the blade: the hand
 * holding it swings and vanilla's attack for that press is swallowed, so no plain click lands as well. With a target in reach the weapon's own stab packet is sent
 * ({@link BladeClientStabs}); with none the press is a pure miss, and nothing is sent but the swing. One stab per press: the edge is the key's {@code wasPressed()} read in
 * {@code MinecraftClient.handleInputEvents}, which also runs while the use key still holds the blade up (vanilla
 * drains attack presses during an item use and never calls {@code doAttack}), and which no attack cooldown gates. A
 * held attack key repeats nothing.
 *
 * <p>The off hand (owner 2026-12-01, the main hand wins): a press an off-hand raised blade would take goes to the
 * main-hand item alone when that item handles the attack key itself, with no stab and no off-hand swing; the stance
 * stays up, so with a plain main hand again the off-hand blade stabs. Such items are found the way they claim the
 * press, not by a list: each cancels vanilla's {@code doAttack} at HEAD for its own main-hand item (the launchers,
 * AXMC, M16A4, M32A1, Gohei, the Accountant's passbook, the Timekeeper's watch, the Death Ray, and any later one on the
 * same scheme). So outside an item use the off-hand stab is not taken at the read but in {@code doAttack}'s body, at
 * its first instruction, which runs only when no HEAD hook cancelled the call ({@link #stabsAtAttackBody}). A main-hand
 * item that rides on vanilla's own attack (a bat, the lightsaber, any melee weapon) claims nothing there, and the
 * raised off-hand blade takes that press. During an item use vanilla calls no {@code doAttack}, so there is nothing to
 * ask: the off-hand blade stabs at the read only over an empty main hand ({@code BladeClientRules.offHandPress}).</p>
 *
 * <p>Everything else stays vanilla's: a press with
 * the blade cooling down or with the holder's weapon action blocked, and every press while the blade is not raised,
 * which with health mode off is every press.</p>
 *
 * 举起的刀的攻击键（仅为客户端意图；服务端复核每一刺，对不接受的刺击无声丢弃）。刀已举起时
 * （{@link BladeStanceClient#raisedBlade}：机制读取的那只手中的刀，主手或副手，所有者 2026-12-01），攻击键的一次按下归刀所有：
 * 持刀的那只手挥动，并吞掉原版对这次按下的攻击，因此不会再额外落下一次普通左键。距离内有目标时发送武器自身的刺击数据包（{@link BladeClientStabs}）；没有目标时是一次纯粹的挥空，除挥手外
 * 不发送任何东西。每次按下只刺一次：按下沿取自
 * {@code MinecraftClient.handleInputEvents} 中对该键 {@code wasPressed()} 的读取——使用键仍把刀举着时它同样会执行（原版在物品使用
 * 期间会取走攻击按键而不调用 {@code doAttack}），并且不受任何攻击冷却限制。按住攻击键不会重复任何动作。
 *
 * <p>副手（所有者 2026-12-01，主手优先）：副手举起的刀本会占用的一次按下，若主手物品自行处理攻击键，则只归主手物品，既不刺出
 * 也不挥动副手；架势保持举起，因此主手重新换成普通物品后副手的刀又能刺出。这类物品按它们占用按下的方式识别，而不是靠名单：每一个都
 * 在 HEAD 处为自己的主手物品取消原版的 {@code doAttack}（各炮筒、AXMC、M16A4、M32A1、御币、会计的存折、守时人的怀表、死光，以及
 * 今后按同一方案加入的物品）。因此在物品使用之外，副手的刺击不在读取时进行，而是在 {@code doAttack} 方法体的第一条指令处进行——
 * 只有没有任何 HEAD 钩子取消这次调用时才会执行到那里（{@link #stabsAtAttackBody}）。借用原版自身攻击的主手物品（球棒、光剑、任何
 * 近战武器）在那里不占用任何东西，举起的副手刀会占用这次按下。物品使用期间原版不调用 {@code doAttack}，无从询问：副手的刀只有在
 * 主手为空时才在读取时刺出（{@code BladeClientRules.offHandPress}）。</p>
 *
 * <p>其余一切仍归原版：刀在冷却中或持有者武器动作被禁用时的按下，以及刀未举起时
 * 的每一次按下——血量模式关闭时即所有按下。</p>
 */
public final class BladeStanceInput {
    /**
     * The attack press read last was the blade's (a stab or a miss): vanilla's {@code doAttack} for it answers "nothing". Cleared by that
     * {@code doAttack}, and by the next read of the key otherwise (during an item use vanilla calls no
     * {@code doAttack}; another mixin may cancel it first).
     * 最近一次读到的攻击按下归刀所有（刺击或挥空）：原版为它执行的 {@code doAttack} 以“什么都没做”作答。由该次 {@code doAttack} 清除，否则由
     * 下一次对该键的读取清除（物品使用期间原版不会调用 {@code doAttack}；也可能有其他 mixin 先行取消）。
     */
    private static boolean swallowAttack;
    /**
     * The attack press read last is the off-hand blade's unless a main-hand item claims it in {@code doAttack}'s HEAD
     * ({@link #stabsAtAttackBody}). Cleared there, and by the next read of the key otherwise (a claimed
     * {@code doAttack} never reaches its body).
     * 最近一次读到的攻击按下归副手的刀，除非主手物品在 {@code doAttack} 的 HEAD 处占用了它（{@link #stabsAtAttackBody}）。在那里
     * 清除，否则由下一次对该键的读取清除（被占用的 {@code doAttack} 永远到不了方法体）。
     */
    private static boolean offHandUnlessClaimed;

    private BladeStanceInput() {
    }

    /**
     * Every {@code wasPressed()} read of the attack key in {@code handleInputEvents}, with its answer.
     * {@code handleInputEvents} 中对攻击键的每一次 {@code wasPressed()} 读取及其结果。
     */
    public static void onAttackKeyRead(MinecraftClient client, boolean pressed) {
        swallowAttack = false;
        offHandUnlessClaimed = false;
        if (!pressed) {
            return;
        }
        ClientPlayerEntity player = client.player;
        Hand hand = stabbingHand(client);
        if (player == null || hand == null) {
            return;
        }
        if (hand == Hand.MAIN_HAND) {
            swallowAttack = stab(client, hand);
            return;
        }
        switch (BladeClientRules.offHandPress(player.isUsingItem(),
                player.isUsingItem() && player.getActiveHand() == Hand.MAIN_HAND,
                player.getMainHandStack().isEmpty())) {
            case STAB_NOW -> swallowAttack = stab(client, hand);
            case STAB_UNLESS_CLAIMED -> offHandUnlessClaimed = true;
            case MAIN_HAND -> {
            }
        }
    }

    /**
     * {@code doAttack} HEAD: whether this attack belongs to a press the blade already took.
     * {@code doAttack} HEAD：这次攻击是否属于一次已被刀占用的按下。
     */
    public static boolean swallowsAttack() {
        boolean swallow = swallowAttack;
        swallowAttack = false;
        return swallow;
    }

    /**
     * {@code doAttack}'s first body instruction, reached only when no HEAD hook cancelled the call, i.e. when no
     * main-hand item claimed the press: the off-hand blade stabs now, and true makes {@code doAttack} answer
     * "nothing" (no vanilla attack, no miss cooldown) as {@link #swallowsAttack} does for the main hand.
     * {@code doAttack} 方法体的第一条指令，只有在没有任何 HEAD 钩子取消这次调用、即没有主手物品占用这次按下时才会到达：副手的刀
     * 此刻刺出，返回 true 让 {@code doAttack} 以“什么都没做”作答（没有原版攻击、没有挥空冷却），与 {@link #swallowsAttack} 对主手
     * 的处理相同。
     */
    public static boolean stabsAtAttackBody(MinecraftClient client) {
        if (!offHandUnlessClaimed) {
            return false;
        }
        offHandUnlessClaimed = false;
        // Same tick as the read: re-ask, in case something in between changed the hands.
        // 与读取在同一刻：再问一次，以防其间双手发生变化。
        return stabbingHand(client) == Hand.OFF_HAND && stab(client, Hand.OFF_HAND);
    }

    /**
     * The hand whose raised blade a press would stab with, or null when the press stays vanilla's.
     * 一次按下会用哪只手中举起的刀刺出；按下仍归原版时为 null。
     */
    private static @Nullable Hand stabbingHand(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) {
            return null;
        }
        // The hand the mechanic reads: the main hand, or the off hand when only it holds a blade (owner 2026-12-01).
        // 机制读取的那只手：主手，或只有副手持刀时的副手（所有者 2026-12-01）。
        Hand hand = BladeStance.bladeHand(player);
        ItemStack blade = player.getStackInHand(hand);
        // The stack test is first: with any other item in hand, and so on almost every press, nothing else is read.
        // 先判断物品：手持其他任何物品时（也就是几乎每一次按下）不再读取别的状态。
        BladeProfile profile = BladeProfiles.of(blade);
        if (profile == null) {
            return null;
        }
        BladeClientStabs.Stab weapon = BladeClientStabs.of(profile);
        return weapon != null && BladeClientRules.stabsOnClick(
                BladeStanceClient.isRaised(player),
                player.isSpectator(),
                player.getItemCooldownManager().isCoolingDown(blade.getItem()),
                SparkTraitsApi.blocksWeaponAction(player, blade)) ? hand : null;
    }

    private static boolean stab(MinecraftClient client, Hand hand) {
        ClientPlayerEntity player = client.player;
        ItemStack blade = player.getStackInHand(hand);
        BladeClientStabs.Stab weapon = BladeClientStabs.of(BladeProfiles.of(blade));
        // A hotbar key drained earlier in this handleInputEvents has changed only the client's slot so far; the
        // server reads both hands (BladeStance.bladeHand), so the slot goes first (SelectedSlotFlushInvoker).
        // 本次 handleInputEvents 中先前取走的快捷栏按键此时只改变了客户端的栏位；服务端要读取双手（BladeStance.bladeHand），
        // 因此先同步栏位（SelectedSlotFlushInvoker）。
        ((SelectedSlotFlushInvoker) client.interactionManager).sparkdlc$flushSelectedSlot();
        // With or without a target the press belongs to the blade: a miss swings and sends nothing else (owner
        // 2026-11-30), so vanilla never lands a plain click on a player the blade's own targeting left out.
        // 无论有没有目标，这次按下都归刀：挥空只挥手、不再发送别的东西（所有者 2026-11-30），因此原版不会对刀自身选目标时
        // 排除的玩家落下一次普通左键。
        weapon.stab(player, blade);
        player.swingHand(hand);
        return true;
    }
}
