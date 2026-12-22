package dev.caecorthus.sparkdlc.role.killer.natsume;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKind;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKinds;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceRaycast;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 夏目安安's Mischief (捣蛋鬼): her shop row (hers only, 15 coins, TOOL, no stock limit, no cooldown), placement on any
 * block face with the tip along its normal, the one stab (the nearest valid player in the 45° half-angle cone with line
 * of sight; never a 夏目安安, nobody outside the cone or behind a wall; Slowness II for 2 s and a push away), the
 * health-mode stab (exactly 5 points on one part, 5 s of Pain, at least minor bleeding), breaking through the Seeker
 * device hits (melee and an add-on gun shot; never by the placer, never with the placer offline), the placer's own
 * client treating it as hers (synced placer), no stab once the round is decided (STOPPING), no credit once the placer
 * is dead, and its removal at round end, on reset and when the placer goes offline. Pencil ticks are run by hand in one test tick, so no real server tick of the faked ACTIVE round runs.
 * 夏目安安的捣蛋鬼：她的商店条目（只有她有，15 金币、TOOL、不限库存、无冷却），在任意方块表面放置且笔尖沿法线，唯一的一刺
 * （锥形半角 45° 内有视线的最近有效玩家；从不刺夏目安安，锥形外与墙后的人都不刺；缓慢 II 2 秒并被推开），血量模式的一刺
 * （恰好对一个部位造成 5 点、5 秒疼痛、至少小流血），经搜寻者设备命中入口被打坏（近战与附属枪械射击；放置者自己打不坏，
 * 放置者离线时谁都打不坏），放置者自己的客户端视其为己有（同步的放置者），对局已分胜负（STOPPING）后不再出手，放置者
 * 死亡后不记在任何人名下，以及在回合结束、重置与放置者离线时被移除。铅笔刻由测试在一个测试刻内手动运行，因此伪造的 ACTIVE 对局不会运行任何
 * 真实的服务端刻。
 */
public final class NatsumeMischiefGameTest implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShopRowIsHersOnly(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, 0);
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 2, 0);

            List<ShopEntry> hers = round.shop(natsume);
            ShopEntry row = hers.stream().filter(entry -> NatsumeShopRules.MISCHIEF_ENTRY_ID.equals(entry.id()))
                    .findFirst().orElse(null);
            test.assertTrue(row != null, "her shop sells Mischief");
            test.assertEquals(NatsumeShopRules.MISCHIEF_PRICE, row.price(), "for 15 coins");
            test.assertEquals(ShopEntry.Type.TOOL, row.type(), "as a tool");
            test.assertFalse(row.hasStockLimit(), "with no stock limit");
            test.assertFalse(row.hasCooldown() || row.hasInitialCooldown(), "and no cooldown");
            test.assertTrue(row.getActualStack().isOf(SparkDlcItems.mischiefPencil()), "it hands over the pencil");
            test.assertFalse(round.shop(killer).stream()
                            .anyMatch(entry -> NatsumeShopRules.MISCHIEF_ENTRY_ID.equals(entry.id())),
                    "no other killer's shop sells it");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void itSticksOutOfTheClickedFace(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, -3);
            BlockPos block = round.solid(0, 0, 3);

            for (Direction side : List.of(Direction.UP, Direction.NORTH, Direction.DOWN, Direction.EAST)) {
                Vec3d hit = Vec3d.ofCenter(block).add(side.getOffsetX() * 0.5D, side.getOffsetY() * 0.5D,
                        side.getOffsetZ() * 0.5D);
                natsume.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.mischiefPencil(), 2));
                ActionResult result = natsume.getMainHandStack().useOnBlock(new ItemUsageContext(natsume,
                        Hand.MAIN_HAND, new BlockHitResult(hit, side, block, false)));
                test.assertTrue(result.isAccepted(), "placing on " + side + " is accepted");
                test.assertEquals(1, natsume.getMainHandStack().getCount(), "one pencil is used per placement");
                NatsumeMischiefPencilEntity pencil = round.lastPencil();
                test.assertTrue(pencil != null, "a pencil stands on " + side);
                test.assertEquals(side, pencil.facing(), "its tip follows the face normal");
                test.assertTrue(pencil.isOwnedBy(natsume.getUuid()), "it is the placer's");
                Vec3d expectedTip = hit.add(side.getOffsetX() * NatsumeMischiefPencilEntity.SIZE,
                        side.getOffsetY() * NatsumeMischiefPencilEntity.SIZE,
                        side.getOffsetZ() * NatsumeMischiefPencilEntity.SIZE);
                test.assertTrue(pencil.tip().squaredDistanceTo(expectedTip) < 1.0E-6D,
                        "the tip is one pencil length out of the face: " + pencil.tip());
                test.assertFalse(pencil.getBoundingBox().intersects(new Box(block)
                        .contract(1.0E-3D)), "and the pencil stays outside the block");
                pencil.discard();
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void itStabsTheNearestInTheConeOnce(TestContext test) throws ReflectiveOperationException {
        test.assertTrue(NatsumeShopRules.mischiefReaches(0, 0, 1, 1, 0, 1.05), "just inside 45°");
        test.assertFalse(NatsumeShopRules.mischiefReaches(0, 0, 1, 1.05, 0, 1), "just outside 45°");
        test.assertFalse(NatsumeShopRules.mischiefReaches(0, 0, 1, 0, 0, NatsumeShopRules.MISCHIEF_RANGE + 0.1),
                "past 15 blocks");
        try (Round round = new Round(test)) {
            // The placer stands nearest, in the cone: a 夏目安安 is never a target.
            // 放置者站在锥形内最近处：夏目安安从不是目标。
            ServerPlayerEntity natsume = round.natsume(0, 2);
            ServerPlayerEntity near = round.add(WatheRoles.CIVILIAN, 1, 5);
            ServerPlayerEntity far = round.add(WatheRoles.CIVILIAN, -1, 9);
            ServerPlayerEntity wide = round.add(WatheRoles.CIVILIAN, 4, 1);
            ServerPlayerEntity behind = round.add(WatheRoles.CIVILIAN, 0, -2);
            NatsumeMischiefPencilEntity pencil = round.pencil(natsume, 0, 0, 0, Direction.SOUTH);

            pencil.tick();
            test.assertTrue(pencil.isRemoved(), "the pencil vanishes after its one stab");
            StatusEffectInstance slowness = near.getStatusEffect(StatusEffects.SLOWNESS);
            test.assertTrue(slowness != null
                            && slowness.getAmplifier() == NatsumeShopRules.MISCHIEF_SLOWNESS_AMPLIFIER
                            && slowness.getDuration() == NatsumeShopRules.MISCHIEF_SLOWNESS_TICKS,
                    "the nearest valid player gets Slowness II for 2 s");
            test.assertTrue(near.getVelocity().z > 0.0D, "and is pushed away from the pencil");
            test.assertFalse(round.dead(near), "a classic-mode stab never kills");
            for (ServerPlayerEntity spared : List.of(natsume, far, wide, behind)) {
                test.assertFalse(spared.hasStatusEffect(StatusEffects.SLOWNESS),
                        "it strikes only once, never 夏目安安 nor anyone outside the cone");
            }

            // Outside the cone or out of sight only: the pencil waits.
            // 只有锥形外或视线外的人：铅笔继续等待。
            NatsumeMischiefPencilEntity waiting = round.pencil(natsume, 10, 0, 0, Direction.SOUTH);
            ServerPlayerEntity hidden = round.add(WatheRoles.CIVILIAN, 10, 4);
            ServerPlayerEntity aside = round.add(WatheRoles.CIVILIAN, 14, 1);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -1; dy <= 3; dy++) {
                    round.solid(10 + dx, dy, 2);
                }
            }
            waiting.tick();
            test.assertFalse(waiting.isRemoved(), "nobody valid in sight: the pencil stays");
            test.assertFalse(hidden.hasStatusEffect(StatusEffects.SLOWNESS), "nobody behind a wall is stabbed");
            test.assertFalse(aside.hasStatusEffect(StatusEffects.SLOWNESS), "nor anyone outside the cone");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void healthModeStabsFivePointsWithPainAndBleeding(TestContext test) throws ReflectiveOperationException {
        test.assertEquals(BodyWoundKind.SHARP, BodyWoundKinds.kindOf(SparkDlcDeathReasons.MISCHIEF_PENCIL),
                "a pencil stab is a sharp wound");
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, -3);
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 4);
            round.healthMode(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            body.restoreAll();
            Map<BodyPart, Integer> before = new EnumMap<>(BodyPart.class);
            for (BodyPart part : BodyPart.values()) {
                before.put(part, body.health(part));
            }
            NatsumeMischiefPencilEntity pencil = round.pencil(natsume, 0, 0, 0, Direction.SOUTH);

            pencil.tick();
            test.assertTrue(pencil.isRemoved(), "the stab landed");
            BodyPart struck = null;
            for (BodyPart part : BodyPart.values()) {
                int lost = before.get(part) - body.health(part);
                if (lost != 0) {
                    test.assertTrue(struck == null, "one part only");
                    test.assertEquals(NatsumeShopRules.MISCHIEF_PART_DAMAGE, lost, "exactly 5 points on " + part);
                    struck = part;
                }
            }
            test.assertTrue(struck != null, "the stab hit a part");
            BodyConditionComponent conditions = BodyConditionComponent.KEY.get(victim);
            test.assertEquals(NatsumeShopRules.MISCHIEF_PAIN_TICKS, conditions.timedPainTicks(), "5 s of Pain");
            test.assertTrue(conditions.bleedingTier(struck) >= NatsumeShopRules.MISCHIEF_MIN_BLEEDING_TIER,
                    "at least minor bleeding on the struck part");
            test.assertEquals(natsume.getUuid(), conditions.credit(struck), "credited to the living placer");
            test.assertFalse(round.dead(victim), "5 points alone kill nobody whole");
            StatusEffectInstance slowness = victim.getStatusEffect(StatusEffects.SLOWNESS);
            test.assertTrue(slowness != null
                    && slowness.getAmplifier() == NatsumeShopRules.MISCHIEF_SLOWNESS_AMPLIFIER, "and Slowness II");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDeadPlacerCreditsNobody(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, -3);
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 4);
            test.assertTrue(NatsumeMischiefPencilEntity.creditedPlacer(round.world, natsume.getUuid()) == natsume,
                    "a living placer is credited");
            test.assertTrue(NatsumeMischiefPencilEntity.creditedPlacer(round.world, UUID.randomUUID()) == null,
                    "an unknown placer is not");
            round.healthMode(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            body.restoreAll();
            Map<BodyPart, Integer> before = new EnumMap<>(BodyPart.class);
            for (BodyPart part : BodyPart.values()) {
                before.put(part, body.health(part));
            }
            NatsumeMischiefPencilEntity pencil = round.pencil(natsume, 0, 0, 0, Direction.SOUTH);
            round.game.markPlayerDead(natsume.getUuid());
            test.assertTrue(NatsumeMischiefPencilEntity.creditedPlacer(round.world, natsume.getUuid()) == null,
                    "a dead placer is credited no more");

            pencil.tick();
            test.assertTrue(pencil.isRemoved(), "the pencil of a dead (still online) placer still stabs");
            BodyPart struck = null;
            for (BodyPart part : BodyPart.values()) {
                if (before.get(part) - body.health(part) == NatsumeShopRules.MISCHIEF_PART_DAMAGE) {
                    struck = part;
                }
            }
            test.assertTrue(struck != null, "5 points landed");
            test.assertTrue(BodyConditionComponent.KEY.get(victim).credit(struck) == null,
                    "its bleeding is credited to nobody");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOfflinePlacersPencilIsRemoved(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, -3);
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 4);
            NatsumeMischiefPencilEntity pencil = round.pencil(natsume, 0, 0, 0, Direction.SOUTH);
            round.offline(natsume);

            pencil.tick();
            test.assertTrue(pencil.isRemoved(), "a pencil whose placer went offline is removed");
            test.assertFalse(victim.hasStatusEffect(StatusEffects.SLOWNESS), "without stabbing anyone");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePlacersClientSeesItsOwnPencil(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, -3);
            ServerPlayerEntity civilian = round.add(WatheRoles.CIVILIAN, 2, -3);
            NatsumeMischiefPencilEntity pencil = round.pencil(natsume, 0, 0, 0, Direction.UP);
            test.assertEquals(natsume.getUuid(), pencil.guestPlacerUuid(), "the placer is tracked data");

            // A copy carrying only what the spawn sync sends: the client's view (no server-only owner field).
            // 只携带生成同步所发送内容的副本：即客户端所见（没有仅服务端的拥有者字段）。
            NatsumeMischiefPencilEntity clientCopy = SparkDlcEntities.natsumeMischiefPencil().create(round.world);
            clientCopy.getDataTracker().writeUpdatedEntries(pencil.getDataTracker().getChangedEntries());
            test.assertTrue(clientCopy.ownerUuid() == null, "the owner field itself stays server-only");
            test.assertTrue(SeekerDeviceRaycast.isOwnDevice(natsume, clientCopy),
                    "the placer's client treats it as her own, so her weapons pass through it");
            test.assertFalse(SeekerDeviceRaycast.isOwnDevice(civilian, clientCopy), "nobody else's client does");
            clientCopy.discard();
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void seekerDeviceHitsBreakIt(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(-1, 2);
            ServerPlayerEntity civilian = round.add(WatheRoles.CIVILIAN, 1, 2);

            NatsumeMischiefPencilEntity own = round.pencil(natsume, 0, 0, 0, Direction.UP);
            test.assertEquals(ActionResult.FAIL, SeekerDeviceHits.onMelee(natsume, own),
                    "the placer cannot break her own pencil");
            test.assertFalse(own.isRemoved(), "it stays");
            test.assertEquals(ActionResult.SUCCESS, SeekerDeviceHits.onMelee(civilian, own),
                    "anyone else breaks it in melee, like the Seeker's car");
            test.assertTrue(own.isRemoved(), "and it is gone");

            NatsumeMischiefPencilEntity shot = round.pencil(natsume, 0, 0, 8, Direction.UP);
            round.aim(civilian, shot);
            test.assertTrue(SeekerDeviceHits.onAddonGunShot(civilian, shot, 30.0D), "a gun shot breaks it");
            test.assertTrue(shot.isRemoved(), "and it is gone");

            NatsumeMischiefPencilEntity orphan = round.pencil(natsume, 0, 0, 0, Direction.UP);
            orphan.setOwner(UUID.randomUUID(), null);
            test.assertEquals(ActionResult.FAIL, SeekerDeviceHits.onMelee(civilian, orphan),
                    "with its placer offline nobody can break it (the Seeker gate)");
            test.assertFalse(orphan.isRemoved(), "it stays");
            orphan.tick();
            test.assertTrue(orphan.isRemoved(), "until its own self-check removes it");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void roundEndAndResetRemoveIt(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume(0, -3);
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 8, 4);

            NatsumeMischiefPencilEntity decided = round.pencil(natsume, 8, 0, 0, Direction.SOUTH);
            round.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            decided.tick();
            test.assertFalse(decided.isRemoved(), "a decided (STOPPING) round still runs, so the pencil stays");
            test.assertFalse(victim.hasStatusEffect(StatusEffects.SLOWNESS), "but it stabs nobody any more");
            decided.discard();
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            NatsumeMischiefPencilEntity idle = round.pencil(natsume, 0, 0, 0, Direction.UP);
            idle.tick();
            test.assertFalse(idle.isRemoved(), "a pencil with nobody to stab waits during the round");
            round.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            idle.tick();
            test.assertTrue(idle.isRemoved(), "it removes itself once the round stops");
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            // The Seeker round sweep (SeekerDeviceEntity.discardAll at game start and finish) selects exactly this;
            // asked without sweeping so concurrent tests keep their own devices.
            // 搜寻者的回合清扫（开局与结束时的 SeekerDeviceEntity.discardAll）正是按此选取；这里只查询不清扫，以免影响并行测试的设备。
            NatsumeMischiefPencilEntity swept = round.pencil(natsume, 2, 0, 0, Direction.UP);
            test.assertTrue(round.world.getEntitiesByType(TypeFilter.instanceOf(SeekerDeviceEntity.class),
                    EntityPredicates.VALID_ENTITY).contains(swept), "the Seeker device round sweep takes it");

            NatsumeMischiefPencilEntity reset = round.pencil(natsume, 4, 0, 0, Direction.UP);
            NatsumeMischiefPencilEntity other = round.pencil(victim, 6, 0, 0, Direction.UP);
            ResetPlayer.EVENT.invoker().onReset(natsume);
            test.assertTrue(swept.isRemoved() && reset.isRemoved(), "reset takes all of the placer's pencils");
            test.assertFalse(reset.shouldSave(), "and a pencil is never saved");
            test.assertFalse(other.isRemoved(), "another placer's pencil stays");
            ResetPlayer.EVENT.invoker().onReset(victim);
            test.assertTrue(other.isRemoved(), "a civilian's reset takes their pencil too");
        }
        test.complete();
    }

    /**
     * A faked ACTIVE round in the test's own corner of the world (the {@code NatsumeBookFangsGameTest} pattern).
     * Closing it removes its pencils and blocks, resets every participant and puts the round and the health-mode switch
     * back. / 在测试自己的世界角落伪造的 ACTIVE 对局（沿用 {@code NatsumeBookFangsGameTest} 的做法）。关闭时移除其铅笔与方块、
     * 重置每名参与者，并恢复对局与血量模式开关。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final BlockPos anchor;
        final GameWorldComponent game;
        private final NbtCompound savedGame = new NbtCompound();
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> participants = new ArrayList<>();
        private final List<NatsumeMischiefPencilEntity> pencils = new ArrayList<>();
        private final List<BlockPos> blocks = new ArrayList<>();

        @SuppressWarnings("unchecked")
        Round(TestContext test) throws ReflectiveOperationException {
            world = test.getWorld();
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
            game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(savedGame, world.getRegistryManager());
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity natsume(int x, int z) {
            return add(WatheRoles.getRole(NatsumeRules.ROLE_ID), x, z);
        }

        ServerPlayerEntity add(Role role, int x, int z) {
            FakePlayer player = FakePlayer.get(world,
                    new GameProfile(UUID.randomUUID(), "mischief-" + participants.size()));
            participants.add(player);
            player.setPosition(anchor.add(x, 0, z).toCenterPos());
            player.setYaw(0.0F);
            player.setHeadYaw(0.0F);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        /**
         * A pencil whose box is centred on the centre of the block at the offset, tip toward {@code facing}.
         * 一支箱体中心位于偏移处方块中心、笔尖朝 {@code facing} 的铅笔。
         */
        NatsumeMischiefPencilEntity pencil(ServerPlayerEntity placer, int x, int y, int z, Direction facing) {
            NatsumeMischiefPencilEntity pencil = SparkDlcEntities.natsumeMischiefPencil().create(world);
            Vec3d centre = anchor.add(x, y, z).toCenterPos();
            pencil.setPosition(centre.x, centre.y - NatsumeMischiefPencilEntity.SIZE / 2.0D, centre.z);
            pencil.setFacing(facing);
            pencil.setOwner(placer.getUuid(), null);
            world.spawnEntity(pencil);
            pencils.add(pencil);
            return pencil;
        }

        /** The most recently spawned pencil near the anchor. / 锚点附近最近生成的铅笔。 */
        NatsumeMischiefPencilEntity lastPencil() {
            List<NatsumeMischiefPencilEntity> found = world.getEntitiesByType(
                    SparkDlcEntities.natsumeMischiefPencil(), new Box(anchor).expand(16.0D),
                    pencil -> !pencil.isRemoved());
            NatsumeMischiefPencilEntity newest = null;
            for (NatsumeMischiefPencilEntity pencil : found) {
                if (newest == null || pencil.getId() > newest.getId()) {
                    newest = pencil;
                }
            }
            if (newest != null) {
                pencils.add(newest);
            }
            return newest;
        }

        /** Takes {@code player} off the player list, as if disconnected. / 将玩家移出玩家列表，如同断线。 */
        void offline(ServerPlayerEntity player) {
            online.remove(player.getUuid());
        }

        BlockPos solid(int x, int y, int z) {
            BlockPos pos = anchor.add(x, y, z);
            world.setBlockState(pos, Blocks.STONE.getDefaultState());
            blocks.add(pos);
            return pos;
        }

        /** Turns {@code shooter} to look at the centre of {@code target}. / 让射手看向目标中心。 */
        void aim(ServerPlayerEntity shooter, Entity target) {
            Vec3d to = target.getBoundingBox().getCenter().subtract(shooter.getEyePos());
            float yaw = (float) (MathHelper.atan2(to.z, to.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0F;
            float pitch = (float) -(MathHelper.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z))
                    * MathHelper.DEGREES_PER_RADIAN);
            shooter.setYaw(yaw);
            shooter.setHeadYaw(yaw);
            shooter.setPitch(pitch);
            shooter.prevYaw = yaw;
            shooter.prevPitch = pitch;
        }

        /** Her or another role's shop, as Wathe builds it. / 按 Wathe 的方式构建的商店。 */
        List<ShopEntry> shop(ServerPlayerEntity player) {
            BuildShopEntries.ShopContext context = new BuildShopEntries.ShopContext(new ArrayList<>());
            BuildShopEntries.EVENT.invoker().buildEntries(player, context);
            return context.getEntries();
        }

        void healthMode(boolean enabled) {
            mode.setEnabled(enabled);
        }

        boolean dead(ServerPlayerEntity player) {
            return game.isPlayerDead(player.getUuid());
        }

        @Override
        public void close() {
            for (NatsumeMischiefPencilEntity pencil : pencils) {
                pencil.discard();
            }
            for (BlockPos pos : blocks) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState());
            }
            for (ServerPlayerEntity player : participants) {
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            mode.setEnabled(modeBefore);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }
}
