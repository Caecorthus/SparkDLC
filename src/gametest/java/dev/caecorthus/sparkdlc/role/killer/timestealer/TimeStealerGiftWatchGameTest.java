package dev.caecorthus.sparkdlc.role.killer.timestealer;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerMomentDriver;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Time Stealer buff of 2026-12-14: every Time Stealer, not only a Conscience one, is granted the Gift Watch; the
 * Gift Watch aimed at a player under a theft cancels that theft (no kill, no stamp, the curse's Slowness gone, no gift
 * started, the watch's own cooldown) whoever holds it, here a civilian; and the theft's "you cast this" bit goes to its
 * caster alone, for the client highlight, and turns false when the theft ends. Real server players in a faked ACTIVE
 * round with a real Wathe match record (the curse and the gift refuse to start without one).
 * 2026-12-14 的窃时者加强：每名窃时者（不只是善良的）都会得到赠时怀表；赠时怀表对准被窃时的玩家会取消这次窃时（不击杀、
 * 不给邮票、诅咒的缓慢消失、不开始赠时、怀表进入自身冷却），无论谁持有，这里是平民；窃时“由你施下”的标记只发给施咒者，
 * 供客户端高亮使用，窃时结束时变为 false。在伪造的 ACTIVE 对局中使用真实的服务端玩家与真实的 Wathe 对局记录（没有记录时
 * 诅咒与赠时都不会开始）。
 */
public final class TimeStealerGiftWatchGameTest implements FabricGameTest {

    /**
     * A plain Time Stealer (effective faction: the killers) gets one Clock and one Gift Watch from his tick, and the
     * watch starts on its 45 s round-start cooldown.
     * 普通窃时者（有效阵营为杀手）从其 tick 得到一块时间怀表与一块赠时怀表，赠时怀表从 45 秒开局冷却开始。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlainTimeStealerIsGrantedTheGiftWatch(TestContext test) {
        try (Round round = new Round(test)) {
            FakePlayer stealer = round.add(SparkDlcRoles.timeStealer(), 0, 0);
            test.assertTrue(FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(stealer, round.game)),
                    "a Time Stealer without Conscience belongs to the killers");
            long now = round.world.getTime();
            TimeStealerLoadoutService.tick(stealer);
            test.assertTrue(count(stealer, SparkDlcItems.timeStealerClock()) == 1,
                    "the plain Time Stealer holds one Clock");
            test.assertTrue(count(stealer, SparkDlcItems.timeStealerGiftWatch()) == 1,
                    "the plain Time Stealer is granted one Gift Watch");
            test.assertTrue(TimeStealerPlayerComponent.KEY.get(stealer).giftReadyAt()
                            == now + TimeStealerRules.GIFT_INITIAL_COOLDOWN_TICKS,
                    "the first grant writes the 45 s round-start cooldown");
            TimeStealerLoadoutService.tick(stealer);
            test.assertTrue(count(stealer, SparkDlcItems.timeStealerGiftWatch()) == 1,
                    "a second tick keeps exactly one Gift Watch");
        }
        test.complete();
    }

    /**
     * A civilian holding the Gift Watch aims it at a player whose time a Time Stealer is stealing: the theft ends, its
     * Slowness goes, the victim lives, the Time Stealer gets no stamp, no gift starts, and the watch goes on its 45 s
     * cooldown. With the cooldown cleared, the same watch on the same (no longer stolen) player gives time as before.
     * 持有赠时怀表的平民对准一名正被窃时者窃取时间的玩家：窃时结束，其缓慢消失，受害者存活，窃时者得不到邮票，不开始赠时，
     * 怀表进入 45 秒冷却。清除冷却后，同一块怀表对同一名（不再被窃的）玩家照常赠时。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianCancelsATheftWithTheGiftWatch(TestContext test) {
        try (Round round = new Round(test)) {
            FakePlayer rescuer = round.add(WatheRoles.CIVILIAN, 0, 0);
            FakePlayer victim = round.add(WatheRoles.CIVILIAN, 2, 0);
            FakePlayer stealer = round.add(SparkDlcRoles.timeStealer(), 0, 3);
            round.startMatch();

            test.assertTrue(TimeTheftRuntime.steal(victim, stealer), "the Time Stealer steals the victim's time");
            TimeTheftPlayerComponent theft = TimeTheftPlayerComponent.KEY.get(victim);
            // The first chime's Slowness, as the curse leaves it: stage 1, the curse's own node, no particles.
            // 第一声钟的缓慢，与诅咒留下的一致：第 1 阶，诅咒自己的节点，无粒子。
            theft.setStage(1);
            theft.setSlownessOwned(true);
            victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                    TimeStealerRules.SLOWNESS_DURATION_TICKS, 0, false, false, true));
            int stampsBefore = TimeStampInventory.balance(stealer);

            rescuer.getInventory().selectedSlot = 0;
            rescuer.getInventory().setStack(0, new ItemStack(SparkDlcItems.timeStealerGiftWatch()));
            aim(rescuer, victim);
            long now = round.world.getTime();
            // What the server will see, for a readable failure. / 服务端将看到的情况，便于失败时阅读。
            String seen = "usable=" + TimeStealerTargeting.canUseGift(rescuer, rescuer.getMainHandStack())
                    + " cancellable=" + TimeStealerTargeting.canCancelTheft(rescuer, victim)
                    + " aimed=" + ClockGeometry.findTarget(rescuer, TimeStealerRules.CLOCK_RANGE,
                    round.world.getPlayers(), candidate -> candidate == victim);
            rescuer.interactionManager.interactItem(rescuer, round.world, rescuer.getMainHandStack(), Hand.MAIN_HAND);

            test.assertFalse(theft.isStolen(), "the civilian's Gift Watch cancels the theft (" + seen + ")");
            test.assertTrue(victim.getStatusEffect(StatusEffects.SLOWNESS) == null, "the curse's Slowness is gone");
            test.assertFalse(TimeGiftPlayerComponent.KEY.get(victim).isGifted(),
                    "cancelling a theft starts no gift on top of it");
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(victim), "the victim lives");
            test.assertTrue(TimeStampInventory.balance(stealer) == stampsBefore, "the Time Stealer gets no stamp");
            TimeStealerPlayerComponent watch = TimeStealerPlayerComponent.KEY.get(rescuer);
            test.assertTrue(watch.giftReadyAt() == now + TimeStealerRules.GIFT_COOLDOWN_TICKS,
                    "the cancel puts the watch on its 45 s cooldown");
            test.assertTrue(count(rescuer, SparkDlcItems.timeStealerGiftWatch()) == 1, "the watch is not used up");

            watch.setGiftReadyAt(0L);
            rescuer.getItemCooldownManager().remove(SparkDlcItems.timeStealerGiftWatch());
            rescuer.interactionManager.interactItem(rescuer, round.world, rescuer.getMainHandStack(), Hand.MAIN_HAND);
            test.assertTrue(TimeGiftPlayerComponent.KEY.get(victim).isGifted(),
                    "on a player who is not being stolen from, the watch gives time as before");
        }
        test.complete();
    }

    /**
     * The theft's sync, which drives the caster's highlight: only the caster is a recipient, he is told "you cast
     * this" while the theft runs, and once it is cancelled nobody is a recipient and the caster's last word is false.
     * 驱动施咒者高亮的窃时同步：只有施咒者是接收者，窃时进行时他收到“由你施下”，取消后没有接收者，施咒者收到的最后一个值为
     * false。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyTheCasterIsToldOfHisTheft(TestContext test) {
        try (Round round = new Round(test)) {
            FakePlayer stealer = round.add(SparkDlcRoles.timeStealer(), 0, 0);
            FakePlayer victim = round.add(WatheRoles.CIVILIAN, 2, 0);
            FakePlayer bystander = round.add(WatheRoles.KILLER, 0, 3);
            round.startMatch();
            TimeTheftPlayerComponent theft = TimeTheftPlayerComponent.KEY.get(victim);
            test.assertFalse(theft.shouldSyncWith(stealer), "nobody is told before a theft");

            test.assertTrue(TimeTheftRuntime.steal(victim, stealer), "the theft starts");
            test.assertTrue(theft.shouldSyncWith(stealer), "the caster is told of his theft");
            test.assertFalse(theft.shouldSyncWith(victim) || theft.shouldSyncWith(bystander),
                    "neither the victim nor anyone else is told");
            test.assertTrue(written(round, theft, stealer), "the caster reads \"you cast this\"");
            test.assertFalse(written(round, theft, bystander), "any other reader would read false");

            test.assertTrue(TimeTheftRuntime.cancel(victim), "the theft is cancelled");
            test.assertFalse(theft.shouldSyncWith(stealer), "once the theft ends nobody is a recipient");
            test.assertFalse(written(round, theft, stealer), "the caster's last word is false");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClockUsedDuringTheLoneWalkerMomentIsReadyAgainAfterRewind(TestContext test) {
        try (Round round = new Round(test)) {
            FakePlayer stealer = round.add(SparkDlcRoles.timeStealer(), 0, 0);
            FakePlayer victim = round.add(WatheRoles.CIVILIAN, 2, 0);
            FakePlayer walker = round.add(WatheRoles.CIVILIAN, 0, 3);
            round.startMatch();
            TimeStealerLoadoutService.tick(stealer);
            Item clock = SparkDlcItems.timeStealerClock();
            stealer.getItemCooldownManager().remove(clock);
            aim(stealer, victim);

            Map<UUID, ServerPlayerEntity> online = online(round.world);
            GameTimeComponent timer = GameTimeComponent.KEY.get(round.world);
            MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(round.world);
            int previousTime = timer.getTime();
            Box previousArea = map.getPlayArea();
            try {
                map.setPlayArea(new Box(round.anchor));
                round.players.forEach(player -> online.put(player.getUuid(), player));
                long now = round.world.getTime();
                round.game.markPlayerDead(walker.getUuid());
                LoneWalkerMomentDriver.open(round.world, walker, now);
                test.assertTrue(RefugeeComponent.isMomentActive(round.world), "the Moment opened");
                stealer.interactionManager.interactItem(stealer, round.world, stealer.getMainHandStack(), Hand.MAIN_HAND);
                TimeTheftPlayerComponent theft = TimeTheftPlayerComponent.KEY.get(victim);
                test.assertTrue(theft.isStolen() && stealer.getItemCooldownManager().isCoolingDown(clock),
                        "the ready Clock steals time and starts its cooldown during the Moment");

                round.game.markPlayerDead(walker.getUuid());
                LoneWalkerMomentDriver.tick(round.world, now + 1);
                TimeStealerLoadoutService.tick(stealer);
                test.assertFalse(theft.isStolen(), "the rewind undoes the theft");
                test.assertTrue(stealer.getItemCooldownManager().isCoolingDown(SparkDlcItems.timeStealerGiftWatch()),
                        "the Gift Watch was already cooling down at the opening");
                stealer.interactionManager.interactItem(stealer, round.world, stealer.getMainHandStack(), Hand.MAIN_HAND);
                test.assertTrue(theft.isStolen(), "the rewound Clock can immediately steal again");
            } finally {
                LoneWalkerMomentDriver.reset(round.world);
                round.players.forEach(player -> online.remove(player.getUuid(), player));
                map.setPlayArea(previousArea);
                timer.setTime(previousTime);
            }
        }
        test.complete();
    }

    // The Moment resolves players by UUID, not through ServerWorld.getPlayers(). / 时刻通过 UUID 而非世界玩家列表查人。
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> online(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#playerMap is not reachable", e);
        }
    }

    /** Turns {@code user} to look straight at {@code target}'s body. / 让 {@code user} 正对 {@code target} 的身体。 */
    private static void aim(ServerPlayerEntity user, ServerPlayerEntity target) {
        double dx = target.getX() - user.getX();
        double dz = target.getZ() - user.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        user.setYaw(yaw);
        user.setHeadYaw(yaw);
        user.setPitch(0.0F);
        user.prevYaw = yaw;
        user.prevPitch = 0.0F;
    }

    /** What {@code theft} writes for {@code recipient}, read back as the client reads it. / 按客户端的读法读回写给接收者的内容。 */
    private static boolean written(Round round, TimeTheftPlayerComponent theft, ServerPlayerEntity recipient) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
        theft.writeSyncPacket(buf, recipient);
        TimeTheftPlayerComponent reader = new TimeTheftPlayerComponent(recipient);
        reader.applySyncPacket(buf);
        return reader.castByViewer();
    }

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final BlockPos anchor;
        final NbtCompound previous = new NbtCompound();
        final List<FakePlayer> players = new ArrayList<>();
        private boolean matchStarted;

        Round(TestContext test) {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            game.writeToNbt(previous, world.getRegistryManager());
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        FakePlayer add(Role role, int x, int z) {
            UUID id = UUID.randomUUID();
            FakePlayer player = FakePlayer.get(world, new GameProfile(id, "timestealer-" + id.toString().substring(0, 8)));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(x, 0, z));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            players.add(player);
            game.addRole(player, role);
            return player;
        }

        void startMatch() {
            GameRecordManager.startMatch(world, game);
            matchStarted = true;
        }

        @Override
        public void close() {
            for (FakePlayer player : players) {
                TimeTheftRuntime.reset(player);
                TimeGiftRuntime.reset(player);
                TimeStealerLoadoutService.reset(player);
                TimeStealerPlayerComponent.KEY.get(player).clear();
                player.clearStatusEffects();
                player.getInventory().clear();
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            if (matchStarted) {
                GameRecordManager.endMatch(world);
            }
            game.readFromNbt(previous, world.getRegistryManager());
        }
    }
}
