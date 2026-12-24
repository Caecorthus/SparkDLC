package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCarEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolShotService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The recon scanner and the detection device (owner 2026-12-16): used here by a civilian (items belong to no role), the
 * scan rhythm and reach (8 blocks through walls; 4 blocks, stopped by them), the throw that sticks, the mount on a car,
 * and every break marking the breaker for whoever set the device. Everything runs inside one test tick.
 * 侦查器与探测装置（所有者 2026-12-16）：这里由平民使用（物品不属于任何职业），覆盖探测节奏与范围（8 格且无视墙；4 格且被墙
 * 挡住）、投掷吸附、装到小车上，以及每次被打坏都为安装者标记损坏者。全部在同一个测试刻内运行。
 */
public final class SeekerScannerGameTest implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlacedReconScannerSeesThroughWallsInItsRhythm(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 0, -2);
            ServerPlayerEntity near = round.add(WatheRoles.KILLER, 0, 7);
            ServerPlayerEntity far = round.add(WatheRoles.KILLER, 0, 10);
            round.wall(3);
            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(holder);

            SeekerScannerEntity scanner = round.placeRecon(holder);
            test.assertTrue(scanner != null, "a civilian sets the scanner it holds");
            test.assertTrue(holder.getMainHandStack().isOf(SparkDlcItems.reconScanner()), "and keeps it");
            test.assertEquals(SeekerRules.RECON_SCANNER_USE_COOLDOWN_TICKS,
                    ExactItemCooldowns.remainingTicks(holder, SparkDlcItems.reconScanner()), "cooling down for 30 s");
            test.assertTrue(round.placeRecon(holder) == null, "a cooling scanner is refused");

            round.run(scanner, holder, 1);
            test.assertEquals(Set.of(near.getUuid()), status.state().scanned(),
                    "it shows who is within 8 blocks, behind a wall too, and nobody farther");
            test.assertTrue(SeekerStatusComponent.KEY.get(near).state().scanned().isEmpty(), "to its user only");
            round.run(scanner, holder, 49);
            test.assertTrue(status.state().scanned().isEmpty(), "2.5 s in, the first scan is over");
            round.run(scanner, holder, 11);
            test.assertFalse(status.state().scanned().isEmpty(), "the next one starts 3 s after the first");
            far.setPosition(near.getPos());
            round.run(scanner, holder, 4);
            test.assertTrue(status.state().scanned().contains(far.getUuid()), "whoever walks in shows up");
            round.run(scanner, holder, 135);
            test.assertFalse(scanner.isRemoved(), "it lasts 10 s");
            round.run(scanner, holder, 1);
            test.assertTrue(scanner.isRemoved(), "and no longer");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThrownDetectionDeviceSticksAndIsStoppedByWalls(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 0, -4);
            ServerPlayerEntity seen = round.add(WatheRoles.KILLER, 2, 0);
            round.add(WatheRoles.KILLER, 0, 5);
            round.wall(3);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.detectionDevice(), 2));

            holder.getMainHandStack().use(round.world, holder, Hand.MAIN_HAND);
            test.assertEquals(1, holder.getMainHandStack().getCount(), "a throw uses one up");
            SeekerScannerEntity device = round.newest();
            test.assertTrue(device != null, "a device flies");
            for (int tick = 0; tick < 20 && device.facing() == Direction.UP; tick++) {
                device.tick();
            }
            test.assertEquals(Direction.NORTH, device.facing(), "it sticks to the wall it hit");
            Vec3d stuck = device.getPos();
            round.run(device, holder, 1);
            test.assertEquals(stuck, device.getPos(), "and stays there");
            test.assertEquals(Set.of(seen.getUuid()), SeekerStatusComponent.KEY.get(holder).state().scanned(),
                    "it shows the player in sight and not the one behind the wall");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThrownDetectionDeviceStandsUprightOnAFlatFloor(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 0, -3);
            // At 13 degrees tick six starts just 0.00032 blocks above the floor.
            // 俯角 13 度时，第六刻开始处离地仅 0.00032 格。
            holder.setYaw(0.0F);
            holder.setPitch(13.0F);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.detectionDevice()));
            holder.getMainHandStack().use(round.world, holder, Hand.MAIN_HAND);
            SeekerScannerEntity device = round.newest();
            round.run(device, holder, 6);
            test.assertTrue(device.isScanning(), "the device landed");
            test.assertEquals(device.facing(), Direction.UP, "device facing after landing on a flat floor");
            test.assertEquals(device.getY(), holder.getY(), "height of the base on the floor");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDeviceMountedOnACarGoesWithIt(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity driver = round.add(SparkDlcRoles.seeker(), 0, 0);
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 1, 0);
            ServerPlayerEntity target = round.add(WatheRoles.KILLER, 0, 9);
            driver.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.seekerCar()));
            driver.getMainHandStack().use(round.world, driver, Hand.MAIN_HAND);
            SeekerCarEntity car = SeekerDeviceService.findCar(driver);
            test.assertTrue(car != null, "the car is out");
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.detectionDevice(), 2));

            test.assertFalse(car.interact(holder, Hand.MAIN_HAND).isAccepted() && car.hasScanner(),
                    "without sneaking nothing is mounted");
            holder.setSneaking(true);
            test.assertTrue(car.interact(holder, Hand.MAIN_HAND).isAccepted() && car.hasScanner(),
                    "sneak + right-click mounts it on anybody's car");
            test.assertFalse(car.interact(holder, Hand.MAIN_HAND).isAccepted(), "one at a time");
            test.assertEquals(1, holder.getMainHandStack().getCount(), "and only the mounted one is used up");

            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(holder);
            car.tick();
            test.assertFalse(status.state().scanned().contains(target.getUuid()), "the target is out of reach");
            car.setPosition(target.getPos().add(0.0D, 0.0D, -2.0D));
            for (int tick = 0; tick < 4; tick++) {
                car.tick();
            }
            test.assertTrue(status.state().scanned().contains(target.getUuid()), "until the car has driven up to it");

            holder.getInventory().setStack(5, new ItemStack(SparkDlcItems.tablet()));
            SeekerDeviceService.breakDevice(car, SeekerBreakSource.GRENADE, target);
            test.assertEquals(target.getUuid(), status.markTarget(),
                    "breaking the car marks the breaker for the one who mounted the device too");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anyAttackBreaksThemAndMarksTheBreaker(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 0, -2);
            ServerPlayerEntity breaker = round.add(WatheRoles.KILLER, 1, 1);
            holder.getInventory().setStack(5, new ItemStack(SparkDlcItems.tablet()));
            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(holder);

            round.breaks(test, holder, breaker, "a bare hand", device ->
                    SeekerDeviceHits.onMelee(breaker, device));
            round.breaks(test, holder, breaker, "a grenade", device ->
                    SeekerDeviceHits.onBlast(round.world, device.getPos().add(1.0D, 0.5D, 0.0D), 3.0D, breaker,
                            SeekerBreakSource.GRENADE));
            round.breaks(test, holder, breaker, "a gun", device -> {
                breaker.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES,
                        device.getBoundingBox().getCenter());
                SeekerDeviceHits.onAddonGunShot(breaker, device, 30.0D);
            });

            holder.getItemCooldownManager().remove(SparkDlcItems.reconScanner());
            SeekerScannerEntity own = round.placeRecon(holder);
            test.assertEquals(ActionResult.FAIL, SeekerDeviceHits.onMelee(holder, own),
                    "as with the car, the one who set it does not break it");
            test.assertTrue(status.state().scanned().isEmpty(), "no scan ran");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSerialPistolNeedsAClearShotAtTheScanner(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity holder = round.add(WatheRoles.KILLER, 0, -2);
            ServerPlayerEntity shooter = round.add(WatheRoles.CIVILIAN, 0, 7);
            holder.getInventory().setStack(5, new ItemStack(SparkDlcItems.tablet()));
            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(holder);
            SeekerScannerEntity scanner = round.placeRecon(holder);
            test.assertTrue(scanner != null, "the recon scanner is placed");
            Item pistol = SparkDlcItems.serialPistol();
            shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(pistol));
            shooter.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES, scanner.getBoundingBox().getCenter());
            shooter.setHeadYaw(shooter.getYaw());

            int wallZ = 3;
            round.wall(wallZ);
            SerialPistolShotService.handle(shooter, scanner.getId(), Hand.MAIN_HAND);
            test.assertTrue(shooter.getItemCooldownManager().isCoolingDown(pistol), "the blocked shot is spent");
            test.assertFalse(scanner.isRemoved(), "claiming the scanner through a wall does not break it");
            test.assertTrue(status.markTarget() == null, "a miss marks nobody");

            BlockPos opening = round.anchor.south(wallZ);
            round.world.setBlockState(opening, Blocks.AIR.getDefaultState());
            round.world.setBlockState(opening.up(), Blocks.AIR.getDefaultState());
            shooter.getItemCooldownManager().remove(pistol);
            SerialPistolShotService.handle(shooter, scanner.getId(), Hand.MAIN_HAND);
            test.assertTrue(scanner.isRemoved(), "the same shot through the opening breaks the scanner");
            test.assertEquals(shooter.getUuid(), status.markTarget(), "the scanner marks the civilian who fired");
        }
        test.complete();
    }

    /**
     * Weapons that passed through a device until 2026-12-16, one of each kind: a ray item, a gun, the packet stab of a
     * knife that is not Wathe's, a dash, an arrow and a blast.
     * 2026-12-16 之前会穿过设备的武器，每类各一：射线物品、枪、非 Wathe 刀的数据包刺击、冲刺、箭与爆炸。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void weaponsThatUsedToPassThroughBreakThem(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 0, -2);
            ServerPlayerEntity breaker = round.add(WatheRoles.KILLER, 1, 1);
            holder.getInventory().setStack(5, new ItemStack(SparkDlcItems.tablet()));

            round.breaks(test, holder, breaker, "a kunai", device -> round.use(breaker, device,
                    SparkDlcItems.ninjaKnife()));
            round.breaks(test, holder, breaker, "the Outlaw Gun", device -> round.use(breaker, device,
                    SparkDlcItems.outlawGun()));
            round.breaks(test, holder, breaker, "an Outlaw Knife stab", device -> {
                breaker.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.outlawKnife()));
                SeekerDeviceHits.onKnifeStabPayload(breaker, device);
            });
            round.breaks(test, holder, breaker, "a dash", device -> SeekerDeviceHits.breakOnDash(breaker,
                    device.getPos().add(-2.0D, 0.9D, 0.0D), device.getPos().add(2.0D, 0.9D, 0.0D), 0.5D, 0.9D, null));
            round.breaks(test, holder, breaker, "a poison arrow", device -> {
                ArrowEntity arrow = new ArrowEntity(round.world, breaker, new ItemStack(SparkDlcItems.poisonArrow()),
                        new ItemStack(SparkDlcItems.detectiveBow()));
                Vec3d centre = device.getBoundingBox().getCenter();
                arrow.setPosition(centre.add(0.0D, 0.0D, -1.5D));
                arrow.setVelocity(0.0D, 0.0D, 3.0D);
                arrow.tick();
                test.assertTrue(arrow.isRemoved(), "the arrow stops there");
            });
            round.breaks(test, holder, breaker, "a bomb drone", device -> SeekerDeviceHits.breakInBlast(round.world,
                    device.getPos().add(1.0D, 0.5D, 0.0D), 4.0D, breaker, SeekerBreakSource.DRONE_BOMB));
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSeekerStartsWithOneAndBuysTheOther(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity seeker = round.add(SparkDlcRoles.seeker(), 0, 0);
            SeekerLoadoutService.grant(seeker);
            test.assertEquals(1, seeker.getInventory().count(SparkDlcItems.reconScanner()), "one recon scanner");
            test.assertEquals(SeekerRules.RECON_SCANNER_INITIAL_COOLDOWN_TICKS,
                    ExactItemCooldowns.remainingTicks(seeker, SparkDlcItems.reconScanner()), "locked for 60 s");
            BuildShopEntries.ShopContext shop = new BuildShopEntries.ShopContext(new ArrayList<>());
            BuildShopEntries.EVENT.invoker().buildEntries(seeker, shop);
            ShopEntry row = shop.getEntries().stream()
                    .filter(entry -> entry.getActualStack().isOf(SparkDlcItems.detectionDevice()))
                    .findFirst().orElse(null);
            test.assertTrue(row != null && row.price() == 50 && !row.hasStockLimit(),
                    "the shop sells detection devices for 50 coins, without a limit");
        }
        test.complete();
    }

    /**
     * An ACTIVE round with a match record and fake players on the player list, put back as it was on close.
     * 一局带对局记录的 ACTIVE 对局，假玩家位于玩家列表中；关闭时恢复原样。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        private final BlockPos anchor;
        private final GameWorldComponent game;
        private final NbtCompound savedGame = new NbtCompound();
        private final MapVariablesWorldComponent map;
        private final Box playAreaBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> participants = new ArrayList<>();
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
            map = MapVariablesWorldComponent.KEY.get(world);
            playAreaBefore = map.getPlayArea();
            map.setPlayArea(new Box(anchor).expand(32.0D));
            for (int x = -2; x <= 2; x++) {
                for (int z = -4; z <= 12; z++) {
                    solid(x, -1, z);
                }
            }
            GameRecordManager.startMatch(world, game);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity add(Role role, int x, int z) {
            FakePlayer player = FakePlayer.get(world,
                    new GameProfile(UUID.randomUUID(), "scan-" + participants.size()));
            participants.add(player);
            player.refreshPositionAndAngles(anchor.getX() + x + 0.5D, anchor.getY(), anchor.getZ() + z + 0.5D, 0.0F,
                    0.0F);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        private void solid(int x, int y, int z) {
            BlockPos pos = anchor.add(x, y, z);
            world.setBlockState(pos, Blocks.STONE.getDefaultState());
            blocks.add(pos);
        }

        /** A wall across the floor, 4 high. / 横跨地面、4 格高的墙。 */
        void wall(int z) {
            for (int x = -6; x <= 6; x++) {
                for (int y = -1; y < 4; y++) {
                    solid(x, y, z);
                }
            }
        }

        /** Uses a recon scanner on the floor at the anchor; null when refused. / 在锚点处的地面使用侦查器；被拒绝时为 null。 */
        SeekerScannerEntity placeRecon(ServerPlayerEntity holder) {
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.reconScanner()));
            BlockPos floor = anchor.down();
            BlockHitResult hit = new BlockHitResult(floor.toCenterPos().add(0.0D, 0.5D, 0.0D), Direction.UP, floor,
                    false);
            return holder.getMainHandStack().useOnBlock(new ItemUsageContext(holder, Hand.MAIN_HAND, hit))
                    .isAccepted() ? newest() : null;
        }

        SeekerScannerEntity newest() {
            return world.getEntitiesByClass(SeekerScannerEntity.class, new Box(anchor).expand(32.0D),
                            entity -> !entity.isRemoved()).stream()
                    .max(Comparator.comparingInt(Entity::getId)).orElse(null);
        }

        /** Ticks the device and the countdown of what it shows. / 推进设备以及其探测结果的倒计时。 */
        void run(SeekerScannerEntity device, ServerPlayerEntity holder, int ticks) {
            for (int tick = 0; tick < ticks; tick++) {
                SeekerStatusComponent.KEY.get(holder).state().tickScanned();
                device.tick();
            }
        }

        /** Looks at the device and right-clicks with {@code item}. / 看向设备并用 {@code item} 右键。 */
        void use(ServerPlayerEntity user, SeekerDeviceEntity device, Item item) {
            user.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES, device.getBoundingBox().getCenter());
            user.prevYaw = user.getYaw();
            user.prevPitch = user.getPitch();
            user.prevHeadYaw = user.getHeadYaw();
            user.setStackInHand(Hand.MAIN_HAND, new ItemStack(item));
            user.getMainHandStack().use(world, user, Hand.MAIN_HAND);
        }

        void breaks(TestContext test, ServerPlayerEntity holder, ServerPlayerEntity breaker, String weapon,
                    Consumer<SeekerDeviceEntity> attack) {
            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(holder);
            status.clearAll();
            holder.getItemCooldownManager().remove(SparkDlcItems.reconScanner());
            SeekerScannerEntity device = placeRecon(holder);
            attack.accept(device);
            test.assertTrue(device.isRemoved(), weapon + " breaks it");
            test.assertEquals(breaker.getUuid(), status.markTarget(), weapon + " gets the breaker marked");
        }

        @Override
        public void close() {
            SeekerDeviceEntity.discardAll(world);
            for (BlockPos pos : blocks) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState());
            }
            for (ServerPlayerEntity player : participants) {
                SeekerStatusComponent.KEY.get(player).clearAll();
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            map.setPlayArea(playAreaBefore);
            GameRecordManager.endMatch(world);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }
}
