package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatch;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatchPity;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherCatchTable;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.PlayerStatsBeforeRefugee;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraits;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.global.SteadyTrait;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
     * count; a cast refused for a full hotbar spends no bait and counts nothing; real casts count every miss and reset on
     * a rare fish; the Lone Walker's rewind gives the count back with the bait.
     * 已连续落空十次的平民再抛一竿，钓到剑鱼或灵光鱼，计数清零；快捷栏满被拒绝的抛竿不花鱼饵也不计数；真实抛竿每次落空都计数，
     * 钓到稀有就清零；孤行者的回溯连同鱼饵一起退回计数。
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
            SilentNetworkHandler network = new SilentNetworkHandler(caster);
            caster.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(2, 2, 1))));
            check(world.spawnEntity(caster), "the caster is in the world");
            game.addRole(caster, WatheRoles.CIVILIAN);
            check(GameFunctions.isPlayerPlayingAndAlive(caster) && !caster.isSpectator() && !caster.isCreative(),
                    "the faked round counts the caster as a living participant");
            check(!FisherRules.isFisher(game.getRole(caster)), "the caster is no Angler");

            PlayerInventory inventory = caster.getInventory();
            inventory.selectedSlot = 0;
            inventory.setStack(0, new ItemStack(SparkDlcItems.fishingRod()));
            inventory.setStack(8, new ItemStack(SparkDlcItems.fishBait(), 12));

            // A full hotbar refuses the cast before the roll: no bait spent, the count untouched.
            // 快捷栏满时在抽取前拒绝：不花鱼饵，计数不变。
            for (int slot = 1; slot < 8; slot++) {
                inventory.setStack(slot, new ItemStack(Items.STICK));
            }
            for (int i = 0; i < 3; i++) {
                FisherCatchPity.record(uuid, FisherCatch.SKUNK);
            }
            cast(caster, world, hit);
            check(inventory.getStack(8).getCount() == 12 && FisherCatchPity.dryCasts(uuid) == 3,
                    "a refused cast spends no bait and counts nothing");
            for (int slot = 1; slot < 8; slot++) {
                inventory.setStack(slot, ItemStack.EMPTY);
            }

            // Ten dry casts behind: the next one is rare. / 已落空十次：下一竿必出稀有。
            for (int i = 3; i < FisherRules.RARE_PITY_DRY_CASTS; i++) {
                FisherCatchPity.record(uuid, FisherCatch.SALMON);
            }
            check(FisherCatchPity.dryCasts(uuid) == 10, "ten dry casts are counted");
            PlayerStatsBeforeRefugee beforeTheMoment = PlayerStatsBeforeRefugee.capture(caster);
            cast(caster, world, hit);
            check(inventory.getStack(8).getCount() == 11, "the cast spends one bait");
            check(rareFish(inventory) == 1, "the eleventh cast lands a Swordfish or a Glimmerfish");
            check(lastActionBarKey(network).equals("message.sparkdlc.fisher.caught_guaranteed"),
                    "the guaranteed cast says so: " + lastActionBarKey(network));
            check(FisherCatchPity.dryCasts(uuid) == 0, "the rare catch resets the count");

            // The Lone Walker's rewind gives back the bait, takes the fish and gives the guarantee back.
            // 孤行者回溯退回鱼饵、收回鱼，也退回保底。
            beforeTheMoment.restore(caster);
            check(inventory.getStack(8).getCount() == 12 && rareFish(inventory) == 0
                            && FisherCatchPity.dryCasts(uuid) == 10,
                    "the rewind puts back the bait, the empty hands and the ten dry casts");
            FisherCatchPity.clear(uuid);

            // Real casts: every miss counts, a rare fish resets. / 真实抛竿：每次落空都计数，稀有清零。
            int expected = 0;
            boolean sawMiss = false;
            for (int i = 0; i < 6; i++) {
                int rareBefore = rareFish(inventory);
                int baitBefore = inventory.getStack(8).getCount();
                cast(caster, world, hit);
                check(inventory.getStack(8).getCount() == baitBefore - 1, "every real cast spends one bait");
                expected = rareFish(inventory) > rareBefore ? 0 : expected + 1;
                check(!lastActionBarKey(network).equals("message.sparkdlc.fisher.caught_guaranteed"),
                        "an ordinary cast never says it was guaranteed");
                sawMiss |= expected > 0;
                check(FisherCatchPity.dryCasts(uuid) == expected,
                        "real cast " + i + " leaves " + FisherCatchPity.dryCasts(uuid) + " dry casts, not " + expected);
            }
            // Six rare fish in a row by chance is one in a million; a cast stuck on the rare pool shows up here.
            // 自然连出六条稀有鱼的概率是百万分之一；若抛竿卡在稀有池里，这里会暴露。
            check(sawMiss, "ordinary casts still miss: the guarantee is not every cast");
        } finally {
            // A random cast may have left a tray pufferfish. / 随机抛竿可能在托盘上留下河豚。
            for (Entity fish : world.getEntitiesByType(EntityType.PUFFERFISH, new Box(pos).expand(4.0), fish -> true)) {
                fish.discard();
            }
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

    /** Steady raises the ceiling; Focus alone only affects gun hits. / 沉稳抬高理智上限，专注本身只影响枪击。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fishRestoreMoodPastEightyPercentOfTheRaisedCap(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "fish", false)) {
            ServerPlayerEntity fisher = stage.join("angler", SparkDlcRoles.fisher(), 1.5, 1.5, 0.0F, null);
            ServerPlayerEntity other = stage.join("other", WatheRoles.CIVILIAN, 3.5, 1.5, 0.0F, null);
            TraitPlayerComponent.KEY.get(fisher).setActiveTraits(List.of(CivilianTraits.FOCUS, SteadyTrait.ID),
                    TraitAssignmentReason.INTERNAL);
            TraitPlayerComponent.KEY.get(other).setActiveTraits(List.of(SteadyTrait.ID), TraitAssignmentReason.INTERNAL);
            ServerPlayerEntity ordinary = stage.join("ordinary", WatheRoles.CIVILIAN, 1.5, 3.5, 0.0F, null);
            TraitPlayerComponent.KEY.get(ordinary).setActiveTraits(List.of(CivilianTraits.FOCUS), TraitAssignmentReason.INTERNAL);
            eatFish(fisher, SparkDlcItems.clownfish(), 1.0F, 1.25F);
            eatFish(ordinary, SparkDlcItems.cod(), 0.95F, 1.0F);

            // The Glimmerfish window needs a match id. / 灵光鱼的生效窗口需要对局编号。
            check(!GameRecordManager.hasActiveMatch(), "no other match is being recorded");
            GameRecordManager.startMatch(stage.world, stage.game);
            try {
                eatFish(other, SparkDlcItems.glimmerfish(), -0.5F, 1.25F);
            } finally {
                GameRecordManager.endMatch(stage.world);
            }
        }
        context.complete();
    }

    private static void eatFish(ServerPlayerEntity player, Item fish, float start, float expected) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.setMood(start);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(fish));
        fish.use(player.getWorld(), player, Hand.MAIN_HAND);
        check(mood.getMood() == expected, fish + " from " + start + ": expected " + expected + ", got " + mood.getMood());
    }

    private static int rareFish(PlayerInventory inventory) {
        int rare = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isOf(SparkDlcItems.swordfish()) || stack.isOf(SparkDlcItems.glimmerfish())) {
                rare += stack.getCount();
            }
        }
        return rare;
    }

    /** One real cast; the rod cooldown is only an anti-double-click guard. / 一次真实抛竿；鱼竿冷却只是防连点。 */
    private static void cast(ServerPlayerEntity caster, ServerWorld world, BlockHitResult hit) {
        caster.getItemCooldownManager().remove(SparkDlcItems.fishingRod());
        caster.interactionManager.interactBlock(caster, world, caster.getMainHandStack(), Hand.MAIN_HAND, hit);
    }

    private static String lastActionBarKey(SilentNetworkHandler network) {
        if (network.actionBar.isEmpty()) {
            return "";
        }
        Text text = network.actionBar.get(network.actionBar.size() - 1);
        return text.getContent() instanceof TranslatableTextContent translatable ? translatable.getKey() : text.getString();
    }

    /**
     * Sends nothing but keeps the action-bar lines; its superclass makes it the player's handler.
     * 不发送任何数据，只记下动作栏文字；其父类会把它设为该玩家的处理器。
     */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        final List<Text> actionBar = new ArrayList<>();

        SilentNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof GameMessageS2CPacket message && message.overlay()) {
                actionBar.add(message.content());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
