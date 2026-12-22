package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.block.JunctionBoxBlock;
import dev.caecorthus.sparkdlc.entity.CaptureDeviceEntity;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerCarState;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerSessionMode;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCarEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoles;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxCircuit;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxService;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxState;
import dev.caecorthus.sparkdlc.sabotage.SabotageAccess;
import dev.caecorthus.sparkdlc.sabotage.SabotageWorldComponent;
import dev.caecorthus.sparkdlc.tablet.TabletAccess;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletChannelResolver;
import dev.caecorthus.sparkdlc.tablet.TabletChannelRules;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModItems;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owner 2026-12-01: a standalone item is never bound to a role. On a real server, a living participant who is not the
 * item's role uses the junction-box tools, the Coroner's bought gear outside the matching disguise, the Search Car and
 * the Security Camera, and holds a Bomber drone with the tablet page that pilots it; for each, one gate that must stay
 * still refuses. The tablet hack of a pried junction box is no item's use (owner 2026-12-02: every player carries a
 * tablet) and stays with the holders of the sabotage page.
 * 所有者 2026-12-01：单独作为物品的东西永远不绑定角色。在真实服务器上，不是该物品所属职业的存活参与者可以使用接线箱工具、
 * 验尸官在对应伪装之外买来的装备、搜寻小车与摄像头，并持有炸弹客无人机及用来驾驶它的平板页面；每一项都另有一个必须保留的门槛
 * 仍然拒绝。用平板入侵已撬开的接线箱不是物品的使用（所有者 2026-12-02：人人都带着平板），仍只属于拥有破坏页的人。
 */
public final class AnyHolderToolsGameTest implements FabricGameTest {
    /**
     * A civilian (no sabotage identity) pries a junction box with a lockpick and repairs it with the repair tool, and
     * so does a stage-2 Undercover with the pry tool. The hack is not theirs: a civilian's tablet click on a pried box
     * opens the tablet and the server starts no hack for either of them, while a killer, who holds the sabotage page,
     * still hacks. The repair tool's cooldown still refuses, and so does everything outside a round.
     * 平民（没有破坏身份）用开锁器撬接线箱，再用维修工具修复它；二阶段卧底拿着撬锁工具同样能撬。入侵不属于他们：平民用平板点击
     * 已撬开的箱子会打开平板，服务端也不会为两者开始入侵；而拥有破坏页的杀手仍然可以入侵。维修工具的冷却仍然拒绝，对局之外的
     * 一切也仍然拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void junctionBoxToolsWorkForWhoeverHoldsThem(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos relative = new BlockPos(2, 2, 4);
        BlockState closed = SparkDlcBlocks.junctionBox().getDefaultState()
                .with(JunctionBoxBlock.FACING, Direction.NORTH)
                .with(JunctionBoxBlock.STATE, JunctionBoxState.CLOSED)
                .with(JunctionBoxBlock.SABOTAGE, JunctionBoxCircuit.LIGHTS);
        context.setBlockState(relative, closed);
        BlockPos box = context.getAbsolutePos(relative);
        TestPlayer civilian = TestPlayer.create(world, "tools-civilian");
        TestPlayer killer = TestPlayer.create(world, "tools-killer");
        TestPlayer undercover = TestPlayer.create(world, "tools-undercover");
        Role undercoverRole = WatheRoles.getRole(UndercoverRoleRules.UNDERCOVER_ID);
        check(undercoverRole != null, "NoellesRoles registers the Undercover");
        // The box hugs the south side of its block and faces north: stand north of it, eyes level with its middle,
        // looking south. / 箱子贴着所在方块的南侧并朝北：站在它北面，视线与箱子中部齐平，面朝南。
        for (TestPlayer player : List.of(civilian, killer, undercover)) {
            player.refreshPositionAndAngles(box.getX() + 0.5, box.getY() + 0.5 - player.getStandingEyeHeight(),
                    box.getZ() - 1.5, 0.0F, 0.0F);
        }
        SabotageWorldComponent sabotage = SabotageWorldComponent.KEY.get(world);

        check(!SabotageAccess.mayPry(civilian) && !SabotageAccess.mayRepairBox(civilian)
                        && !SabotageAccess.canHack(killer),
                "no junction-box tool and no hack works outside a round");
        Map<TestPlayer, Role> roles = new LinkedHashMap<>();
        roles.put(civilian, WatheRoles.CIVILIAN);
        roles.put(killer, WatheRoles.KILLER);
        roles.put(undercover, undercoverRole);
        inRound(world, roles, () -> {
            sabotage.markMapReady(List.of(), List.of(), List.of());
            try {
                check(!SabotageAccess.hasSabotageIdentity(civilian) && !SabotageAccess.canHack(civilian),
                        "a civilian has no sabotage identity and no hack");
                check(SabotageAccess.mayPry(civilian) && SabotageAccess.mayRepairBox(civilian),
                        "the tools ask no identity of a living participant");
                check(SabotageAccess.hasSabotageIdentity(killer) && SabotageAccess.canHack(killer),
                        "a killer holds the sabotage page and hacks");

                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.LOCKPICK));
                JunctionBoxService.onPry(civilian, box, world.getBlockState(box));
                check(sabotage.existingBox(box) != null && channels().containsKey(civilian.getUuid()),
                        "the civilian's lockpick starts prying the box");
                JunctionBoxService.onDisconnect(civilian);

                // The pry tool is an item: a stage-2 Undercover pries with it like anyone, though the page's rule
                // still keeps the hack from it (its own track needs no box).
                // 撬锁工具是物品：二阶段卧底和任何人一样能用它撬箱，但破坏页的规则仍不让它入侵（它自己的轨道不需要箱子）。
                UndercoverPlayerComponent.KEY.get(undercover).enterStage2();
                check(UndercoverRoles.isStage2(undercover) && SabotageAccess.hasSabotageIdentity(undercover),
                        "the Undercover is in stage 2 and holds the sabotage page");
                check(SabotageAccess.mayPry(undercover) && !SabotageAccess.canHack(undercover),
                        "a stage-2 Undercover pries and does not hack");
                undercover.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.LOCKPICK));
                JunctionBoxService.onPry(undercover, box, world.getBlockState(box));
                check(channels().containsKey(undercover.getUuid()), "a stage-2 Undercover's lockpick starts prying");
                JunctionBoxService.onDisconnect(undercover);

                // The hack channel only advances for a connected player, which a fake one is not; what is checked is
                // what the block makes of a tablet click on a pried box, on the path both sides run, and whether the
                // server's gate lets a hack start.
                // 入侵读条只对已连接的玩家推进，假玩家不算；这里检查的是：方块如何处理平板对已撬开箱子的点击（双端都走的路径），
                // 以及服务端的门槛是否允许入侵开始。
                BlockState pried = closed.with(JunctionBoxBlock.STATE, JunctionBoxState.BROKEN);
                world.setBlockState(box, pried);
                BlockHitResult aim = new BlockHitResult(JunctionBoxService.frontOf(box, Direction.NORTH),
                        Direction.NORTH, box, false);
                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.tablet()));
                ItemActionResult noHack = pried.onUseWithItem(civilian.getMainHandStack(), world, civilian,
                        Hand.MAIN_HAND, aim);
                check(noHack == ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION,
                        "a civilian's tablet click on a pried box opens the tablet, it is no hack: " + noHack);
                JunctionBoxService.onHack(civilian, box, pried);
                check(!channels().containsKey(civilian.getUuid()), "the server starts no hack for a civilian");
                undercover.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.tablet()));
                JunctionBoxService.onHack(undercover, box, pried);
                check(!channels().containsKey(undercover.getUuid()),
                        "the server starts no hack for a stage-2 Undercover");

                killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.tablet()));
                ItemActionResult hack = pried.onUseWithItem(killer.getMainHandStack(), world, killer,
                        Hand.MAIN_HAND, aim);
                check(hack == ItemActionResult.CONSUME && channels().containsKey(killer.getUuid()),
                        "a killer's tablet click on a pried box starts a hack: " + hack);
                JunctionBoxService.onDisconnect(killer);
                ItemActionResult onClosed = closed.onUseWithItem(killer.getMainHandStack(), world, killer,
                        Hand.MAIN_HAND, aim);
                check(onClosed == ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION,
                        "a tablet click on a box nobody pried still opens the tablet: " + onClosed);

                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.REPAIR_TOOL));
                JunctionBoxService.onRepair(civilian, box, pried);
                check(world.getBlockState(box).get(JunctionBoxBlock.STATE) == JunctionBoxState.CLOSED,
                        "the civilian's repair tool closes the box: " + world.getBlockState(box));
                check(civilian.getItemCooldownManager().isCoolingDown(ModItems.REPAIR_TOOL),
                        "a repair puts the repair tool on its cooldown");

                // The gate that stays: the tool's own cooldown. / 保留的门槛：工具自身的冷却。
                world.setBlockState(box, pried);
                JunctionBoxService.onRepair(civilian, box, pried);
                check(world.getBlockState(box).get(JunctionBoxBlock.STATE) == JunctionBoxState.BROKEN,
                        "a cooling repair tool repairs nothing");
            } finally {
                for (TestPlayer player : List.of(civilian, killer, undercover)) {
                    JunctionBoxService.onDisconnect(player);
                }
                JunctionBoxService.clear(world);
                sabotage.clearRoundState();
            }
        });
        context.complete();
    }

    /**
     * The running pry and hack channels of {@code JunctionBoxService}, by player; the service has no reader of its
     * own for them.
     * {@code JunctionBoxService} 中正在进行的撬与入侵读条，按玩家索引；该服务自己没有读取它们的方法。
     */
    private static Map<?, ?> channels() {
        try {
            Field channels = JunctionBoxService.class.getDeclaredField("CHANNELS");
            channels.setAccessible(true);
            return (Map<?, ?>) channels.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read the junction box channels: " + failure);
        }
    }

    /**
     * A Coroner in no disguise places a capture device and uses a capsule, like any other holder (the inverse disguise
     * gate is gone). The capture device's own placement rule still refuses a side face.
     * 没有任何伪装的验尸官可以放置捕捉装置并使用胶囊，与其他持有者一样（反向伪装门槛已移除）。捕捉装置自身的放置规则仍然拒绝侧面。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCoronerUsesWhatItHoldsOutsideTheMatchingDisguise(TestContext context) {
        ServerWorld world = context.getWorld();
        Role coronerRole = WatheRoles.getRole(CoronerRules.CORONER_ID);
        check(coronerRole != null, "NoellesRoles registers the Coroner");
        BlockPos relativeFloor = new BlockPos(2, 1, 2);
        context.setBlockState(relativeFloor, Blocks.STONE);
        BlockPos floor = context.getAbsolutePos(relativeFloor);
        TestPlayer coroner = TestPlayer.create(world, "tools-coroner");
        coroner.refreshPositionAndAngles(floor.getX() + 0.5, floor.getY() + 1.0, floor.getZ() + 2.5, 180.0F, 30.0F);
        Box around = new Box(floor).expand(3.0);

        inRound(world, Map.of(coroner, coronerRole), () -> {
            try {
                check(CoronerService.isActualCoroner(coroner) && !CoronerService.hasEngineerDisguise(coroner)
                        && !CoronerService.hasToxicologistDisguise(coroner), "a Coroner in no disguise");

                coroner.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.captureDevice()));
                BlockHitResult side = new BlockHitResult(Vec3d.ofCenter(floor).add(0.0, 0.0, 0.5), Direction.SOUTH,
                        floor, false);
                ActionResult onSide = coroner.getMainHandStack()
                        .useOnBlock(new ItemUsageContext(coroner, Hand.MAIN_HAND, side));
                check(!onSide.isAccepted() && devices(world, around).isEmpty(),
                        "a capture device is still not placed on a side face: " + onSide);

                BlockHitResult top = new BlockHitResult(Vec3d.ofCenter(floor).add(0.0, 0.5, 0.0), Direction.UP, floor,
                        false);
                ActionResult onTop = coroner.getMainHandStack()
                        .useOnBlock(new ItemUsageContext(coroner, Hand.MAIN_HAND, top));
                List<CaptureDeviceEntity> placed = devices(world, around);
                check(onTop.isAccepted() && placed.size() == 1
                                && coroner.getUuid().equals(placed.get(0).getOwnerUuid())
                                && coroner.getMainHandStack().isEmpty(),
                        "the Coroner places the capture device it holds: " + onTop + ", " + placed.size());

                coroner.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.capsule()));
                TypedActionResult<ItemStack> empty = coroner.getMainHandStack().use(world, coroner, Hand.MAIN_HAND);
                check(empty.getResult() == ActionResult.FAIL,
                        "the Coroner's capsule answers like anybody's (an empty one fails, it is not passed over): "
                                + empty.getResult());
            } finally {
                devices(world, around).forEach(CaptureDeviceEntity::discard);
            }
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void coronerResetReclaimsOnlyTheOwnersCurrentDrops(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer coroner = TestPlayer.create(world, "gear-coroner");
        TestPlayer other = TestPlayer.create(world, "gear-other");
        BlockPos at = context.getAbsolutePos(new BlockPos(2, 2, 2));
        inRound(world, Map.of(coroner, WatheRoles.getRole(CoronerRules.CORONER_ID), other, WatheRoles.CIVILIAN), () -> {
            UUID body = UUID.randomUUID();
            CoronerPlayerComponent.KEY.get(coroner).unlockBody(body,
                    new CoronerPlayerComponent.BodySnapshot(WatheRoles.KILLER.identifier()));
            check(CoronerService.selectDisguise(coroner, body), "the Coroner borrows the killer's knife");
            ItemStack loan = coroner.getInventory().removeStack(0);
            check(CoronerService.isTemporaryGrant(loan), "the knife carries the grant marker");
            ItemEntity dropped = new ItemEntity(world, at.getX(), at.getY(), at.getZ(), new ItemStack(WatheItems.KNIFE));
            ItemEntity ordinary = new ItemEntity(world, at.getX(), at.getY(), at.getZ(), new ItemStack(WatheItems.KNIFE));
            try {
                check(world.spawnEntity(dropped) && world.spawnEntity(ordinary), "both knives are in the world");
                dropped.setStack(loan);
                CoronerService.clearPlayer(other);
                check(!dropped.isRemoved(), "another player's reset leaves the loan alone");
                CoronerService.clearPlayer(coroner);
                check(dropped.isRemoved() && !ordinary.isRemoved(), "only the currently marked knife is reclaimed");
            } finally {
                dropped.discard();
                ordinary.discard();
            }
        });
        context.complete();
    }

    /**
     * A civilian who holds a Search Car and Security Cameras deploys the car on the first use (no loadout needed),
     * passes the gate of driving and recalling, recalls it into the 90 s cooldown, and places a camera that is theirs
     * to watch. The car item's cooldown still refuses, a player without a round role is refused, and a camera of a
     * holder outside the police channel is shared with nobody.
     * 持有搜寻小车与摄像头的平民第一次使用就能部署小车（无需开局装备），通过驾驶与回收的门槛，回收后进入 90 秒冷却，并放置一台
     * 归自己观看的摄像头。小车物品的冷却仍然拒绝，没有局内身份的玩家被拒绝，义警频道之外的持有者的摄像头不与任何人共享。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSearchCarAndCameraWorkForWhoeverHoldsThem(TestContext context) {
        ServerWorld world = context.getWorld();
        for (int x = 0; x <= 4; x++) {
            for (int z = 0; z <= 5; z++) {
                context.setBlockState(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        BlockPos relativeWall = new BlockPos(2, 3, 0);
        context.setBlockState(relativeWall, Blocks.STONE);
        BlockPos wall = context.getAbsolutePos(relativeWall);
        Vec3d feet = context.getAbsolute(new Vec3d(2.5, 2.0, 2.5));
        TestPlayer civilian = TestPlayer.create(world, "tools-holder");
        TestPlayer officer = TestPlayer.create(world, "tools-officer");
        TestPlayer seeker = TestPlayer.create(world, "tools-seeker");
        TestPlayer outsider = TestPlayer.create(world, "tools-outsider");
        Item car = SparkDlcItems.seekerCar();
        Item camera = SparkDlcItems.seekerCamera();
        MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(world);
        Box playAreaBefore = map.getPlayArea();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Map<ServerPlayerEntity, Role> roles = new LinkedHashMap<>();
        roles.put(civilian, WatheRoles.CIVILIAN);
        roles.put(officer, WatheRoles.VIGILANTE);
        roles.put(seeker, SparkDlcRoles.seeker());

        inRound(world, roles, () -> {
            check(!GameRecordManager.hasActiveMatch(), "no Wathe match record runs when the test starts");
            GameRecordManager.startMatch(world, game);
            map.setPlayArea(new Box(context.getAbsolutePos(BlockPos.ORIGIN)).expand(16.0));
            try {
                SeekerStatusComponent status = SeekerStatusComponent.KEY.get(civilian);
                civilian.getInventory().setStack(1, new ItemStack(SparkDlcItems.tablet()));
                civilian.refreshPositionAndAngles(feet.x, feet.y, feet.z, 0.0F, 0.0F);
                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(car));
                check(status.carState() == SeekerCarState.NONE, "a civilian never got the Seeker's loadout");

                // The gate that stays: the item's own cooldown. / 保留的门槛：物品自身的冷却。
                civilian.getItemCooldownManager().set(car, 40);
                TypedActionResult<ItemStack> cooling = civilian.getMainHandStack().use(world, civilian, Hand.MAIN_HAND);
                check(cooling.getResult() == ActionResult.FAIL && status.carState() == SeekerCarState.NONE
                        && SeekerDeviceService.findCar(civilian) == null, "a cooling car item deploys nothing");
                civilian.getItemCooldownManager().remove(car);

                TypedActionResult<ItemStack> deployed = civilian.getMainHandStack().use(world, civilian, Hand.MAIN_HAND);
                SeekerCarEntity carEntity = SeekerDeviceService.findCar(civilian);
                check(deployed.getResult() == ActionResult.CONSUME && status.carState() == SeekerCarState.DEPLOYED
                                && carEntity != null && civilian.getMainHandStack().isOf(car),
                        "the civilian deploys the car it holds and keeps the item: " + deployed.getResult() + ", "
                                + status.carState());
                check(SeekerTargeting.isOwnerOfRecord(civilian) && SeekerTargeting.isActiveParticipant(civilian),
                        "the holder is the car's owner of record, whatever the role");
                check(SeekerTargeting.sessionDenyReason(civilian, SeekerSessionMode.CAR) == null,
                        "the gate of driving and remote recall passes for the holder: "
                                + SeekerTargeting.sessionDenyReason(civilian, SeekerSessionMode.CAR));

                ActionResult recalled = SeekerDeviceService.recallCar(civilian, carEntity);
                check(recalled == ActionResult.SUCCESS && status.carState() == SeekerCarState.READY
                                && carEntity.isRemoved() && SeekerCooldowns.remainingTicks(civilian) > 0,
                        "the holder recalls the car into its cooldown: " + recalled + ", " + status.carState());

                civilian.refreshPositionAndAngles(feet.x, feet.y, feet.z, 180.0F, 0.0F);
                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(camera, 2));
                BlockHitResult face = new BlockHitResult(
                        new Vec3d(wall.getX() + 0.5, wall.getY() + 0.5, wall.getZ() + 1.0), Direction.SOUTH, wall,
                        false);
                ActionResult mounted = civilian.getMainHandStack()
                        .useOnBlock(new ItemUsageContext(civilian, Hand.MAIN_HAND, face));
                check(mounted.isAccepted() && status.cameraCount() == 1 && civilian.getMainHandStack().getCount() == 1
                                && SeekerDeviceService.findCamera(civilian, status.cameras().get(0).entityId()) != null,
                        "the civilian places the camera it holds: " + mounted + ", " + status.cameraCount());
                check(SeekerTargeting.sessionDenyReason(civilian, SeekerSessionMode.CAMERA) == null,
                        "the camera's owner may open a camera view: "
                                + SeekerTargeting.sessionDenyReason(civilian, SeekerSessionMode.CAMERA));

                // Sharing is the police channel's, not the item's. / 共享属于义警频道，而不是物品。
                check(SeekerTargeting.mayViewCameraOf(civilian, civilian), "an owner watches their own camera");
                check(!SeekerTargeting.sharesCameras(civilian) && !SeekerTargeting.mayViewCameraOf(officer, civilian),
                        "a camera of a holder outside the police channel is not shared with the channel");
                check(!SeekerTargeting.mayViewCameraOf(civilian, seeker),
                        "a holder outside the police channel sees nobody else's camera");
                check(!SeekerTargeting.mayViewCameraOf(officer, seeker),
                        "cameras are not shared before the tasks that open the police channel");
                for (TestPlayer member : List.of(officer, seeker)) {
                    for (int task = 0; task < TabletChannelRules.POLICE_JOIN_TASKS; task++) {
                        TabletWorldComponent.KEY.get(world).recordCompletedTask(member.getUuid());
                    }
                }
                check(SeekerTargeting.mayViewCameraOf(officer, seeker) && SeekerTargeting.mayViewCameraOf(seeker, officer),
                        "police-channel members still share their cameras");
                check(SeekerTargeting.sessionDenyReason(officer, SeekerSessionMode.CAMERA) == null,
                        "a police-channel member may still open a camera view");

                // The gate that stays: a round participant. / 保留的门槛：必须是对局参与者。
                outsider.refreshPositionAndAngles(feet.x, feet.y, feet.z, 0.0F, 0.0F);
                outsider.setStackInHand(Hand.MAIN_HAND, new ItemStack(car));
                TypedActionResult<ItemStack> refused = outsider.getMainHandStack().use(world, outsider, Hand.MAIN_HAND);
                check(refused.getResult() == ActionResult.FAIL
                                && SeekerStatusComponent.KEY.get(outsider).carState() == SeekerCarState.NONE
                                && SeekerDeviceService.findCar(outsider) == null,
                        "a player without a round role deploys nothing: " + refused.getResult());
            } finally {
                for (ServerPlayerEntity player : List.of(civilian, officer, seeker, outsider)) {
                    SeekerDeviceService.discardAllFor(world.getServer(), player.getUuid());
                    SeekerStatusComponent.KEY.get(player).clearAll();
                }
                map.setPlayArea(playAreaBefore);
                GameRecordManager.endMatch(world);
            }
        });
        context.complete();
    }

    /**
     * A civilian who holds a Bomber drone may operate drones and gets the tablet's drone page (the way a placed drone
     * is piloted); a civilian without a drone gets no page, and nobody operates a drone outside a round. Placing and
     * piloting themselves need the drone round of a real Wathe round start, which a game test never fakes.
     * 持有炸弹客无人机的平民可以操作无人机，并得到平板的无人机页面（驾驶已放置无人机的入口）；没有无人机的平民没有该页面，对局之外
     * 无人能操作无人机。放置与驾驶本身需要真实 Wathe 开局才会建立的无人机回合，游戏测试从不伪造它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDroneHolderMayOperateItAndGetsTheTabletPage(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer holder = TestPlayer.create(world, "tools-pilot");
        TestPlayer bystander = TestPlayer.create(world, "tools-bystander");
        holder.getInventory().setStack(3, new ItemStack(SparkDlcItems.grenadeDrone()));

        check(!DroneService.mayOperateDrones(holder), "nobody operates a drone outside a round");
        Map<ServerPlayerEntity, Role> roles = new LinkedHashMap<>();
        roles.put(holder, WatheRoles.CIVILIAN);
        roles.put(bystander, WatheRoles.CIVILIAN);
        inRound(world, roles, () -> {
            check(!DroneService.isRealBomber(holder), "a civilian is no Bomber");
            check(DroneService.mayOperateDrones(holder) && DroneService.keepsDrones(holder),
                    "a living participant may place, pilot and pick up drones, whatever the role");
            check(DroneService.holdsDrones(holder)
                            && TabletChannelResolver.features(holder).contains(TabletFeature.DRONE),
                    "a drone holder gets the tablet's drone page");
            check(!DroneService.holdsDrones(bystander)
                            && !TabletChannelResolver.features(bystander).contains(TabletFeature.DRONE),
                    "a civilian without a drone gets no drone page");

            // The gate that stays: survival. / 保留的门槛：生存模式。
            holder.changeGameMode(GameMode.SPECTATOR);
            check(!DroneService.mayOperateDrones(holder), "a holder out of survival operates no drone");
            holder.changeGameMode(GameMode.SURVIVAL);
        });
        context.complete();
    }

    /**
     * A tablet is carried in either shown row: the hotbar or the second row (27-35); the hidden rows 9-26 do not count
     * (owner 2026-12-05: a tablet moved to the second row used to drop its holder from the police channel). The medical
     * shop page follows health mode for every living participant.
     * 平板放在任一显示行中都算携带：快捷栏或第二行（27-35）；隐藏的 9-26 不算（所有者 2026-12-05：平板挪到第二行曾会让持有者从
     * 警察频道消失）。医疗商城页面对每名存活参与者随血量模式出现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTabletInTheSecondRowIsStillCarried(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer officer = TestPlayer.create(world, "tools-officer");
        check(!TabletAccess.carriesTablet(officer), "no tablet, not carried");
        officer.getInventory().setStack(LimitedInventoryRows.SECOND_ROW_START + 4, new ItemStack(SparkDlcItems.tablet()));
        check(TabletAccess.carriesTablet(officer), "a tablet in the second row is carried");
        officer.getInventory().setStack(LimitedInventoryRows.SECOND_ROW_START + 4, ItemStack.EMPTY);
        officer.getInventory().setStack(12, new ItemStack(SparkDlcItems.tablet()));
        check(!TabletAccess.carriesTablet(officer), "a tablet in a hidden row is not carried");
        officer.getInventory().setStack(12, ItemStack.EMPTY);
        officer.getInventory().setStack(0, new ItemStack(SparkDlcItems.tablet()));
        check(TabletAccess.carriesTablet(officer), "a tablet in the hotbar is carried");

        HealthModeComponent healthMode = HealthModeComponent.KEY.get(world.getScoreboard());
        boolean healthModeBefore = healthMode.isEnabled();
        Map<ServerPlayerEntity, Role> roles = new LinkedHashMap<>();
        roles.put(officer, WatheRoles.VIGILANTE);
        inRound(world, roles, () -> {
            try {
                healthMode.setEnabled(false);
                check(!TabletChannelResolver.features(officer).contains(TabletFeature.MEDICAL),
                        "no medical shop without health mode");
                healthMode.setEnabled(true);
                check(TabletChannelResolver.features(officer).contains(TabletFeature.MEDICAL),
                        "a living participant gets the medical shop in health mode");
            } finally {
                healthMode.setEnabled(healthModeBefore);
            }
        });
        context.complete();
    }

    // -----------------------------------------------------------------------------------------------------------------

    /** A fake survival player; never spawned, so no tick and no other test sees it. / 生存模式的假玩家；从不加入世界，因此没有任何 tick 或其他测试会看到它。 */
    private static final class TestPlayer extends FakePlayer {
        private TestPlayer(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }

        static TestPlayer create(ServerWorld world, String name) {
            TestPlayer player = new TestPlayer(world, new GameProfile(UUID.randomUUID(), name));
            player.changeGameMode(GameMode.SURVIVAL);
            return player;
        }
    }

    /**
     * A police holder joins the police channel with the second completed task of the round (owner 2026-12-16): one task
     * short, they are on the public channel only and a member who has joined does not count them.
     * 义警持有者在本局完成第二个任务时进入义警频道（所有者 2026-12-16）：还差一个任务时只在公共频道，已进入的成员也不会把他算在内。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePoliceChannelOpensWithTheSecondTask(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer done = TestPlayer.create(world, "tools-done");
        TestPlayer busy = TestPlayer.create(world, "tools-busy");
        Map<ServerPlayerEntity, Role> roles = new LinkedHashMap<>();
        roles.put(done, WatheRoles.VIGILANTE);
        roles.put(busy, WatheRoles.VIGILANTE);
        inRound(world, roles, () -> {
            TabletStateService.onTaskComplete(done);
            TabletStateService.onTaskComplete(done);
            TabletStateService.onTaskComplete(busy);

            Map<UUID, TabletChannelResolver.Access> roster =
                    TabletChannelResolver.roster(List.<ServerPlayerEntity>of(done, busy));
            check(TabletAccess.policeElectorate(roster).equals(Set.of(done.getUuid())),
                    "only the holder with two tasks is in the police channel");
            TabletSnapshot locked = TabletStateService.buildSnapshot(busy, roster);
            check(locked.channel() == TabletChannel.PUBLIC
                            && locked.allowedChannels().equals(Set.of(TabletChannel.PUBLIC))
                            && locked.policeTasksRemaining() == 1 && !locked.localMeetingParticipant(),
                    "one task short: the public channel only, with the progress: " + locked);

            TabletStateService.onTaskComplete(busy);
            roster = TabletChannelResolver.roster(List.<ServerPlayerEntity>of(done, busy));
            check(TabletAccess.policeElectorate(roster).equals(Set.of(done.getUuid(), busy.getUuid())),
                    "the second task lets the holder in");
            check(TabletStateService.buildSnapshot(busy, roster).policeTasksRemaining() == 0, "nothing is left to do");
        });
        context.complete();
    }

    /**
     * Runs {@code body} with the given players holding the given roles in an ACTIVE round, then puts the world's
     * round back as it was. Everything happens inside one server task, so no tick and no other test ever sees the
     * round; Wathe's {@code isPlayerPlayingAndAlive} reads only the status, the role and the dead set.
     * 在给定玩家以给定身份参与 ACTIVE 对局的状态下执行 {@code body}，然后把世界的对局状态恢复原样。全部发生在同一个服务器任务里，
     * 因此没有任何 tick 或其他测试会看到这局对局；Wathe 的 {@code isPlayerPlayingAndAlive} 只读取状态、身份与死亡集合。
     */
    private static void inRound(ServerWorld world, Map<? extends ServerPlayerEntity, Role> roles, Runnable body) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameWorldComponent.GameStatus before = game.getGameStatus();
        // Wathe stops the round of every world when the server starts, so the first ticks may still be STOPPING
        // (with nobody in it); that is no round, and it is put back as found.
        // Wathe 在服务器启动时会停止每个世界的对局，因此最初几刻可能仍是 STOPPING（且无人参与）；这不算对局，并按原样恢复。
        check(before != GameWorldComponent.GameStatus.ACTIVE && before != GameWorldComponent.GameStatus.STARTING
                        && game.getRoles().isEmpty(),
                "the game test server must not be running a round: " + before + ", roles " + game.getRoles());
        roles.forEach((player, role) -> game.addRole(player.getUuid(), role));
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        try {
            for (ServerPlayerEntity player : roles.keySet()) {
                check(GameFunctions.isPlayerPlayingAndAlive(player), "the fake round is not running");
            }
            body.run();
        } finally {
            for (ServerPlayerEntity player : roles.keySet()) {
                game.getRoles().remove(player.getUuid());
            }
            game.setGameStatus(before);
        }
    }

    private static List<CaptureDeviceEntity> devices(ServerWorld world, Box around) {
        return world.getEntitiesByClass(CaptureDeviceEntity.class, around, entity -> !entity.isRemoved());
    }

    private static void check(boolean condition, String rule) {
        if (!condition) {
            throw new GameTestException(rule);
        }
    }
}
