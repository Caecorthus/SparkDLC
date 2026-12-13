/*
 * Derived from StarRailExpress DecreeLivingMixin, DecreePlayerActionsMixin and DecreeServerPlayerMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The rules of the six decrees that bind a player's body and hands: 禁止移动 (no jump; its Slowness IV is
 * {@link DecreeEffects}), 禁止疾跑, 禁止盲视 (no new Blindness or Darkness), 禁止切换物品, 禁止打开背包 and 禁止发言. Each
 * answer reads {@link Decrees#isRestricted} only, never a role, so it is the same on the server and on the bound
 * player's own client; the mixins in {@code mixin.role.civilian.decreemage} and
 * {@code client.mixin.role.civilian.decreemage} only forward here.
 *
 * <p>What "switching the held item" (禁止切换物品) covers: choosing another hotbar slot, pick-item, the off-hand swap,
 * dropping the held item, and every container click that could change what the main or the off hand holds (see
 * {@link #refusesClick}). A selection another feature forces from the server (the Barbarian's berserk hand, the Serial
 * Killer's pistol lock, the Jester's bat) is not the player's switch and is never refused.</p>
 *
 * 约束玩家身体与双手的六条律令的规则：“禁止移动”（不能跳跃；其缓慢 IV 见 {@link DecreeEffects}）、“禁止疾跑”、“禁止盲视”
 * （不再获得新的失明或黑暗）、“禁止切换物品”、“禁止打开背包”与“禁止发言”。每个答案只读取 {@link Decrees#isRestricted}，从不读取职业，
 * 因此在服务端与被约束玩家自己的客户端上相同；{@code mixin.role.civilian.decreemage} 与
 * {@code client.mixin.role.civilian.decreemage} 中的 mixin 只负责转发到这里。
 *
 * <p>“切换手持物品”（禁止切换物品）包括：选择另一个快捷栏槽位、选取物品、换手、丢弃手持物品，以及一切可能改变主手或副手物品的容器点击
 * （见 {@link #refusesClick}）。其他功能由服务端强制的选槽（野人狂暴的手、连环杀手的手枪锁、小丑的球棒）不是玩家自己的切换，永不拒绝。</p>
 */
public final class DecreeHands {
    private DecreeHands() {
    }

    /** Both sides. 禁止移动: the player's {@code jump()} does nothing. / 两端通用。“禁止移动”：玩家的 {@code jump()} 无效。 */
    public static boolean refusesJump(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.MOVEMENT);
    }

    /** Both sides. 禁止疾跑: a sprint neither starts nor goes on. / 两端通用。“禁止疾跑”：疾跑既不能开始也不能继续。 */
    public static boolean refusesSprint(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.SPRINT);
    }

    /**
     * Both sides. 禁止盲视: a new Blindness or Darkness does not land on the bound player, whatever gives it
     * (禁止光明 included; {@link DecreeEffects} takes no lease of the two for such a player and clears what was there).
     * A source that gives the effect once loses it for good; one that gives it again and again has it back the
     * moment the player is free.
     * 两端通用。“禁止盲视”：新的失明或黑暗不会落到被约束的玩家身上，无论来源（包括“禁止光明”；{@link DecreeEffects} 不会为这样的玩家
     * 租用这两种效果，并清除已有的）。只给予一次的来源就此失去该效果；反复给予的来源在玩家解除约束的那一刻即恢复。
     */
    public static boolean refusesEffect(@Nullable PlayerEntity player, @Nullable StatusEffectInstance effect) {
        return effect != null
                && (effect.equals(StatusEffects.BLINDNESS) || effect.equals(StatusEffects.DARKNESS))
                && Decrees.isRestricted(player, Decree.BLINDNESS);
    }

    /**
     * Both sides. 禁止光明 also takes instinct away from those it binds, for as long as they are bound (owner
     * 2026-12-12: "律令法师禁止光明加个禁用本能的效果"); its caster is never bound, so keeps his. An overlapping 禁止盲视
     * lifts the Blindness and Darkness only, not this. Read by {@code WatheClientDecreeInstinctGateMixin}, which wraps
     * Wathe's two keyed instinct gates like the Barbarian's smoke; keyless outlines (a domain's own caster outline
     * included) stay.
     * 两端通用。“禁止光明”在约束期间同时取消被约束者的本能（所有者 2026-12-12：「律令法师禁止光明加个禁用本能的效果」）；施法者从不被
     * 约束，保留本能。重叠的“禁止盲视”只解除失明与黑暗，不解除这一点。由 {@code WatheClientDecreeInstinctGateMixin} 读取，它与野人烟雾
     * 一样包装 Wathe 的两个按键本能入口；无需按键的描边（包括领域施法者自身的描边）保持不变。
     */
    public static boolean blocksInstinct(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.LIGHT);
    }

    /** Both sides. 禁止切换物品. / 两端通用。“禁止切换物品”。 */
    public static boolean locksHands(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.HOTBAR);
    }

    /**
     * Both sides. Whether the player's own request to select hotbar slot {@code slot} is refused. A request for the
     * slot already selected is not one: a client answers a server-forced selection with exactly that packet.
     * 两端通用。玩家自己选择快捷栏槽位 {@code slot} 的请求是否被拒绝。请求当前已选中的槽位不算：客户端正是用这样的数据包回应服务端
     * 强制的选槽。
     */
    public static boolean refusesSelect(@Nullable PlayerEntity player, int slot) {
        return player != null && slot != player.getInventory().selectedSlot && locksHands(player);
    }

    /** Both sides. 禁止打开背包: no inventory, no container. / 两端通用。“禁止打开背包”：不能打开背包与任何容器。 */
    public static boolean locksInventory(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.INVENTORY);
    }

    /**
     * Both sides. Whether a click in {@code handler} is refused: every click under 禁止打开背包; under 禁止切换物品 a
     * click on the selected hotbar slot or the off-hand slot of the player's own inventory, a number-key or off-hand
     * swap ({@code SWAP}), and the two clicks that move stacks to or from slots the click does not name
     * ({@code QUICK_MOVE}, {@code PICKUP_ALL}), since either may fill or empty the hand.
     * 两端通用。在 {@code handler} 中的一次点击是否被拒绝：“禁止打开背包”下的所有点击；“禁止切换物品”下，对玩家自己背包中当前选中的
     * 快捷栏槽位或副手槽位的点击、数字键或副手交换（{@code SWAP}），以及两种会在未点名的槽位之间移动物品的点击（{@code QUICK_MOVE}、
     * {@code PICKUP_ALL}），因为它们都可能填满或清空手中的物品。
     */
    public static boolean refusesClick(@Nullable PlayerEntity player, @Nullable ScreenHandler handler, int slotIndex,
                                       SlotActionType action) {
        if (player == null || Decrees.domainsAround(player).isEmpty()) {
            return false;
        }
        if (locksInventory(player)) {
            return true;
        }
        if (!locksHands(player)) {
            return false;
        }
        if (action == SlotActionType.SWAP || action == SlotActionType.QUICK_MOVE
                || action == SlotActionType.PICKUP_ALL) {
            return true;
        }
        if (handler == null || slotIndex < 0 || slotIndex >= handler.slots.size()) {
            return false;
        }
        Slot slot = handler.getSlot(slotIndex);
        PlayerInventory inventory = player.getInventory();
        return slot.inventory == inventory
                && (slot.getIndex() == inventory.selectedSlot || slot.getIndex() == PlayerInventory.OFF_HAND_SLOT);
    }

    /**
     * Both sides, any thread (the voice chat thread asks it): 禁止发言 silences the player's microphone, text chat,
     * message commands and tablet chat; they still hear and read everything.
     * 两端通用，任意线程（语音线程会调用）：“禁止发言”使玩家的麦克风、文字聊天、消息指令与平板聊天静默；仍能听到并看到一切。
     */
    public static boolean isSilenced(@Nullable PlayerEntity player) {
        return Decrees.isRestricted(player, Decree.SPEECH);
    }

    /**
     * Server thread only: {@link #isSilenced}, telling the player so when it refuses. For the text channels.
     * 仅服务端线程：{@link #isSilenced}，拒绝时提示玩家。用于文字渠道。
     */
    public static boolean refusesText(@Nullable ServerPlayerEntity player) {
        if (!isSilenced(player)) {
            return false;
        }
        Decrees.notifyBlocked(player);
        return true;
    }

    /**
     * Server only, from the end-of-tick pass of {@code DecreeDomainService} over a player in a domain: 禁止打开背包
     * closes a container that was open when the decree began (the player's own inventory has no server-side screen;
     * its client closes it and the close packet puts a stack on the cursor back).
     * 仅服务端，由 {@code DecreeDomainService} 的刻末遍历对身处领域的玩家调用：“禁止打开背包”关闭律令开始时已打开的容器（玩家自己的
     * 背包在服务端没有界面；由其客户端关闭，关闭数据包会把光标上的物品放回）。
     */
    static void tickBound(ServerPlayerEntity player) {
        if (player.currentScreenHandler != player.playerScreenHandler && locksInventory(player)) {
            player.closeHandledScreen();
        }
    }
}
