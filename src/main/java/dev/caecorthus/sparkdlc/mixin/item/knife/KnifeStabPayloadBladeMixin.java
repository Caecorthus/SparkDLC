package dev.caecorthus.sparkdlc.mixin.item.knife;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.OutlawKnifeItem;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe's knife-stab receiver as one attack of the attack core ({@code item.knife.WatheKnife}): the plain path, i.e.
 * every sender whose stab no HEAD takeover handles (the Veteran, the Coroner's instant knife and the Silencer settle
 * theirs in their own services, by the same rules). Wathe's receiver stays the one entry of a stab and everything
 * hooked on it keeps answering; four narrow hooks change what a stab does. Where the pool does not take the stab
 * (health mode off, a victim outside the round, a stand-in target) the blow is Wathe's kill call and the swing is
 * Wathe's, as always.
 * <ol>
 *     <li>HEAD, priority 1500: after the default-1000 handlers (the faction veto, the takeovers, the Knight duel
 *     knife and NoellesRoles' Shadow Jester limits) and the 900 ones (drones, Partygoers, the Otherworld Specter),
 *     before the traits' 2200 guard and the parry behind it. A stab at a player Wathe would accept (not a spectator,
 *     within 3 blocks) whom the pool covers is dropped unless the sender is in the stance, holds the
 *     knife in the hand that stance was raised in (main or off, {@code BladeStance.bladeHand}) off cooldown, has a
 *     stab of the stance's three left and has not stabbed in this server tick. A non-player id (a crow, a puppet, a
 *     device) is left alone.</li>
 *     <li>Wathe's {@code killPlayer} call becomes the blow, struck through the attack core
 *     ({@code WatheKnife.receiverStab}): 7 damage on the body part the stab's ray strikes, and Wathe's kill only when
 *     that leaves the pool lethal; the original call itself where the pool does not take the stab, and for a Raven
 *     Form crow resolved to its owner (the payload's id is then not the victim's).</li>
 *     <li>Wathe's {@code ItemCooldownManager.set} for the knife is skipped after a blow that costs nothing (a wound,
 *     or a blow an immunity voided, in either mode): the cooldown is paid for a lethal blow and for one a shield
 *     absorbed whole (owner, 2026-11-30). A wound pays it if the victim bleeds out of it. The stabbing knife
 *     ({@code WatheKnife.knifeOf}) pays a fixed base before traits, not Wathe's population-adjusted value. The
 *     Outlaw Knife pays its own kill cooldown.</li>
 *     <li>Wathe's {@code swingHand(MAIN_HAND)} swings the hand the stance was raised in for a stab the stance accepted
 *     at the head: an off-hand stab shows an off-hand swing to the other players (owner, 2026-12-01, the blade rule
 *     takes the off hand). Every other stab keeps Wathe's main-hand swing.</li>
 * </ol>
 * Wathe's record, stab sound and swing run for every accepted stab, lethal or not. Class-level {@code remap = false}
 * (Wathe and Fabric members); the vanilla target says {@code remap = true}.
 *
 * 作为攻击核心一次攻击的 Wathe 刀刺接收器（{@code item.knife.WatheKnife}）：普通路径，即刺击未被任何 HEAD 接管处理的发包者
 * （老兵、验尸官瞬发刀与静语者按同样的规则在各自的服务中结算）。Wathe 的接收器仍是刺击的唯一入口，挂在其上的一切照常作答；
 * 这里用四个窄钩子改变一刺的行为。血量池不接下这一刺时（血量模式关闭、受害者不在对局中、替身目标），这一击就是 Wathe 的击杀
 * 调用，挥手也是 Wathe 的，与以往一致。
 * <ol>
 *     <li>HEAD，优先级 1500：位于默认 1000 的处理器（阵营否决、各接管、骑士决斗刀与 NoellesRoles 影子小丑的限制）以及 900 的
 *     处理器（无人机、派对客、里世界幽魂）之后，词条的 2200 守卫及其后的格挡之前。刺向 Wathe 会接受（非旁观者、3 格以内）且被
 *     血量池覆盖的玩家时，除非发包者处于架势、在举起架势的那只手（主手或副手，{@code BladeStance.bladeHand}）中持刀且不在冷却、
 *     架势的三刺尚未用完，并且本服务端刻内尚未刺过，否则丢弃。非玩家 id
 *     （乌鸦、皮套、装置）不作处理。</li>
 *     <li>Wathe 的 {@code killPlayer} 调用变为经攻击核心打出的这一击（{@code WatheKnife.receiverStab}）：对刺击射线击中的部位
 *     造成 7 点伤害，只有当血量池因此致死时才执行 Wathe 的击杀；血量池不接下这一刺时，以及化鸦乌鸦被解析为其主人时（此时数据包的
 *     id 不是受害者的 id），就是原调用本身。</li>
 *     <li>不付出任何代价的一击（未致死的伤害，或两种模式下被免疫判为无效的一击）之后，跳过 Wathe 对小刀的
 *     {@code ItemCooldownManager.set}：冷却是为致命一击以及被护盾整个吸收的一击支付的（所有者，2026-11-30）；伤势在受害者因它
 *     流血而死时支付。出刺的刀（{@code WatheKnife.knifeOf}）在词条修正前按固定值计，不受 Wathe 人数补偿影响；亡命徒之刀
 *     按自身击杀冷却计。</li>
 *     <li>对在开头被架势接受的一刺，Wathe 的 {@code swingHand(MAIN_HAND)} 改为挥动举起架势的那只手：副手的刺击在其他玩家眼中是
 *     副手挥动（所有者，2026-12-01，刀规则接入副手）。其他所有刺击保留 Wathe 的主手挥动。</li>
 * </ol>
 * Wathe 的记录、刺击音效与挥手对每一次被接受的刺击都会执行，无论是否致命。类级 {@code remap = false}（Wathe 与 Fabric 成员）；
 * 原版目标显式声明 {@code remap = true}。
 */
@Mixin(value = KnifeStabPayload.Receiver.class, remap = false, priority = 1500)
public abstract class KnifeStabPayloadBladeMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$dropStabOutsideTheStance(KnifeStabPayload payload, ServerPlayNetworking.Context context,
                                                   CallbackInfo ci, @Share("stabHand") LocalRef<Hand> stabHand) {
        ServerPlayerEntity attacker = context.player();
        if (attacker.isSpectator()
                || !(attacker.getServerWorld().getEntityById(payload.target()) instanceof ServerPlayerEntity victim)
                || victim.isSpectator()
                || victim.distanceTo(attacker) > WatheKnife.REACH) {
            return;
        }
        // Read before the gate: an accepted stab ends the item use, not the hand. / 在关口之前读取：被接受的刺击结束物品使用，不改变手。
        Hand bladeHand = BladeStance.bladeHand(attacker);
        BladeStrike.StabGate gate = WatheKnife.gateStab(attacker, victim);
        if (gate == BladeStrike.StabGate.REFUSED) {
            ci.cancel();
        } else if (gate == BladeStrike.StabGate.TAKEN) {
            // Accepted from the stance: the stab comes from the hand the stance was raised in.
            // 从架势中被接受：这一刺来自举起架势的那只手。
            stabHand.set(bladeHand);
        }
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/game/GameFunctions;killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;)V"),
            require = 1, allow = 1)
    private void sparkdlc$strikeInsteadOfKill(ServerPlayerEntity victim, boolean spawnBody, ServerPlayerEntity attacker,
                                              Identifier deathReason, Operation<Void> original,
                                              KnifeStabPayload payload, ServerPlayNetworking.Context context,
                                              @Share("survivedBlow") LocalBooleanRef survivedBlow) {
        AttackOutcome blow = WatheKnife.receiverStab(attacker, victim,
                WatheKnife.isStandIn(attacker, payload.target(), victim),
                () -> original.call(victim, spawnBody, attacker, deathReason));
        // The cooldown Wathe sets below is skipped for a blow that costs nothing (a wound, a voided blow); a bleed-out of
        // a wound pays it then (declared on the attack, WatheKnife.receiverStab).
        // 不付出代价的一击（伤势、被判无效的一击）会跳过下方 Wathe 设置的冷却；伤势因它流血而死时再行支付（声明在攻击上，
        // WatheKnife.receiverStab）。
        survivedBlow.set(!blow.costsAKill());
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;swingHand(Lnet/minecraft/util/Hand;)V",
                    remap = true),
            require = 1, allow = 1)
    private void sparkdlc$swingTheStabbingHand(ServerPlayerEntity player, Hand hand, Operation<Void> original,
                                               @Share("stabHand") LocalRef<Hand> stabHand) {
        Hand stabbing = stabHand.get();
        original.call(player, stabbing != null ? stabbing : hand);
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V",
                    remap = true),
            require = 1, allow = 1)
    private void sparkdlc$cooldownOnlyForALethalBlow(ItemCooldownManager cooldowns, Item knife, int ticks,
                                                     Operation<Void> original,
                                                     KnifeStabPayload payload, ServerPlayNetworking.Context context,
                                                     @Share("survivedBlow") LocalBooleanRef survivedBlow) {
        if (survivedBlow.get()) {
            return;
        }
        Item blade = WatheKnife.knifeOf(context.player(), knife);
        if (blade instanceof OutlawKnifeItem outlaw) {
            outlaw.coolDownAfterHit(context.player());
        } else {
            original.call(cooldowns, blade, BladeRules.KNIFE_KILL_COOLDOWN_TICKS);
        }
    }
}
