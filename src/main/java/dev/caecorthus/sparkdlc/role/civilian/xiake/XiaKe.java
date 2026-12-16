package dev.caecorthus.sparkdlc.role.civilian.xiake;

import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.lethalmark.LethalMarks;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.FactionRoleDefinition;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleFireService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.util.ChargedMeleeFeedback;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.caecorthus.sparkdlc.util.NonlethalMeleeHit;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 侠客 XiaKe, a civilian police seat (PR #21): the Blade of Justice (正义之刃), the Gun of Benevolence (仁之枪) and the
 * Inquest ({@link XiaKeInquest}).
 *
 * <p>The Blade of Justice is an item, never bound to the role (AGENTS.md): any holder playing and alive in an active
 * round strikes with it. Two hits on the same player within 5 s: the first marks (3 s of slowness, every item of the
 * victim locked for 2 s) and the second kills, after which the blade cools down for 30 s if the death holds. Each hit is
 * one attack of the attack core (owner ruling 2, 2026-12-03, "给一个伤害吧"): on the body-health pool the first is a plain
 * {@link #FIRST_HIT_DAMAGE} and the second a {@link #SECOND_HIT_DAMAGE} stab, on the part the striker's look strikes,
 * through armour, each killing only a lethal pool; in classic mode the first never kills (it writes nothing to the
 * body) and the second is the kill. The marks stay in both modes; the cooldown follows a real death, at once or at a
 * bleed-out of the second hit's wound (owner ruling 5).</p>
 *
 * 侠客，平民警位（PR #21）：正义之刃、仁之枪与审讯（{@link XiaKeInquest}）。
 *
 * <p>正义之刃是物品，永不绑定职业（AGENTS.md）：进行中对局里任何在局存活的持有者都可用它出手。5 秒内对同一玩家两次命中：第一击做
 * 标记（3 秒缓慢，受害者的每件物品锁定 2 秒），第二击击杀，死亡成立后刃进入 30 秒冷却。每一击都是攻击核心的一次攻击（所有者裁决 2，
 * 2026-12-03，「给一个伤害吧」）：部位血量池上第一击是一次普通的 {@link #FIRST_HIT_DAMAGE}，第二击是一次 {@link #SECOND_HIT_DAMAGE}
 * 的刺击，落在出手者视线击中的部位并经过护甲，都只在血量池致死时击杀；原模式下第一击从不致死（它不向身体写入任何东西），第二击即
 * 击杀。标记在两种模式下都保留；冷却跟随真实的死亡，立即或在第二击的伤口流血致死时支付（所有者裁决 5）。</p>
 */
public final class XiaKe {
    /**
     * The Blade of Justice's first hit on the body-health pool, vanilla points (owner ruling 2, 2026-12-03: a plain 0.5).
     * 正义之刃第一击在部位血量池上的伤害，原版点数（所有者裁决 2，2026-12-03：普通的 0.5）。
     */
    public static final float FIRST_HIT_DAMAGE = 0.5F;
    /**
     * The Blade of Justice's second hit within the window on the body-health pool, vanilla points (owner ruling 2,
     * 2026-12-03: a 7.0 stab, as the knife). / 正义之刃在窗口内的第二击在部位血量池上的伤害，原版点数（所有者裁决 2，
     * 2026-12-03：一次 7.0 的刺击，与小刀相同）。
     */
    public static final float SECOND_HIT_DAMAGE = 7.0F;
    /**
     * The Blade of Justice's cooldown at round start, 45 s before trait modifiers (owner 2026-12-14).
     * 正义之刃的开局冷却，词条倍率生效前为 45 秒（所有者 2026-12-14）。
     */
    public static final int BLADE_OPENING_COOLDOWN_TICKS = 900;
    public static final Identifier ID = SparkDLC.id("xia_ke");
    public static final Identifier BLADE = SparkDLC.id("blade_of_justice");
    public static final Identifier GUN = SparkDLC.id("gun_of_benevolence");
    public static final Identifier EXECUTION = SparkDLC.id("xia_ke_execution");
    private static final Map<UUID, Strike> STRIKES = new HashMap<>();
    private static Role role;

    private XiaKe() {}

    public static void registerRole() {
        role = SparkFactionApi.registerRole(FactionRoleDefinition.builder(ID, FactionIds.CIVILIAN)
                .color(0x12725A).nativeWatheFaction(Faction.CIVILIAN)
                .moodType(WatheRoles.VETERAN.getMoodType()).maxSprintTime(WatheRoles.VETERAN.getMaxSprintTime())
                .appearanceCondition(context -> false).build());
        PoliceRoles.register(ID);
    }

    public static boolean isRole(@Nullable Role current) {
        return current != null && ID.equals(current.identifier());
    }

    /** Replace at most one veteran seat. A lone seat is a coin flip; subsequent seats stay veteran. /
     * 仅替换一个老兵警位；只有一个名额时二选一，后续名额仍归老兵。 */
    public static Role chooseVeteranSeat(ServerWorld world, GameWorldComponent game, int players, int policeSeats) {
        if (players < 18 || !game.isRoleEnabled(role) || !game.getAllWithRole(role).isEmpty()) return WatheRoles.VETERAN;
        return policeSeats >= 6 || world.getRandom().nextBoolean() ? role : WatheRoles.VETERAN;
    }

    public static void registerGameplay() {
        SparkTraitsApi.registerTerminalDeathReasonAllowingLastEscape(EXECUTION);
        FeigningVictims.registerFeignPiercingReason(EXECUTION);
        XiaKeInquest.register();
        // Next-hit sight: the blade's open window outlines its marked victim for whoever struck the first hit.
        // 下一击透视：剑的窗口未结束时，打出第一击的人会看到被标记者的描边。
        LethalMarks.registerSource(XiaKe::pendingVictims);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) {
                for (ServerPlayerEntity player : server.getPlayers()) {
                    if (isRole(game.getRole(player))) grantLoadout(player);
                }
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) ->
                world.getPlayers().forEach(player -> STRIKES.remove(player.getUuid())));
        ResetPlayer.EVENT.register(player -> STRIKES.remove(player.getUuid()));
        ServerDisconnectCleanup.register((player, server) -> STRIKES.remove(player.getUuid()));
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            STRIKES.remove(victim.getUuid());
            GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
            if (isRole(game.getRole(victim)) && game.isPlayerDead(victim.getUuid())
                    && !SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                victim.dropItem(WatheItems.REVOLVER.getDefaultStack(), true, false);
            }
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            ItemStack sword = player.getMainHandStack();
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerEntity)
                    || !sword.isOf(SparkDlcItems.bladeOfJustice()) || !game.isRunning()) return ActionResult.PASS;
            // The swing itself reads no role (items are never role-bound); strike's canAct keeps the server rules.
            // 挥击本身不读取职业（物品永不绑定职业）；服务端规则仍由 strike 的 canAct 判定。
            if (GameFunctions.isPlayerPlayingAndAlive(player)
                    && !player.getItemCooldownManager().isCoolingDown(sword.getItem())) {
                boolean charged = player.getAttackCooldownProgress(0.5F) >= 1.0F;
                player.resetLastAttackedTicks();
                if (charged && player instanceof ServerPlayerEntity attacker && entity instanceof ServerPlayerEntity target) {
                    strike(attacker, target, sword);
                }
            }
            return ActionResult.SUCCESS;
        });
    }

    /**
     * The player {@code attacker} marked with the blade's first hit while its 5 s window is open at {@code now}: the
     * blade's own state, whoever holds it ({@link LethalMarks}). / {@code attacker} 用剑的第一击标记、且其 5 秒窗口在
     * {@code now} 仍未结束的玩家：剑自身的状态，不论持有者是谁（{@link LethalMarks}）。
     */
    static List<UUID> pendingVictims(ServerPlayerEntity attacker, long now) {
        Strike strike = STRIKES.get(attacker.getUuid());
        return strike == null || now > strike.until() ? List.of() : List.of(strike.target());
    }

    /**
     * The round-start kit of the role: both items, the gun locked for an exact 60 s and the blade for
     * {@link #BLADE_OPENING_COOLDOWN_TICKS}. The blade's opening cooldown is written through a plain {@code set} on
     * purpose (owner 2026-12-14, "能吃词条 buff"): the cooldown modifiers on {@code ItemCooldownManager.set} (the Fast
     * Hands trait x0.9, NoellesRoles Stimulation x0.8, ...) shorten it. Traits are committed before
     * {@code ON_FINISH_INITIALIZE}, so they are already in force here. It belongs to this grant, not to the item: a
     * blade obtained any other way has no opening cooldown (items are never role-bound, AGENTS.md).
     * 职业的开局装备：两件物品，枪精确锁定 60 秒，剑锁定 {@link #BLADE_OPENING_COOLDOWN_TICKS}。剑的开局冷却刻意经普通
     * {@code set} 写入（所有者 2026-12-14：「能吃词条 buff」）：挂在 {@code ItemCooldownManager.set} 上的冷却倍率（快手词条
     * ×0.9、NoellesRoles 亢奋 ×0.8 等）会缩短它。词条在 {@code ON_FINISH_INITIALIZE} 之前已提交，此处已生效。它属于这次发放而
     * 非物品本身：以其他方式得到的剑没有开局冷却（物品永不绑定职业，AGENTS.md）。
     */
    static void grantLoadout(ServerPlayerEntity player) {
        player.getInventory().offerOrDrop(SparkDlcItems.bladeOfJustice().getDefaultStack());
        player.getInventory().offerOrDrop(SparkDlcItems.gunOfBenevolence().getDefaultStack());
        ExactItemCooldowns.setPastModifiers(player, SparkDlcItems.gunOfBenevolence(), 1200);
        player.getItemCooldownManager().set(SparkDlcItems.bladeOfJustice(), BLADE_OPENING_COOLDOWN_TICKS);
    }

    static boolean canAct(ServerPlayerEntity player, GameWorldComponent game) {
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && isRole(game.getRole(player))
                && GameFunctions.isPlayerPlayingAndAlive(player) && GameFunctions.isPlayerAliveAndSurvival(player)
                && !SparkTraitsApi.isLastStandPending(player);
    }

    /**
     * Whether {@code holder} may strike with the Blade of Justice now: any holder playing and alive, in survival, in an
     * active round, not waiting on Last Stand; no role is read (AGENTS.md). / {@code holder} 此刻能否用正义之刃出手：进行中
     * 对局里任何在局存活、处于生存模式、未在等待最后一搏的持有者；不读取职业（AGENTS.md）。
     */
    static boolean canStrike(ServerPlayerEntity holder, GameWorldComponent game) {
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(holder) && GameFunctions.isPlayerAliveAndSurvival(holder)
                && !SparkTraitsApi.isLastStandPending(holder);
    }

    static void strike(ServerPlayerEntity attacker, ServerPlayerEntity target, ItemStack sword) {
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getWorld());
        if (!canStrike(attacker, game) || attacker == target || !GameFunctions.isPlayerPlayingAndAlive(target)
                || !GameFunctions.isPlayerAliveAndSurvival(target)
                || !attacker.canInteractWithEntityIn(target.getBoundingBox(), 0)
                || !attacker.canSee(target)
                || attacker.getItemCooldownManager().isCoolingDown(sword.getItem())
                || !SparkFactionApi.canAffectPlayer(attacker, target, BLADE, game)
                || SparkTraitsApi.blocksWeaponAction(attacker, sword)) return;
        long now = attacker.getWorld().getTime();
        Strike previous = STRIKES.remove(attacker.getUuid());
        if (SparkTraitsApi.shouldCancelMeleeAttack(attacker, target, sword)) return;
        ChargedMeleeFeedback.play(attacker, target, true);
        GameRecordManager.recordItemUse(attacker, BLADE, target, null);
        ServerWorld world = target.getServerWorld();
        NonlethalMeleeHit.apply(attacker, target);
        if (previous == null || !previous.target().equals(target.getUuid()) || now > previous.until()) {
            STRIKES.put(attacker.getUuid(), new Strike(target.getUuid(), now + 100));
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 0));
            ForcedCooldowns.raiseAll(target, CooldownKind.ITEM, 40);
            // The first hit kills only a body it leaves lethal: a classic strike writes nothing to the body, so there it
            // never kills, as it never did. / 第一击只会杀死被它打到致死的身体：原模式出手不向身体写入任何东西，因此在原模式下
            // 它从不致死，与以往一致。
            Attacks.strike(BodyHit
                    .of(target, world.getDamageSources().playerAttack(attacker), attacker, BLADE)
                    .onLook(attacker, FIRST_HIT_DAMAGE)
                    .build(), () -> {
                if (BodyHealthComponent.KEY.get(target).isLethal()) {
                    GameFunctions.killPlayer(target, true, attacker, BLADE);
                }
            });
            return;
        }
        // Read before the strike: a blade kill of an effective civilian kills the XiaKe (PR #26, an Impostor excepted),
        // judged in whenVictimDies so a pool death or a later bleed-out of this wound counts like a classic kill.
        // 在出手前读取：剑杀死有效平民时侠客随之死亡（PR #26，内鬼除外）；在 whenVictimDies 中判定，因此血量池上的死亡或此伤口
        // 之后的失血与原模式击杀同样计入。
        boolean innocent = FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(target, game));
        boolean impostor = SparkTraitsApi.hasActiveTrait(attacker, TraitIds.IMPOSTOR);
        // Stands Firm voids a same-side blow, so the victim never dies and whenVictimDies never pays; yet the voided
        // blow is itself proof that the Xia Ke struck his own side to kill (owner 2026-12-12, "侠客打立场坚定不会小脑"), as
        // Wathe's revolver punishes a shot at an innocent whatever became of it. So a killing blow that Stands Firm
        // itself voids on an effective civilian costs the Xia Ke the same 小脑: the core names the immunity that voided
        // the blow, so one an earlier immunity voided (a Judge's kill ban on the Xia Ke, say) and every shield still
        // cost nothing.
        // 立场坚定使同阵营的攻击无效，受害者不会死，whenVictimDies 也就不会支付；但这一击被判无效本身就证明侠客为杀人而砍向了
        // 自己一方（所有者 2026-12-12：“侠客打立场坚定不会小脑”），与 Wathe 左轮无论结果如何都惩罚射向好人的一枪一致。因此由立场
        // 坚定本身对有效平民判为无效的致命一击，同样让侠客小脑：核心会指明判其无效的免疫，因此被更早的免疫判为无效的一击（例如
        // 侠客身负法官的禁杀判决）以及所有护盾仍不付出代价。
        Attacks.strike(BodyHit
                .of(target, world.getDamageSources().playerAttack(attacker), attacker, BLADE)
                .onLook(attacker, SECOND_HIT_DAMAGE)
                .whenVoidedBy(SparkTraitsApi.standsFirmProtection(), () -> {
                    if (innocent && !impostor && GameFunctions.isPlayerPlayingAndAlive(attacker)) {
                        GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
                    }
                })
                .whenVictimDies(() -> {
                    if (!SparkTraitsApi.isLastStandDeathIntercepted(target)) {
                        ExactItemCooldowns.setPastModifiers(attacker, sword.getItem(), 600);
                        if (innocent && !impostor && GameFunctions.isPlayerPlayingAndAlive(attacker)) {
                            GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
                        }
                    }
                })
                .build(), () -> GameFunctions.killPlayer(target, true, attacker, BLADE));
    }

    /**
     * 仁之枪: a non-lethal 30-block shot through at most three blocks, fired by this item's own use. It is deliberately
     * not in {@code wathe:guns}: Wathe's {@code wathe:gunshoot} receiver kills with any tagged item, and the tag's other
     * consumers would treat it as a real gun. The client gives it the gun pose itself ({@code XiaKeGunArmPoseMixin},
     * {@code XiaKeGunEquipMixin}).
     * 仁之枪：由本物品自身的使用发射、射程 30 格、至多穿透三格方块的非致命射击。刻意不放入 {@code wathe:guns}：Wathe 的
     * {@code wathe:gunshoot} 接收器会用任何带标签的物品直接击杀，标签的其他使用方也会把它当作真枪。持枪姿势由客户端自行提供
     * （{@code XiaKeGunArmPoseMixin}、{@code XiaKeGunEquipMixin}）。
     */
    public static final class BenevolenceGunItem extends Item {
        public BenevolenceGunItem(Settings settings) {
            super(settings);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(stack);
            if (user instanceof ServerPlayerEntity player && !fire(player, stack)) return TypedActionResult.fail(stack);
            return TypedActionResult.consume(stack);
        }
    }

    static boolean fire(ServerPlayerEntity shooter, ItemStack stack) {
        ServerWorld world = shooter.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!canAct(shooter, game) || shooter.getItemCooldownManager().isCoolingDown(stack.getItem())
                || SparkTraitsApi.blocksWeaponAction(shooter, stack)) return false;
        int cooldown = SparkTraitsApi.hasActiveTrait(shooter, TraitIds.FAST_RELOAD) ? 140 : 200;
        ExactItemCooldowns.setPastModifiers(shooter, stack.getItem(), cooldown);
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_SHOOT,
                SoundCategory.PLAYERS, 5F, 1F);
        var muzzle = new ShootMuzzleS2CPayload(shooter.getUuidAsString());
        for (ServerPlayerEntity tracking : PlayerLookup.tracking(shooter)) {
            if (ServerPlayNetworking.canSend(tracking, ShootMuzzleS2CPayload.ID)) {
                ServerPlayNetworking.send(tracking, muzzle);
            }
        }
        if (ServerPlayNetworking.canSend(shooter, ShootMuzzleS2CPayload.ID)) {
            ServerPlayNetworking.send(shooter, muzzle);
        }
        if (ServerPlayNetworking.canSend(shooter, XiaKePackets.GunFired.ID)) {
            ServerPlayNetworking.send(shooter, new XiaKePackets.GunFired());
        }
        ServerPlayerEntity target = UsecRifleFireService.fireStraightShot(shooter, 30.0, 3,
                SeekerBreakSource.BENEVOLENCE_GUN);
        if (target != null && SparkFactionApi.canAffectPlayer(shooter, target, GUN, game)) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 100, 0));
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 2));
            ForcedCooldowns.raiseAll(target, CooldownKind.ITEM, 100);
        }
        GameRecordManager.recordItemUse(shooter, GUN, target, null);
        return true;
    }

    private record Strike(UUID target, long until) {}
}
