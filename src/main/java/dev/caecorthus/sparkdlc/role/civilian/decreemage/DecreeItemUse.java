/*
 * Derived from StarRailExpress DecreeService (blocksUse and its UseItem / UseBlock / UseEntity / AttackEntity
 * listeners), DecreeAttackMixin and DecreePlayerActionsMixin (handleUseItem, handleUseItemOn) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.medical.MedicalSessions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import org.jetbrains.annotations.Nullable;

/**
 * 禁止使用物品, 禁止使用枪械 and 禁止使用刀具: one predicate, {@link #blocks}, on every path an item is used through.
 * It reads where the player stands (the owner-synced domains) and the stack, never a role, so it answers the same on
 * the server and on the bound player's own client, where a refusal means that no packet is sent.
 * <ol>
 *     <li><b>Vanilla interactions</b> ({@link #register}, phase {@link #PHASE} ordered before the default one, so the
 *     listeners decide before every listener that acts inside the callback; a player no decree binds always gets
 *     PASS, so nothing else moves): item use, block use and entity use FAIL for a blocked stack in that hand, an
 *     attack FAILs for a blocked main-hand stack. Bare hands are never blocked: doors, buttons and punches stay.</li>
 *     <li><b>Weapon actions</b>: the predicate is registered with {@code SparkTraitsApi.registerWeaponActionBlock}, so
 *     every weapon path of the mod that asks {@code SparkTraitsApi.blocksWeaponAction} (its stabs, shots, throws and
 *     their client predictions) obeys it; the receivers of Wathe's gun and knife packets and of NoellesRoles' Demon
 *     Hunter shot ask the same list.</li>
 *     <li><b>A use already running</b> when the decree arrives is ended on the next server tick without its release
 *     ({@code clearActiveItem}: a raised knife does not stab, a drawn bow does not shoot, a pulled M67 is cancelled by
 *     its own upkeep), and a medical treatment from the inventory is interrupted under 禁止使用物品.</li>
 * </ol>
 * Not an item use: buying (shops, the vending machine), selecting a slot, dropping, and what an item does by being
 * carried or worn.
 *
 * “禁止使用物品”“禁止使用枪械”“禁止使用刀具”：一个谓词 {@link #blocks}，接在物品被使用的每条路径上。它读取玩家所处位置（同步给本人的
 * 领域）与物品堆，从不读取职业，因此服务端与被约束玩家自己的客户端答案相同；在客户端，拒绝即不发送数据包。（1）原版交互
 * （{@link #register}，阶段 {@link #PHASE} 排在默认阶段之前，先于所有在回调内直接行动的监听器做出决定；未被任何律令约束的玩家始终
 * 得到 PASS，因此其他一切不变）：该手中的物品堆被禁止时，使用物品、使用方块、使用实体返回 FAIL；主手物品堆被禁止时攻击返回 FAIL。
 * 空手永不被禁止：开门、按按钮与挥拳照常。（2）武器动作：谓词经 {@code SparkTraitsApi.registerWeaponActionBlock} 登记，因此本模组
 * 所有询问 {@code SparkTraitsApi.blocksWeaponAction} 的武器路径（刺击、射击、投掷及其客户端预测）都服从它；Wathe 枪与刀数据包、
 * NoellesRoles 猎魔人射击的接收器询问同一张表。（3）律令到来时已在进行的使用，在下一个服务端刻被结束且不触发松手
 * （{@code clearActiveItem}：举起的刀不会刺出，拉开的弓不会射出，拔了环的 M67 由其自身的维持逻辑取消）；“禁止使用物品”下，背包中
 * 进行的治疗被打断。不属于使用物品：购买（商店、售货机）、切换栏位、丢弃，以及物品因被携带或穿戴而生效的部分。
 */
public final class DecreeItemUse {
    /** The guards' event phase, before {@link Event#DEFAULT_PHASE}. / 守卫所在的事件阶段，排在默认阶段之前。 */
    public static final Identifier PHASE = SparkDLC.id("decree_item_use");

    private static boolean registered;

    private DecreeItemUse() {
    }

    /**
     * Both sides, cheap, no side effect: whether a decree forbids {@code player} to act with {@code stack}. 禁止使用物品
     * forbids every non-empty stack, 禁止使用枪械 a gun, 禁止使用刀具 a knife ({@link DecreeWeapons}). An empty stack
     * (bare hands) is never forbidden.
     * 两端通用，廉价、无副作用：是否有律令禁止 {@code player} 用 {@code stack} 行动。“禁止使用物品”禁止任何非空物品堆，“禁止使用
     * 枪械”禁止枪，“禁止使用刀具”禁止刀（{@link DecreeWeapons}）。空物品堆（空手）永不被禁止。
     */
    public static boolean blocks(@Nullable PlayerEntity player, @Nullable ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty() || Decrees.domainsAround(player).isEmpty()) {
            return false;
        }
        return Decrees.isRestricted(player, Decree.ITEM_USE)
                || Decrees.isRestricted(player, Decree.GUN) && DecreeWeapons.isGun(stack)
                || Decrees.isRestricted(player, Decree.KNIFE) && DecreeWeapons.isKnife(stack);
    }

    /**
     * Server only, where an action is turned down: {@link #blocks}, and the player is told (rate-limited). For the
     * receiver of an item action that has a packet of its own.
     * 仅服务端，用在拒绝动作之处：即 {@link #blocks}，并提示玩家（限频）。供拥有自己数据包的物品动作接收器使用。
     */
    public static boolean refuses(@Nullable ServerPlayerEntity player, @Nullable ItemStack stack) {
        if (!blocks(player, stack)) {
            return false;
        }
        Decrees.notifyBlocked(player);
        return true;
    }

    /** Called once by the role's hub, on both sides. / 由职业的注册中心在两端各调用一次。 */
    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Every weapon path of the mod, on both sides; the notice is for the packet receivers that refuse.
        // 本模组的每条武器路径，两端一致；提示用于拒绝动作的数据包接收器。
        SparkTraitsApi.registerWeaponActionBlock(DecreeItemUse::blocks, Decrees::notifyBlocked);

        UseItemCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        UseItemCallback.EVENT.register(PHASE, (player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            return refusal(player, stack) ? TypedActionResult.fail(stack) : TypedActionResult.pass(stack);
        });
        UseBlockCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(PHASE, (player, world, hand, hit) ->
                refusal(player, player.getStackInHand(hand)) ? ActionResult.FAIL : ActionResult.PASS);
        UseEntityCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(PHASE, (player, world, hand, entity, hit) ->
                refusal(player, player.getStackInHand(hand)) ? ActionResult.FAIL : ActionResult.PASS);
        // Attacks always come from the main hand. / 攻击始终来自主手。
        AttackEntityCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(PHASE, (player, world, hand, entity, hit) ->
                refusal(player, player.getMainHandStack()) ? ActionResult.FAIL : ActionResult.PASS);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                endRunningUse(player);
            }
        });
    }

    private static boolean refusal(PlayerEntity player, ItemStack stack) {
        if (!blocks(player, stack)) {
            return false;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            Decrees.notifyBlocked(serverPlayer);
        }
        return true;
    }

    /**
     * Server only, once a server tick for every player: ends a use the decree now forbids, without its release, and a
     * running inventory treatment under 禁止使用物品. The owner's client follows through the synced living flags.
     * 仅服务端，每个服务端刻对每名玩家执行一次：结束律令此刻禁止的使用（不触发松手），并在“禁止使用物品”下打断背包中进行的治疗。
     * 本人的客户端随同步的标志位跟随结束。
     */
    public static void endRunningUse(ServerPlayerEntity player) {
        if (Decrees.domainsAround(player).isEmpty()) {
            return;
        }
        if (player.isUsingItem() && blocks(player, player.getActiveItem())) {
            player.clearActiveItem();
            Decrees.notifyBlocked(player);
        }
        if (MedicalSessions.isRunning(player) && Decrees.isRestricted(player, Decree.ITEM_USE)) {
            MedicalSessions.interrupt(player);
            Decrees.notifyBlocked(player);
        }
    }
}
