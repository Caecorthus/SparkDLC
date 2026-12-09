package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeItem;
import dev.caecorthus.sparkdlc.item.pistol.Pistols;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.murdersense.MurderSenseAbility;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.item.BatItem;
import dev.doctor4t.wathe.item.GrenadeItem;
import dev.doctor4t.wathe.item.KnifeItem;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Start-up wiring of the ghost arts, one call from the arts block of {@code SackGhostFeatureService}: the upkeep
 * ({@link GhostArtUpkeep}), the click forwarding that lets an art win over a block or an entity, what breaks a
 * Shroud, and the item guards that need a listener ({@link GhostArtGuards}; the others are mixins). Nothing here
 * reads a role.
 * 诡物的启动接线，由 {@code SackGhostFeatureService} 的诡物段调用一次：维护（{@link GhostArtUpkeep}）、让诡物优先于方块与实体的点击
 * 转发、打破隐身的各种行为，以及需要监听器的物品防护（{@link GhostArtGuards}；其余是 mixin）。这里不读取任何职业。
 */
public final class GhostArtFeature {
    /**
     * Phase of the Shroud breaker on {@code AttackEntityCallback}, before the default phase: it must see an attack
     * that a weapon's own listener then consumes. / 隐身打破监听器在 {@code AttackEntityCallback} 上的阶段，先于默认阶段：
     * 它必须看到随后被武器自身监听器消耗掉的攻击。
     */
    public static final Identifier SHROUD_BREAK_PHASE = SparkDLC.id("ghost_art_shroud_break");

    private static boolean registered;

    private GhostArtFeature() {
    }

    /** Idempotent. / 幂等。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GhostArtUpkeep.register();

        // ---- Click forwarding (both sides) / 点击转发（两端） ----
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> forward(player, world, hand));
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            ActionResult result = forward(player, world, hand);
            // Even with the art on cooldown, nothing that keeps the held stack gets it. / 即使诡物在冷却，会收走手持物品的目标也拿不到它。
            return result == ActionResult.PASS && GhostArtGuards.blocksEntityUse(player.getStackInHand(hand), entity)
                    ? ActionResult.FAIL : result;
        });

        // ---- Shroud breakers (server) / 打破隐身（服务端） ----
        AttackEntityCallback.EVENT.addPhaseOrdering(SHROUD_BREAK_PHASE, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(SHROUD_BREAK_PHASE, (player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity holder && !holder.isSpectator()
                    && SackGhostForms.has(holder, SackGhostFormComponent.SHROUD) && !TaotieHeadDaze.isDazed(holder)) {
                SackGhostForms.breakShroud(holder);
            }
            return ActionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (player instanceof ServerPlayerEntity holder && !holder.isSpectator()
                    && SackGhostForms.has(holder, SackGhostFormComponent.SHROUD) && isOffensive(stack)) {
                SackGhostForms.breakShroud(holder);
            }
            return TypedActionResult.pass(stack);
        });

        // ---- Item guards (the item only) / 物品防护（只看物品） ----
        // A real death deletes the dead player's arts (Wathe's drop loop already skipped them); a death that was
        // answered leaves a living holder, who keeps them. / 真正的死亡删除死者的诡物（Wathe 掉落流程已跳过它们）；被接住的死亡
        // 留下存活的持有者，诡物保留。
        KillPlayer.AFTER.register((victim, killer, deathReason) -> {
            if (victim != null && !SparkTraitsApi.isLastStandDeathIntercepted(victim)
                    && !(GameFunctions.isPlayerPlayingAndAlive(victim) && !victim.isSpectator())) {
                GhostArtGuards.strip(victim);
            }
        });
        // A disconnect from a live round strips before the save: Wathe's ESCAPED kill only runs afterwards.
        // 在进行中的对局里断线会在存档前清除：Wathe 的 ESCAPED 击杀在之后才执行。
        ServerDisconnectCleanup.register((player, server) -> {
            if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                GhostArtGuards.strip(player);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            for (PlayerEntity player : world.getPlayers()) {
                if (player instanceof ServerPlayerEntity serverPlayer) {
                    GhostArtGuards.strip(serverPlayer);
                }
            }
            if (world instanceof ServerWorld serverWorld) {
                GhostArtGuards.discardItemEntities(serverWorld);
            }
        });
    }

    /**
     * A right click on a block or an entity with an art in hand becomes the art's use, before the block or entity
     * sees it. The server runs vanilla's item-use flow ({@code interactItem}), so the cast passes the same
     * {@code UseItemCallback} locks and cooldown check as a click in the air; the client answers SUCCESS so only this
     * click is sent. While the art is on cooldown the click is left to the block or entity (a door still opens).
     * 手持诡物右键方块或实体时，在方块或实体处理之前变成对诡物的使用。服务端走原版物品使用流程（{@code interactItem}），因此施放经过
     * 与对空气点击相同的 {@code UseItemCallback} 锁与冷却检查；客户端返回 SUCCESS，从而只发送这一次点击。诡物冷却期间点击留给方块或实体
     * （门照常打开）。
     */
    private static ActionResult forward(PlayerEntity player, World world, Hand hand) {
        ItemStack held = player.getStackInHand(hand);
        if (!GhostArtGuards.isArt(held) || player.isSpectator()
                || player.getItemCooldownManager().isCoolingDown(held.getItem())) {
            return ActionResult.PASS;
        }
        if (!(player instanceof ServerPlayerEntity holder)) {
            return ActionResult.SUCCESS;
        }
        ActionResult result = holder.interactionManager.interactItem(holder, world, held, hand);
        return result == ActionResult.PASS ? ActionResult.FAIL : result;
    }

    /**
     * Whether using {@code stack} is an attack that breaks a Shroud (spec 4.3): guns, bows and crossbows, swords,
     * axes, tridents, knives, grenades and bat-like items; never a ghost art. Reads the item only.
     * 使用 {@code stack} 是否属于会打破隐身的攻击（规格 4.3）：枪、弓与弩、剑、斧、三叉戟、刀、手雷与棍棒类物品；诡物永远不算。只看物品。
     */
    public static boolean isOffensive(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || GhostArtGuards.isArt(stack)) {
            return false;
        }
        Item item = stack.getItem();
        return stack.isIn(WatheItemTags.GUNS) || stack.isIn(WatheItemTags.PSYCHOSIS_ITEMS)
                || Pistols.takesFireButton(stack)
                || MurderSenseAbility.DANGEROUS_ITEM_IDS.contains(Registries.ITEM.getId(item))
                || stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES)
                || item instanceof RangedWeaponItem || item instanceof TridentItem
                || item instanceof KnifeItem || item instanceof GrenadeItem || item instanceof BatItem
                || item instanceof AreaGrenadeItem;
    }
}
