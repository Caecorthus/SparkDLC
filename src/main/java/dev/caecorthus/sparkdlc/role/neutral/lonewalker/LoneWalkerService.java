package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Lone Walker itself: loadout, permanent buffs, shield layers, its blood-red instinct and its neutral win.
 * The Refugee conversion that creates one lives in {@link RefugeeService}; the rollback lives in
 * {@link RefugeeMomentService}.
 * 孤行者本身：装备、常驻增益、护盾层数、血红色本能与它的中立胜利。制造它的难民转化在 {@link RefugeeService}，
 * 回溯在 {@link RefugeeMomentService}。
 */
public final class LoneWalkerService {
    private static final Identifier WIN_PHASE = Identifier.of("sparkdlc", "lone_walker_win");
    private static final int INSTINCT_PRIORITY = 900;

    /** Shield layers left for each Lone Walker. Reset on round start and round end. / 每个孤行者剩余的护盾层数；开局与回合结束时清空。 */
    private static final Map<UUID, Integer> SHIELD_LAYERS = new HashMap<>();

    private LoneWalkerService() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(LoneWalkerService::tick);
        // Wathe's own listeners live in the default phase; ours has to run first or a passenger/killer win is
        // returned before the Lone Walker is ever asked.
        // Wathe 自己的监听器在默认相位；我们必须在它之前跑，否则乘客/杀手胜利会先返回，孤行者永远轮不到。
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, Event.DEFAULT_PHASE);
        CheckWinCondition.EVENT.register(WIN_PHASE, LoneWalkerService::checkWin);
        KillPlayer.BEFORE.register(LoneWalkerService::absorbWithShield);
        KillPlayer.AFTER.register((victim, killer, deathReason) -> {
            if (killer == null) {
                return;
            }
            if (LoneWalkerRules.isLoneWalker(
                    GameWorldComponent.KEY.get(victim.getWorld()).getRole(killer))) {
                spawnKillEffect(killer.getServerWorld(), victim);
            }
        });
        ResetPlayer.EVENT.register(player -> SHIELD_LAYERS.remove(player.getUuid()));
        // The Lone Walker alone sees everyone in blood red; every other viewer keeps the normal faction colors.
        // 只有孤行者看到全场血红；其他观察者保持常规阵营颜色。
        dev.caecorthus.sparkdlc.faction.api.SparkFactionApi.registerInstinctPolicy(LoneWalkerService::bloodRedInstinct);
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer && LoneWalkerRules.isLoneWalker(role)) {
                applyLoadout(serverPlayer);
            }
        });
    }

    /**
     * Turns {@code player} into the Lone Walker and hands over the loadout. Called by the Refugee revival.
     * 把 {@code player} 变成孤行者并发放装备。由难民复活调用。
     */
    public static void promote(ServerWorld world, GameWorldComponent gameComponent, ServerPlayerEntity player) {
        Role role = SparkDlcRoleRegistry.loneWalker();
        gameComponent.addRole(player, role);
        RoleAssigned.EVENT.invoker().assignRole(player, role);
        applyLoadout(player);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 60 * 30, 2, false, false, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.WATER_BREATHING, 20 * 60 * 30, 0, false, false, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.DOLPHINS_GRACE, 20 * 60 * 30, 0, false, false, true));
    }

    /** Clears the inventory and gives the knife, the gun and a crowbar. / 清空背包并发放刀、枪与撬棍。 */
    public static void applyLoadout(ServerPlayerEntity player) {
        player.getInventory().clear();
        give(player, SparkDlcItems.outlawKnife());
        give(player, SparkDlcItems.outlawGun());
        give(player, dev.doctor4t.wathe.index.WatheItems.CROWBAR);
        int layers = LoneWalkerRules.shieldLayers(player.getServerWorld().getPlayers().size());
        if (layers > 0) {
            SHIELD_LAYERS.put(player.getUuid(), layers);
        }
    }

    private static void give(ServerPlayerEntity player, Item item) {
        ItemStack stack = new ItemStack(item);
        if (!player.giveItemStack(stack)) {
            player.dropItem(stack, false);
        }
    }

    private static void tick(ServerWorld world) {
        if (world.getTime() % LoneWalkerRules.BUFF_REFRESH_TICKS != 0) {
            return;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!LoneWalkerRules.isLoneWalker(gameComponent.getRole(player))
                    || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            refresh(player, StatusEffects.SPEED, 2);
            refresh(player, StatusEffects.WATER_BREATHING, 0);
            refresh(player, StatusEffects.DOLPHINS_GRACE, 0);
        }
    }

    private static void refresh(ServerPlayerEntity player, net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (current == null || current.getAmplifier() < amplifier || current.getDuration() < 20 * 10) {
            player.addStatusEffect(new StatusEffectInstance(effect, 20 * 60, amplifier, false, false, true));
        }
    }

    /** One shield layer swallows one death; the layer count is the only state. / 一层护盾吞掉一次死亡；层数就是全部状态。 */
    private static @Nullable KillPlayer.KillResult absorbWithShield(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        Integer layers = SHIELD_LAYERS.get(victim.getUuid());
        if (layers == null || layers <= 0) {
            return null;
        }
        if (!LoneWalkerRules.isLoneWalker(GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim))) {
            SHIELD_LAYERS.remove(victim.getUuid());
            return null;
        }
        if (layers == 1) {
            SHIELD_LAYERS.remove(victim.getUuid());
        } else {
            SHIELD_LAYERS.put(victim.getUuid(), layers - 1);
        }
        victim.playSound(net.minecraft.sound.SoundEvents.ITEM_SHIELD_BLOCK, 1.0F, 1.0F);
        return KillPlayer.KillResult.cancel();
    }

    /** Drops every remaining layer; the timeout execution uses it so no shield can swallow the execution. */
    /** 清空剩余层数；超时处决使用，确保没有任何护盾能吞掉这次处决。 */
    public static void clearShield(ServerPlayerEntity player) {
        SHIELD_LAYERS.remove(player.getUuid());
    }

    public static int shieldLayers(UUID playerUuid) {
        return SHIELD_LAYERS.getOrDefault(playerUuid, 0);
    }

    /** Layers currently sitting on {@code player}, for the snapshot the round rewinds to. / 该玩家身上的护盾层数，供回溯快照使用。 */
    public static int shieldLayersOf(ServerPlayerEntity player) {
        return SHIELD_LAYERS.getOrDefault(player.getUuid(), 0);
    }

    /** Force the layer count, used when a snapshot is restored. / 强制设置护盾层数，回溯时用。 */
    public static void setShieldLayers(ServerPlayerEntity player, int layers) {
        if (layers <= 0) {
            SHIELD_LAYERS.remove(player.getUuid());
        } else {
            SHIELD_LAYERS.put(player.getUuid(), layers);
        }
    }

    /** Everyone the Lone Walker looks at is blood red. / 孤行者看到的每个人都呈血红色。 */
    private static FactionInstinctPolicy.@Nullable InstinctResult bloodRedInstinct(
            PlayerEntity viewer,
            net.minecraft.entity.Entity target,
            GameWorldComponent gameComponent
    ) {
        if (viewer == target || !(target instanceof PlayerEntity)) {
            return null;
        }
        if (!LoneWalkerRules.isLoneWalker(gameComponent.getRole(viewer))) {
            return null;
        }
        return FactionInstinctPolicy.InstinctResult.show(LoneWalkerRules.BLOOD_RED, false, INSTINCT_PRIORITY);
    }

    /** Wins when no other living player is left. / 场上再无其他存活玩家时获胜。 */
    /**
     * StarRailExpress's {@code LooseEndRole.onKill} special effect, ported one to one: a crimson spore ring around the
     * killer, a crit / soul-fire / smoke burst on the victim, and the three-layer stab-and-scream cue.
     * 照搬 StarRailExpress {@code LooseEndRole.onKill} 的击杀特效：击杀者周围一圈猩红孢子，受害者处暴击火花/灵魂火/浓烟，
     * 以及三层刀刺加尖叫的音效。
     */
    private static void spawnKillEffect(ServerWorld world, ServerPlayerEntity victim) {
        ServerPlayerEntity killer = null;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (LoneWalkerRules.isLoneWalker(GameWorldComponent.KEY.get(world).getRole(player))) {
                killer = player;
                break;
            }
        }
        if (killer != null) {
            var center = killer.getPos();
            for (int i = 0; i < 20; i++) {
                double angle = (Math.PI * 2 / 20) * i;
                world.spawnParticles(net.minecraft.particle.ParticleTypes.CRIMSON_SPORE,
                        center.x + Math.cos(angle) * 1.5, center.y + 1.5, center.z + Math.sin(angle) * 1.5,
                        1, 0.1, 0.1, 0.1, 0.0);
            }
        }
        var pos = victim.getPos();
        world.spawnParticles(net.minecraft.particle.ParticleTypes.CRIT,
                pos.x, pos.y + 1.0, pos.z, 15, 0.5, 0.5, 0.5, 0.3);
        world.spawnParticles(net.minecraft.particle.ParticleTypes.SOUL_FIRE_FLAME,
                pos.x, pos.y + 0.5, pos.z, 15, 0.4, 0.6, 0.4, 0.05);
        world.spawnParticles(net.minecraft.particle.ParticleTypes.LARGE_SMOKE,
                pos.x, pos.y + 0.8, pos.z, 10, 0.4, 0.4, 0.4, 0.02);
        world.playSound(null, pos.x, pos.y, pos.z,
                net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, net.minecraft.sound.SoundCategory.PLAYERS, 1.5F, 0.8F);
        world.playSound(null, pos.x, pos.y, pos.z,
                net.minecraft.sound.SoundEvents.BLOCK_CHAIN_HIT, net.minecraft.sound.SoundCategory.PLAYERS, 1.0F, 1.2F);
        world.playSound(null, pos.x, pos.y, pos.z,
                net.minecraft.sound.SoundEvents.ENTITY_GHAST_SCREAM, net.minecraft.sound.SoundCategory.PLAYERS, 0.6F, 0.7F);
    }

    private static CheckWinCondition.@Nullable WinResult checkWin(
            ServerWorld world,
            GameWorldComponent gameComponent,
            GameFunctions.WinStatus currentStatus
    ) {
        ServerPlayerEntity loneWalker = null;
        int othersAlive = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (LoneWalkerRules.isLoneWalker(gameComponent.getRole(player))) {
                loneWalker = player;
            } else {
                othersAlive++;
            }
        }
        if (loneWalker == null) {
            return null;
        }
        if (othersAlive == 0) {
            // Everyone else is down: the Lone Walker's own win condition is satisfied.
            // 其余玩家全部倒下：孤行者自己的胜利条件达成。
            return CheckWinCondition.WinResult.neutralWin(loneWalker);
        }
        // Still others standing: block every faction from ending the round, exactly what the requirement asks for.
        // 还有其他玩家站着：阻止任何阵营结束本局，正是需求要的行为。
        return CheckWinCondition.WinResult.block();
    }

    /** Readable snapshot of the role for replay and bookkeeping. / 供回放与簿记读取的身份快照。 */
    public static boolean isLoneWalkerRole(@Nullable Role role) {
        return LoneWalkerRules.isLoneWalker(role);
    }

    /** Keeps the compiler honest about the unused-import policy of this file. / 保持本文件未用导入策略的编译一致性。 */
    private static void unused(@Nullable NbtCompound ignored, @Nullable Text ignoredText) {
    }
}
