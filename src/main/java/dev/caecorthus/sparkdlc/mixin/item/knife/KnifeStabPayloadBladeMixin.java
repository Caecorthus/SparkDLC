package dev.caecorthus.sparkdlc.mixin.item.knife;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe's knife-stab receiver in body-health mode ({@code item.knife.WatheKnife}): the plain path, i.e. every sender
 * whose stab no HEAD takeover handles (the Veteran, the Coroner's instant knife and the Silencer settle theirs in
 * their own services, by the same rules). Wathe's receiver stays the one entry of a stab and everything hooked on it
 * keeps answering; three narrow hooks change what a stab at a victim the pool covers does. Where the pool does not
 * apply (health mode off, a victim outside the round, a stand-in target) none of them changes anything.
 * <ol>
 *     <li>HEAD, priority 1500: after the default-1000 handlers (the faction veto, the takeovers, the Knight duel
 *     knife and NoellesRoles' Shadow Jester limits) and the 900 ones (drones, Partygoers, the Otherworld Specter),
 *     before the traits' 2200 guard and the parry behind it. A stab at a player Wathe would accept (not a spectator,
 *     within 3 blocks) whom the pool covers is dropped unless the sender is in the stance, holds the
 *     knife in the main hand off cooldown and has not stabbed in this server tick. A non-player id (a crow, a
 *     puppet, a device) is left alone.</li>
 *     <li>Wathe's {@code killPlayer} call becomes the blow: 7 damage on the body part the stab's ray strikes, and
 *     Wathe's kill only when that leaves the pool lethal. The original call runs unchanged where the pool does not
 *     apply, and for a Raven Form crow resolved to its owner (the payload's id is then not the victim's).</li>
 *     <li>Wathe's {@code ItemCooldownManager.set} for the knife is skipped after a blow that costs nothing (a wound,
 *     or a blow an immunity voided): the cooldown is paid for a lethal blow and for one a shield absorbed whole
 *     (owner, 2026-11-30), with Wathe's own formula and every modifier of that call.</li>
 * </ol>
 * Wathe's record, stab sound and swing run for every accepted stab, lethal or not. Class-level {@code remap = false}
 * (Wathe and Fabric members); the vanilla target says {@code remap = true}.
 *
 * 部位血量模式下的 Wathe 刀刺接收器（{@code item.knife.WatheKnife}）：普通路径，即刺击未被任何 HEAD 接管处理的发包者（老兵、
 * 验尸官瞬发刀与静语者按同样的规则在各自的服务中结算）。Wathe 的接收器仍是刺击的唯一入口，挂在其上的一切照常作答；这里用
 * 三个窄钩子改变“刺向血量池覆盖的受害者”时的行为。血量池不适用时（血量模式关闭、受害者不在对局中、替身目标），它们不改变
 * 任何东西。
 * <ol>
 *     <li>HEAD，优先级 1500：位于默认 1000 的处理器（阵营否决、各接管、骑士决斗刀与 NoellesRoles 影子小丑的限制）以及 900 的
 *     处理器（无人机、派对客、里世界幽魂）之后，词条的 2200 守卫及其后的格挡之前。刺向 Wathe 会接受（非旁观者、3 格以内）且被
 *     血量池覆盖的玩家时，除非发包者处于架势、主手持刀且不在冷却、并且本服务端刻内尚未刺过，否则丢弃。非玩家 id
 *     （乌鸦、皮套、装置）不作处理。</li>
 *     <li>Wathe 的 {@code killPlayer} 调用变为这一击：对刺击射线击中的部位造成 7 点伤害，只有当血量池因此致死时才执行 Wathe 的
 *     击杀。血量池不适用时，以及化鸦乌鸦被解析为其主人时（此时数据包的 id 不是受害者的 id），原调用原样执行。</li>
 *     <li>不付出任何代价的一击（未致死的伤害，或被免疫判为无效的一击）之后，跳过 Wathe 对小刀的
 *     {@code ItemCooldownManager.set}：冷却是为致命一击以及被护盾整个吸收的一击支付的（所有者，2026-11-30），沿用 Wathe 自身的
 *     公式以及该调用上的全部修正。</li>
 * </ol>
 * Wathe 的记录、刺击音效与挥手对每一次被接受的刺击都会执行，无论是否致命。类级 {@code remap = false}（Wathe 与 Fabric 成员）；
 * 原版目标显式声明 {@code remap = true}。
 */
@Mixin(value = KnifeStabPayload.Receiver.class, remap = false, priority = 1500)
public abstract class KnifeStabPayloadBladeMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$dropStabOutsideTheStance(KnifeStabPayload payload, ServerPlayNetworking.Context context,
                                                   CallbackInfo ci) {
        ServerPlayerEntity attacker = context.player();
        if (attacker.isSpectator()
                || !(attacker.getServerWorld().getEntityById(payload.target()) instanceof ServerPlayerEntity victim)
                || victim.isSpectator()
                || victim.distanceTo(attacker) > WatheKnife.REACH) {
            return;
        }
        if (WatheKnife.refusesStab(attacker, victim, false)) {
            ci.cancel();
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
        BladeStrike.Result blow = WatheKnife.strike(attacker, victim,
                WatheKnife.isStandIn(attacker, payload.target(), victim),
                () -> original.call(victim, spawnBody, attacker, deathReason));
        survivedBlow.set(!blow.costsAKill());
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V",
                    remap = true),
            require = 1, allow = 1)
    private void sparkdlc$cooldownOnlyForALethalBlow(ItemCooldownManager cooldowns, Item knife, int ticks,
                                                     Operation<Void> original,
                                                     @Share("survivedBlow") LocalBooleanRef survivedBlow) {
        if (!survivedBlow.get()) {
            original.call(cooldowns, knife, ticks);
        }
    }
}
