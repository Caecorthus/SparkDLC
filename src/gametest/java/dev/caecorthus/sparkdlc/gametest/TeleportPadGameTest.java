package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.SparkDlcItemGroups;
import dev.caecorthus.sparkdlc.block.teleport.TeleportPadBlockEntity;
import dev.caecorthus.sparkdlc.block.teleport.TeleportPadService;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Teleport pads on a real server: the linker makes a one-way link from a pad to a landing and a two-way link between two
 * pads, only for a creative-mode operator; a player standing on a linked pad lands on top of the target, keeps facing the
 * same way and does not bounce back until they step off; relinking or unlinking one end of a pair clears the other; a
 * left-click with the linker switches a pad's announcement and never breaks a teleport block; and the link is an
 * offset, so a pad copied together with its landing to another place (as a template and its match copies are) still
 * leads to that landing, while a link whose target is gone does nothing.
 * 在真实服务器上检查传送点：绑定器只在创造模式管理员手中把传送点单向绑到落点、把两个传送点双向绑定；站在已绑定传送点上的玩家
 * 落到目标上方、朝向不变，离开之前不会被弹回；重新绑定或解除配对的一端会清除另一端；绑定器左键开关传送点的传送提示且从不破坏
 * 传送方块；绑定保存为偏移，因此传送点连同落点被复制到别处（如模板及其对局副本）后仍通往那个落点，而目标已消失的绑定不起作用。
 */
public final class TeleportPadGameTest implements FabricGameTest {
    private static final BlockPos PAD_A = new BlockPos(1, 1, 1);
    private static final BlockPos PAD_B = new BlockPos(5, 1, 1);
    private static final BlockPos PAD_C = new BlockPos(5, 1, 5);
    private static final BlockPos LANDING = new BlockPos(1, 1, 5);
    /** Somewhere that is no teleport block, to step off onto. / 不是传送方块的地方，用来走下传送点。 */
    private static final BlockPos FLOOR = new BlockPos(3, 1, 3);

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void linkerAppearsInSparkDlcAndOperatorTabs(TestContext context) {
        ServerWorld world = context.getWorld();
        ItemGroup spark = Registries.ITEM_GROUP.get(SparkDlcItemGroups.ITEMS_GROUP);
        spark.updateEntries(new ItemGroup.DisplayContext(world.getEnabledFeatures(), false, world.getRegistryManager()));
        check(spark.getDisplayStacks().stream().anyMatch(stack -> stack.isOf(SparkDlcBlocks.teleportLinker())),
                "the linker is visible in SparkDLC without the operator tab");
        ItemGroup operator = Registries.ITEM_GROUP.get(ItemGroups.OPERATOR);
        operator.updateEntries(new ItemGroup.DisplayContext(world.getEnabledFeatures(), true, world.getRegistryManager()));
        check(operator.getDisplayStacks().stream().anyMatch(stack -> stack.isOf(SparkDlcBlocks.teleportLinker())),
                "the linker is still available under Operator Utilities");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPadLinkedToALandingSendsPlayersOneWay(TestContext context) {
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(context.getWorld(), "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        check(TeleportPadService.hasSelection(operator.getMainHandStack()), "the first click is kept on the linker");
        click(context, operator, LANDING, false);
        check(!TeleportPadService.hasSelection(operator.getMainHandStack()), "the second click clears the selection");
        check(abs(context, LANDING).equals(target(context, PAD_A)), "the pad leads to the landing: " + target(context, PAD_A));

        TestPlayer walker = TestPlayer.create(context.getWorld(), "teleport-walker", 0, GameMode.ADVENTURE);
        standOn(context, walker, PAD_A);
        check(TeleportPadService.step(walker), "standing on the linked pad teleports");
        requireOnTop(context, walker, LANDING);
        check(!TeleportPadService.step(walker), "a landing sends nobody anywhere");

        // Landing first, pad second makes the same one-way link. / 先落点后传送点，结果是同样的单向绑定。
        click(context, operator, LANDING, false);
        click(context, operator, PAD_B, false);
        check(abs(context, LANDING).equals(target(context, PAD_B)), "the order of the clicks does not matter");

        // Two landings, or a player who is no creative-mode operator, link nothing.
        // 两个落点，或不是创造模式管理员的玩家，都绑定不了。
        TestPlayer guest = TestPlayer.create(context.getWorld(), "teleport-guest", 0, GameMode.CREATIVE);
        holdLinker(guest);
        click(context, guest, PAD_C, false);
        click(context, guest, LANDING, false);
        check(target(context, PAD_C) == null, "a non-operator linked a pad");
        check(!TeleportPadService.hasSelection(guest.getMainHandStack()), "a non-operator's click selected a block");
        context.setBlockState(PAD_C, SparkDlcBlocks.teleportLanding());
        click(context, operator, LANDING, false);
        click(context, operator, PAD_C, false);
        check(!TeleportPadService.hasSelection(operator.getMainHandStack()), "two landings left a selection behind");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void padTriggersThroughOneFloorBlockOnly(TestContext context) {
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(context.getWorld(), "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, LANDING, false);
        TestPlayer walker = TestPlayer.create(context.getWorld(), "teleport-walker", 0, GameMode.ADVENTURE);
        context.setBlockState(PAD_A.up(), Blocks.STONE);
        context.setBlockState(PAD_A.up(2), Blocks.STONE);
        standOn(context, walker, PAD_A.up(2));
        check(!TeleportPadService.step(walker), "a pad triggered through two blocks");
        context.setBlockState(PAD_A.up(2), Blocks.AIR);
        standOn(context, walker, PAD_A.up());
        walker.setOnGround(false);
        check(!TeleportPadService.step(walker), "a covered pad triggered in midair");
        walker.setOnGround(true);
        check(TeleportPadService.step(walker), "a pad under one floor block did not trigger");
        requireOnTop(context, walker, LANDING);
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void landingUsesOneCoverSurfaceWithRoomForThePlayer(TestContext context) {
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(context.getWorld(), "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, LANDING, false);
        TestPlayer walker = TestPlayer.create(context.getWorld(), "teleport-walker", 0, GameMode.ADVENTURE);
        Vec3d base = Vec3d.ofBottomCenter(abs(context, LANDING).up());
        context.setBlockState(LANDING.up(), Blocks.RED_CARPET);
        standOn(context, walker, PAD_A);
        check(TeleportPadService.step(walker), "a carpet blocked arrival");
        check(walker.getPos().squaredDistanceTo(base.add(0, 1.0 / 16, 0)) < 1.0E-6, "missed the carpet surface");
        context.setBlockState(LANDING.up(), Blocks.STONE_SLAB);
        standOn(context, walker, PAD_A);
        check(TeleportPadService.step(walker), "a slab blocked arrival");
        check(walker.getPos().squaredDistanceTo(base.add(0, 0.5, 0)) < 1.0E-6, "missed the slab surface");
        context.setBlockState(LANDING.up(), Blocks.STONE);
        context.setBlockState(LANDING.up(2), Blocks.STONE);
        standOn(context, walker, PAD_A);
        check(!TeleportPadService.step(walker), "the player was moved through two cover blocks");
        context.setBlockState(LANDING.up(2), Blocks.AIR);
        context.setBlockState(LANDING.up(3), Blocks.STONE);
        check(!TeleportPadService.step(walker), "the raised landing had no headroom");
        requireOnTop(context, walker, PAD_A);
        context.setBlockState(LANDING.up(3), Blocks.AIR);
        check(TeleportPadService.step(walker), "one floor block blocked arrival");
        requireOnTop(context, walker, LANDING.up());
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void twoLinkedPadsSendPlayersBothWaysWithoutBouncing(TestContext context) {
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(context.getWorld(), "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, PAD_B, false);
        check(abs(context, PAD_B).equals(target(context, PAD_A)) && abs(context, PAD_A).equals(target(context, PAD_B)),
                "two pads link to each other");

        TestPlayer walker = TestPlayer.create(context.getWorld(), "teleport-walker", 0, GameMode.ADVENTURE);
        standOn(context, walker, PAD_A);
        check(TeleportPadService.step(walker), "pad A sends the player");
        requireOnTop(context, walker, PAD_B);
        check(!TeleportPadService.step(walker) && !TeleportPadService.step(walker),
                "a player who just arrived on pad B was sent straight back");
        standOn(context, walker, FLOOR);
        check(!TeleportPadService.step(walker), "plain floor teleported the player");
        standOn(context, walker, PAD_B);
        check(TeleportPadService.step(walker), "stepping back onto pad B sends the player");
        requireOnTop(context, walker, PAD_A);

        // Nobody in the air, no spectator, no sneaking creative-mode map maker.
        // 悬空者、旁观者、潜行的创造模式地图作者都不会被传送。
        TestPlayer other = TestPlayer.create(context.getWorld(), "teleport-other", 0, GameMode.ADVENTURE);
        standOn(context, other, PAD_B);
        other.setOnGround(false);
        check(!TeleportPadService.step(other), "a player in the air was teleported");
        TestPlayer spectator = TestPlayer.create(context.getWorld(), "teleport-spectator", 0, GameMode.SPECTATOR);
        standOn(context, spectator, PAD_B);
        check(!TeleportPadService.step(spectator), "a spectator was teleported");
        standOn(context, operator, PAD_B);
        operator.setSneaking(true);
        check(!TeleportPadService.step(operator), "a sneaking creative-mode player was teleported");
        operator.setSneaking(false);
        check(TeleportPadService.step(operator), "a creative-mode player who stands normally is teleported");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void coveredPadsWaitForPlayersToStepOffBeforeReturning(TestContext context) {
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(context.getWorld(), "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, PAD_B, false);
        context.setBlockState(PAD_A.up(), Blocks.RED_CARPET);
        context.setBlockState(PAD_B.up(), Blocks.STONE);
        TestPlayer walker = TestPlayer.create(context.getWorld(), "teleport-walker", 0, GameMode.ADVENTURE);
        Vec3d carpet = Vec3d.ofBottomCenter(abs(context, PAD_A).up()).add(0, 1.0 / 16, 0);
        walker.refreshPositionAndAngles(carpet.x, carpet.y, carpet.z, 0, 0);
        walker.setOnGround(true);
        check(TeleportPadService.step(walker), "a carpet prevented departure");
        requireOnTop(context, walker, PAD_B.up());
        walker.setOnGround(true);
        check(!TeleportPadService.step(walker), "the buried partner bounced the player back");
        standOn(context, walker, FLOOR);
        check(!TeleportPadService.step(walker), "plain floor teleported the player");
        standOn(context, walker, PAD_B.up());
        check(TeleportPadService.step(walker), "the buried partner did not rearm");
        check(walker.getPos().squaredDistanceTo(carpet) < 1.0E-6, "the return missed the carpet");
        walker.setOnGround(true);
        check(!TeleportPadService.step(walker), "the carpeted pad bounced the player back");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void relinkingOrUnlinkingOneEndClearsTheOther(TestContext context) {
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(context.getWorld(), "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, PAD_B, false);
        click(context, operator, PAD_A, false);
        click(context, operator, PAD_C, false);
        check(abs(context, PAD_C).equals(target(context, PAD_A)) && abs(context, PAD_A).equals(target(context, PAD_C)),
                "pad A now pairs with pad C");
        check(target(context, PAD_B) == null, "pad B still led to pad A after A was relinked");

        click(context, operator, PAD_C, true);
        check(target(context, PAD_C) == null && target(context, PAD_A) == null, "unlinking pad C left pad A linked to it");

        // Clicking the same block twice only drops the selection. / 同一个方块点两次只会取消选择。
        click(context, operator, PAD_A, false);
        click(context, operator, PAD_A, false);
        check(target(context, PAD_A) == null && !TeleportPadService.hasSelection(operator.getMainHandStack()),
                "clicking a pad twice linked it to itself");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCopiedPadStillLeadsToItsCopiedLanding(TestContext context) {
        ServerWorld world = context.getWorld();
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(world, "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, LANDING, false);
        NbtCompound saved = pad(context, PAD_A).createNbtWithIdentifyingData(world.getRegistryManager());

        // The pad and its landing copied two blocks up, as a template copy puts a whole map somewhere else.
        // 传送点与落点一起被复制到上方两格，就像模板副本把整张地图放到别处。
        BlockPos shift = new BlockPos(0, 2, 0);
        BlockPos copyPad = PAD_A.add(shift);
        BlockPos copyLanding = LANDING.add(shift);
        context.setBlockState(copyPad, SparkDlcBlocks.teleportPad());
        context.setBlockState(copyLanding, SparkDlcBlocks.teleportLanding());
        pad(context, copyPad).read(saved, world.getRegistryManager());
        check(abs(context, copyLanding).equals(target(context, copyPad)),
                "the copied pad leads to " + target(context, copyPad) + " instead of the copied landing");

        TestPlayer walker = TestPlayer.create(world, "teleport-walker", 0, GameMode.ADVENTURE);
        standOn(context, walker, copyPad);
        check(TeleportPadService.step(walker), "the copied pad sends the player");
        requireOnTop(context, walker, copyLanding);

        context.setBlockState(copyLanding, Blocks.AIR);
        standOn(context, walker, copyPad);
        check(!TeleportPadService.step(walker), "a pad whose landing is gone still teleported");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLinkerSwitchesAnAnnouncementAndPlayersKeepTheirFacing(TestContext context) {
        ServerWorld world = context.getWorld();
        placeBlocks(context);
        TestPlayer operator = TestPlayer.create(world, "teleport-op", 2, GameMode.CREATIVE);
        holdLinker(operator);
        click(context, operator, PAD_A, false);
        click(context, operator, LANDING, false);
        Item linker = operator.getMainHandStack().getItem();
        BlockPos padPos = abs(context, PAD_A);
        BlockState padState = world.getBlockState(padPos);

        // Left-click: the linker never breaks a teleport block and switches a pad's announcement.
        // 左键：绑定器从不破坏传送方块，并开关传送点的传送提示。
        check(!linker.canMine(padState, world, padPos, operator), "the linker would break a pad");
        check(pad(context, PAD_A).announces(), "a left-click did not switch the announcement on");
        NbtCompound saved = pad(context, PAD_A).createNbt(world.getRegistryManager());
        TeleportPadBlockEntity reloaded = new TeleportPadBlockEntity(padPos, padState);
        reloaded.read(saved, world.getRegistryManager());
        check(reloaded.announces() && abs(context, LANDING).equals(reloaded.target()), "the announcement is not saved");
        check(!linker.canMine(padState, world, padPos, operator) && !pad(context, PAD_A).announces(),
                "a second left-click did not switch it off");
        TestPlayer guest = TestPlayer.create(world, "teleport-guest", 0, GameMode.CREATIVE);
        holdLinker(guest);
        linker.canMine(padState, world, padPos, guest);
        check(!pad(context, PAD_A).announces(), "a non-operator switched the announcement");
        BlockPos landingPos = abs(context, LANDING);
        check(!linker.canMine(world.getBlockState(landingPos), world, landingPos, operator), "the linker would break a landing");
        BlockPos floorPos = abs(context, FLOOR);
        check(linker.canMine(world.getBlockState(floorPos), world, floorPos, operator), "the linker stopped breaking other blocks");

        TestPlayer walker = TestPlayer.create(world, "teleport-walker", 0, GameMode.ADVENTURE);
        standOn(context, walker, PAD_A);
        walker.setYaw(90.0F);
        walker.setPitch(10.0F);
        check(TeleportPadService.step(walker), "the pad did not send the player");
        requireOnTop(context, walker, LANDING);
        check(walker.getYaw() == 90.0F && walker.getPitch() == 10.0F,
                "the player now faces " + walker.getYaw() + " / " + walker.getPitch());
        context.complete();
    }

    private static void placeBlocks(TestContext context) {
        context.setBlockState(PAD_A, SparkDlcBlocks.teleportPad());
        context.setBlockState(PAD_B, SparkDlcBlocks.teleportPad());
        context.setBlockState(PAD_C, SparkDlcBlocks.teleportPad());
        context.setBlockState(LANDING, SparkDlcBlocks.teleportLanding());
        context.setBlockState(FLOOR, Blocks.STONE);
    }

    private static void holdLinker(TestPlayer player) {
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcBlocks.teleportLinker()));
    }

    private static void click(TestContext context, TestPlayer player, BlockPos relative, boolean sneaking) {
        BlockPos pos = abs(context, relative);
        player.setSneaking(sneaking);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos).add(0.0, 0.5, 0.0), Direction.UP, pos, false);
        player.getMainHandStack().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit));
        player.setSneaking(false);
    }

    private static void standOn(TestContext context, TestPlayer player, BlockPos relative) {
        Vec3d top = Vec3d.ofBottomCenter(abs(context, relative).up());
        player.refreshPositionAndAngles(top.x, top.y, top.z, 0.0F, 0.0F);
        player.setOnGround(true);
    }

    private static void requireOnTop(TestContext context, TestPlayer player, BlockPos relative) {
        Vec3d expected = Vec3d.ofBottomCenter(abs(context, relative).up());
        check(player.getPos().squaredDistanceTo(expected) < 1.0E-6,
                "the player stands at " + player.getPos() + " instead of on top of " + abs(context, relative));
    }

    private static TeleportPadBlockEntity pad(TestContext context, BlockPos relative) {
        if (context.getWorld().getBlockEntity(abs(context, relative)) instanceof TeleportPadBlockEntity pad) {
            return pad;
        }
        throw new GameTestException("no teleport pad at " + relative);
    }

    @Nullable
    private static BlockPos target(TestContext context, BlockPos relative) {
        return pad(context, relative).target();
    }

    private static BlockPos abs(TestContext context, BlockPos relative) {
        return context.getAbsolutePos(relative);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }

    /**
     * A fake server player with a chosen permission level, as in the vending machine tests.
     * 具有指定权限等级的假服务端玩家，与售货机测试相同。
     */
    private static final class TestPlayer extends FakePlayer {
        private final int permissionLevel;

        private TestPlayer(ServerWorld world, GameProfile profile, int permissionLevel) {
            super(world, profile);
            this.permissionLevel = permissionLevel;
        }

        static TestPlayer create(ServerWorld world, String name, int permissionLevel, GameMode mode) {
            TestPlayer player = new TestPlayer(world, new GameProfile(UUID.randomUUID(), name), permissionLevel);
            player.changeGameMode(mode);
            return player;
        }

        @Override
        protected int getPermissionLevel() {
            return permissionLevel;
        }
    }
}
