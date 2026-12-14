package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatch;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatchPity;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatchTable;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherRules;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * The Angler's bait pity, owner 2026-12-14: ten bait casts in a row without a Swordfish or Glimmerfish make the next
 * cast one of them. The cast goes through the real server path (Fabric's {@code UseBlockCallback} from
 * {@code interactBlock}) by a Civilian, never an Angler: the rod is an any-holder item.
 * 钓鱼佬的鱼饵保底，所有者 2026-12-14：连续十次用鱼饵没钓到剑鱼或灵光鱼，下一竿必出其一。抛竿走真实服务端路径
 * （{@code interactBlock} 触发的 Fabric {@code UseBlockCallback}），由平民而非钓鱼佬抛竿：鱼竿是任何持有者都能用的物品。
 */
public final class FisherCatchPityGameTest implements FabricGameTest {
    /** The pure draw and the count. / 纯抽取与计数。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRareCatchIsGuaranteedAfterTenDryCasts(TestContext context) {
        check(FisherRules.RARE_PITY_DRY_CASTS == 10, "the pity triggers after ten dry casts");
        check(FisherCatchTable.RARE_WEIGHT == 10 && FisherCatch.SWORDFISH.isRare() && FisherCatch.GLIMMERFISH.isRare(),
                "the rare pool is the Swordfish and the Glimmerfish, 5 + 5");
        for (FisherCatch fisherCatch : FisherCatch.values()) {
            check(fisherCatch.isRare() == (fisherCatch == FisherCatch.SWORDFISH || fisherCatch == FisherCatch.GLIMMERFISH),
                    "only the Swordfish and the Glimmerfish are rare: " + fisherCatch);
        }
        boolean sawSword = false;
        boolean sawGlimmer = false;
        boolean sawOrdinaryAtNine = false;
        for (long seed = 0; seed < 400; seed++) {
            FisherCatch guaranteed = FisherCatchTable.roll(Random.create(seed), 10);
            check(guaranteed.isRare(), "the eleventh cast is rare: seed " + seed + " gave " + guaranteed);
            check(FisherCatchTable.roll(Random.create(seed), 25).isRare(), "a longer streak is guaranteed too");
            sawSword |= guaranteed == FisherCatch.SWORDFISH;
            sawGlimmer |= guaranteed == FisherCatch.GLIMMERFISH;
            sawOrdinaryAtNine |= !FisherCatchTable.roll(Random.create(seed), 9).isRare();
        }
        check(sawSword && sawGlimmer, "a guaranteed cast can be either rare fish");
        check(sawOrdinaryAtNine, "nine dry casts guarantee nothing yet");

        UUID caster = UUID.nameUUIDFromBytes("sparkdlc-gametest-fisher-pity-pure".getBytes(StandardCharsets.UTF_8));
        try {
            check(FisherCatchPity.dryCasts(caster) == 0, "the count starts at zero");
            FisherCatchPity.record(caster, FisherCatch.SKUNK);
            FisherCatchPity.record(caster, FisherCatch.PUFFERFISH);
            FisherCatchPity.record(caster, FisherCatch.KEY_FISH);
            check(FisherCatchPity.dryCasts(caster) == 3, "a skunk, a pufferfish and an ordinary fish each count");
            FisherCatchPity.record(caster, FisherCatch.GLIMMERFISH);
            check(FisherCatchPity.dryCasts(caster) == 0, "a rare catch resets the count");
        } finally {
            FisherCatchPity.clear(caster);
        }
        context.complete();
    }

    /**
     * A Civilian with ten dry casts behind them casts once more and lands a Swordfish or a Glimmerfish, which resets the
     * count; a cast refused for a full hotbar spends no bait and counts nothing.
     * 已连续落空十次的平民再抛一竿，钓到剑鱼或灵光鱼，计数清零；快捷栏满被拒绝的抛竿不花鱼饵也不计数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCastingAfterTenDryCastsLandsARareFish(TestContext context) {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        BlockPos relative = new BlockPos(1, 2, 1);
        context.setBlockState(relative, WatheBlocks.DRINK_TRAY.getDefaultState());
        BlockPos pos = context.getAbsolutePos(relative);
        check(world.getBlockEntity(pos) instanceof BeveragePlateBlockEntity, "a Wathe drink tray stands there");
        BeveragePlateBlockEntity tray = (BeveragePlateBlockEntity) world.getBlockEntity(pos);
        if (!tray.isDrink()) {
            tray.setDrink(true);
        }
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);

        GameWorldComponent.GameStatus statusBefore = game.getGameStatus();
        if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            statusBefore = GameWorldComponent.GameStatus.INACTIVE;
        }
        check(!game.isRunning() && !GameRecordManager.hasActiveMatch(), "no round runs when the test starts");
        ServerPlayerEntity caster = null;
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        GameRecordManager.startMatch(world, game);
        try {
            UUID uuid = UUID.nameUUIDFromBytes("sparkdlc-gametest-fisher-pity-caster".getBytes(StandardCharsets.UTF_8));
            caster = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, "pitycaster"),
                    SyncedClientOptions.createDefault());
            new SilentNetworkHandler(caster);
            caster.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(2, 2, 1))));
            check(world.spawnEntity(caster), "the caster is in the world");
            game.addRole(caster, WatheRoles.CIVILIAN);
            check(GameFunctions.isPlayerPlayingAndAlive(caster) && !caster.isSpectator() && !caster.isCreative(),
                    "the faked round counts the caster as a living participant");
            check(!FisherRules.isFisher(game.getRole(caster)), "the caster is no Angler");

            PlayerInventory inventory = caster.getInventory();
            inventory.selectedSlot = 0;
            inventory.setStack(0, new ItemStack(SparkDlcItems.fishingRod()));
            inventory.setStack(8, new ItemStack(SparkDlcItems.fishBait(), 4));

            // A full hotbar refuses the cast before the roll: no bait spent, the count untouched.
            // 快捷栏满时在抽取前拒绝：不花鱼饵，计数不变。
            for (int slot = 1; slot < 8; slot++) {
                inventory.setStack(slot, new ItemStack(Items.STICK));
            }
            for (int i = 0; i < 3; i++) {
                FisherCatchPity.record(uuid, FisherCatch.SKUNK);
            }
            cast(caster, world, hit);
            check(inventory.getStack(8).getCount() == 4 && FisherCatchPity.dryCasts(uuid) == 3,
                    "a refused cast spends no bait and counts nothing");
            for (int slot = 1; slot < 8; slot++) {
                inventory.setStack(slot, ItemStack.EMPTY);
            }

            // Ten dry casts behind: the next one is rare. / 已落空十次：下一竿必出稀有。
            for (int i = 3; i < FisherRules.RARE_PITY_DRY_CASTS; i++) {
                FisherCatchPity.record(uuid, FisherCatch.SALMON);
            }
            check(FisherCatchPity.dryCasts(uuid) == 10, "ten dry casts are counted");
            cast(caster, world, hit);
            check(inventory.getStack(8).getCount() == 3, "the cast spends one bait");
            int rare = 0;
            for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (stack.isOf(SparkDlcItems.swordfish()) || stack.isOf(SparkDlcItems.glimmerfish())) {
                    rare += stack.getCount();
                }
            }
            check(rare == 1, "the eleventh cast lands a Swordfish or a Glimmerfish");
            check(FisherCatchPity.dryCasts(uuid) == 0, "the rare catch resets the count");

            // The next cast is an ordinary draw again and counts once if it is not rare.
            // 下一竿重新按普通表抽取，不是稀有就计一次。
            cast(caster, world, hit);
            check(inventory.getStack(8).getCount() == 2, "the next cast spends one bait");
            check(FisherCatchPity.dryCasts(uuid) <= 1, "the count restarts from zero");
        } finally {
            if (caster != null) {
                FisherCatchPity.clear(caster.getUuid());
                game.getRoles().remove(caster.getUuid());
                game.getGameProfiles().remove(caster.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(caster.getUuid());
                caster.remove(Entity.RemovalReason.DISCARDED);
            }
            GameRecordManager.endMatch(world);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            context.setBlockState(relative, Blocks.AIR.getDefaultState());
        }
        context.complete();
    }

    /** One real cast; the rod cooldown is only an anti-double-click guard. / 一次真实抛竿；鱼竿冷却只是防连点。 */
    private static void cast(ServerPlayerEntity caster, ServerWorld world, BlockHitResult hit) {
        caster.getItemCooldownManager().remove(SparkDlcItems.fishingRod());
        caster.interactionManager.interactBlock(caster, world, caster.getMainHandStack(), Hand.MAIN_HAND, hit);
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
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
