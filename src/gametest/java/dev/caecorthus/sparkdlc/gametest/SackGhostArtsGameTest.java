package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtEffigy;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtFeature;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtGuards;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtMotions;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtUpkeep;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.MinecraftServer;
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
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The eight ghost arts (诡物) as items of no role: every cast here is made by a plain Wathe killer or civilian, never
 * by a Sack Ghost, through vanilla's item-use flow ({@code interactItem}). Each test fakes an ACTIVE round on a stone
 * floor, casts, and drives the arts' upkeep by hand ({@code GhostArtUpkeep.tick}, the method the server's tick
 * calls), so nothing waits for a real tick. Covered: each art's numbers and effects, the forced movements and walls,
 * the Shroud's toggle, cooldown and breakers, the effigy's hunt and pounce, the Echo out and back, the Wail's pulses
 * and slow steps, the Parasite's pulses, execution and a shield answering it, the Seize's drag and root, the
 * consumption rules, casts that fail and cost nothing, and the item guards (drop, container, death).
 * 八种诡物作为不属于任何职业的物品：这里的每次施放都由普通的 Wathe 杀手或平民完成，从不是布袋鬼，并且走原版物品使用流程
 * （{@code interactItem}）。每个测试在石头地板上伪造一场 ACTIVE 对局，施放后手动驱动诡物的维护（{@code GhostArtUpkeep.tick}，即服务端
 * 每刻调用的方法），因此不等待真实的刻。覆盖：每种诡物的数值与效果、强制位移与墙、隐身的开关、冷却与打破方式、草人的追击与扑击、回响的
 * 往返、怨声的脉冲与减速档位、寄生的脉冲、处决与护盾作答、夺魄的拖拽与定身、消耗规则、失败不消耗的施放，以及物品防护（丢弃、容器、
 * 死亡）。
 */
public final class SackGhostArtsGameTest implements FabricGameTest {
    private static final float EPSILON = 2.0E-3F;
    /** Yaw of a look along +x. / 朝 +x 方向看的偏航角。 */
    private static final float EAST = -90.0F;

    // ---- Any holder / 任意持有者 ----

    /**
     * Every art casts for a plain killer and for a plain civilian: the holder's role and faction are never asked.
     * 每种诡物都能由普通杀手与普通平民施放：从不询问持有者的职业与阵营。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyArtCastsForAHolderOfAnyRole(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity killer = stage.join("arts_any_killer", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity civilian = stage.join("arts_any_civilian", WatheRoles.CIVILIAN, 4.5, 4.5);
            for (ServerPlayerEntity holder : List.of(killer, civilian)) {
                ServerPlayerEntity other = holder == killer ? civilian : killer;
                check(!SackGhostComponent.KEY.get(holder).started(), "the holder is no Sack Ghost");
                for (GhostArt art : GhostArt.values()) {
                    stage.put(holder, 1.5, 4.5, EAST, 0.0F);
                    stage.put(other, 4.5, 4.5, -EAST, 0.0F);
                    hold(holder, art);
                    check(use(holder), art.id() + " casts for " + holder.getGameProfile().getName());
                    check(art == GhostArt.SHROUD || art == GhostArt.ECHO || cooling(holder, art),
                            art.id() + " starts its cooldown at the cast");
                    GhostArtUpkeep.clear(holder);
                    GhostArtUpkeep.clear(other);
                    cool(holder);
                    calm(other);
                }
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Veil / 鬼遮眼 ----

    /**
     * The Veil: 32 SAN (x 1.3), 3 s of Blindness, the daze and the victim's own veil count, for everyone near the
     * aimed point the holder sees; a civilian's Veil blinds a killer the same way.
     * 鬼遮眼：32 SAN（x 1.3）、3 秒失明、眩晕与受害者自身的遮眼计数，作用于瞄准点附近持有者看得到的所有人；平民的鬼遮眼同样致盲杀手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVeilBlindsDazesAndDrainsWhoTheHolderSees(TestContext context) {
        Stage stage = new Stage(context);
        try {
            // A wall along z = 2 hides whoever stands north of it. / 沿 z = 2 的墙挡住站在其北侧的人。
            for (int x = 0; x < 8; x++) {
                context.setBlockState(x, 2, 2, Blocks.STONE);
                context.setBlockState(x, 3, 2, Blocks.STONE);
            }
            ServerPlayerEntity holder = stage.join("arts_veil_holder", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity seen = stage.join("arts_veil_seen", WatheRoles.CIVILIAN, 4.5, 4.5);
            ServerPlayerEntity hidden = stage.join("arts_veil_hidden", WatheRoles.CIVILIAN, 4.5, 1.5);
            mood(seen, 1.0F);
            mood(hidden, 1.0F);
            hold(holder, GhostArt.VEIL);
            holder.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES, seen.getPos());
            check(use(holder), "the Veil casts");

            StatusEffectInstance blind = seen.getStatusEffect(StatusEffects.BLINDNESS);
            check(near(mood(seen), 0.584F), "32 points remove 41.6 SAN: " + mood(seen));
            check(blind != null && blind.getDuration() == SackGhostRules.VEIL_DURATION_TICKS
                    && blind.getAmplifier() == 0, "3 s of Blindness: " + blind);
            check(TaotieHeadDaze.isDazed(seen), "the veiled can neither attack nor use anything");
            check(SackGhostVictimComponent.KEY.get(seen).veilTicks() == SackGhostRules.VEIL_DURATION_TICKS,
                    "the victim's own veil count runs 60 ticks");
            check(near(mood(hidden), 1.0F) && !hidden.hasStatusEffect(StatusEffects.BLINDNESS)
                    && !TaotieHeadDaze.isDazed(hidden), "someone the holder cannot see is spared");
            check(cooling(holder, GhostArt.VEIL), "25 s of item cooldown");
            check(!SackGhostComponent.KEY.get(holder).started() && SackGhostComponent.KEY.get(holder).fear() == 0.0F,
                    "a holder who is no Sack Ghost gains no fear");

            // A civilian's Veil on a killer: the same blindness; a killer has no mood to lose.
            // 平民对杀手使用鬼遮眼：同样致盲；杀手没有可削减的心情值。
            calm(seen);
            hold(seen, GhostArt.VEIL);
            seen.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES, holder.getPos());
            check(use(seen) && holder.hasStatusEffect(StatusEffects.BLINDNESS) && TaotieHeadDaze.isDazed(holder),
                    "a civilian veils a killer");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Push / 推走 ----

    /**
     * The Push: 20 SAN at once and a carry straight away from the holder over 6 ticks, which ends in front of a wall.
     * 推走：立即 20 SAN，并在 6 刻内把人沿远离持有者的方向带走，在墙前停下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePushCarriesAwayAndStopsAtAWall(TestContext context) {
        Stage stage = new Stage(context);
        try {
            for (int z = 3; z <= 5; z++) {
                context.setBlockState(6, 2, z, Blocks.STONE);
                context.setBlockState(6, 3, z, Blocks.STONE);
            }
            ServerPlayerEntity holder = stage.join("arts_push_holder", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity pushed = stage.join("arts_push_target", WatheRoles.CIVILIAN, 3.5, 4.5);
            mood(pushed, 1.0F);
            hold(holder, GhostArt.PUSH);
            // No aim and no line of sight is asked. / 不需要瞄准，也不需要视线。
            stage.put(holder, 1.5, 4.5, -EAST, 0.0F);
            Vec3d before = pushed.getPos();
            check(use(holder), "the Push casts");
            check(near(mood(pushed), 0.74F), "20 points remove 26 SAN at once: " + mood(pushed));
            check(GhostArtMotions.moving(pushed) && pushed.getPos().equals(before), "the carry starts next tick");

            MinecraftServer server = stage.world.getServer();
            for (int tick = 1; tick <= SackGhostRules.PUSH_MOTION_TICKS; tick++) {
                check(GhostArtMotions.moving(pushed), "still carried on tick " + tick);
                GhostArtUpkeep.tick(server);
            }
            double travelled = pushed.getX() - before.x;
            check(!GhostArtMotions.moving(pushed), "the carry takes 6 ticks");
            // The wall's face is 2.5 blocks from the start; the 0.6-wide body stops 0.25-step short of it.
            // 墙面离起点 2.5 格；0.6 宽的身体按 0.25 的步长停在它前面。
            check(travelled > 1.9 && travelled < 2.21 && Math.abs(pushed.getZ() - before.z) < 1.0E-6
                    && Math.abs(pushed.getY() - before.y) < 1.0E-6, "pushed east up to the wall: " + travelled);
            check(cooling(holder, GhostArt.PUSH), "25 s of item cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Shroud / 隐身 ----

    /**
     * The Shroud: 15 s of form flag and Invisibility, never consumed; used again it ends; its 30 s cooldown starts
     * when it ends, however it ends; an attack or an offensive item breaks it, another art does not.
     * 隐身：15 秒的形态标记与隐身效果，从不消耗；再次使用即结束；30 秒冷却在它结束时开始，无论因何结束；攻击或攻击性物品会打破它，
     * 其他诡物不会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShroudTogglesCoolsDownAndBreaks(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_shroud_holder", WatheRoles.CIVILIAN, 1.5, 4.5);
            ServerPlayerEntity other = stage.join("arts_shroud_other", WatheRoles.KILLER, 4.5, 4.5);
            SackGhostComponent state = SackGhostComponent.KEY.get(holder);
            Item shroud = SparkDlcItems.ghostArt(GhostArt.SHROUD);
            hold(holder, GhostArt.SHROUD);

            check(use(holder), "the Shroud casts");
            check(shrouded(holder) && state.shroudRemaining() == SackGhostRules.SHROUD_DURATION_TICKS
                    && holder.hasStatusEffect(StatusEffects.INVISIBILITY), "15 s unseen");
            check(!holder.getItemCooldownManager().isCoolingDown(shroud) && holder.getMainHandStack().getCount() == 1,
                    "no cooldown while it runs, and it is not consumed");

            check(use(holder), "using it again ends it");
            check(!shrouded(holder) && state.shroudRemaining() == 0
                    && !holder.hasStatusEffect(StatusEffects.INVISIBILITY), "the Shroud is over");
            check(holder.getItemCooldownManager().isCoolingDown(shroud) && !use(holder) && !shrouded(holder),
                    "the cooldown starts at the end and refuses a new cast");
            for (int tick = 1; tick < SackGhostRules.SHROUD_COOLDOWN_TICKS; tick++) {
                holder.getItemCooldownManager().update();
            }
            check(holder.getItemCooldownManager().isCoolingDown(shroud), "still cooling after 599 ticks");
            holder.getItemCooldownManager().update();
            check(!holder.getItemCooldownManager().isCoolingDown(shroud), "the cooldown is 30 s");

            // An attack breaks it. / 攻击会打破它。
            check(use(holder) && shrouded(holder), "shrouded again");
            AttackEntityCallback.EVENT.invoker().interact(holder, stage.world, Hand.MAIN_HAND, other, null);
            check(!shrouded(holder) && !holder.hasStatusEffect(StatusEffects.INVISIBILITY)
                    && holder.getItemCooldownManager().isCoolingDown(shroud), "an attack breaks the Shroud");
            cool(holder);

            // An offensive item breaks it; another art and a harmless item do not.
            // 攻击性物品会打破它；其他诡物与无害物品不会。
            check(GhostArtFeature.isOffensive(new ItemStack(WatheItems.REVOLVER))
                    && GhostArtFeature.isOffensive(new ItemStack(WatheItems.KNIFE))
                    && GhostArtFeature.isOffensive(new ItemStack(Items.IRON_SWORD))
                    && GhostArtFeature.isOffensive(new ItemStack(Items.BOW))
                    && !GhostArtFeature.isOffensive(new ItemStack(Items.BREAD))
                    && !GhostArtFeature.isOffensive(new ItemStack(SparkDlcItems.ghostArt(GhostArt.PARASITE)))
                    && !GhostArtFeature.isOffensive(ItemStack.EMPTY), "what counts as an offensive item");
            check(use(holder) && shrouded(holder), "shrouded a third time");
            hold(holder, GhostArt.WAIL);
            check(use(holder) && shrouded(holder), "casting another art keeps the Shroud");
            holder.getInventory().setStack(0, new ItemStack(Items.BREAD));
            UseItemCallback.EVENT.invoker().interact(holder, stage.world, Hand.MAIN_HAND);
            check(shrouded(holder), "a harmless item keeps the Shroud");
            holder.getInventory().setStack(0, new ItemStack(Items.IRON_SWORD));
            UseItemCallback.EVENT.invoker().interact(holder, stage.world, Hand.MAIN_HAND);
            check(!shrouded(holder) && holder.getItemCooldownManager().isCoolingDown(shroud),
                    "using a weapon breaks the Shroud");
            cool(holder);
            GhostArtUpkeep.clear(holder);

            // Left alone it lasts 300 ticks. / 不去管它时持续 300 刻。
            hold(holder, GhostArt.SHROUD);
            check(use(holder) && shrouded(holder), "shrouded a fourth time");
            MinecraftServer server = stage.world.getServer();
            for (int tick = 1; tick < SackGhostRules.SHROUD_DURATION_TICKS; tick++) {
                GhostArtUpkeep.tick(server);
            }
            check(shrouded(holder) && state.shroudRemaining() == 1, "still unseen on its last tick");
            GhostArtUpkeep.tick(server);
            check(!shrouded(holder) && !holder.hasStatusEffect(StatusEffects.INVISIBILITY)
                    && holder.getItemCooldownManager().isCoolingDown(shroud) && holder.getMainHandStack().getCount() == 1,
                    "it ends after 15 s, starts its cooldown and is still in hand");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Effigy / 替身草人 ----

    /**
     * The effigy: one per holder, set down where the holder aims, it walks at the nearest target and pounces (35 SAN,
     * a 2 s root), then is gone; without a target it lives 30 s.
     * 草人：每名持有者一个，放在持有者瞄准的位置，走向最近的目标并扑击（35 SAN、定身 2 秒），随后消失；没有目标时存活 30 秒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEffigyHuntsPouncesAndExpires(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_effigy_holder", WatheRoles.KILLER, 1.5, 4.5);
            stage.put(holder, 1.5, 4.5, EAST, 0.0F);
            hold(holder, GhostArt.EFFIGY);
            check(use(holder), "the Effigy casts");
            SackGhostEffigyEntity first = GhostArtEffigy.of(holder);
            check(first != null && !first.isRemoved() && holder.getUuid().equals(first.ownerUuid())
                    && holder.getGameProfile().getName().equals(first.ownerName()), "an effigy with its owner's look");
            Vec3d spot = stage.at(5.5, 4.5);
            check(first.getPos().squaredDistanceTo(spot) < 0.01, "set down 4 blocks ahead, on the floor: "
                    + first.getPos() + " vs " + spot);

            // Nobody to hunt: it stands for its 30 s. / 无人可追：它站满 30 秒。
            for (int tick = 1; tick < SackGhostRules.EFFIGY_LIFETIME_TICKS; tick++) {
                first.brain().tick();
            }
            check(!first.isRemoved() && first.getPos().squaredDistanceTo(spot) < 0.01, "it lasts 599 ticks in place");
            first.brain().tick();
            check(first.isRemoved() && GhostArtEffigy.of(holder) == null, "and is gone on the 600th");

            // A second cast replaces the first effigy. / 再次施放会替换第一个草人。
            cool(holder);
            hold(holder, GhostArt.EFFIGY);
            check(use(holder), "a second effigy");
            SackGhostEffigyEntity second = GhostArtEffigy.of(holder);
            cool(holder);
            hold(holder, GhostArt.EFFIGY);
            check(use(holder), "a third effigy");
            SackGhostEffigyEntity third = GhostArtEffigy.of(holder);
            check(second != null && third != null && second != third && second.isRemoved() && !third.isRemoved(),
                    "one effigy per holder");

            ServerPlayerEntity prey = stage.join("arts_effigy_prey", WatheRoles.CIVILIAN, 5.5, 1.5);
            mood(prey, 1.0F);
            int ticks = 0;
            while (!third.isRemoved() && ticks < 60) {
                third.brain().tick();
                ticks++;
            }
            check(third.isRemoved() && ticks > 2 && ticks < 30, "it walked up and pounced after " + ticks + " ticks");
            check(near(mood(prey), 0.545F), "35 points remove 45.5 SAN: " + mood(prey));
            check(HunterPlayerComponent.KEY.get(prey).isRooted(), "the victim is rooted");
            check(prey.getPos().squaredDistanceTo(stage.at(5.5, 1.5)) < 1.0E-6, "the victim was not moved");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Echo / 回响 ----

    /**
     * The Echo: a dash along the look to the farthest safe spot, 8 s to come back by using it again (24 SAN around
     * the origin), consumption and cooldown settled when the echo finishes.
     * 回响：沿视线冲到最远的安全位置，8 秒内再次使用即返回（原点周围 24 SAN），消耗与冷却在回响结束时结算。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEchoDashesOutAndComesBack(TestContext context) {
        Stage stage = new Stage(context);
        try {
            for (int z = 3; z <= 5; z++) {
                context.setBlockState(7, 2, z, Blocks.STONE);
                context.setBlockState(7, 3, z, Blocks.STONE);
            }
            ServerPlayerEntity holder = stage.join("arts_echo_holder", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity near = stage.join("arts_echo_near", WatheRoles.CIVILIAN, 1.5, 6.5);
            SackGhostComponent state = SackGhostComponent.KEY.get(holder);
            Item echo = SparkDlcItems.ghostArt(GhostArt.ECHO);
            Vec3d origin = stage.at(1.5, 4.5);
            MinecraftServer server = stage.world.getServer();
            boolean consumedOnce = false;
            boolean keptOnce = false;
            for (int round = 0; round < 40; round++) {
                stage.put(holder, 1.5, 4.5, EAST, 0.0F);
                mood(near, 1.0F);
                hold(holder, GhostArt.ECHO);
                check(use(holder), "the Echo casts");
                double dashed = holder.getX() - origin.x;
                // The wall's face is 5.5 blocks away: the 0.6-wide body gets 5.0 far in steps of 0.25.
                // 墙面在 5.5 格外：0.6 宽的身体以 0.25 的步长最远到 5.0 格。
                check(Math.abs(dashed - 5.0) < 0.01 && Math.abs(holder.getZ() - origin.z) < 1.0E-6,
                        "dashed to the wall: " + dashed);
                check(GhostArtUpkeep.echoPending(holder) && state.echoRemaining() == SackGhostRules.ECHO_WINDOW_TICKS
                        && origin.squaredDistanceTo(state.echoOrigin()) < 1.0E-6, "8 s to return to the origin");
                check(holder.getMainHandStack().getCount() == 1 && !holder.getItemCooldownManager().isCoolingDown(echo)
                        && near(mood(near), 1.0F), "nothing is settled and nobody is hurt on the way out");
                if (round % 2 == 0) {
                    check(use(holder), "used again, it returns");
                    check(holder.getPos().squaredDistanceTo(origin) < 1.0E-6, "back at the origin");
                    check(near(mood(near), 0.688F), "24 points remove 31.2 SAN around the origin: " + mood(near));
                } else {
                    for (int tick = 1; tick < SackGhostRules.ECHO_WINDOW_TICKS; tick++) {
                        GhostArtUpkeep.tick(server);
                    }
                    check(GhostArtUpkeep.echoPending(holder), "still open on the last tick of the window");
                    GhostArtUpkeep.tick(server);
                    check(Math.abs(holder.getX() - origin.x - 5.0) < 0.01 && near(mood(near), 1.0F),
                            "the window closes without a return");
                }
                check(!GhostArtUpkeep.echoPending(holder) && state.echoOrigin() == null && state.echoRemaining() == 0,
                        "the echo is finished");
                check(holder.getItemCooldownManager().isCoolingDown(echo), "the cooldown runs once it is finished");
                boolean consumed = holder.getMainHandStack().isEmpty();
                consumedOnce |= consumed;
                keptOnce |= !consumed;
                check(consumed || holder.getMainHandStack().getCount() == 1, "consumed at most once");
                check(!use(holder) && !GhostArtUpkeep.echoPending(holder), "no new echo while it cools down");
                cool(holder);
            }
            check(consumedOnce && keptOnce, "the Echo is consumed on one roll in two");

            // Facing the wall from half a block: no spot a block away, nothing spent.
            // 在半格外面对墙：一格外没有落点，不消耗任何东西。
            stage.put(holder, 6.2, 4.5, EAST, 0.0F);
            hold(holder, GhostArt.ECHO);
            check(!use(holder) && !GhostArtUpkeep.echoPending(holder) && holder.getMainHandStack().getCount() == 1
                    && !holder.getItemCooldownManager().isCoolingDown(echo), "a dash with no landing costs nothing");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Wail / 怨声 ----

    /**
     * The Wail: 5 s around the holder, a pulse of 8 SAN every second (five in all) and a slow that deepens with the
     * time spent in it.
     * 怨声：环绕持有者 5 秒，每秒一次 8 SAN 的脉冲（共五次），减速随停留时间加深。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWailPulsesAndSlowsInSteps(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_wail_holder", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity victim = stage.join("arts_wail_victim", WatheRoles.CIVILIAN, 4.5, 4.5);
            SackGhostComponent state = SackGhostComponent.KEY.get(holder);
            mood(victim, 1.0F);
            hold(holder, GhostArt.WAIL);
            check(use(holder) && state.wailRemaining() == SackGhostRules.WAIL_DURATION_TICKS, "the Wail runs 5 s");
            check(near(mood(victim), 1.0F) && !victim.hasStatusEffect(StatusEffects.SLOWNESS), "nothing at the cast");

            MinecraftServer server = stage.world.getServer();
            for (int tick = 1; tick <= SackGhostRules.WAIL_DURATION_TICKS; tick++) {
                GhostArtUpkeep.tick(server);
                StatusEffectInstance slow = victim.getStatusEffect(StatusEffects.SLOWNESS);
                int amplifier = tick <= 40 ? 0 : tick <= 80 ? 1 : 2;
                check(slow != null && slow.getAmplifier() == amplifier, "slow step " + amplifier + " on tick " + tick
                        + ": " + slow);
                float expected = 1.0F - 0.104F * (tick / 20);
                check(near(mood(victim), expected), "pulses on tick " + tick + ": " + mood(victim) + " vs " + expected);
            }
            check(state.wailRemaining() == 0 && near(mood(victim), 0.48F), "five pulses of 10.4 SAN");
            float after = mood(victim);
            GhostArtUpkeep.tick(server);
            check(mood(victim) == after, "nothing after the 5 s");
            check(cooling(holder, GhostArt.WAIL), "25 s of item cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Parasite / 寄生 ----

    /**
     * The Parasite: 5 SAN a second for 15 s on the one player aimed at, and the execution the moment the victim's
     * mood is empty; a shield answers the execution, and the Parasite is gone either way.
     * 寄生：对瞄准的那名玩家每秒 5 SAN、持续 15 秒，受害者心情值清空的那一刻处决；护盾会对处决作答，无论结果如何寄生都消失。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theParasitePulsesExecutesAndMeetsShields(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_parasite_holder", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity survivor = stage.join("arts_parasite_survivor", WatheRoles.CIVILIAN, 4.5, 4.5);
            MinecraftServer server = stage.world.getServer();
            stage.put(holder, 1.5, 4.5, EAST, 0.0F);

            // A full mood outlasts it: fifteen pulses of 6.5 SAN. / 满心情值能撑过去：十五次 6.5 SAN 的脉冲。
            mood(survivor, 1.0F);
            hold(holder, GhostArt.PARASITE);
            check(use(holder), "the Parasite casts");
            check(GhostArtUpkeep.isParasitized(survivor) && SackGhostVictimComponent.KEY.get(survivor).parasiteTicks()
                    == SackGhostRules.PARASITE_DURATION_TICKS && near(mood(survivor), 1.0F), "15 s on the victim");
            cool(holder);
            hold(holder, GhostArt.PARASITE);
            check(!use(holder) && !cooling(holder, GhostArt.PARASITE) && holder.getMainHandStack().getCount() == 1,
                    "a second Parasite on the same victim fails and costs nothing");
            for (int tick = 1; tick <= SackGhostRules.PARASITE_DURATION_TICKS; tick++) {
                GhostArtUpkeep.tick(server);
                float expected = 1.0F - 0.065F * (tick / 20);
                check(Math.abs(mood(survivor) - expected) < 5.0E-3F, "a pulse a second, tick " + tick + ": "
                        + mood(survivor));
                check(GhostArtUpkeep.isParasitized(survivor) == tick < SackGhostRules.PARASITE_DURATION_TICKS,
                        "it lasts 300 ticks, tick " + tick);
            }
            check(GameFunctions.isPlayerPlayingAndAlive(survivor)
                    && SackGhostVictimComponent.KEY.get(survivor).parasiteTicks() == 0, "the survivor lives");

            // A shielded victim with an empty mood: the shield takes the execution. / 心情值已空但有护盾：护盾挡下处决。
            mood(survivor, 0.0F);
            IronManPlayerComponent.KEY.get(survivor).applyBuff();
            cool(holder);
            hold(holder, GhostArt.PARASITE);
            check(use(holder), "the Parasite casts on an empty mood");
            check(GameFunctions.isPlayerPlayingAndAlive(survivor) && !IronManPlayerComponent.KEY.get(survivor).hasBuff(),
                    "the shield answers the execution and is spent");
            check(!GhostArtUpkeep.isParasitized(survivor)
                    && SackGhostVictimComponent.KEY.get(survivor).parasiteTicks() == 0,
                    "the Parasite is gone after its one execution");
            GhostArtUpkeep.tick(server);
            check(GameFunctions.isPlayerPlayingAndAlive(survivor), "no second execution");

            // A low mood runs out on the fourth pulse: executed. / 低心情值在第四次脉冲时清空：处决。
            mood(survivor, 0.2F);
            cool(holder);
            hold(holder, GhostArt.PARASITE);
            check(use(holder) && GhostArtUpkeep.isParasitized(survivor), "a third Parasite");
            for (int tick = 1; tick < 80; tick++) {
                GhostArtUpkeep.tick(server);
            }
            check(GameFunctions.isPlayerPlayingAndAlive(survivor) && mood(survivor) > 0.0F, "alive after three pulses");
            GhostArtUpkeep.tick(server);
            check(!GameFunctions.isPlayerPlayingAndAlive(survivor), "executed when the mood is empty");
            check(!GhostArtUpkeep.isParasitized(survivor), "the Parasite ends with the victim");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Seize / 夺魄 ----

    /**
     * The Seize: the player aimed at is dragged over 8 ticks to 2 blocks in front of the holder, then loses 30 SAN and
     * is rooted; without a target, or without a free path, nothing is spent.
     * 夺魄：瞄准的玩家在 8 刻内被拖到持有者面前 2 格处，然后失去 30 SAN 并被定身；没有目标或路径不通时不消耗任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSeizeDragsThenDrainsAndRoots(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_seize_holder", WatheRoles.KILLER, 1.5, 4.5);
            ServerPlayerEntity seized = stage.join("arts_seize_target", WatheRoles.CIVILIAN, 6.5, 4.5);
            mood(seized, 1.0F);
            hold(holder, GhostArt.SEIZE);

            // Looking away: no target. / 看向别处：没有目标。
            stage.put(holder, 1.5, 4.5, -EAST, 0.0F);
            check(!use(holder) && !cooling(holder, GhostArt.SEIZE) && holder.getMainHandStack().getCount() == 1
                    && !GhostArtMotions.moving(seized), "a Seize with no target costs nothing");

            stage.put(holder, 1.5, 4.5, EAST, 0.0F);
            check(use(holder), "the Seize casts");
            check(GhostArtMotions.moving(seized) && near(mood(seized), 1.0F)
                    && !HunterPlayerComponent.KEY.get(seized).isRooted(), "the drag comes first");
            MinecraftServer server = stage.world.getServer();
            for (int tick = 1; tick < SackGhostRules.SEIZE_MOTION_TICKS; tick++) {
                GhostArtUpkeep.tick(server);
            }
            check(GhostArtMotions.moving(seized) && near(mood(seized), 1.0F), "still dragged on the 7th tick");
            GhostArtUpkeep.tick(server);
            check(!GhostArtMotions.moving(seized) && seized.getPos().squaredDistanceTo(stage.at(3.5, 4.5)) < 1.0E-6,
                    "put down 2 blocks in front of the holder: " + seized.getPos());
            check(near(mood(seized), 0.61F), "30 points remove 39 SAN on arrival: " + mood(seized));
            check(HunterPlayerComponent.KEY.get(seized).isRooted(), "and rooted");
            check(cooling(holder, GhostArt.SEIZE), "25 s of item cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Cast rules / 施放规则 ----

    /**
     * Consumption: one roll in two outside a realm, never while the holder's realm is open, never the Shroud; and
     * what stops a cast (the round, the daze, the shade, the cooldown) leaves the item and its cooldown alone.
     * 消耗：里世界之外二分之一的概率，持有者的里世界开启时从不，隐身从不；阻止施放的条件（对局、眩晕、鬼影、冷却）不动物品与其冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void consumptionAndWhatStopsACast(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_rules_holder", WatheRoles.CIVILIAN, 1.5, 4.5);
            stage.join("arts_rules_other", WatheRoles.KILLER, 4.5, 4.5);
            SackGhostComponent state = SackGhostComponent.KEY.get(holder);
            check(SackGhostRules.consumesOnCast(GhostArt.VEIL, false, true)
                    && !SackGhostRules.consumesOnCast(GhostArt.VEIL, false, false)
                    && !SackGhostRules.consumesOnCast(GhostArt.VEIL, true, true)
                    && !SackGhostRules.consumesOnCast(GhostArt.SHROUD, false, true), "the consumption rule");

            boolean consumedOnce = false;
            boolean keptOnce = false;
            for (int round = 0; round < 40; round++) {
                hold(holder, GhostArt.WAIL);
                check(use(holder), "the Wail casts");
                boolean consumed = holder.getMainHandStack().isEmpty();
                consumedOnce |= consumed;
                keptOnce |= !consumed;
                GhostArtUpkeep.clear(holder);
                cool(holder);
            }
            check(consumedOnce && keptOnce, "an art is consumed on one roll in two");

            state.openRealm(600);
            check(state.realmOpen(), "the holder's realm is open");
            for (int round = 0; round < 30; round++) {
                for (GhostArt art : List.of(GhostArt.WAIL, GhostArt.VEIL, GhostArt.PUSH)) {
                    hold(holder, art);
                    check(use(holder) && holder.getMainHandStack().getCount() == 1,
                            "no art is consumed while the holder's realm is open");
                    cool(holder);
                }
            }
            state.clear();
            GhostArtUpkeep.clear(holder);

            // What stops a cast. / 阻止施放的条件。
            hold(holder, GhostArt.VEIL);
            TaotieHeadDaze.apply(holder, 60);
            check(!use(holder) && untouched(holder, GhostArt.VEIL), "a dazed holder casts nothing");
            TaotieHeadDaze.clear(holder);
            SackGhostForms.set(holder, SackGhostFormComponent.SHADE);
            check(!use(holder) && untouched(holder, GhostArt.VEIL), "a shade casts nothing");
            SackGhostForms.clear(holder, SackGhostFormComponent.SHADE);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            check(!use(holder) && untouched(holder, GhostArt.VEIL), "no cast outside an ACTIVE round");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(use(holder) && cooling(holder, GhostArt.VEIL), "and then it casts");
            hold(holder, GhostArt.VEIL);
            check(!use(holder) && holder.getMainHandStack().getCount() == 1, "an art on cooldown casts nothing");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Item guards / 物品防护 ----

    /**
     * An art lives in a player's own inventory only: dropping destroys it, no container, bundle, pot or frame takes
     * it, and a dead player's arts are deleted, never dropped. All of it reads the item, never the holder's role.
     * 诡物只存在于玩家自己的背包里：丢弃即销毁，容器、收纳袋、陶罐与展示框都收不走它，死者的诡物被删除而不是掉落。这些全都只看物品，
     * 不看持有者的职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void artsAreDestroyedWhenDroppedAndEnterNoContainer(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity holder = stage.join("arts_guard_holder", WatheRoles.CIVILIAN, 1.5, 4.5);
            stage.join("arts_guard_other", WatheRoles.KILLER, 4.5, 4.5);
            ItemStack art = new ItemStack(SparkDlcItems.ghostArt(GhostArt.SEIZE));
            check(GhostArtGuards.isArt(art) && GhostArtGuards.artOf(art) == GhostArt.SEIZE
                    && !GhostArtGuards.isArt(new ItemStack(Items.BREAD)) && !GhostArtGuards.isArt(ItemStack.EMPTY)
                    && art.getMaxCount() == 1 && !art.getItem().canBeNested()
                    && art.getItem() instanceof GhostArtItem, "an art is told by its item and nests nowhere");

            // Drop key and a direct drop. / 丢弃键与直接丢弃。
            hold(holder, GhostArt.SEIZE);
            holder.dropSelectedItem(false);
            check(holder.getMainHandStack().isEmpty() && GhostArtGuards.count(holder) == 0 && stage.droppedArts() == 0,
                    "the drop key destroys the art");
            ItemStack loose = new ItemStack(SparkDlcItems.ghostArt(GhostArt.VEIL));
            check(holder.dropItem(loose, false, true) == null && loose.isEmpty() && stage.droppedArts() == 0,
                    "a dropped art never becomes an item entity");

            // Own inventory: an art moves freely (Wathe itself refuses throws out of it during a round).
            // 自己的背包：诡物可以自由移动（对局中 Wathe 自身就拒绝从背包里抛出）。
            hold(holder, GhostArt.SEIZE);
            holder.playerScreenHandler.onSlotClick(36, 0, SlotActionType.PICKUP, holder);
            check(GhostArtGuards.isArt(holder.playerScreenHandler.getCursorStack())
                    && holder.getInventory().getStack(0).isEmpty() && GhostArtGuards.count(holder) == 1,
                    "an art is picked up inside its holder's own inventory");
            holder.playerScreenHandler.onSlotClick(37, 0, SlotActionType.PICKUP, holder);
            check(holder.playerScreenHandler.getCursorStack().isEmpty()
                    && GhostArtGuards.isArt(holder.getInventory().getStack(1)) && GhostArtGuards.count(holder) == 1,
                    "and put down in another slot of it");
            holder.getInventory().setStack(1, ItemStack.EMPTY);

            // A container: no click moves it. / 容器：任何点击都移不动它。
            hold(holder, GhostArt.SEIZE);
            GenericContainerScreenHandler chest = GenericContainerScreenHandler.createGeneric9x3(7, holder.getInventory());
            holder.currentScreenHandler = chest;
            try {
                check(GhostArtGuards.isArt(chest.getSlot(54).getStack()), "the hotbar's first slot is slot 54 of a chest");
                chest.onSlotClick(54, 0, SlotActionType.QUICK_MOVE, holder);
                chest.onSlotClick(54, 0, SlotActionType.PICKUP, holder);
                chest.onSlotClick(0, 0, SlotActionType.SWAP, holder);
                chest.onSlotClick(54, 1, SlotActionType.THROW, holder);
                check(chest.getCursorStack().isEmpty() && GhostArtGuards.isArt(holder.getInventory().getStack(0))
                        && GhostArtGuards.count(holder) == 1, "the art stays in the hotbar");
                for (int slot = 0; slot < 27; slot++) {
                    check(chest.getSlot(slot).getStack().isEmpty(), "nothing entered the chest, slot " + slot);
                }
            } finally {
                holder.currentScreenHandler = holder.playerScreenHandler;
            }
            check(GhostArtGuards.blocksSlotClick(false, SlotActionType.PICKUP, true)
                    && GhostArtGuards.blocksSlotClick(true, SlotActionType.CLONE, true)
                    && !GhostArtGuards.blocksSlotClick(true, SlotActionType.PICKUP, true)
                    && !GhostArtGuards.blocksSlotClick(false, SlotActionType.QUICK_MOVE, false),
                    "the slot rule: no container, no clone, and only clicks that involve an art");
            check(GhostArtGuards.blocksBlockUse(art, Blocks.DECORATED_POT.getDefaultState())
                    && !GhostArtGuards.blocksBlockUse(art, Blocks.STONE.getDefaultState())
                    && GhostArtGuards.blocksEntityUse(art, new ItemFrameEntity(EntityType.ITEM_FRAME, stage.world))
                    && !GhostArtGuards.blocksEntityUse(art, holder), "no pot and no frame takes it");

            // A stray item entity is swept. / 清除游离的物品实体。
            ItemEntity stray = new ItemEntity(stage.world, holder.getX(), holder.getY(), holder.getZ(), art.copy());
            check(stage.world.spawnEntity(stray) && stage.droppedArts() == 1, "a stray art on the ground");
            check(GhostArtGuards.discardItemEntities(stage.world) >= 1 && stray.isRemoved() && stage.droppedArts() == 0,
                    "the round-end sweep discards it");

            // Death: never dropped, deleted. / 死亡：从不掉落，直接删除。
            holder.getInventory().setStack(5, new ItemStack(SparkDlcItems.ghostArt(GhostArt.WAIL)));
            check(GhostArtGuards.count(holder) == 2 && !GameFunctions.shouldDropOnDeath(art, holder),
                    "Wathe's death drop skips an art");
            GameFunctions.killPlayer(holder, true, null, GameConstants.DeathReasons.KNIFE);
            check(!GameFunctions.isPlayerPlayingAndAlive(holder), "the holder died");
            check(GhostArtGuards.count(holder) == 0 && stage.droppedArts() == 0, "a dead holder's arts are deleted");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Harness / 测试支架 ----

    private static boolean use(ServerPlayerEntity holder) {
        return holder.interactionManager.interactItem(holder, holder.getWorld(), holder.getMainHandStack(),
                Hand.MAIN_HAND).isAccepted();
    }

    private static void hold(ServerPlayerEntity holder, GhostArt art) {
        holder.getInventory().selectedSlot = 0;
        holder.getInventory().setStack(0, new ItemStack(SparkDlcItems.ghostArt(art)));
    }

    private static boolean cooling(ServerPlayerEntity holder, GhostArt art) {
        return holder.getItemCooldownManager().isCoolingDown(SparkDlcItems.ghostArt(art));
    }

    /** The art is still in hand and not on cooldown. / 诡物仍在手中且不在冷却。 */
    private static boolean untouched(ServerPlayerEntity holder, GhostArt art) {
        return GhostArtGuards.artOf(holder.getMainHandStack()) == art && holder.getMainHandStack().getCount() == 1
                && !cooling(holder, art);
    }

    private static void cool(ServerPlayerEntity holder) {
        for (GhostArt art : GhostArt.values()) {
            holder.getItemCooldownManager().remove(SparkDlcItems.ghostArt(art));
        }
    }

    /** Takes what the arts left on a victim. / 清掉诡物留在受害者身上的东西。 */
    private static void calm(ServerPlayerEntity victim) {
        victim.clearStatusEffects();
        TaotieHeadDaze.clear(victim);
        HunterPlayerComponent.KEY.get(victim).reset();
        SackGhostVictimComponent.KEY.get(victim).clear();
    }

    private static boolean shrouded(ServerPlayerEntity holder) {
        return SackGhostForms.has(holder, SackGhostFormComponent.SHROUD);
    }

    private static float mood(ServerPlayerEntity player) {
        return PlayerMoodComponent.KEY.get(player).getMood();
    }

    private static void mood(ServerPlayerEntity player, float value) {
        PlayerMoodComponent.KEY.get(player).setMood(value);
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) <= EPSILON;
    }

    /**
     * A faked ACTIVE round with faked online players on a stone floor (feet at y = 2 of the structure), as in
     * {@code SackGhostGameTest}; everything it touches is put back by {@link #restore}.
     * 石头地板上伪造的 ACTIVE 回合与伪造的在线玩家（脚在结构的 y = 2），与 {@code SackGhostGameTest} 相同；它改动的一切都由
     * {@link #restore} 还原。
     */
    private static final class Stage {
        final TestContext context;
        final ServerWorld world;
        final GameWorldComponent game;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final MapVariablesWorldComponent map;
        private final Box playAreaBefore;

        Stage(TestContext context) {
            this.context = context;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            // The arts keep every landing inside Wathe's play area: put it around the structure.
            // 诡物把每个落点都限制在 Wathe 游戏区域内：把游戏区域放到结构周围。
            map = MapVariablesWorldComponent.KEY.get(world);
            playAreaBefore = map.getPlayArea();
            map.setPlayArea(new Box(context.getAbsolutePos(BlockPos.ORIGIN)).expand(16.0));
            for (int x = 0; x < 8; x++) {
                for (int z = 0; z < 8; z++) {
                    context.setBlockState(x, 1, z, Blocks.STONE);
                }
            }
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        /** Feet on the floor at the structure's (x, z). / 脚踩地板，位于结构的 (x, z)。 */
        Vec3d at(double x, double z) {
            return context.getAbsolute(new Vec3d(x, 2.0, z));
        }

        void put(ServerPlayerEntity player, double x, double z, float yaw, float pitch) {
            Vec3d spot = at(x, z);
            player.refreshPositionAndAngles(spot.x, spot.y, spot.z, yaw, pitch);
            player.setHeadYaw(yaw);
            player.setVelocity(Vec3d.ZERO);
        }

        ServerPlayerEntity join(String name, Role role, double x, double z) {
            ServerPlayerEntity player = newPlayer(world, name);
            put(player, x, z, 0.0F, 0.0F);
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** Item entities that hold an art, around the structure. / 结构周围装着诡物的物品实体数。 */
        int droppedArts() {
            return world.getEntitiesByType(EntityType.ITEM, area(), item -> GhostArtGuards.isArt(item.getStack())).size();
        }

        private Box area() {
            return new Box(context.getAbsolutePos(new BlockPos(0, 0, 0))).expand(24.0);
        }

        void restore() {
            for (ServerPlayerEntity player : cast) {
                GhostArtUpkeep.clear(player);
            }
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                calm(player);
                cool(player);
                IronManPlayerComponent.KEY.get(player).reset();
                player.getInventory().clear();
                SackGhostComponent.KEY.get(player).clear();
                SackGhostFormComponent.KEY.get(player).clear();
                SackGhostVictimComponent.KEY.get(player).clear();
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            for (Entity left : world.getOtherEntities(null, area(), entity -> entity instanceof PlayerBodyEntity
                    || entity instanceof SackGhostEffigyEntity
                    || entity instanceof ItemEntity item && GhostArtGuards.isArt(item.getStack()))) {
                left.discard();
            }
            map.setPlayArea(playAreaBefore);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    /** Vanilla's list of online players ({@code PlayerManager#getPlayerList}). / 原版在线玩家列表。 */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-ghost-arts-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing. / 不发送任何数据包。 */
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
