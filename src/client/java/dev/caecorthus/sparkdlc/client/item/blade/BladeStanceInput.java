package dev.caecorthus.sparkdlc.client.item.blade;

import dev.caecorthus.sparkdlc.client.mixin.input.SelectedSlotFlushInvoker;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

/**
 * The attack key of a raised blade (client intent only; the server validates every stab and drops, without an
 * answer, any it does not accept). While the main-hand blade is raised ({@link BladeStanceClient#isRaisedWith}), a
 * press of the attack key that finds a target is a stab: the weapon's own stab packet is sent
 * ({@link BladeClientStabs}), the hand swings, and vanilla's attack for that press is swallowed, so the plain click
 * does not land as well. One stab per press: the edge is the key's {@code wasPressed()} read in
 * {@code MinecraftClient.handleInputEvents}, which also runs while the use key still holds the blade up (vanilla
 * drains attack presses during an item use and never calls {@code doAttack}), and which no attack cooldown gates. A
 * held attack key repeats nothing.
 *
 * <p>Everything else stays vanilla's: a press with no target in reach (a miss swings as it always did), a press with
 * the blade cooling down or with the holder's weapon action blocked, and every press while the blade is not raised,
 * which with health mode off is every press.</p>
 *
 * 举起的刀的攻击键（仅为客户端意图；服务端复核每一刺，对不接受的刺击无声丢弃）。主手的刀已举起时
 * （{@link BladeStanceClient#isRaisedWith}），找到目标的一次攻击键按下就是一次刺击：发送武器自身的刺击数据包
 * （{@link BladeClientStabs}）、挥手，并吞掉原版对这次按下的攻击，因此不会再额外落下一次普通左键。每次按下只刺一次：按下沿取自
 * {@code MinecraftClient.handleInputEvents} 中对该键 {@code wasPressed()} 的读取——使用键仍把刀举着时它同样会执行（原版在物品使用
 * 期间会取走攻击按键而不调用 {@code doAttack}），并且不受任何攻击冷却限制。按住攻击键不会重复任何动作。
 *
 * <p>其余一切仍归原版：距离内没有目标的按下（挥空与以往一样挥手）、刀在冷却中或持有者武器动作被禁用时的按下，以及刀未举起时
 * 的每一次按下——血量模式关闭时即所有按下。</p>
 */
public final class BladeStanceInput {
    /**
     * The attack press read last was a stab: vanilla's {@code doAttack} for it answers "nothing". Cleared by that
     * {@code doAttack}, and by the next read of the key otherwise (during an item use vanilla calls no
     * {@code doAttack}; another mixin may cancel it first).
     * 最近一次读到的攻击按下是一次刺击：原版为它执行的 {@code doAttack} 以“什么都没做”作答。由该次 {@code doAttack} 清除，否则由
     * 下一次对该键的读取清除（物品使用期间原版不会调用 {@code doAttack}；也可能有其他 mixin 先行取消）。
     */
    private static boolean swallowAttack;

    private BladeStanceInput() {
    }

    /**
     * Every {@code wasPressed()} read of the attack key in {@code handleInputEvents}, with its answer.
     * {@code handleInputEvents} 中对攻击键的每一次 {@code wasPressed()} 读取及其结果。
     */
    public static void onAttackKeyRead(MinecraftClient client, boolean pressed) {
        swallowAttack = pressed && stab(client);
    }

    /**
     * {@code doAttack} HEAD: whether this attack belongs to a press that already stabbed.
     * {@code doAttack} HEAD：这次攻击是否属于一次已经刺出的按下。
     */
    public static boolean swallowsAttack() {
        boolean swallow = swallowAttack;
        swallowAttack = false;
        return swallow;
    }

    private static boolean stab(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) {
            return false;
        }
        ItemStack blade = player.getMainHandStack();
        // The stack test is first: with any other item in hand, and so on almost every press, nothing else is read.
        // 先判断物品：手持其他任何物品时（也就是几乎每一次按下）不再读取别的状态。
        BladeProfile profile = BladeProfiles.of(blade);
        if (profile == null) {
            return false;
        }
        BladeClientStabs.Stab weapon = BladeClientStabs.of(profile);
        if (weapon == null || !BladeClientRules.stabsOnClick(
                BladeStanceClient.isRaised(player),
                player.isSpectator(),
                player.getItemCooldownManager().isCoolingDown(blade.getItem()),
                SparkTraitsApi.blocksWeaponAction(player, blade))) {
            return false;
        }
        // A hotbar key drained earlier in this handleInputEvents has changed only the client's slot so far; the
        // server reads the main hand, so the slot goes first (SelectedSlotFlushInvoker).
        // 本次 handleInputEvents 中先前取走的快捷栏按键此时只改变了客户端的栏位；服务端要读取主手，因此先同步栏位
        // （SelectedSlotFlushInvoker）。
        ((SelectedSlotFlushInvoker) client.interactionManager).sparkdlc$flushSelectedSlot();
        if (!weapon.stab(player, blade)) {
            return false;
        }
        player.swingHand(Hand.MAIN_HAND);
        return true;
    }
}
