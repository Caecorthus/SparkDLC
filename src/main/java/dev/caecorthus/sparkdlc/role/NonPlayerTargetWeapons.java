package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.OutlawKnifeItem;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.shadowjester.ShadowJesterPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Knife-stab checks for the non-player targets our hooks resolve before NoellesRoles sees the stab (Bomber drones,
 * Partygoers): which hand holds the knife, NoellesRoles' Shadow Jester gate, and the cooldown a real stab pays.
 * 我们的钩子先于 NoellesRoles 处理的非玩家目标（炸弹客无人机、派对客）的刀刺检查：哪只手持刀、NoellesRoles 的影子小丑门槛，
 * 以及真实刺杀需付出的冷却。
 */
public final class NonPlayerTargetWeapons {
    private NonPlayerTargetWeapons() {
    }

    /** The hand holding a Wathe knife, main hand first, or null. / 持 Wathe 刀的手（主手优先），没有则为 null。 */
    public static @Nullable Hand knifeHand(ServerPlayerEntity attacker) {
        return attacker.getMainHandStack().getItem() instanceof KnifeItem ? Hand.MAIN_HAND
                : attacker.getOffHandStack().getItem() instanceof KnifeItem ? Hand.OFF_HAND : null;
    }

    /**
     * Mirrors NoellesRoles' ShadowJesterKnifeMixin (a higher-priority HEAD handler our stab hooks run before): a Shadow
     * Jester without the real knife may only stab its duel partner, which a drone or a Partygoer never is, and a
     * betrayal trophy holder's stabs never work. Re-check against NoellesRoles when it changes that mixin.
     * 镜像 NoellesRoles 的 ShadowJesterKnifeMixin（优先级更高的 HEAD 处理，我们的刀刺钩子先于它执行）：没有真刀的影子小丑只能刺其
     * 决斗搭档（无人机与派对客永远不是），背叛战利品持有者的刺击永远无效。NoellesRoles 修改该 mixin 时需同步复核。
     */
    public static boolean noellesRolesBlocksStab(ServerPlayerEntity attacker) {
        ShadowJesterPlayerComponent shadow = ShadowJesterPlayerComponent.KEY.get(attacker);
        if (GameWorldComponent.KEY.get(attacker.getWorld()).isRole(attacker, Noellesroles.SHADOW_JESTER)) {
            return !shadow.isRealKnife();
        }
        return shadow.isBetrayalTrophy();
    }

    /**
     * The knife's base kill cooldown before traits, also used for the stance's share. Creative, Loose Ends, the Veteran
     * and an instant-knife Coroner pay nothing.
     * 词条修正前的刀击杀基础冷却，架势结束也按其比例计价。创造模式、Loose Ends、老兵与验尸官瞬刀伪装免冷却。
     */
    public static int knifeStabCooldownTicks(ServerPlayerEntity attacker) {
        return knifeStabCooldownTicks(attacker, WatheItems.KNIFE);
    }

    /** Price the actual knife, even after a swap. / 即使已经换手，仍按出刺的刀计价。 */
    public static int knifeStabCooldownTicks(ServerPlayerEntity attacker, Item knife) {
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getWorld());
        if (attacker.isCreative() || game.getGameMode() == WatheGameModes.LOOSE_ENDS
                || VeteranRules.isVeteran(game.getRole(attacker))
                || CoronerService.hasInstantSilentKnifeDisguise(attacker)) {
            return 0;
        }
        if (knife instanceof OutlawKnifeItem) {
            return LoneWalkerRules.KNIFE_COOLDOWN_TICKS;
        }
        return BladeRules.KNIFE_KILL_COOLDOWN_TICKS;
    }

    /**
     * Puts {@code knife}'s item on the cooldown of a real stab ({@link #knifeStabCooldownTicks}); nothing where that
     * is 0. / 让 {@code knife} 的物品进入真实刺杀的冷却（{@link #knifeStabCooldownTicks}）；为 0 时不做任何事。
     */
    public static void applyKnifeStabCooldown(ServerPlayerEntity attacker, ItemStack knife) {
        int cooldown = knifeStabCooldownTicks(attacker, knife.getItem());
        if (cooldown <= 0) {
            return;
        }
        if (knife.getItem() instanceof OutlawKnifeItem outlaw) {
            outlaw.coolDownAfterHit(attacker);
        } else {
            attacker.getItemCooldownManager().set(knife.getItem(), cooldown);
        }
    }
}
