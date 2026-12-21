package dev.caecorthus.sparkdlc.role.killer.silencer;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.veteran.KnifeStabTargets;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;

/**
 * 静语者匕首刺杀的服务端静音接管。
 *
 * <p>NoellesRoles 已经用 redirect 静音清道夫的 {@code target.playSound(...)}。
 * 为避免两个 redirect 抢同一个调用，这里在 {@link KnifeStabPayload.Receiver#receive} 开头
 * 只接管静语者/验尸官静语者伪装，并手动复刻 Wathe 原刺杀流程，唯一删除刺杀声音。</p>
 *
 * <p>Body-health mode ({@code item.knife.WatheKnife}): where the pool applies to the victim this is the plain knife
 * without its sounds. A stab is accepted only from the stance, deals 7 damage to the part it strikes, and the cooldown
 * below is written for a lethal blow only. Where the pool does not apply it is the one-stab kill it always was.
 * 部位血量模式（{@code item.knife.WatheKnife}）：血量池适用于受害者时，这就是去掉音效的普通小刀。只接受来自架势的刺击，对击中的
 * 部位造成 7 点伤害，下方的冷却只在致命一击时写入。血量池不适用时，仍是一直以来的一刺一杀。</p>
 */
public final class SilencerKnifeService {
    private SilencerKnifeService() {
    }

    /**
     * @return true 表示这次刀包已经由静语者静音逻辑处理，原 Wathe 流程必须取消。
     */
    public static boolean handleQuietKnifeStab(KnifeStabPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayerEntity player = context.player();
        // A stab at a Seeker device is the device receiver's. / 刺向搜寻者设备的一刺交给设备接收器处理。
        if (!SilencerQuietService.usesSilencerQuietWeapons(player)
                || player.getServerWorld().getEntityById(payload.target()) instanceof SeekerDeviceEntity) {
            return false;
        }

        if (SparkTraitsApi.isKillerInteractionBlocked(player) || player.isSpectator()) {
            return true;
        }

        // A Raven Form crow id resolves to its owner; the quiet stab below runs on it unchanged.
        // 化鸦乌鸦 id 解析为其主人；下方静音刺击原样作用于它。
        ServerPlayerEntity target = KnifeStabTargets.resolve(player, payload.target());
        if (target == null) {
            return true;
        }
        if (!SilencerQuietService.isHoldingWatheKnife(player)
                || player.getItemCooldownManager().isCoolingDown(WatheItems.KNIFE)) {
            return true;
        }

        if (!SparkFactionApi.canAffectPlayer(player, target, GameConstants.DeathReasons.KNIFE)) {
            return true;
        }
        // Body-health mode (item.knife.WatheKnife): the Silencer's knife is the plain knife without its sounds, so a
        // stab at a victim the pool covers is accepted only from the stance, with the knife in the hand that stance
        // was raised in (main or off), three times a stance and once per server tick. Asked before the parry, so a
        // dropped stab never spends the victim's counter. A crow stand-in keeps the old outcome (its owner dies).
        // 部位血量模式（item.knife.WatheKnife）：静语者的刀就是去掉音效的普通小刀，因此刺向血量池覆盖的受害者时，只有处于架势、
        // 刀在举起架势的那只手（主手或副手）中、每次架势至多三刺且每个服务端刻至多一次的刺击才被接受。先于格挡询问，因此被丢弃的
        // 刺击不会消耗受害者的反制。乌鸦替身保持原有结果（其主人直接死亡）。
        boolean standIn = WatheKnife.isStandIn(player, payload.target(), target);
        if (WatheKnife.refusesStab(player, target, standIn)
                || SparkTraitsApi.blocksOrCancelsMeleeAttack(player, target, player.getStackInHand(heldKnifeHand(player)))) {
            return true;
        }

        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(player.getWorld());
        GameRecordManager.recordItemUse(
                player,
                Registries.ITEM.getId(WatheItems.KNIFE),
                target,
                null
        );

        // A Coroner in a Silencer body stabs like a real Silencer: no innocent-kill "小脑".
        // 验尸官顶着静语者尸体刀人与真静语者一致，杀到好人也不会“小脑”。
        // The cooldown is the price of a kill, declared on the attack (one attack in both modes, 2026-12-03): a blow
        // that costs a kill pays it (the outright kill where the pool does not take the stab, a lethal blow or one a
        // shield took whole where it does; one an immunity voided pays nothing), once the kill has run, before the
        // swing; a blow the victim survived owes it for a bleed-out of that blow (owner 2026-12-02).
        // 冷却是击杀的代价，声明在攻击上（两种模式下同一次攻击，2026-12-03）：付出击杀代价的一击支付它（血量池不接下这一刺时即
        // 直接击杀，接下时为致命一击或被护盾整个接下的一击；被免疫判为无效的一击不支付），在击杀执行之后、挥手之前；受害者承受住的
        // 一击把它欠到因这一击流血而死之时（所有者 2026-12-02）。
        WatheKnife.stab(player, target)
                .throughStandIn(standIn)
                .whenKillIsPaid(() -> applyWatheKnifeCooldown(player, gameComponent))
                .strike(() -> GameFunctions.killPlayer(target, true, player, GameConstants.DeathReasons.KNIFE));
        player.swingHand(heldKnifeHand(player));
        return true;
    }

    private static void applyWatheKnifeCooldown(ServerPlayerEntity player, GameWorldComponent gameComponent) {
        if (player.isCreative() || gameComponent.getGameMode() == WatheGameModes.LOOSE_ENDS) {
            return;
        }

        // 完整保留 Wathe 原版“人数过多时动态降低刀 CD”的计算，只移除刺杀音效。
        int totalPlayers = player.getServerWorld().getPlayers().size();
        int killerCount = gameComponent.getAllKillerTeamPlayers().size();
        int killerRatio = gameComponent.getKillerDividend();
        int excessPlayers = Math.max(0, totalPlayers - (killerCount * killerRatio));
        int baseCooldown = GameConstants.ITEM_COOLDOWNS.get(WatheItems.KNIFE);
        int cooldownReductionPerExcess = GameConstants.getInTicks(0, 5);
        int adjustedCooldown = Math.max(
                GameConstants.getInTicks(0, 10),
                baseCooldown - (excessPlayers * cooldownReductionPerExcess)
        );
        player.getItemCooldownManager().set(WatheItems.KNIFE, adjustedCooldown);
    }

    private static Hand heldKnifeHand(ServerPlayerEntity player) {
        return player.getMainHandStack().isOf(WatheItems.KNIFE) ? Hand.MAIN_HAND : Hand.OFF_HAND;
    }
}
