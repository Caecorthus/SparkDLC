package dev.caecorthus.sparkdlc.trait.killer;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.sabotage.SabotageAccess;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.replay.TraitAchievementRecords;
import dev.caecorthus.sparkdlc.trait.selection.RoleExcludedTraits;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.PsychoModeEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * Shared runtime rules for killer-only traits.
 * 杀手专用天赋的运行时规则集中入口，避免污染阵营翻转服务。
 */
public final class KillerTraitService {
    /** Second Strike as a repeat of the protections. Not saved, not on the wire. / 二次打击作为保护登记表中的一条重复规则。不保存，也不上线路。 */
    public static final Identifier SECOND_STRIKE_REPEAT = SparkDLC.id("second_strike");

    public static final int SHOWMAN_RANGE = 8;
    public static final int SHOWMAN_MAX_PLAYERS = 10;
    public static final int SHOWMAN_MONEY_PER_PLAYER = 8;
    public static final int CORNERED_TEAMMATE_REWARD = 75;
    public static final int CORNERED_LAST_KILLER_REWARD = 200;
    public static final int PARANOID_EXTRA_TICKS = 20 * 20;
    public static final float OPPRESSIVE_DRAIN_MULTIPLIER = 1.2f;
    public static final double THRUST_EXTRA_KNOCKBACK = 0.25;
    public static final Identifier THRUST_KNOCKBACK_MODIFIER_ID = SparkDLC.id("thrust_knockback");
    public static final Identifier CHARISMA_SHOP_PHASE = SparkDLC.id("charisma_discount");
    public static final int MASTER_SABOTEUR_DURATION_PERCENT = 150;
    public static final int SEASONED_WINDUP_PERCENT = 80;
    // Attack cooldown is 20 / attack speed ticks, so a 20% shorter cooldown needs 1 / 0.8 - 1 extra speed.
    // 攻击冷却为 20 / 攻速 刻，冷却缩短 20% 需要额外 1 / 0.8 - 1 的攻速。
    public static final double MANIC_ATTACK_SPEED_BONUS = 0.25;
    public static final Identifier MANIC_ATTACK_SPEED_MODIFIER_ID = SparkDLC.id("manic_attack_speed");

    private static final ThreadLocal<Deque<KillAttempt>> KILL_ATTEMPTS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Boolean> MASTER_SABOTEUR_BLACKOUT = ThreadLocal.withInitial(() -> false);
    private static final EntityAttributeModifier THRUST_KNOCKBACK_MODIFIER = new EntityAttributeModifier(
            THRUST_KNOCKBACK_MODIFIER_ID,
            THRUST_EXTRA_KNOCKBACK,
            EntityAttributeModifier.Operation.ADD_VALUE
    );
    private static final EntityAttributeModifier MANIC_ATTACK_SPEED_MODIFIER = new EntityAttributeModifier(
            MANIC_ATTACK_SPEED_MODIFIER_ID,
            MANIC_ATTACK_SPEED_BONUS,
            EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
    );

    private KillerTraitService() {
    }

    public static void register() {
        // The Showman's witnesses at each wound, for a later bleed-out; a wound listener, which only records.
        // 作秀在每处伤口时的目击者，供之后的流血致死使用；一个只做记录的伤口监听器。
        showmanWitnessFacts = dev.caecorthus.sparkdlc.health.condition.WoundFacts.register(
                KillerTraitService::showmanWitnessesAtWound);
        // Role shops (e.g. the Witch Maiden's) clear and rebuild entries in the default phase,
        // so the discount must wrap the final list; the explicit ordering is required because unlinked phases sort by id.
        // 职业商店（如巫女）会在默认阶段清空并重建条目，魅力必须包装最终列表；
        // 未显式排序的阶段会按 id 排序，因此必须声明排在默认阶段之后。
        BuildShopEntries.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, CHARISMA_SHOP_PHASE);
        BuildShopEntries.EVENT.register(CHARISMA_SHOP_PHASE, (player, context) -> {
            if (!hasEligibleTrait(player, KillerTraits.CHARISMA)) {
                return;
            }
            for (int i = 0; i < context.size(); i++) {
                context.setEntry(i, discountedShopEntry(context.getEntry(i)));
            }
        });
        PsychoModeEvents.ON_PSYCHO_START.register((player, trackActive) -> {
            if (hasEligibleTrait(player, KillerTraits.PARANOID)) {
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                psycho.setPsychoTicks(paranoidPsychoTicks(psycho.getPsychoTicks()));
                psycho.setArmour(paranoidPsychoArmour(psycho.getArmour()));
            }
        });
    }

    public static boolean canSelectKillerTrait(Role role, Collection<Identifier> selectedTraits) {
        return EffectiveTraitService.isOriginalKiller(role)
                && !EffectiveTraitService.hasConscience(selectedTraits)
                && !EffectiveTraitService.hasImpostor(selectedTraits);
    }

    public static boolean canSelectParanoid(Role role, Collection<Identifier> selectedTraits, boolean hasPsychoModeEntry) {
        // A role that excludes Paranoid (SparkTraitsApi.registerRoleExcludedTraits) never rolls it.
        // 排除偏执的职业（SparkTraitsApi.registerRoleExcludedTraits）永远抽不到它。
        return hasPsychoModeEntry && canSelectKillerTrait(role, selectedTraits)
                && !RoleExcludedTraits.excludes(role, KillerTraits.PARANOID);
    }

    public static boolean canSelectThrust(Role role, Collection<Identifier> selectedTraits, boolean hasThrustWeaponAccess) {
        return hasThrustWeaponAccess && canSelectKillerTrait(role, selectedTraits);
    }

    /**
     * The killer traits of the Final Moment Loose End's loadout (Thrust, Second Strike) work for an eligible killer
     * holder, and for the Loose End, who is no killer (Wathe's Loose End cannot use killer items) but is handed them.
     * 亡命徒词条组合中的杀手词条（突刺、二次打击）对合格的杀手持有者生效，也对亡命徒生效：亡命徒不是杀手（Wathe 的亡命徒
     * 不能使用杀手物品），但被直接授予了这些词条。
     */
    static boolean canUseOutlawKillerTrait(boolean activeTrait, boolean eligibleKiller, boolean finalMomentLooseEnd) {
        return activeTrait && (eligibleKiller || finalMomentLooseEnd);
    }

    public static boolean hasPsychoModeShopEntry(PlayerEntity player) {
        return hasShopEntry(player, List.of("psycho_mode"), List.of(WatheItems.PSYCHO_MODE));
    }

    /**
     * Master Saboteur's pool rule: Wathe's shop blackout, or the tablet sabotage, which replaced it (there
     * the trait speeds up prying and hacking and makes the player's lights and engine sabotage harder to repair).
     * 破坏大师的抽取条件：Wathe 商店关灯，或取代它的平板破坏（在那里该词条加快撬箱与入侵，并让本人发起的
     * 灯光破坏和动力破坏更难修）。
     */
    public static boolean canSabotage(PlayerEntity player) {
        return hasBlackoutShopEntry(player) || SabotageAccess.hasSabotageIdentity(player);
    }

    public static boolean hasBlackoutShopEntry(PlayerEntity player) {
        return hasShopEntry(player, List.of("blackout"), List.of(WatheItems.BLACKOUT));
    }

    public static boolean hasThrustWeaponAccess(PlayerEntity player) {
        if (player == null) {
            return false;
        }
        for (ShopEntry entry : ShopUtils.getShopEntriesForPlayer(player)) {
            if (KillerWeaponTags.isThrustWeapon(entry.stack())) {
                return true;
            }
        }
        return player.getInventory().contains(KillerWeaponTags::isThrustWeapon);
    }

    private static boolean hasShopEntry(PlayerEntity player, Collection<String> ids, Collection<Item> items) {
        if (player == null) {
            return false;
        }
        for (ShopEntry entry : ShopUtils.getShopEntriesForPlayer(player)) {
            if (ids.contains(entry.id()) || items.stream().anyMatch(item -> entry.stack().isOf(item))) {
                return true;
            }
        }
        return false;
    }

    public static int bloodthirstyCooldown(int duration, int killCount, int totalPlayers) {
        if (duration <= 0) {
            return duration;
        }
        int stacks = Math.min(Math.max(0, killCount), Math.max(0, totalPlayers / 3));
        if (stacks <= 0) {
            return duration;
        }
        float multiplier = 1.0f - stacks * 0.05f;
        return Math.max(1, (int) (duration * multiplier));
    }

    public static int bloodthirstyCooldown(ServerPlayerEntity player, int duration) {
        if (!hasEligibleTrait(player, KillerTraits.BLOODTHIRSTY)) {
            return duration;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return bloodthirstyCooldown(
                duration,
                TraitPlayerComponent.KEY.get(player).getBloodthirstyKillCount(),
                game.getAllPlayers().size()
        );
    }

    public static int showmanReward(int nearbyAlivePlayers) {
        return Math.min(Math.max(0, nearbyAlivePlayers), SHOWMAN_MAX_PLAYERS) * SHOWMAN_MONEY_PER_PLAYER;
    }

    public static int plunderedAmount(int victimBalance) {
        return Math.max(0, victimBalance) / 3;
    }

    public static int charismaPrice(int price) {
        if (price <= 0) {
            return price;
        }
        return Math.max(0, (int) (price * 0.9f));
    }

    public static int effectiveCharismaPurchasePrice(PlayerEntity player, ShopEntry entry) {
        if (!hasEligibleTrait(player, KillerTraits.CHARISMA) || entry instanceof DiscountedShopEntry) {
            return entry.price();
        }
        return charismaPrice(entry.price());
    }

    /**
     * Returns a shop entry wrapped with the charisma discount when the player actually owns that trait.
     * 当且仅当玩家真实拥有【魅力】词条时，返回一个已包装的折扣商店条目。
     *
     * <p>这会让商店界面显示的价格和最终购买结算保持一致；若条目已经是折扣包装或价格本来就是非正数，
     * 则直接原样返回，避免重复打折。</p>
     */
    public static @Nullable ShopEntry applyCharismaDiscount(PlayerEntity player, @Nullable ShopEntry entry) {
        if (player == null || entry == null
                || !hasEligibleTrait(player, KillerTraits.CHARISMA)
                || entry instanceof DiscountedShopEntry
                || entry.price() <= 0) {
            return entry;
        }
        return discountedShopEntry(entry);
    }

    /**
     * Scopes one shop blackout to its buyer so only a Master Saboteur's own blackout is extended.
     * 将一次商店关灯限定到购买者，只延长破坏大师本人发起的关灯。
     */
    public static boolean triggerBlackoutFor(PlayerEntity initiator, BooleanSupplier trigger) {
        boolean previous = MASTER_SABOTEUR_BLACKOUT.get();
        MASTER_SABOTEUR_BLACKOUT.set(hasEligibleTrait(initiator, KillerTraits.MASTER_SABOTEUR));
        try {
            return trigger.getAsBoolean();
        } finally {
            if (previous) {
                MASTER_SABOTEUR_BLACKOUT.set(true);
            } else {
                MASTER_SABOTEUR_BLACKOUT.remove();
            }
        }
    }

    public static int masterSaboteurBlackoutDuration(int duration) {
        return masterSaboteurBlackoutDuration(duration, MASTER_SABOTEUR_BLACKOUT.get());
    }

    static int masterSaboteurBlackoutDuration(int duration, boolean ownBlackout) {
        if (!ownBlackout || duration <= 0) {
            return duration;
        }
        return (int) Math.min(Integer.MAX_VALUE, (long) duration * MASTER_SABOTEUR_DURATION_PERCENT / 100);
    }

    public static int seasonedKnifeReleaseThreshold(PlayerEntity player, int threshold) {
        return seasonedKnifeReleaseThreshold(threshold, hasEligibleTrait(player, KillerTraits.SEASONED));
    }

    /**
     * Wathe accepts a stab once elapsed use ticks exceed the threshold, so the windup is threshold + 1 ticks.
     * Wathe 在已用刻数超过阈值后才接受出刀，因此前摇为阈值加一刻。
     */
    static int seasonedKnifeReleaseThreshold(int threshold, boolean seasoned) {
        if (!seasoned || threshold <= 0) {
            return threshold;
        }
        int windupTicks = ((threshold + 1) * SEASONED_WINDUP_PERCENT + 99) / 100;
        return Math.max(0, windupTicks - 1);
    }

    public static int paranoidPsychoTicks(int originalTicks) {
        return originalTicks + PARANOID_EXTRA_TICKS;
    }

    static int paranoidPsychoArmour(int currentArmour) {
        return currentArmour + 1;
    }

    static int corneredReward(boolean becomesSoleTeammate) {
        return becomesSoleTeammate ? CORNERED_LAST_KILLER_REWARD : CORNERED_TEAMMATE_REWARD;
    }

    static boolean shouldCountShowmanWitness(
            boolean sameAsVictim,
            boolean sameAsKiller,
            boolean playingAndAlive,
            boolean withinRange
    ) {
        return !sameAsVictim && !sameAsKiller && playingAndAlive && withinRange;
    }

    public static float oppressiveAdjustedMood(float currentMood, float proposedMood, boolean oppressiveActive) {
        if (!oppressiveActive || proposedMood >= currentMood) {
            return proposedMood;
        }
        return currentMood - (currentMood - proposedMood) * OPPRESSIVE_DRAIN_MULTIPLIER;
    }

    public static float oppressiveAdjustedMood(float currentMood, float proposedMood, PlayerEntity affectedPlayer) {
        // Rising or unchanged mood is never amplified, so skip the world scan.
        // 理智上升或不变时不会被放大，因此跳过整个世界的扫描。
        if (proposedMood >= currentMood) {
            return proposedMood;
        }
        return oppressiveAdjustedMood(currentMood, proposedMood, hasActiveOppressiveInWorld(affectedPlayer));
    }

    /**
     * Second Strike, registered as an {@code attack.api.AttackRepeat}, the same in both damage modes: an attack a
     * shield took whole lands once more when its attacker is an eligible holder of the trait (owner 2026-11-30: every
     * shield counts, the Democracy Shield and the vest, the Ninja's parry, the Guardian Angel's and the Specter's
     * shields, the curtain, the Bell Ringer's layer and the native layers included). The core asks it, never about the
     * repeat itself: on the pool the landing repeats the hit, in classic mode the outer kill wrap runs the kill once
     * more. Not for a forced kill, an attack nobody answers for, nor one the holder makes on himself.
     *
     * <p>Until 2026-12-03 the classic kill was retried here, by a snapshot around the kill call, only after the psycho
     * armour, Iron Man or whiskey had been consumed, and the Democracy Shield mirrored the retry for its own gear by
     * {@code SparkTraitsApi.hasActiveTrait}; the owner's rule now holds in classic mode too, and both use this one
     * check. The eligible holder ({@link #hasEligibleTrait}: an original killer without Conscience or Impostor) is
     * the one every other killer trait asks: Second Strike is a killer trait, and Conscience excludes the killer
     * traits. The Final Moment Loose End is the one other holder (owner 2026-12-04: its loadout carries Second
     * Strike), as for Thrust ({@link #canUseOutlawKillerTrait}).</p>
     * 二次打击，注册为 {@code attack.api.AttackRepeat}，两种伤害模式相同：被护盾整个接下的攻击，在攻击者是该词条的合格持有者时再落
     * 一次（所有者 2026-11-30：每一种护盾都算，民主盾牌与防弹衣、忍者格挡、守护天使与幽魂的护盾、谢幕护盾、敲钟人护盾层以及各原生
     * 护盾层）。由核心询问，且从不就重复的那一次询问：血量池上由落点重复这一击，原模式下由最外层的击杀包装再执行一次击杀。强制击杀、
     * 无人负责的攻击以及持有者对自己的攻击都不重复。
     *
     * <p>2026-12-03 之前，原模式的击杀在此通过击杀调用外围的快照重试，且只在疯魔护甲、铁人或威士忌被消耗之后；民主盾牌则按
     * {@code SparkTraitsApi.hasActiveTrait} 为自己的装备模拟重试；如今所有者的规则在原模式下同样成立，两者使用这同一个判断。合格持有者
     * （{@link #hasEligibleTrait}：没有善良或内鬼词条的原始杀手）与其他所有杀手词条的判断相同：二次打击是杀手词条，而善良排斥杀手词条。
     * 终局时刻的亡命徒是唯一的另一种持有者（所有者 2026-12-04：其词条组合带有二次打击），与突刺相同（{@link #canUseOutlawKillerTrait}）。</p>
     */
    public static boolean repeatsShieldedHit(Attack attack) {
        ServerPlayerEntity killer = attack.killer();
        return !attack.forced() && killer != null && killer != attack.victim()
                && canUseOutlawKillerTrait(
                        TraitPlayerComponent.KEY.get(killer).hasActiveTrait(KillerTraits.SECOND_STRIKE),
                        hasEligibleKillerTraitOwner(killer),
                        LastStandFinalMomentService.isFinalMomentLooseEnd(killer));
    }

    /**
     * Opens the kill attempt of one {@code killPlayer} call ({@code TraitKillRulesMixin}, the traits' wrap), which
     * keeps its force flag for {@link #isCurrentKillAttemptForced}. / 打开一次 {@code killPlayer} 调用的击杀尝试
     * （{@code TraitKillRulesMixin}，词条的包装），保存其强制标记供 {@link #isCurrentKillAttemptForced} 使用。
     */
    public static void beginKillAttempt(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, boolean force) {
        KILL_ATTEMPTS.get().push(new KillAttempt(force));
    }

    /**
     * Whether the innermost killPlayer call on this thread runs with Wathe's force flag (Last Escape's train deaths
     * included). KillPlayer.BEFORE does not expose it, and Wathe ignores a BEFORE cancel for forced kills, so a
     * listener that would start a fake death asks here first. False outside a kill attempt.
     * 当前线程最内层的 killPlayer 调用是否带有 Wathe 的强制标记（含绝处逢生的列车死亡）。KillPlayer.BEFORE 不提供该标记，
     * 而 Wathe 会无视强制击杀的 BEFORE 取消，因此准备启动假死的监听需先在此查询。不在击杀尝试内时返回 false。
     */
    public static boolean isCurrentKillAttemptForced() {
        KillAttempt attempt = KILL_ATTEMPTS.get().peek();
        if (attempt == null) {
            KILL_ATTEMPTS.remove();
            return false;
        }
        return attempt.forced;
    }

    /**
     * Last Escape's activation inside a kill. It used to keep the kill-time Second Strike retry from reading the psycho
     * armour its activation clears as a spent shield; since Second Strike is the attack core's repeat (2026-12-03),
     * which only a shield's own answer triggers, nothing needs it, and it only leaves the attempt as it is.
     * 击杀中脱险的触发。它过去用于防止击杀时的二次打击重试把触发时清除的疯魔护甲当作被消耗的护盾；自二次打击改为攻击核心的重复规则
     * （2026-12-03，只由护盾自己的答复触发）以来不再需要它，它只让尝试保持原样。
     */
    public static void terminateKillAttempt() {
        if (KILL_ATTEMPTS.get().isEmpty()) {
            KILL_ATTEMPTS.remove();
        }
    }

    public static void abortKillAttempt() {
        Deque<KillAttempt> attempts = KILL_ATTEMPTS.get();
        if (!attempts.isEmpty()) attempts.pop();
        if (attempts.isEmpty()) KILL_ATTEMPTS.remove();
    }

    /**
     * Closes the kill attempt of a {@code killPlayer} call that returned. Second Strike no longer retries here: the
     * attack core repeats an attack a shield took whole ({@link #repeatsShieldedHit}).
     * 关闭一次已返回的 {@code killPlayer} 调用的击杀尝试。二次打击不再在此重试：由攻击核心重复被护盾整个接下的攻击
     * （{@link #repeatsShieldedHit}）。
     */
    public static void finishKillAttempt(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force
    ) {
        abortKillAttempt();
    }

    public static void handleAfterRealKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (killer != null && victim != killer && hasEligibleKillerTraitOwner(killer)) {
            TraitPlayerComponent killerTraits = TraitPlayerComponent.KEY.get(killer);
            if (killerTraits.hasActiveTrait(KillerTraits.BLOODTHIRSTY)) {
                killerTraits.incrementBloodthirstyKillCount();
            }
            if (killerTraits.hasActiveTrait(KillerTraits.THE_SHOWMAN)) {
                int witnesses = showmanWitnesses(victim, killer, deathReason);
                int reward = showmanReward(witnesses);
                if (reward > 0) {
                    PlayerShopComponent.KEY.get(killer).addToBalance(reward);
                    TraitAchievementRecords.recordShowmanReward(killer, victim, witnesses, reward);
                }
            }
            if (killerTraits.hasActiveTrait(KillerTraits.PLUNDERER)) {
                PlayerShopComponent victimShop = PlayerShopComponent.KEY.get(victim);
                int stolen = plunderedAmount(victimShop.getBalance());
                if (stolen > 0) {
                    victimShop.setBalance(victimShop.getBalance() - stolen);
                    PlayerShopComponent.KEY.get(killer).addToBalance(stolen);
                    TraitAchievementRecords.recordPlundererSteal(killer, victim, stolen);
                }
            }
        }
        handleCorneredAfterRealKill(victim);
    }

    public static boolean isCorneredTeamMember(Role role, Collection<Identifier> traits) {
        if (EffectiveTraitService.hasConscience(traits)) {
            return false;
        }
        return EffectiveTraitService.hasImpostor(traits) || EffectiveTraitService.isOriginalKiller(role);
    }

    public static void updateThrustKnockback(PlayerEntity player) {
        EntityAttributeInstance knockback = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_KNOCKBACK);
        if (knockback == null) {
            return;
        }
        TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(player);
        // Runs every tick for every player: without Thrust there is only a stale modifier to remove.
        // 每个玩家每 tick 都会执行：没有突刺时只需移除残留的修饰。
        if (!traits.hasActiveTrait(KillerTraits.THRUST)) {
            if (knockback.hasModifier(THRUST_KNOCKBACK_MODIFIER_ID)) {
                knockback.removeModifier(THRUST_KNOCKBACK_MODIFIER_ID);
            }
            return;
        }
        boolean active = canUseOutlawKillerTrait(
                traits.hasActiveTrait(KillerTraits.THRUST),
                hasEligibleKillerTraitOwner(player),
                LastStandFinalMomentService.isFinalMomentLooseEnd(player)
        ) && isHoldingThrustWeapon(player);
        if (active && !knockback.hasModifier(THRUST_KNOCKBACK_MODIFIER_ID)) {
            knockback.addTemporaryModifier(THRUST_KNOCKBACK_MODIFIER);
        } else if (!active && knockback.hasModifier(THRUST_KNOCKBACK_MODIFIER_ID)) {
            knockback.removeModifier(THRUST_KNOCKBACK_MODIFIER_ID);
        }
    }

    public static void updateManicAttackSpeed(PlayerEntity player) {
        EntityAttributeInstance attackSpeed = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_SPEED);
        if (attackSpeed == null) {
            return;
        }
        boolean active = player.getMainHandStack().isOf(WatheItems.BAT) && hasEligibleTrait(player, KillerTraits.MANIC);
        if (active && !attackSpeed.hasModifier(MANIC_ATTACK_SPEED_MODIFIER_ID)) {
            attackSpeed.addTemporaryModifier(MANIC_ATTACK_SPEED_MODIFIER);
        } else if (!active && attackSpeed.hasModifier(MANIC_ATTACK_SPEED_MODIFIER_ID)) {
            attackSpeed.removeModifier(MANIC_ATTACK_SPEED_MODIFIER_ID);
        }
    }

    /**
     * {@code entry} with {@code listed} applied to the row that carries its listed price: {@code entry} itself, or,
     * under a Charisma wrapper, the wrapped row, which is then wrapped again so Charisma is computed from the new
     * price. Returns {@code entry} itself when {@code listed} returned the row it was given.
     * 把 {@code listed} 作用到带有上架价的那个条目后的 {@code entry}：{@code entry} 本身，或魅力包装之下被包装的条目；后者随后
     * 重新包装，让魅力按新价格计算。{@code listed} 原样返回传入的条目时，返回 {@code entry} 本身。
     */
    public static ShopEntry mapListedShopEntry(ShopEntry entry, UnaryOperator<ShopEntry> listed) {
        if (entry instanceof DiscountedShopEntry discounted) {
            ShopEntry mapped = listed.apply(discounted.delegate);
            return mapped == discounted.delegate ? entry : discountedShopEntry(mapped);
        }
        return listed.apply(entry);
    }

    private static ShopEntry discountedShopEntry(ShopEntry entry) {
        if (entry instanceof DiscountedShopEntry || entry.price() <= 0) {
            return entry;
        }
        return new DiscountedShopEntry(entry);
    }

    /** The Showman's witnesses at each pool wound ({@link #showmanWitnessesAtWound}). / 作秀在血量池每处伤口时的目击者。 */
    private static dev.caecorthus.sparkdlc.health.condition.WoundFacts<Integer> showmanWitnessFacts;

    /**
     * The Showman's witnesses of a kill, judged at its attack: counted now for a death at once, and for a death that
     * came later than its attack (a bleed-out) those counted when the wound was dealt (0 when the killer was no
     * Showman then).
     * 作秀一次击杀的目击者，按其攻击时评判：当场死亡此刻计数；晚于其攻击的死亡（流血致死）取伤口落下时的计数（届时击杀者不是作秀
     * 则为 0）。
     */
    private static int showmanWitnesses(ServerPlayerEntity victim, ServerPlayerEntity killer, Identifier deathReason) {
        var cause = dev.caecorthus.sparkdlc.attack.api.DeathCause.of(victim, deathReason);
        if (!cause.ofCondition()) {
            return countNearbyAlivePlayers(victim, killer);
        }
        var facts = showmanWitnessFacts;
        Integer atWound = facts == null ? null : facts.atAttack(victim, cause);
        return atWound == null ? 0 : atWound;
    }

    /** The witnesses of a pool wound dealt by an eligible Showman, else null. / 合格的作秀造成的血量池伤口的目击者，否则为 null。 */
    private static @Nullable Integer showmanWitnessesAtWound(dev.caecorthus.sparkdlc.health.BodyHit hit) {
        ServerPlayerEntity killer = hit.killer();
        if (killer == null || !hasEligibleKillerTraitOwner(killer)
                || !TraitPlayerComponent.KEY.get(killer).hasActiveTrait(KillerTraits.THE_SHOWMAN)) {
            return null;
        }
        return countNearbyAlivePlayers(hit.victim(), killer);
    }

    private static int countNearbyAlivePlayers(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer) {
        if (!(victim.getWorld() instanceof ServerWorld world)) {
            return 0;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        double rangeSquared = SHOWMAN_RANGE * SHOWMAN_RANGE;
        int count = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            boolean sameAsVictim = player.getUuid().equals(victim.getUuid());
            boolean sameAsKiller = killer != null && player.getUuid().equals(killer.getUuid());
            boolean alive = game.hasAnyRole(player) && !game.isPlayerDead(player.getUuid());
            boolean withinRange = player.squaredDistanceTo(victim) <= rangeSquared;
            if (shouldCountShowmanWitness(sameAsVictim, sameAsKiller, alive, withinRange)) {
                count++;
            }
        }
        return count;
    }

    private static void handleCorneredAfterRealKill(ServerPlayerEntity victim) {
        ServerWorld world = victim.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!isCorneredTeamMember(game.getRole(victim), TraitPlayerComponent.KEY.get(victim).getActiveTraitIds())) {
            return;
        }

        int aliveTeamMembers = countAliveCorneredTeamMembers(world, game);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.getUuid().equals(victim.getUuid()) || !isAliveInGame(player, game)) {
                continue;
            }
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(player);
            if (!traits.hasActiveTrait(KillerTraits.CORNERED) || !hasEligibleKillerTraitOwner(player)) {
                continue;
            }
            boolean becomesSoleTeammate = aliveTeamMembers == 1
                    && isCorneredTeamMember(game.getRole(player), traits.getActiveTraitIds())
                    && !traits.hasCorneredLastKillerRewardPaid();
            PlayerShopComponent.KEY.get(player).addToBalance(corneredReward(becomesSoleTeammate));
            if (becomesSoleTeammate) {
                traits.markCorneredLastKillerRewardPaid();
            }
        }
    }

    private static int countAliveCorneredTeamMembers(ServerWorld world, GameWorldComponent game) {
        int count = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (isAliveInGame(player, game)
                    && isCorneredTeamMember(game.getRole(player), TraitPlayerComponent.KEY.get(player).getActiveTraitIds())) {
                count++;
            }
        }
        return count;
    }

    private static boolean isAliveInGame(ServerPlayerEntity player, GameWorldComponent game) {
        return game.hasAnyRole(player) && !game.isPlayerDead(player.getUuid());
    }

    private static boolean hasActiveOppressiveInWorld(PlayerEntity affectedPlayer) {
        if (affectedPlayer == null || !(affectedPlayer.getWorld() instanceof ServerWorld world)) {
            return false;
        }
        // Every player's mood tick asks the same question, so scan the world once per tick.
        // 每个玩家的理智 tick 都会问同一个问题，因此每 tick 只扫描一次世界。
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(world);
        long time = world.getTime();
        int serverTick = world.getServer().getTicks();
        Boolean cached = traitWorld.oppressiveActiveAt(time, serverTick);
        if (cached != null) {
            return cached;
        }
        boolean active = scanActiveOppressive(world);
        traitWorld.rememberOppressiveActive(time, serverTick, active);
        return active;
    }

    private static boolean scanActiveOppressive(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (hasEligibleTrait(player, KillerTraits.OPPRESSIVE)
                    && GameFunctions.isPlayerPlayingAndAlive(player)
                    && !SwallowedPlayerComponent.isPlayerSwallowed(player)
                    && game.hasAnyRole(player)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHoldingThrustWeapon(PlayerEntity player) {
        return KillerWeaponTags.isThrustWeapon(player.getMainHandStack());
    }

    static boolean hasEligibleTrait(PlayerEntity player, Identifier traitId) {
        return player != null
                && TraitPlayerComponent.KEY.get(player).hasActiveTrait(traitId)
                && hasEligibleKillerTraitOwner(player);
    }

    private static boolean hasEligibleKillerTraitOwner(PlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return canSelectKillerTrait(game.getRole(player), TraitPlayerComponent.KEY.get(player).getActiveTraitIds());
    }

    /** One {@code killPlayer} call on this thread. / 本线程上的一次 {@code killPlayer} 调用。 */
    private record KillAttempt(boolean forced) {
        // forced: Wathe's force flag for this attempt, as passed on to the wrapped killPlayer. / 本次尝试传给 killPlayer 的强制标记。
    }

    private static final class DiscountedShopEntry extends ShopEntry {
        private final ShopEntry delegate;

        private DiscountedShopEntry(ShopEntry delegate) {
            super(
                    delegate.id(),
                    delegate.displayStack(),
                    delegate.getActualStack(),
                    charismaPrice(delegate.price()),
                    delegate.type(),
                    delegate.cooldownTicks(),
                    delegate.initialCooldownTicks(),
                    delegate.maxStock(),
                    null
            );
            this.delegate = delegate;
        }

        @Override
        public boolean onBuy(PlayerEntity player) {
            return delegate.onBuy(player);
        }
    }
}
