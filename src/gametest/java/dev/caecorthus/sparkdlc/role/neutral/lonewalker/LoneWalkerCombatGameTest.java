package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.gun.WatheGunRules;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.RoleSpeech;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Lone Walker's combat (PR #53), on real server players in a faked running round: the Outlaw Knife's dash and the
 * Outlaw Gun used by players of other roles (items are never bound to a role) in both damage modes, the gun's slowing
 * beam, the promotion's kit and shield layers and those layers stopping a hit in both modes, and the Lone Walker's win.
 * 孤行者的战斗（PR #53），在伪造的进行中对局里对真实服务端玩家测试：其他身份的玩家在两种伤害模式下使用亡命徒之刀的冲刺与
 * 亡命徒之枪（物品永不绑定身份）、枪的减速光束、晋升时的装备与护盾层以及这些护盾层在两种模式下挡下一击，以及孤行者的胜利。
 */
public final class LoneWalkerCombatGameTest implements FabricGameTest {
    /**
     * Its own batch, so these tests do not change the layout of the default batches (some tests there place players
     * outside their own structure). / 独立批次，使这些测试不改变默认批次的布局（其中有些测试把玩家放在自己的结构之外）。
     */
    private static final String BATCH = "lone_walker_combat";

    /** Facing east (+x). / 面朝东（+x）。 */
    private static final float EAST = -90.0F;

    /**
     * A civilian dashes with the Outlaw Knife at a killer two blocks ahead. Classic mode: the killer dies of a knife
     * kill credited to the civilian. Health mode: the blow is a knife stab, 70 body points on one part, and the killer
     * lives. Either way the dash moves the civilian forward and leaves the dash cooldown on the knife.
     * 平民持亡命徒之刀向两格外的杀手冲刺。经典模式：杀手死于记在平民名下的刀杀。血量模式：这一击就是刀刺，对一个部位造成 70 点
     * 部位伤害，杀手存活。两种模式下冲刺都会让平民前冲，并在刀上留下冲刺冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void anyHolderDashStrikesLikeAKnifeStab(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "dash_" + health)) {
                ServerPlayerEntity holder = table.join("holder", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1), EAST, 0.0F);
                ServerPlayerEntity victim = table.join("victim", WatheRoles.KILLER, new BlockPos(3, 2, 1), 90.0F, 0.0F);
                ItemStack knife = new ItemStack(SparkDlcItems.outlawKnife());
                holder.setStackInHand(Hand.MAIN_HAND, knife);
                check(WatheKnife.PROFILE.matches(knife), "the Outlaw Knife is a Wathe knife to the blade mechanic");
                table.begin(health);
                BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
                if (health) {
                    // Room for one stab on any part. / 让任何部位都容得下一刺。
                    body.scaleMaxAndFill(3.0);
                }
                int before = body.totalHealth();
                knife.onStoppedUsing(table.world, holder, knife.getMaxUseTime(holder) - LoneWalkerRules.KNIFE_CHARGE_TICKS);
                check(holder.getVelocity().x > 0.4, "the dash throws the holder east: " + holder.getVelocity());
                check(holder.getItemCooldownManager().isCoolingDown(knife.getItem()),
                        "a dash hit leaves the dash cooldown on the knife");
                if (health) {
                    check(!table.game.isPlayerDead(victim.getUuid()), "health mode: the stab wounds, the killer lives");
                    int lost = before - body.totalHealth();
                    check(lost == BodyDamageRules.fromVanilla(BladeRules.KNIFE_STAB_DAMAGE),
                            "health mode: the dash deals a knife stab's 70 body points, not " + lost);
                } else {
                    check(table.game.isPlayerDead(victim.getUuid()), "classic mode: the dash kills the killer");
                    checkCause(victim, GameConstants.DeathReasons.KNIFE, holder, "classic mode: the dash");
                }
            }
        }
        context.complete();
    }

    /**
     * A dash whose path is empty strikes nobody and leaves no cooldown. / 路径上空无一人的冲刺不击中任何人，也不留冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void dashAtNobodyStrikesNobody(TestContext context) {
        try (Table table = new Table(context, "dash_empty")) {
            ServerPlayerEntity holder = table.join("holder", WatheRoles.KILLER, new BlockPos(1, 2, 1), EAST, 0.0F);
            ServerPlayerEntity aside = table.join("aside", WatheRoles.CIVILIAN, new BlockPos(2, 2, 4), 0.0F, 0.0F);
            ItemStack knife = new ItemStack(SparkDlcItems.outlawKnife());
            holder.setStackInHand(Hand.MAIN_HAND, knife);
            table.begin(false);
            knife.onStoppedUsing(table.world, holder, knife.getMaxUseTime(holder) - LoneWalkerRules.KNIFE_CHARGE_TICKS);
            check(!table.game.isPlayerDead(aside.getUuid()), "a player beside the path is not struck");
            check(!holder.getItemCooldownManager().isCoolingDown(knife.getItem()), "a missed dash costs no cooldown");
            // A release before the charge is complete does not dash. / 蓄力未完成就松手不会冲刺。
            holder.setVelocity(Vec3d.ZERO);
            knife.onStoppedUsing(table.world, holder, knife.getMaxUseTime(holder) - LoneWalkerRules.KNIFE_CHARGE_TICKS + 1);
            check(holder.getVelocity().lengthSquared() < 1.0e-6, "an uncharged release does not dash");
        }
        context.complete();
    }

    /** A Wraith in adventure mode must not take the dash. / 冒险模式的冤魂不能挡下冲刺。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void dashPassesThroughWraiths(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "ghost_" + health)) {
                ServerPlayerEntity holder = table.join("holder", SparkDlcRoles.loneWalker(), new BlockPos(1, 2, 1), EAST, 0);
                ServerPlayerEntity ghost = table.join("ghost", WatheRoles.CIVILIAN, new BlockPos(2, 2, 1), 0, 0);
                holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.outlawKnife()));
                table.begin(health);
                ghost.changeGameMode(GameMode.ADVENTURE);
                ((GameWorldComponentAccessor) table.game).sparkdlc$getDeadPlayers().add(ghost.getUuid());
                WraithPlayerComponent.KEY.get(ghost).activate(WraithState.Alignment.GOOD);
                OutlawKnifeItem.dash(holder);
                check(!holder.getItemCooldownManager().isCoolingDown(SparkDlcItems.outlawKnife()),
                        "dashing through only a Wraith is a miss");
                ServerPlayerEntity victim = table.join("victim", WatheRoles.KILLER, new BlockPos(3, 2, 1), 0, 0);
                BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
                if (health) body.scaleMaxAndFill(3.0);
                int before = body.totalHealth();
                check(OutlawKnifeItem.dash(holder) == victim, "the dash reaches the player behind the Wraith");
                check(health ? before - body.totalHealth() == BodyDamageRules.fromVanilla(BladeRules.KNIFE_STAB_DAMAGE)
                        : table.game.isPlayerDead(victim.getUuid()), "the dash lands on the living player");
            }
        }
        context.complete();
    }

    /**
     * A killer fires the Outlaw Gun at a civilian five blocks away (inside the test's barrier walls). Classic mode: the civilian dies of a gun kill
     * credited to the killer, and the kill reloads the gun (Wathe's derringer rule). Health mode: the shot is the
     * derringer's 85 body points, the civilian lives (and is slowed by the beam), the gun stays spent, and a spent gun
     * only clicks. The gun's cooldown follows every shot.
     * 杀手用亡命徒之枪射击五格外的平民（在测试的屏障墙之内）。经典模式：平民死于记在杀手名下的枪杀，这次击杀为枪补弹（Wathe 德林加规则）。血量模式：
     * 这一枪就是德林加的 85 点部位伤害，平民存活（并被光束减速），枪保持空膛，空枪只会咔哒。每一枪之后枪都进入冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void anyHolderGunShootsLikeADerringer(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "gun_" + health)) {
                // Pitched a little down so the shot meets the chest. / 略微向下，使这一枪打在胸口。
                float pitch = (float) Math.toDegrees(Math.atan2(0.4, 5.0));
                ServerPlayerEntity shooter = table.join("shooter", WatheRoles.KILLER, new BlockPos(1, 2, 1), EAST, pitch);
                ServerPlayerEntity victim = table.join("victim", WatheRoles.CIVILIAN, new BlockPos(6, 2, 1), 90.0F, 0.0F);
                ItemStack gun = new ItemStack(SparkDlcItems.outlawGun());
                shooter.setStackInHand(Hand.MAIN_HAND, gun);
                table.begin(health);
                BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
                if (health) {
                    body.scaleMaxAndFill(3.0);
                }
                int before = body.totalHealth();
                gun.use(table.world, shooter, Hand.MAIN_HAND);
                check(shooter.getItemCooldownManager().isCoolingDown(gun.getItem()), "a shot leaves the gun's cooldown");
                if (health) {
                    check(!table.game.isPlayerDead(victim.getUuid()), "health mode: the shot wounds, the civilian lives");
                    int lost = before - body.totalHealth();
                    check(lost == BodyDamageRules.fromVanilla(WatheGunRules.DERRINGER_SHOT_DAMAGE),
                            "health mode: the shot deals the derringer's 85 body points, not " + lost);
                    check(OutlawGunItem.isSpent(gun), "health mode: no kill, the gun stays spent");
                    StatusEffectInstance slow = victim.getStatusEffect(StatusEffects.SLOWNESS);
                    check(slow != null && slow.getAmplifier() == LoneWalkerRules.GUN_SLOW_AMPLIFIER,
                            "the beam slows the wounded civilian with Slowness V");
                    shooter.getItemCooldownManager().remove(gun.getItem());
                    gun.use(table.world, shooter, Hand.MAIN_HAND);
                    check(before - body.totalHealth() == lost, "a spent gun only clicks");
                } else {
                    check(table.game.isPlayerDead(victim.getUuid()), "classic mode: the shot kills the civilian");
                    checkCause(victim, GameConstants.DeathReasons.GUN, shooter, "classic mode: the shot");
                    check(!OutlawGunItem.isSpent(gun), "classic mode: the holder's kill reloads the gun");
                }
            }
        }
        context.complete();
    }

    /** The shot follows the turn in the use packet. / 开枪按使用物品包里的转向判定。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void loneWalkerShootsImmediatelyAfterTurning(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "turn_" + health)) {
                ServerPlayerEntity walker = table.join("walker", SparkDlcRoles.loneWalker(), new BlockPos(1, 2, 1), 0, 0);
                ServerPlayerEntity victim = table.join("victim", WatheRoles.CIVILIAN, new BlockPos(6, 2, 1), 90, 0);
                walker.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.outlawGun()));
                table.begin(health);
                walker.networkHandler.onPlayerInteractItem(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 1, EAST, 0));
                check(table.game.isPlayerDead(victim.getUuid()), health + ": turning east and firing kills the civilian");
                checkCause(victim, GameConstants.DeathReasons.GUN, walker, "the Lone Walker's shot");
            }
        }
        context.complete();
    }

    /** A moving target is still on the shooter's screen, but a wall cuts even the rewound shot.
     * 移动目标仍在射手画面里，回溯命中也不能穿墙。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void gunRewindsTheMovingTargetButNotTheWall(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "moving_" + health)) {
                ServerPlayerEntity shooter = table.join("shooter", WatheRoles.KILLER, new BlockPos(1, 2, 1), EAST, 0);
                ServerPlayerEntity victim = table.join("victim", WatheRoles.CIVILIAN, new BlockPos(6, 2, 1), 90, 0);
                table.begin(health);
                var server = table.world.getServer();
                server.getPlayerManager().getPlayerList().add(victim);
                try {
                    ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(server);
                } finally {
                    server.getPlayerManager().getPlayerList().remove(victim);
                }
                victim.setPosition(victim.getPos().add(0, 0, 0.8));
                BlockPos wall = context.getAbsolutePos(new BlockPos(3, 3, 1));
                BlockState previous = table.world.getBlockState(wall);
                ItemStack gun = new ItemStack(SparkDlcItems.outlawGun());
                shooter.setStackInHand(Hand.MAIN_HAND, gun);
                try {
                    table.world.setBlockState(wall, Blocks.STONE.getDefaultState());
                    check(OutlawGunItem.fire(shooter, gun) == null, "a wall stops a shot at the old position");
                } finally {
                    table.world.setBlockState(wall, previous);
                }
                ServerPlayerEntity ghost = table.join("ghost", WatheRoles.CIVILIAN, new BlockPos(2, 2, 1), 0, 0);
                ghost.changeGameMode(GameMode.ADVENTURE);
                table.game.markPlayerDead(ghost.getUuid());
                WraithPlayerComponent.KEY.get(ghost).activate(WraithState.Alignment.GOOD);
                gun.use(table.world, shooter, Hand.MAIN_HAND);
                check(table.game.isPlayerDead(victim.getUuid()),
                        health + ": the shot passes the Wraith and hits the drawn head");
                checkCause(victim, GameConstants.DeathReasons.GUN, shooter, "the rewound gunshot");
            }
        }
        context.complete();
    }

    /**
     * The beam slows every other living player within 1.35 blocks of its 20 blocks, nobody farther aside, nobody past
     * its end, and not the shooter; a shot that meets nobody kills nobody.
     * 光束减速其 20 格内、距光束 1.35 格以内的其他每名存活玩家，不减速更远处、光束末端之外的人，也不减速射手；没有命中任何人的
     * 一枪不杀任何人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void gunSlowsOnlyPlayersNearTheBeam(TestContext context) {
        try (Table table = new Table(context, "beam")) {
            ServerPlayerEntity shooter = table.join("shooter", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1), EAST, 0.0F);
            ServerPlayerEntity near = table.join("near", WatheRoles.CIVILIAN, new BlockPos(11, 2, 2), 0.0F, 0.0F);
            ServerPlayerEntity aside = table.join("aside", WatheRoles.CIVILIAN, new BlockPos(11, 2, 3), 0.0F, 0.0F);
            ServerPlayerEntity beyond = table.join("beyond", WatheRoles.KILLER, new BlockPos(25, 2, 2), 0.0F, 0.0F);
            ItemStack gun = new ItemStack(SparkDlcItems.outlawGun());
            shooter.setStackInHand(Hand.MAIN_HAND, gun);
            table.begin(false);
            gun.use(table.world, shooter, Hand.MAIN_HAND);
            check(slowed(near), "a player one block off the beam is slowed");
            check(!slowed(aside), "a player two blocks off the beam is not slowed");
            check(!slowed(beyond), "a player past the beam's end is not slowed");
            check(!slowed(shooter), "the shooter is not slowed");
            for (ServerPlayerEntity player : List.of(near, aside, beyond)) {
                check(!table.game.isPlayerDead(player.getUuid()), player.getNameForScoreboard() + " is not shot");
            }
        }
        // The pure rule. / 纯规则。
        Box body = new Box(-0.3, 0.0, 1.0, 0.3, 1.8, 1.6);
        check(OutlawGunItem.nearBeam(body, new Vec3d(-5, 1.6, 0), new Vec3d(5, 1.6, 0), 1.35), "1.0 off the beam");
        check(!OutlawGunItem.nearBeam(body.offset(0, 0, 0.5), new Vec3d(-5, 1.6, 0), new Vec3d(5, 1.6, 0), 1.35),
                "1.5 off the beam");
        context.complete();
    }

    /**
     * Promotion: the kit (the Outlaw Knife, the Outlaw Gun and the 10 s Destruction Crowbar in place of Wathe's, each
     * once), Speed II, Water Breathing and Dolphin's Grace, and clamp(living others / 6, 1, 3) round-long whiskey
     * layers: one for 5 living others and for 11 with a dead player at the table, two for 12, three for 24.
     * 晋升：装备（亡命徒之刀、亡命徒之枪与 10 秒的破坏撬棍而非 Wathe 撬棍，各一件）、速度 II、水下呼吸与海豚的恩惠，
     * 以及 clamp(存活的其他玩家 / 6, 1, 3) 层整局威士忌护盾：5 名存活的其他玩家，以及 11 名加一名死者时为一层，12 名为两层，24 名为三层。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void promotionGivesTheKitAndShieldLayersByLivingOthers(TestContext context) {
        int[][] cases = {{5, 0, 1}, {11, 1, 1}, {12, 0, 2}, {24, 0, 3}};
        for (int[] testCase : cases) {
            try (Table table = new Table(context, "promote_" + testCase[0] + "_" + testCase[1])) {
                ServerPlayerEntity loneWalker = table.join("refugee", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1), EAST, 0.0F);
                List<ServerPlayerEntity> others = table.crowd(testCase[0] + testCase[1]);
                for (int i = 0; i < testCase[1]; i++) {
                    table.game.markPlayerDead(others.get(i).getUuid());
                }
                table.begin(false);
                LoneWalkerService.promote(table.world, table.game, loneWalker);
                String what = testCase[0] + " living others, " + testCase[1] + " dead";
                check(LoneWalkerRules.isLoneWalker(table.game.getRole(loneWalker)), what + ": promoted");
                check(whiskeyLayers(loneWalker) == testCase[2],
                        what + ": expected " + testCase[2] + " layers, found " + whiskeyLayers(loneWalker));
                StatusEffectInstance whiskey = loneWalker.getStatusEffect(ModEffects.WHISKEY_SHIELD);
                check(whiskey != null && whiskey.isInfinite(), what + ": the layers last the round");
                check(count(loneWalker, SparkDlcItems.outlawKnife()) == 1 && count(loneWalker, SparkDlcItems.outlawGun()) == 1
                        && count(loneWalker, SparkDlcItems.destructionCrowbar()) == 1
                        && count(loneWalker, WatheItems.CROWBAR) == 0, what + ": the kit is handed over once");
                StatusEffectInstance speed = loneWalker.getStatusEffect(StatusEffects.SPEED);
                check(speed != null && speed.getAmplifier() == LoneWalkerRules.SPEED_AMPLIFIER && !speed.shouldShowParticles(),
                        what + ": Speed II without particles");
                check(loneWalker.hasStatusEffect(StatusEffects.WATER_BREATHING)
                        && loneWalker.hasStatusEffect(StatusEffects.DOLPHINS_GRACE), what + ": the water buffs");
            }
        }
        context.complete();
    }

    /**
     * The two layers twelve living others give stop a knife stab in both damage modes: the Lone Walker lives, one
     * layer is spent, and in health mode the pool is untouched.
     * 十二名存活的其他玩家带来的两层护盾在两种伤害模式下都能挡下一次刀刺：孤行者存活，消耗一层，血量模式下部位血量不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void promotionLayersStopAHitInBothModes(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            try (Table table = new Table(context, "layers_" + health)) {
                ServerPlayerEntity loneWalker = table.join("refugee", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1), 90.0F, 0.0F);
                ServerPlayerEntity striker = table.join("striker", WatheRoles.KILLER, new BlockPos(1, 2, 1), EAST, 0.0F);
                table.crowd(11);
                table.begin(health);
                LoneWalkerService.promote(table.world, table.game, loneWalker);
                check(whiskeyLayers(loneWalker) == 2, "twelve living others give two layers");
                BodyHealthComponent body = BodyHealthComponent.KEY.get(loneWalker);
                int before = body.totalHealth();
                Vec3d start = striker.getEyePos();
                WatheKnife.stabFrom(striker, loneWalker, start,
                                loneWalker.getBoundingBox().getCenter().subtract(start).normalize())
                        .strike(() -> GameFunctions.killPlayer(loneWalker, true, striker, GameConstants.DeathReasons.KNIFE));
                check(!table.game.isPlayerDead(loneWalker.getUuid()), health + ": a layer stops the stab");
                check(whiskeyLayers(loneWalker) == 1, health + ": the stab spends one layer, " + whiskeyLayers(loneWalker) + " left");
                check(body.totalHealth() == before, health + ": the pool is untouched");
            }
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void onlyTheLivingLoneWalkerIsMuted(TestContext context) {
        try (Table table = new Table(context, "mute")) {
            ServerPlayerEntity walker = table.join("walker", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1), EAST, 0.0F);
            table.begin(false);
            check(canChat(walker), "a civilian can speak before promotion");
            LoneWalkerService.promote(table.world, table.game, walker);
            check(!canChat(walker) && RoleSpeech.isMuted(walker), "a living Lone Walker cannot speak");
            table.game.markPlayerDead(walker.getUuid());
            check(canChat(walker), "the role mute ends on death");
        }
        context.complete();
    }

    private static boolean canChat(ServerPlayerEntity player) {
        return ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(
                SignedMessage.ofUnsigned(player.getUuid(), "hello"), player, MessageType.params(MessageType.CHAT, player));
    }

    /**
     * The Lone Walker's win through Wathe's real event: alone with only a settlement-excluded Black Raven, he wins;
     * alive beside a killer who has killed every civilian, the killers' win is blocked; once dead, he blocks nothing.
     * 经 Wathe 真实事件判定孤行者的胜利：身边只剩结算排除的黑羽鸦时独自获胜；与已杀光平民的杀手同时存活时阻断杀手胜利；死后不阻断
     * 任何胜利。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void loneWalkerWinsAloneAndBlocksOthersWhileAlive(TestContext context) {
        try (Table table = new Table(context, "win")) {
            ServerPlayerEntity loneWalker = table.join("lone_walker", SparkDlcRoleRegistry.loneWalker(),
                    new BlockPos(1, 2, 1), EAST, 0.0F);
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1), 0.0F, 0.0F);
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1), 0.0F, 0.0F);
            table.join("raven", SparkDlcRoles.blackRaven(), new BlockPos(7, 2, 1), 0.0F, 0.0F);
            table.begin(false);
            table.game.markPlayerDead(civilian.getUuid());

            CheckWinCondition.WinResult blocked = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS);
            check(blocked != null && blocked.status() == GameFunctions.WinStatus.NONE,
                    "a living Lone Walker blocks the killers' win: " + blocked);
            check(LoneWalkerService.checkWin(table.world, table.game, GameFunctions.WinStatus.TIME) == null,
                    "the round clock running out is let through");

            table.game.markPlayerDead(killer.getUuid());
            CheckWinCondition.WinResult alone = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.NONE);
            check(alone != null && alone.status() == GameFunctions.WinStatus.NEUTRAL && alone.winner() == loneWalker,
                    "the last counted player alive, the Lone Walker wins alone: " + alone);

            ((GameWorldComponentAccessor) table.game).sparkdlc$getDeadPlayers().remove(killer.getUuid());
            table.game.markPlayerDead(loneWalker.getUuid());
            check(LoneWalkerService.checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS) == null,
                    "a dead Lone Walker blocks nothing");
        }
        context.complete();
    }

    /**
     * The Fiend's 20 s item cooldown spares a Lone Walker whose own shot caused it, and nobody else (owner 2026-12-15):
     * a bystander gets it from that shot, and the Lone Walker gets it from the bystander's shot.
     * 魔人的 20 秒物品冷却只放过自己开枪引发它的孤行者（所有者 2026-12-15）：旁观者会因那一枪进入冷却，孤行者也会因旁观者开的枪
     * 进入冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void ownShotAtAFiendCostsTheLoneWalkerNoItemCooldown(TestContext context) {
        try (Table table = new Table(context, "fiend")) {
            ServerPlayerEntity loneWalker = table.join("walker", SparkDlcRoles.loneWalker(), new BlockPos(1, 2, 1), EAST, 0);
            ServerPlayerEntity fiend = table.join("fiend", SparkDlcRoles.fiend(), new BlockPos(4, 2, 1), 90.0F, 0.0F);
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(4, 2, 5), 180.0F, 0.0F);
            for (ServerPlayerEntity carrier : List.of(loneWalker, killer)) {
                // Not slot 0, where the gun goes. / 不放在 0 号格，那里要放枪。
                carrier.getInventory().setStack(5, new ItemStack(WatheItems.CROWBAR));
            }
            table.begin(false);
            shootAndSettle(table, loneWalker);
            check(!table.game.isPlayerDead(fiend.getUuid()), "the Fiend survives the shot");
            check(!loneWalker.getItemCooldownManager().isCoolingDown(WatheItems.CROWBAR),
                    "the Lone Walker's own shot leaves their items ready");
            check(killer.getItemCooldownManager().isCoolingDown(WatheItems.CROWBAR),
                    "the same shot puts a bystander's items on cooldown");
            shootAndSettle(table, killer);
            check(loneWalker.getItemCooldownManager().isCoolingDown(WatheItems.CROWBAR),
                    "somebody else's shot still reaches the Lone Walker");
        }
        context.complete();
    }

    /** {@code shooter} fires a fresh Outlaw Gun, then the tick ends. / {@code shooter} 用新的亡命徒之枪开一枪，随后本刻结束。 */
    private static void shootAndSettle(Table table, ServerPlayerEntity shooter) {
        ItemStack gun = new ItemStack(SparkDlcItems.outlawGun());
        shooter.setStackInHand(Hand.MAIN_HAND, gun);
        gun.use(table.world, shooter, Hand.MAIN_HAND);
        ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(table.world.getServer());
    }

    // ---- Harness ----

    private static boolean slowed(ServerPlayerEntity player) {
        StatusEffectInstance slow = player.getStatusEffect(StatusEffects.SLOWNESS);
        return slow != null && slow.getAmplifier() == LoneWalkerRules.GUN_SLOW_AMPLIFIER;
    }

    private static void checkCause(ServerPlayerEntity victim, Object weapon, ServerPlayerEntity attacker, String what) {
        DeathCause cause = DeathCause.last(victim);
        check(cause != null && weapon.equals(cause.weapon()) && cause.attacker() == attacker,
                what + ": the death is the weapon's, credited to its user: " + cause);
    }

    private static int whiskeyLayers(ServerPlayerEntity player) {
        StatusEffectInstance whiskey = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        return whiskey == null ? 0 : whiskey.getAmplifier() + 1;
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(item)) {
                count += player.getInventory().getStack(slot).getCount();
            }
        }
        return count;
    }

    /**
     * A faked running round of fresh online players. {@link #close} resets every player (Wathe's {@code ResetPlayer})
     * and takes them out of the round and the world, discards the bodies their deaths left, and puts back the round
     * status, the health-mode switch and the round clock.
     * 由新的在线玩家组成的伪造进行中对局。{@link #close} 重置每名玩家（Wathe 的 {@code ResetPlayer}），将其移出对局与世界，清除其
     * 死亡留下的尸体，并恢复回合状态、血量模式开关与回合计时。
     */
    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        private final TestContext context;
        private final String name;
        private final HealthModeComponent mode;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> players = new ArrayList<>();

        Table(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        /**
         * A new online survival player with {@code role}, its feet at {@code pos} of the test, looking along
         * {@code yaw} / {@code pitch} (also the previous tick's look, which server ray picks read).
         * 一名身份为 {@code role} 的新在线生存模式玩家，脚位于测试中的 {@code pos}，视线为 {@code yaw} / {@code pitch}（上一刻的
         * 视线也设为如此，服务端的射线选靶读取它）。
         */
        ServerPlayerEntity join(String who, Role role, BlockPos pos, float yaw, float pitch) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-lone-walker-" + name + "-" + who)
                    .getBytes(StandardCharsets.UTF_8));
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid, (name + "_" + who).substring(0, Math.min(16, (name + "_" + who).length()))),
                    SyncedClientOptions.createDefault());
            new DeafNetworkHandler(player);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(pos)));
            player.setYaw(yaw);
            player.setHeadYaw(yaw);
            player.bodyYaw = yaw;
            player.setPitch(pitch);
            player.prevYaw = yaw;
            player.prevPitch = pitch;
            player.prevHeadYaw = yaw;
            world.onPlayerConnected(player);
            online.put(uuid, player);
            game.addRole(player, role);
            players.add(player);
            return player;
        }

        /** {@code count} civilians and killers standing well away. / {@code count} 名站在远处的平民与杀手。 */
        List<ServerPlayerEntity> crowd(int count) {
            List<ServerPlayerEntity> crowd = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                crowd.add(join("p" + i, i % 3 == 0 ? WatheRoles.KILLER : WatheRoles.CIVILIAN,
                        new BlockPos(1 + i % 6, 2, 6 + 2 * (i / 6)), 0.0F, 0.0F));
            }
            return crowd;
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : players) {
                check(game.isPlayerDead(player.getUuid()) || GameFunctions.isPlayerPlayingAndAlive(player),
                        player.getNameForScoreboard() + " plays in the faked round");
            }
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                BodyHealthComponent.KEY.get(player).restoreAll();
                online.remove(uuid, player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            Vec3d origin = Vec3d.of(context.getAbsolutePos(BlockPos.ORIGIN));
            world.getEntitiesByClass(PlayerBodyEntity.class, new Box(origin, origin).expand(48.0),
                    corpse -> true).forEach(Entity::discard);
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /** The player manager's online players, so lookups by UUID find the table. / 玩家管理器的在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("the player manager has no player map: " + failure);
        }
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
