package dev.caecorthus.sparkdlc.role.civilian.veteran;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerVeteranComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

/**
 * 老兵匕首的服务端规则。
 *
 * <p>这个服务由 mixin 在 {@link KnifeStabPayload.Receiver#receive} 开头调用。
 * 如果发包者是老兵，就由这里完整接管刺杀并取消 Wathe 原逻辑，从而同时做到：
 * 无刺杀音效、刺杀后无刀 CD、支持多把商店匕首累计次数，以及避免原版 0/1/2 次组件吞掉新买的刀。</p>
 *
 * <p>Body-health mode ({@code item.knife.WatheKnife}): where the pool applies to the victim the Veteran, like a
 * Coroner with the instant knife, stabs only from the blade stance, which the press of the use key raises at once
 * (no windup; outside the stance the left-click is the plain click, so a shove never kills by accident). A stab
 * deals the knife's 7 damage instead of killing, and a use is spent only by a lethal blow, a stab or a plain click
 * alike: uses count kills, not stabs. The punishment for knifing a good player is settled for a lethal blow only. Where the pool does
 * not take the stab it is the outright kill it always was; since 2026-12-03 (one attack in both modes) its use is
 * spent once the kill has run, as on the pool, and a stab an immunity voided spends none.
 * 部位血量模式（{@code item.knife.WatheKnife}）：血量池适用于受害者时，老兵与借得瞬发刀的验尸官一样只能在举刀架势中刺出，
 * 而按下使用键即可立刻举起架势（没有前摇；架势之外的左键是普通左键，因此推人不会误杀）。一刺造成小刀的 7 点伤害而不是直接击杀，
 * 并且只有致命一击才扣次数——无论来自刺击还是普通左键：次数按击杀计，而不是按刺击计。刀到好人的惩罚只在致命一击时结算。血量池不接下这一刺时，它仍是一贯的直接击杀；自 2026-12-03 起
 * （两种模式下同一次攻击），其次数与血量池上一样在击杀执行之后扣除，被免疫判为无效的一刺不扣次数。</p>
 */
public final class VeteranKnifeService {
    private VeteranKnifeService() {
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        VeteranKnifeComponent knife = VeteranKnifeComponent.KEY.get(player);
        if (VeteranRules.isVeteran(role)) {
            knife.initializeStartingKnife();
            syncWatheVeteranGuard(player, knife);
        } else {
            knife.reset();
            PlayerVeteranComponent.KEY.get(player).reset();
        }
    }

    public static void reset(ServerPlayerEntity player) {
        VeteranKnifeComponent.KEY.get(player).reset();
        PlayerVeteranComponent.KEY.get(player).reset();
    }

    /**
     * @return true 表示本次 payload 已由老兵逻辑处理，原 Wathe 刀人逻辑必须取消。
     */
    public static boolean handleKnifeStab(KnifeStabPayload payload, ServerPlayNetworking.Context context) {
        // Guards the knife before a stab charge is consumed, and before the role is even looked at: a stab at a player
        // the player-affect policies protect is reported as handled for every sender (Veteran or not), so Wathe's own
        // knife logic is cancelled too. The target here is the player behind the payload's raw entity id; the reach,
        // spectator and crow rules below do not apply to this first check.
        // 在消耗刺击次数之前、甚至在查看身份之前拦截刀刺：刺向受玩家影响策略保护的玩家时，无论发包者是否为老兵都按“已处理”
        // 返回，因此 Wathe 自身的刀逻辑也被取消。此处的目标是数据包原始实体 id 对应的玩家；下方的距离、旁观与乌鸦规则不作用于
        // 这第一道检查。
        ServerPlayerEntity player = context.player();
        // A stab at a Seeker device is the device receiver's, for every knife holder; it costs no stab use.
        // 刺向搜寻者设备的一刺交给设备接收器处理，对任何持刀者都一样；不消耗刺击次数。
        if (player.getServerWorld().getEntityById(payload.target()) instanceof SeekerDeviceEntity) {
            return false;
        }
        if (player.getServerWorld().getEntityById(payload.target()) instanceof ServerPlayerEntity guardedTarget
                && !SparkFactionApi.allowsPlayerAction(player, guardedTarget, GameConstants.DeathReasons.KNIFE)) {
            return true;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Role role = game.getRole(player);
        if (!VeteranRules.isVeteran(role) && CoronerService.hasInstantSilentKnifeDisguise(player)) {
            return handleCoronerInstantSilentKnifeDisguise(payload, player);
        }
        if (!VeteranRules.isVeteran(role)) {
            return false;
        }

        // 只要是老兵的刀包，就不再放回原逻辑；无效目标直接整刀无效，避免原版播放声音/设置 CD。
        if (SparkTraitsApi.isKillerInteractionBlocked(player) || player.isSpectator()) {
            return true;
        }
        // A Raven Form crow id resolves to its owner (KnifeStabTargets); the Veteran rules below apply to it.
        // 化鸦乌鸦 id 解析为其主人（KnifeStabTargets）；下方老兵规则同样作用于它。
        ServerPlayerEntity target = KnifeStabTargets.resolve(player, payload.target());
        if (target == null) {
            return true;
        }
        if (!isHoldingKnife(player)) {
            return true;
        }

        VeteranKnifeComponent knife = VeteranKnifeComponent.KEY.get(player);
        adoptExistingWatheUsesIfNeeded(player, knife);
        if (!knife.hasStabUsesLeft()) {
            syncWatheVeteranGuard(player, knife);
            return true;
        }

        Hand usedHand = heldKnifeHand(player);
        if (!SparkFactionApi.canAffectPlayer(player, target, GameConstants.DeathReasons.KNIFE)) {
            return true;
        }
        // Body-health mode (item.knife.WatheKnife): the stab needs the stance like anybody's (the Veteran raises it
        // at once with the use key), the knife in the hand that stance was raised in (main or off), off cooldown, a
        // stab of the stance's three left, and at most one stab per server tick.
        // Asked before the parry, so a dropped stab never spends the victim's counter. A crow stand-in keeps the old
        // outcome (its owner dies).
        // 部位血量模式（item.knife.WatheKnife）：这一刺与任何人的一样需要架势（老兵按下使用键即可立刻举起），并要求刀在举起架势的那只手
        // （主手或副手）中、
        // 不在冷却中、架势的三刺尚未用完，且每个服务端刻至多一刺。先于格挡询问，因此被丢弃的刺击不会消耗受害者的反制。乌鸦替身保持原有结果
        // （其主人直接死亡）。
        boolean standIn = WatheKnife.isStandIn(player, payload.target(), target);
        if (WatheKnife.refusesStab(player, target, standIn)
                || SparkTraitsApi.blocksOrCancelsMeleeAttack(player, target, player.getStackInHand(usedHand))) {
            return true;
        }
        // 保留 Wathe 的回放记录：之后复盘仍能看到老兵使用了刀。
        GameRecordManager.recordItemUse(
                player,
                Registries.ITEM.getId(WatheItems.KNIFE),
                target,
                null
        );

        InnocentKnifeKillRules.PreKill preKill = captureInnocentKnifeKill(game, player, target);
        // Uses count kills (one attack in both modes, 2026-12-03): a blow that costs a kill (a lethal one, or one a shield
        // absorbed whole: owner, 2026-11-30) spends one, once that is known, and the 小脑 rule follows a real death, with
        // what was captured before the stab; a stab an immunity voided costs nothing. A blow the victim survived owes both
        // for the day the victim dies of the bleeding it caused (owner 2026-12-02): one use (the count is of kills; the
        // knife goes with the last one, wherever it is carried), then the 小脑 rule.
        // 次数按击杀计（两种模式下同一次攻击，2026-12-03）：付出击杀代价的一击（致命一击，或被护盾整个吸收的一击：所有者，
        // 2026-11-30）在得知结果之后扣一次次数，小脑规则跟随真实的死亡，使用这一刺之前捕获的事实；被免疫判为无效的一刺不付出任何
        // 代价。受害者承受住的一击把两者都欠到受害者因它引发的出血而死的那一天（所有者 2026-12-02）：一次次数（次数按击杀计；最后
        // 一次用完时刀随之消失，无论它带在哪里），然后是小脑规则。
        WatheKnife.stab(player, target)
                .throughStandIn(standIn)
                .whenKillIsPaid(() -> {
                    adoptExistingWatheUsesIfNeeded(player, knife);
                    if (knife.hasStabUsesLeft()) {
                        spendUse(player, knife);
                    }
                })
                .whenVictimDies(() -> punishVeteranForStabbingInnocent(game, player, target, preKill))
                .strike(() -> GameFunctions.killPlayer(target, true, player, GameConstants.DeathReasons.KNIFE));
        player.swingHand(usedHand);
        // 老兵加强要求刺杀后没有刀 CD；这里显式清掉，防止其他逻辑在同 tick 写入冷却。
        player.getItemCooldownManager().remove(WatheItems.KNIFE);
        return true;
    }

    /**
     * The Veteran's side of a plain knife click that lands on the body-health pool ({@code BladeProfile.PlainClick},
     * asked by {@code item.knife.WatheKnife}); null when {@code attacker} is no Veteran. A click that turns out to be
     * a lethal blow is a knife kill like a lethal stab: it spends a use (and the knife with the second) and is
     * punished the same way when the victim was good. A click a shield absorbed whole spends the use too (owner,
     * 2026-11-30); nobody died of it, so nothing is punished. The facts of that punishment are read here, before the
     * hit.
     * 落在部位血量池上的小刀普通左键中属于老兵的部分（{@code BladeProfile.PlainClick}，由 {@code item.knife.WatheKnife} 询问）；
     * {@code attacker} 不是老兵时返回 null。结果为致命一击的左键与致命的刺击一样是一次刀杀：扣一次次数（第二次时连同刀一起），
     * 受害者为好人时同样受罚。被护盾整个吸收的左键同样扣次数（所有者，2026-11-30）；无人因此死亡，所以不会受罚。该惩罚所依据的
     * 事实在此处、命中之前读取。
     */
    public static @Nullable BladeProfile.PlainClick.Landed beginPlainClick(ServerPlayerEntity attacker,
                                                                        ServerPlayerEntity target) {
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getWorld());
        if (!VeteranRules.isVeteran(game.getRole(attacker))) {
            return null;
        }
        InnocentKnifeKillRules.PreKill preKill = captureInnocentKnifeKill(game, attacker, target);
        return costsAKill -> {
            if (!costsAKill) {
                return;
            }
            VeteranKnifeComponent knife = VeteranKnifeComponent.KEY.get(attacker);
            adoptExistingWatheUsesIfNeeded(attacker, knife);
            if (knife.hasStabUsesLeft()) {
                spendUse(attacker, knife);
            }
            punishVeteranForStabbingInnocent(game, attacker, target, preKill);
        };
    }

    private static void spendUse(ServerPlayerEntity player, VeteranKnifeComponent knife) {
        knife.useStab();
        if (VeteranRules.shouldRemoveKnifeAfterUse(knife.getStabUsesLeft())) {
            removeOneHeldOrInventoryKnife(player);
        }
        syncWatheVeteranGuard(player, knife);
    }

    private static boolean handleCoronerInstantSilentKnifeDisguise(KnifeStabPayload payload, ServerPlayerEntity player) {
        if (SparkTraitsApi.isKillerInteractionBlocked(player) || player.isSpectator()) {
            return true;
        }
        ServerPlayerEntity target = KnifeStabTargets.resolve(player, payload.target());
        if (target == null) {
            return true;
        }
        if (!isHoldingKnife(player)) {
            return true;
        }

        /*
         * 验尸官只从“老兵/清道夫尸体身份”借到无蓄力、无声音出刀，
         * 不接入老兵 2 次次数池，也不继承老兵“小脑惩罚”：无论老兵还是清道夫尸体，借刀杀到好人都不会“小脑”；
         * 临时匕首会在解除/切换变形时统一回收。
         * Neither the Veteran nor the Scavenger body inherits the Veteran knife penalty: a Coroner is never punished
         * for a borrowed-knife innocent kill.
         */
        Hand usedHand = heldKnifeHand(player);
        if (!SparkFactionApi.canAffectPlayer(player, target, GameConstants.DeathReasons.KNIFE)) {
            return true;
        }
        // Body-health mode: from the stance like the Veteran, with no use counter (see handleKnifeStab).
        // 部位血量模式：与老兵一样从架势中刺出，但没有次数（见 handleKnifeStab）。
        boolean standIn = WatheKnife.isStandIn(player, payload.target(), target);
        if (WatheKnife.refusesStab(player, target, standIn)
                || SparkTraitsApi.blocksOrCancelsMeleeAttack(player, target, player.getStackInHand(usedHand))) {
            return true;
        }
        GameRecordManager.recordItemUse(
                player,
                Registries.ITEM.getId(WatheItems.KNIFE),
                target,
                null
        );
        WatheKnife.stab(player, target)
                .throughStandIn(standIn)
                .strike(() -> GameFunctions.killPlayer(target, true, player, GameConstants.DeathReasons.KNIFE));
        player.swingHand(usedHand);
        player.getItemCooldownManager().remove(WatheItems.KNIFE);
        return true;
    }

    public static void addPurchasedKnife(ServerPlayerEntity player) {
        VeteranKnifeComponent knife = VeteranKnifeComponent.KEY.get(player);
        knife.addKnife();
        syncWatheVeteranGuard(player, knife);
    }

    private static InnocentKnifeKillRules.PreKill captureInnocentKnifeKill(
            GameWorldComponent game,
            ServerPlayerEntity attacker,
            ServerPlayerEntity target
    ) {
        // Read before killPlayer: the trait feature clears the victim's active traits in its KillPlayer.AFTER listener.
        // 必须在 killPlayer 之前读取：天赋功能会在 KillPlayer.AFTER 监听中清空死者的生效天赋。
        return InnocentKnifeKillRules.beforeKill(
                game.isInnocent(target),
                SparkTraitsApi.hasActiveTrait(target, TraitIds.IMPOSTOR),
                SparkTraitsApi.hasActiveTrait(target, TraitIds.CONSCIENCE),
                SparkTraitsApi.hasActiveTrait(attacker, TraitIds.IMPOSTOR)
        );
    }

    private static void punishVeteranForStabbingInnocent(
            GameWorldComponent game,
            ServerPlayerEntity veteran,
            ServerPlayerEntity target,
            InnocentKnifeKillRules.PreKill preKill
    ) {
        if (!InnocentKnifeKillRules.shouldPunish(
                preKill,
                game.isPlayerDead(target.getUuid()),
                GameFunctions.isPlayerPlayingAndAlive(veteran))) {
            return;
        }

        // 需求指定“使用匕首 knife 杀到好人阵营时老兵小脑死亡”；好人阵营按 InnocentKnifeKillRules 的有效阵营判定。
        // 先确认目标已死亡，避免疯魔盾或其它 KillPlayer.BEFORE 取消死亡时误罚老兵。
        // 此服务只接管 Wathe knife 的刺杀包，所以这里天然只覆盖明确使用匕首的成功击杀。
        // 天赋功能对真老兵刀杀善良杀手的特判可能已在 AFTER 中先处死老兵，此时上面的存活检查会跳过，不会重复击杀。
        GameFunctions.killPlayer(veteran, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
    }

    private static void adoptExistingWatheUsesIfNeeded(ServerPlayerEntity player, VeteranKnifeComponent knife) {
        if (knife.hasStabUsesLeft()) {
            return;
        }
        PlayerVeteranComponent watheVeteran = PlayerVeteranComponent.KEY.get(player);
        if (watheVeteran.hasStabUsesLeft()) {
            // 兼容中途加载/旧局状态：如果 Wathe 原组件还有开局刀次数，而我们还没记录，就接管过来。
            knife.addStabUses(watheVeteran.getStabUsesLeft());
        }
    }

    private static void syncWatheVeteranGuard(ServerPlayerEntity player, VeteranKnifeComponent knife) {
        PlayerVeteranComponent watheVeteran = PlayerVeteranComponent.KEY.get(player);
        if (knife.hasStabUsesLeft()) {
            // 原组件最多只能记 2 次，这里只把它当作“老兵仍有可用刀，不能捡枪”的布尔标记。
            watheVeteran.initialize();
        } else {
            watheVeteran.reset();
        }
    }

    private static boolean isHoldingKnife(ServerPlayerEntity player) {
        return player.getMainHandStack().isOf(WatheItems.KNIFE)
                || player.getOffHandStack().isOf(WatheItems.KNIFE);
    }

    private static Hand heldKnifeHand(ServerPlayerEntity player) {
        return player.getMainHandStack().isOf(WatheItems.KNIFE) ? Hand.MAIN_HAND : Hand.OFF_HAND;
    }

    private static void removeOneHeldOrInventoryKnife(ServerPlayerEntity player) {
        if (removeOneKnifeFromStack(player.getMainHandStack())) {
            return;
        }
        if (removeOneKnifeFromStack(player.getOffHandStack())) {
            return;
        }
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(WatheItems.KNIFE)) {
                player.getInventory().removeStack(slot, 1);
                return;
            }
        }
    }

    private static boolean removeOneKnifeFromStack(ItemStack stack) {
        if (!stack.isOf(WatheItems.KNIFE)) {
            return false;
        }
        stack.decrement(1);
        return true;
    }
}
