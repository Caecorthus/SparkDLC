package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenRules;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusCarrierComponent;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterAccess;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterService;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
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
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Pathogen's Virus, owner 2026-12-12: its sneeze sounds only for a target not infected yet, and it can be put on a
 * food platter, where the next item taken carries it and makes whoever eats it a carrier. Only the Toxicologist's client
 * draws a laced platter, so the client NBT holds one bit and never the lacer. The take goes through Wathe's real
 * {@code FoodPlatterBlock.onUse} with every mixin on it, the eating and drinking through the item's own
 * {@code finishUsing} (food reaches Wathe's {@code PoisonUtils.applyFoodPoison}; NoellesRoles' Fine Drink and Base
 * Spirit never do).
 * 病原体的病毒，所有者 2026-12-12：喷嚏只为尚未感染的目标发出；病毒可以放进餐盘，下一件被拿走的物品带走病毒，吃下它的人成为
 * 带毒者。只有毒理学家的客户端会画出放了病毒的餐盘，因此客户端 NBT 只带一位标记，从不带放病毒的玩家。拿取走 Wathe 真正的
 * {@code FoodPlatterBlock.onUse}（带上其上的全部 mixin），吃喝走物品自己的 {@code finishUsing}（食物会走到 Wathe 的
 * {@code PoisonUtils.applyFoodPoison}；NoellesRoles 的精酿与基酒从不走到）。
 */
public final class PathogenVirusPlatterGameTest implements FabricGameTest {
    /**
     * The pure rules: the sneeze, the platter verdict and who eating the Virus infects.
     * 纯规则：喷嚏、餐盘判定以及吃下病毒会感染谁。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVirusRules(TestContext context) {
        check(PathogenRules.sneezesOnInfection(false) && !PathogenRules.sneezesOnInfection(true),
                "the Virus sneezes only for a target not infected yet");
        check(PathogenRules.platterVerdict(true, false, false, false) == PathogenRules.PlatterVerdict.OK
                        && PathogenRules.platterVerdict(false, false, false, false)
                        == PathogenRules.PlatterVerdict.UNAVAILABLE
                        && PathogenRules.platterVerdict(true, true, false, false)
                        == PathogenRules.PlatterVerdict.UNAVAILABLE
                        && PathogenRules.platterVerdict(true, false, true, false) == PathogenRules.PlatterVerdict.EMPTY
                        && PathogenRules.platterVerdict(true, false, false, true)
                        == PathogenRules.PlatterVerdict.ALREADY_LACED,
                "a living, unswallowed user laces a platter that holds something and has no Virus yet");
        check(PathogenRules.foodInfects(true, true, false, false, false)
                        && !PathogenRules.foodInfects(false, true, false, false, false)
                        && !PathogenRules.foodInfects(true, false, false, false, false)
                        && !PathogenRules.foodInfects(true, true, true, false, false)
                        && !PathogenRules.foodInfects(true, true, false, true, false)
                        && !PathogenRules.foodInfects(true, true, false, false, true),
                "eating the Virus infects a living, unswallowed participant who is neither a Pathogen nor a carrier");
        context.complete();
    }

    /**
     * The whole platter path: an empty platter refuses the Virus (kept); a platter with food takes one (spent), and a
     * second is refused (kept); the client NBT says "laced" and nothing else; the next taker's item carries the Virus
     * and the platter is clean again, so the taker after gets a clean item; eating the laced item makes its eater a
     * carrier (and spends the Virus on it), eating the clean one does nothing; a Fine Drink or a Base Spirit taken from a
     * laced tray infects its drinker too, though neither ever eats.
     * 完整的餐盘流程：空餐盘拒绝病毒（保留）；有食物的餐盘接受一支（用掉），第二支被拒绝（保留）；客户端 NBT 只说“已放病毒”；
     * 下一个拿取者的物品带走病毒，餐盘恢复干净，因此再下一个人拿到干净的物品；吃下带病毒的物品使食用者成为带毒者（并用掉物品上的
     * 病毒），吃下干净的物品没有任何效果；从放了病毒的托盘拿到的精酿或基酒同样感染饮用者，尽管两者都不走进食。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aVirusOnAPlatterInfectsTheNextEater(TestContext context) {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        BlockPos relative = new BlockPos(1, 2, 1);
        context.setBlockState(relative, WatheBlocks.FOOD_PLATTER.getDefaultState());
        BlockPos pos = context.getAbsolutePos(relative);
        check(world.getBlockEntity(pos) instanceof BeveragePlateBlockEntity, "a Wathe food platter stands there");
        BeveragePlateBlockEntity plate = (BeveragePlateBlockEntity) world.getBlockEntity(pos);
        VirusPlatterAccess virus = (VirusPlatterAccess) plate;
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        // One tray per drink: a platter hands out a random one of what it holds. / 每种饮品一个托盘：餐盘随机发出所盛之物。
        List<Item> drinks = List.of(ModItems.FINE_DRINK, ModItems.BASE_SPIRIT);
        List<BlockPos> trayRelatives = List.of(new BlockPos(1, 2, 5), new BlockPos(1, 2, 6));
        for (BlockPos trayRelative : trayRelatives) {
            context.setBlockState(trayRelative, WatheBlocks.FOOD_PLATTER.getDefaultState());
        }

        GameWorldComponent.GameStatus statusBefore = game.getGameStatus();
        if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            statusBefore = GameWorldComponent.GameStatus.INACTIVE;
        }
        check(!game.isRunning() && !GameRecordManager.hasActiveMatch(), "no round runs when the test starts");
        List<ServerPlayerEntity> cast = new ArrayList<>();
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        GameRecordManager.startMatch(world, game);
        try {
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(3, 2, 3)));
            ServerPlayerEntity lacer = join(world, game, cast, "lacer", Noellesroles.PATHOGEN, feet);
            ServerPlayerEntity eater = join(world, game, cast, "eater", WatheRoles.CIVILIAN, feet.add(1.0, 0.0, 0.0));
            ServerPlayerEntity later = join(world, game, cast, "later", WatheRoles.CIVILIAN, feet.add(0.0, 0.0, 1.0));

            // An empty platter refuses the Virus. / 空餐盘拒绝病毒。
            lacer.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.virus(), 2));
            ActionResult empty = world.getBlockState(pos).onUse(world, lacer, hit);
            check(empty == ActionResult.SUCCESS && !virus.sparkdlc$isVirusLaced()
                            && lacer.getMainHandStack().getCount() == 2,
                    "an empty platter takes no Virus and spends none, and the Virus never reaches Wathe: " + empty);

            // A platter with food takes one Virus. / 有食物的餐盘接受一支病毒。
            plate.addItem(new ItemStack(Items.COOKIE));
            world.getBlockState(pos).onUse(world, lacer, hit);
            check(virus.sparkdlc$isVirusLaced() && plate.getStoredItems().size() == 1
                            && lacer.getMainHandStack().getCount() == 1,
                    "the platter is laced and one Virus is spent");
            world.getBlockState(pos).onUse(world, lacer, hit);
            check(virus.sparkdlc$isVirusLaced() && lacer.getMainHandStack().getCount() == 1,
                    "one Virus per platter: the second is refused and kept");

            // Clients get the bit alone. / 客户端只得到标记位。
            NbtCompound client = plate.toInitialChunkDataNbt(world.getRegistryManager());
            check(client.getBoolean("sparkdlc:virus_laced") && !client.contains("sparkdlc:virus"),
                    "the client NBT says the platter is laced and never who laced it: " + client);

            // The next taker carries the Virus away. / 下一个拿取者把病毒带走。
            eater.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            world.getBlockState(pos).onUse(world, eater, hit);
            ItemStack taken = eater.getMainHandStack();
            check(taken.isOf(Items.COOKIE)
                            && lacer.getUuidAsString().equals(taken.get(SparkDlcDataComponents.VIRUS_SOURCE)),
                    "the next item taken carries the lacer's Virus: " + taken.getComponents());
            check(!virus.sparkdlc$isVirusLaced(), "the platter is clean after the take");
            later.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            world.getBlockState(pos).onUse(world, later, hit);
            ItemStack clean = later.getMainHandStack();
            check(clean.isOf(Items.COOKIE) && !clean.contains(SparkDlcDataComponents.VIRUS_SOURCE),
                    "the taker after gets a clean item: " + clean.getComponents());

            // Eating it makes a carrier: the real consumption, vanilla's eatFood into Wathe's applyFoodPoison.
            // 吃下它成为带毒者：真实的食用，原版 eatFood 走到 Wathe 的 applyFoodPoison。
            check(!InfectedPlayerComponent.KEY.get(eater).isInfected() && !VirusCarrierComponent.isCarrier(eater),
                    "the eater is healthy before eating");
            taken.finishUsing(world, eater);
            check(VirusCarrierComponent.isCarrier(eater) && InfectedPlayerComponent.KEY.get(eater).isInfected()
                            && lacer.getUuid().equals(VirusCarrierComponent.KEY.get(eater).getSource()),
                    "eating the laced item makes the eater a carrier of the lacer's Virus");
            check(!taken.contains(SparkDlcDataComponents.VIRUS_SOURCE), "eating spends the Virus on the item");
            clean.finishUsing(world, later);
            check(!VirusCarrierComponent.isCarrier(later) && !InfectedPlayerComponent.KEY.get(later).isInfected(),
                    "eating the clean item does nothing");

            // NoellesRoles lets a tray serve a Fine Drink or a Base Spirit (DefenseVialApplyMixin.fineDrinkPlatter);
            // both finish use without eating, and drinking one from a laced tray still makes a carrier.
            // NoellesRoles 允许托盘盛放精酿或基酒（DefenseVialApplyMixin.fineDrinkPlatter）；两者使用完毕时都不走进食，
            // 从放了病毒的托盘喝下仍会成为带毒者。
            for (int i = 0; i < drinks.size(); i++) {
                Item drinkItem = drinks.get(i);
                BlockPos trayPos = context.getAbsolutePos(trayRelatives.get(i));
                check(world.getBlockEntity(trayPos) instanceof BeveragePlateBlockEntity, "a tray stands there");
                BeveragePlateBlockEntity tray = (BeveragePlateBlockEntity) world.getBlockEntity(trayPos);
                tray.addItem(new ItemStack(drinkItem));
                check(((VirusPlatterAccess) tray).sparkdlc$laceVirus(
                                lacer.getUuid(), VirusPlatterService.activeMatchId()),
                        "the tray with " + drinkItem + " is laced");
                ServerPlayerEntity drinker = join(world, game, cast, "drinker" + i, WatheRoles.CIVILIAN,
                        feet.add(-1.0, 0.0, 2.0 + i));
                drinker.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
                world.getBlockState(trayPos).onUse(world, drinker,
                        new BlockHitResult(Vec3d.ofCenter(trayPos), Direction.UP, trayPos, false));
                ItemStack drink = drinker.getMainHandStack();
                check(drink.isOf(drinkItem)
                                && lacer.getUuidAsString().equals(drink.get(SparkDlcDataComponents.VIRUS_SOURCE)),
                        "the drink taken carries the lacer's Virus: " + drink.getComponents());
                check(!VirusCarrierComponent.isCarrier(drinker) && !InfectedPlayerComponent.KEY.get(drinker).isInfected(),
                        "the drinker is healthy before drinking");
                drink.finishUsing(world, drinker);
                check(VirusCarrierComponent.isCarrier(drinker) && InfectedPlayerComponent.KEY.get(drinker).isInfected()
                                && lacer.getUuid().equals(VirusCarrierComponent.KEY.get(drinker).getSource()),
                        "drinking " + drinkItem + " from a laced tray makes the drinker a carrier");
            }

            // Already infected: upgraded to a carrier, the infection kept. / 已感染者：升级为带毒者，感染保留。
            InfectedPlayerComponent.KEY.get(later).setInfected(true, lacer.getUuid());
            check(VirusService.infectFromFood(later, lacer.getUuid()) && VirusCarrierComponent.isCarrier(later)
                            && InfectedPlayerComponent.KEY.get(later).isInfected(),
                    "an infected eater is upgraded to a carrier");

            // A round cleanup clears a laced platter. / 单局清理清除放了病毒的餐盘。
            check(virus.sparkdlc$laceVirus(lacer.getUuid(), VirusPlatterService.activeMatchId())
                            && virus.sparkdlc$isVirusLaced(), "the platter is laced again");
            VirusPlatterService.clearLoadedPlates();
            check(!virus.sparkdlc$isVirusLaced(), "the round cleanup clears the platter");
        } finally {
            virus.sparkdlc$clearVirus();
            for (ServerPlayerEntity player : cast) {
                InfectedPlayerComponent.KEY.get(player).reset();
                VirusCarrierComponent.KEY.get(player).clear();
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            GameRecordManager.endMatch(world);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            context.setBlockState(relative, Blocks.AIR.getDefaultState());
            for (BlockPos trayRelative : trayRelatives) {
                if (context.getWorld().getBlockEntity(context.getAbsolutePos(trayRelative))
                        instanceof VirusPlatterAccess tray) {
                    tray.sparkdlc$clearVirus();
                }
                context.setBlockState(trayRelative, Blocks.AIR.getDefaultState());
            }
        }
        context.complete();
    }

    private static ServerPlayerEntity join(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> cast,
                                           String name, Role role, Vec3d feet) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-virus-platter-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        player.setPosition(feet);
        check(world.spawnEntity(player), name + " is in the world");
        game.addRole(player, role);
        cast.add(player);
        check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator() && !player.isCreative(),
                "the faked round counts " + name + " as a living participant");
        return player;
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
