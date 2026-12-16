package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.faction.api.FactionGunPunishmentPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.condition.WoundFacts;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.item.RevolverItem;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.IntConsumer;

/** The issued stacks keep Wathe's item, model and input path, under their own names. / 发放的刀枪沿用 Wathe 的物品、外观和操作，只换上自己的名称。 */
public final class DualFacedWeapons {
    public static final int OATH_COOLDOWN_TICKS = 200;
    /**
     * Share of the knife's charge time the Oath and Dancer blades need, in percent (owner 2026-12-16
     * "影誓之刃减少75%蓄力时间" / "独舞之刃减少75%蓄力时间"). / 影誓之刃与独舞之刃所需蓄力时间占小刀的百分比。
     */
    public static final int SWIFT_BLADE_WINDUP_PERCENT = 25;

    private enum Weapon {
        UNDECIDED("undecided", WatheItems.KNIFE, 3),
        REVENGE("revenge", WatheItems.KNIFE, 3),
        OATH_GUN("oath_gun", WatheItems.REVOLVER, 20),
        OATH_BLADE("oath_blade", WatheItems.KNIFE, 3),
        DANCER_GUN("dancer_gun", WatheItems.DERRINGER, 20),
        DANCER_BLADE("dancer_blade", WatheItems.KNIFE, 3);

        final String id;
        final Item item;
        final int range;

        Weapon(String id, Item item, int range) {
            this.id = id;
            this.item = item;
            this.range = range;
        }

        ItemStack stack() {
            ItemStack stack = item.getDefaultStack();
            stack.set(SparkDlcDataComponents.DUAL_FACED_WEAPON, id);
            // Only the shown name differs; the Wathe item and the marker stay what the input paths match on.
            // 仅显示名称不同；Wathe 物品与标记保持不变，输入路径仍按它们识别。
            stack.set(DataComponentTypes.ITEM_NAME, Text.translatable("item.sparkdlc.dual_faced." + id));
            return stack;
        }

        boolean matches(ItemStack stack) {
            return stack.isOf(item) && id.equals(stack.get(SparkDlcDataComponents.DUAL_FACED_WEAPON));
        }

        boolean isOathWeapon() {
            return this == OATH_GUN || this == OATH_BLADE;
        }
    }

    private static final class Attack {
        final ServerPlayerEntity actor;
        final ItemStack stack;
        final Weapon weapon;
        final int targetId;
        boolean accepted;

        Attack(ServerPlayerEntity actor, ItemStack stack, Weapon weapon, int targetId) {
            this.actor = actor;
            this.stack = stack;
            this.weapon = weapon;
            this.targetId = targetId;
        }
    }

    private static final ThreadLocal<Attack> CURRENT = new ThreadLocal<>();
    /**
     * The pool wounds the Dancer's gun or blade dealt, judged at the hit ({@link #dancerAttack}), so that their later
     * bleed-out is the same non-lethal attack ({@link #dancerWoundBledOut}). / 独舞者的枪或刀在血量池上造成的伤口，在命中时
     * 判定（{@link #dancerAttack}），使其之后的流血致死仍是同一次非致死攻击（{@link #dancerWoundBledOut}）。
     */
    private static @Nullable WoundFacts<Boolean> dancerWounds;

    private DualFacedWeapons() {}

    public static ItemStack undecidedKnife() { return Weapon.UNDECIDED.stack(); }
    public static ItemStack revengeKnife() { return Weapon.REVENGE.stack(); }
    public static ItemStack oathGun() { return Weapon.OATH_GUN.stack(); }
    public static ItemStack oathBlade() { return Weapon.OATH_BLADE.stack(); }
    public static ItemStack dancerGun() { return Weapon.DANCER_GUN.stack(); }
    public static ItemStack dancerBlade() { return Weapon.DANCER_BLADE.stack(); }

    public static boolean isMarked(ItemStack stack) {
        return stack.contains(SparkDlcDataComponents.DUAL_FACED_WEAPON);
    }

    /** Only oath variants have a custom timer. / 只有影誓武器使用独立计时。 */
    public static int oathCooldownRemaining(PlayerEntity player, ItemStack stack) {
        if (Weapon.OATH_GUN.matches(stack)) return oathCooldownRemaining(player, false);
        if (Weapon.OATH_BLADE.matches(stack)) return oathCooldownRemaining(player, true);
        return -1;
    }

    private static int oathCooldownRemaining(PlayerEntity player, boolean knife) {
        long remaining = DualFacedPair.KEY.get(player).oathReady(knife) - player.getWorld().getTime();
        return (int) Math.clamp(remaining, 0L, OATH_COOLDOWN_TICKS);
    }

    /** Vanilla uses the base item; the interaction gates can check the actual stack. /
     * 原版按基础物品判定冷却，双端使用入口可以检查具体的物品堆。 */
    public static boolean isCoolingDownOnUse(@Nullable PlayerEntity user, ItemStack stack, boolean nativeCooling) {
        if (user == null) return nativeCooling;
        int oathRemaining = oathCooldownRemaining(user, stack);
        if (oathRemaining >= 0) return oathRemaining > 0;
        return nativeCooling && !(Weapon.DANCER_BLADE.matches(stack)
                && DualFacedRoles.is(GameWorldComponent.KEY.get(user.getWorld()).getRole(user), DualFacedRoles.DANCER));
    }

    /**
     * Whether a kill with {@code stack} skips the native item cooldown ({@link #skipsNativeCooldown}): the Oath
     * weapons, which keep their own timer, and the Dancer blade. Reads the stack only; the knife's stance is priced
     * from it ({@code item.knife.WatheKnife}).
     * 用 {@code stack} 击杀时是否跳过原生物品冷却（{@link #skipsNativeCooldown}）：影誓武器（使用自己的计时）与舞者之刃。只读取
     * 物品堆；小刀的架势据此计价（{@code item.knife.WatheKnife}）。
     */
    public static boolean killSkipsNativeCooldown(ItemStack stack) {
        return Weapon.DANCER_BLADE.matches(stack) || Weapon.OATH_BLADE.matches(stack) || Weapon.OATH_GUN.matches(stack);
    }

    /**
     * The constant Wathe's knife compares elapsed use ticks against ({@code elapsed > threshold} stabs) for
     * {@code stack}: an Oath or Dancer blade charges in {@link #SWIFT_BLADE_WINDUP_PERCENT} of the knife's time,
     * rounded up to a whole tick (threshold 10 becomes 2: the first tick that counts is the 3rd instead of the 11th);
     * every other stack keeps {@code threshold}. Reads the stack only, never the holder, so it is the same on both
     * sides and for whoever holds the blade. Called from the one knife windup rule
     * ({@code trait.killer.combat.CloseQuartersService.knifeReleaseThreshold}).
     * Wathe 小刀针对 {@code stack} 用来比较已用刻数的常量（{@code elapsed > threshold} 时出刀）：影誓之刃与独舞之刃的蓄力
     * 时间为小刀的 {@link #SWIFT_BLADE_WINDUP_PERCENT}%，向上取整到整刻（阈值 10 变为 2：第一个有效刻由第 11 刻变为第 3 刻）；
     * 其他物品堆保持 {@code threshold}。只读取物品堆，不读取持有者，因此两端一致，谁拿着都一样。由唯一的小刀前摇规则调用
     * （{@code trait.killer.combat.CloseQuartersService.knifeReleaseThreshold}）。
     */
    public static int bladeReleaseThreshold(ItemStack stack, int threshold) {
        if (!Weapon.OATH_BLADE.matches(stack) && !Weapon.DANCER_BLADE.matches(stack)) {
            return threshold;
        }
        int windupTicks = ((threshold + 1) * SWIFT_BLADE_WINDUP_PERCENT + 99) / 100;
        return windupTicks - 1;
    }

    public static boolean skipsNativeCooldown(ItemCooldownManager manager, Item item) {
        Attack attack = CURRENT.get();
        return attack != null && attack.weapon.item == item && attack.actor.getItemCooldownManager() == manager
                && (attack.weapon.isOathWeapon() || attack.weapon == Weapon.DANCER_BLADE);
    }

    public static boolean blocksOathGunPickup(PlayerEntity player, ItemStack stack) {
        return player instanceof ServerPlayerEntity && Weapon.OATH_GUN.matches(stack)
                && !DualFacedRoles.isOathRole(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /** Range used by Wathe's client crosshair and by the server's validation. / 客户端准星与服务端共同使用的射程。 */
    public static double gunRange(ItemStack stack, double normal) {
        if (Weapon.OATH_GUN.matches(stack)) return Weapon.OATH_GUN.range;
        if (Weapon.DANCER_GUN.matches(stack)) return Weapon.DANCER_GUN.range;
        return normal;
    }

    public static void register() {
        // A wound listener only records; its place among the wound listeners does not matter.
        // 伤口监听器只做记录；它在伤口监听器中的位置无关紧要。
        dancerWounds = WoundFacts.register(hit -> dancerAttack(hit.killer(), hit.victim(), hit.deathReason())
                ? Boolean.TRUE : null);
        AdminCooldownClear.registerBeforeRemove((player, item) -> {
            if ((item == WatheItems.REVOLVER || item == WatheItems.KNIFE)
                    && DualFacedRoles.isOathRole(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
                DualFacedPair.KEY.get(player).setOathReady(item == WatheItems.KNIFE, 0L);
            }
        });
        ShouldPunishGunShooter.EVENT.register((actor, victim) -> {
            Attack attack = CURRENT.get();
            return attack != null && attack.actor == actor && attack.weapon == Weapon.OATH_GUN
                    ? ShouldPunishGunShooter.PunishResult.cancel() : null;
        });
        // No identity of the pair ever drops the gun (owner 2026-12-12, "双面怜人及其变种身份应该都不掉枪"): shooting an
        // innocent with any Wathe revolver, not only the Oath gun, is never punished; GameFunctionsDualFacedGunDropMixin
        // keeps their guns out of the death drop.
        // 这对搭档的任何身份都不掉枪（所有者 2026-12-12，“双面怜人及其变种身份应该都不掉枪”）：用任何 Wathe 左轮（不只是影誓之枪）
        // 射杀无辜者都不受惩罚；GameFunctionsDualFacedGunDropMixin 让他们的枪不在死亡时掉落。
        SparkFactionApi.registerGunPunishmentPolicy((player, subject, game) ->
                subject == FactionGunPunishmentPolicy.Subject.SHOOTER && DualFacedRoles.isAny(game.getRole(player))
                        ? Boolean.FALSE : null);
    }

    /**
     * Server: whether Wathe's death drop keeps {@code stack} on {@code victim}: any gun of a Dual-Faced identity.
     * 服务端：Wathe 的死亡掉落是否把 {@code stack} 留在 {@code victim} 身上：双面怜人任一身份的任何枪。
     */
    public static boolean keepsGunOnDeath(ItemStack stack, PlayerEntity victim) {
        return stack.isIn(WatheItemTags.GUNS)
                && DualFacedRoles.isAny(GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim));
    }

    /** Only an issued weapon gets a scoped attack. Invalid gun targets still consume a shot. /
     * 仅职业道具进入专用攻击作用域。枪未瞄准有效目标仍会消耗弹药和冷却。 */
    public static void receive(ServerPlayerEntity actor, int claimedId, boolean knife, IntConsumer nativeReceiver) {
        ItemStack held = actor.getMainHandStack();
        if (knife && !held.isOf(WatheItems.KNIFE)) held = actor.getOffHandStack();
        if (!isMarked(held)) {
            nativeReceiver.accept(claimedId);
            return;
        }
        Weapon weapon = null;
        for (Weapon candidate : Weapon.values()) {
            if (candidate.matches(held)) {
                weapon = candidate;
                break;
            }
        }
        if (weapon == null || (weapon.item == WatheItems.KNIFE) != knife
                || actor.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(actor)
                || isCoolingDownOnUse(actor, held, actor.getItemCooldownManager().isCoolingDown(weapon.item))) return;
        Role role = GameWorldComponent.KEY.get(actor.getWorld()).getRole(actor);
        boolean authorized = switch (weapon) {
            case UNDECIDED -> DualFacedRoles.is(role, DualFacedRoles.INITIAL);
            case REVENGE -> DualFacedRoles.is(role, DualFacedRoles.AVENGER);
            case OATH_GUN, OATH_BLADE -> DualFacedRoles.isOathRole(role);
            case DANCER_GUN, DANCER_BLADE -> DualFacedRoles.is(role, DualFacedRoles.DANCER);
        };
        if (!authorized) return;

        int targetId = validatedTarget(actor, weapon, claimedId);
        if (knife && targetId < 0) return;
        Attack prior = CURRENT.get();
        Attack attack = new Attack(actor, held, weapon, targetId);
        CURRENT.set(attack);
        try {
            nativeReceiver.accept(targetId);
            if (attack.accepted) finishCooldown(attack);
        } finally {
            if (prior == null) CURRENT.remove();
            else CURRENT.set(prior);
        }
    }

    private static int validatedTarget(ServerPlayerEntity actor, Weapon weapon, int claimedId) {
        if (!(actor.getServerWorld().getEntityById(claimedId) instanceof ServerPlayerEntity target)
                || target == actor || target.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(target)) return -1;
        var ray = ProjectileUtil.getCollision(actor,
                entity -> entity instanceof PlayerEntity player && GameFunctions.isPlayerAliveAndSurvival(player),
                weapon.range);
        if (RevolverItem.resolveTargetFromHitResult(actor.getWorld(), ray) != claimedId) return -1;
        if (weapon == Weapon.UNDECIDED && (!target.getUuid().equals(DualFacedService.partner(actor))
                || !DualFacedRoles.is(GameWorldComponent.KEY.get(actor.getWorld()).getRole(target), DualFacedRoles.INITIAL))) return -1;
        if (weapon == Weapon.REVENGE && !target.getUuid().equals(DualFacedService.revengeTarget(actor))) return -1;
        return claimedId;
    }

    /** Called at native item-use recording, after validation and before shields or actual death. /
     * 原生使用记录入口位于校验之后、护盾和死亡之前，未击杀的命中在此仍有效。 */
    public static void accepted(ServerPlayerEntity actor) {
        Attack attack = CURRENT.get();
        if (attack == null || attack.actor != actor || attack.accepted) return;
        attack.accepted = true;
        if (attack.targetId < 0) return;
        switch (attack.weapon) {
            case DANCER_GUN -> reloadDancerGun(actor, attack.stack);
            case OATH_GUN -> refreshCounterpart(actor, true);
            case OATH_BLADE -> refreshCounterpart(actor, false);
            default -> {}
        }
    }

    /** Reloads the first spent Dancer gun the player carries (main inventory, armour, off hand); reads the item only.
     * 为玩家携带的第一把已打空的独舞手枪补弹（主背包、盔甲栏、副手）；只读取物品。 */
    static void reloadDancerGun(ServerPlayerEntity dancer) {
        var inventory = dancer.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (Weapon.DANCER_GUN.matches(stack) && stack.getOrDefault(WatheDataComponentTypes.USED, false)) {
                reloadDancerGun(dancer, stack);
                inventory.markDirty();
                return;
            }
        }
    }

    private static void reloadDancerGun(ServerPlayerEntity dancer, ItemStack gun) {
        gun.set(WatheDataComponentTypes.USED, false);
        dancer.playSoundToPlayer(WatheSounds.ITEM_DERRINGER_RELOAD, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    private static void refreshCounterpart(ServerPlayerEntity actor, boolean knife) {
        DualFacedPair.KEY.get(actor).setOathReady(knife, 0L);
        UUID partnerId = DualFacedService.partner(actor);
        if (partnerId != null && actor.getServerWorld().getPlayerByUuid(partnerId) instanceof ServerPlayerEntity partner) {
            DualFacedPair.KEY.get(partner).setOathReady(knife, 0L);
        }
    }

    private static void finishCooldown(Attack attack) {
        if (attack.weapon.isOathWeapon() && attack.actor.getInventory().contains(attack.weapon::matches)) {
            DualFacedPair.KEY.get(attack.actor).setOathReady(attack.weapon == Weapon.OATH_BLADE,
                    attack.actor.getWorld().getTime() + OATH_COOLDOWN_TICKS);
        }
    }

    public static boolean dancerAttack(@Nullable ServerPlayerEntity actor, ServerPlayerEntity victim, Identifier reason) {
        Attack attack = CURRENT.get();
        return attack != null && attack.actor == actor && actor != victim && attack.targetId == victim.getId()
                && ((attack.weapon == Weapon.DANCER_GUN && GameConstants.DeathReasons.GUN.equals(reason))
                || (attack.weapon == Weapon.DANCER_BLADE && GameConstants.DeathReasons.KNIFE.equals(reason)));
    }

    /**
     * Inside a kill of {@code victim} by {@code reason}: whether it is the later death (a bleed-out) of a wound
     * {@code actor}'s Dancer gun or blade dealt on the pool, which the death cause credits to {@code actor} (owner
     * ruling 5, 2026-12-03: a bleed-out is the attack of the weapon that wounded, so the Dancer's non-lethal weapon
     * stays non-lethal when its wound bleeds out).
     * 在以 {@code reason} 击杀 {@code victim} 的过程中：这是否是 {@code actor} 的独舞者之枪或之刃在血量池上造成的伤口之后的死亡
     * （流血致死），且死因记在 {@code actor} 名下（所有者裁决 5，2026-12-03：流血致死是造成伤口的武器的攻击，因此独舞者的非致死
     * 武器在其伤口流血致死时仍不致死）。
     */
    public static boolean dancerWoundBledOut(@Nullable ServerPlayerEntity actor, ServerPlayerEntity victim,
                                             Identifier reason) {
        WoundFacts<Boolean> wounds = dancerWounds;
        if (actor == null || actor == victim || wounds == null) return false;
        DeathCause cause = DeathCause.of(victim, reason);
        return cause.attacker() == actor && Boolean.TRUE.equals(wounds.atAttack(victim, cause));
    }
}
