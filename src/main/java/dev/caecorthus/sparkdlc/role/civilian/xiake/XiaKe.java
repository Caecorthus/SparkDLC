package dev.caecorthus.sparkdlc.role.civilian.xiake;

import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.FactionRoleDefinition;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleFireService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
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
    public static final Identifier ID = SparkDLC.id("xia_ke");
    public static final Identifier BLADE = SparkDLC.id("blade_of_justice");
    public static final Identifier GUN = SparkDLC.id("gun_of_benevolence");
    public static final Identifier EXECUTION = SparkDLC.id("xia_ke_execution");
    private static final Map<UUID, Strike> STRIKES = new HashMap<>();
    private static Role role;

    private XiaKe() {}

    public static void registerRole() {
        role = SparkFactionApi.registerRole(FactionRoleDefinition.builder(ID, FactionIds.CIVILIAN)
                .color(0x398D79).nativeWatheFaction(Faction.CIVILIAN)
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
            if (!(player instanceof ServerPlayerEntity attacker) || !(entity instanceof ServerPlayerEntity target)
                    || !player.getStackInHand(hand).isOf(SparkDlcItems.bladeOfJustice())
                    || !GameWorldComponent.KEY.get(world).isRunning()) return ActionResult.PASS;
            strike(attacker, target, player.getStackInHand(hand));
            return ActionResult.SUCCESS;
        });
    }

    static void grantLoadout(ServerPlayerEntity player) {
        player.getInventory().offerOrDrop(SparkDlcItems.bladeOfJustice().getDefaultStack());
        player.getInventory().offerOrDrop(SparkDlcItems.gunOfBenevolence().getDefaultStack());
        ExactItemCooldowns.setPastModifiers(player, SparkDlcItems.gunOfBenevolence(), 1200);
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
        GameRecordManager.recordItemUse(attacker, BLADE, target, null);
        ServerWorld world = target.getServerWorld();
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
                    .onLanding(() -> world.sendEntityDamage(target, world.getDamageSources().generic()))
                    .build(), () -> {
                if (BodyHealthComponent.KEY.get(target).isLethal()) {
                    GameFunctions.killPlayer(target, true, attacker, BLADE);
                }
            });
            return;
        }
        Attacks.strike(BodyHit
                .of(target, world.getDamageSources().playerAttack(attacker), attacker, BLADE)
                .onLook(attacker, SECOND_HIT_DAMAGE)
                .onLanding(() -> world.sendEntityDamage(target, world.getDamageSources().generic()))
                .whenVictimDies(() -> {
                    if (!SparkTraitsApi.isLastStandDeathIntercepted(target)) {
                        ExactItemCooldowns.setPastModifiers(attacker, sword.getItem(), 600);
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
            return TypedActionResult.success(stack, world.isClient);
        }
    }

    static boolean fire(ServerPlayerEntity shooter, ItemStack stack) {
        ServerWorld world = shooter.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!canAct(shooter, game) || shooter.getItemCooldownManager().isCoolingDown(stack.getItem())
                || SparkTraitsApi.blocksWeaponAction(shooter, stack)) return false;
        ExactItemCooldowns.setPastModifiers(shooter, stack.getItem(), 200);
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_SHOOT,
                SoundCategory.PLAYERS, 5F, 1F);
        ServerPlayerEntity target = UsecRifleFireService.findPlayerAlongStraightShot(shooter, 30.0, 3);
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
