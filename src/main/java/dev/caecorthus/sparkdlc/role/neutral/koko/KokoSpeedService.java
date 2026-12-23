package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.AbilityLocks;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Koko's Speed III (owner 2026-12-04): holding {@link KokoRules#speedTraffic} unlocks it for the rest of the round
 * (spending traffic later does not lock it again); it starts off, and her Role Skill 2 key
 * ({@code sparkdlc:koko_speed_toggle}) switches it. While on she has an infinite ambient Speed III (amplifier 2, no
 * particles, icon shown); switching it off, a role change and {@code ResetPlayer} remove exactly that effect, so a
 * Speed from anything else is left alone. The world tick ({@code KokoStreamService}) re-applies it while she is a
 * living Koko with it on, in case something else cleared it.
 * 可可的速度 III（所有者 2026-12-04）：流量达到 {@link KokoRules#speedTraffic} 时在本局余下时间内解锁（之后花掉流量也不会再
 * 锁上）；默认关闭，由她的职业技能 2 键（{@code sparkdlc:koko_speed_toggle}）切换。开启时获得无限时长的环境速度 III（等级 2、
 * 无粒子、显示图标）；关闭、换职业与 {@code ResetPlayer} 只移除这一份效果，其他来源的速度不受影响。世界刻
 * （{@code KokoStreamService}）在她是开启了速度的存活可可时会重新补上它，以防被其他东西清除。
 */
final class KokoSpeedService {
    /** Vanilla's NBT keys of a status effect. / 原版状态效果的 NBT 键。 */
    private static final String EFFECT_ID_KEY = "id";
    private static final String HIDDEN_EFFECT_KEY = "hidden_effect";

    private KokoSpeedService() {
    }

    /**
     * {@code koko_speed_toggle}, server thread: {@link KokoRules#speedToggleVerdict}, then flips the switch and
     * applies or removes the effect at once, with an action-bar line.
     * {@code koko_speed_toggle}，服务端线程：{@link KokoRules#speedToggleVerdict}，然后切换开关并立即施加或移除效果，附一条
     * 动作栏提示。
     */
    static void toggle(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        KokoComponent state = KokoComponent.KEY.get(player);
        int roundPlayers = game.getAllPlayers().size();
        boolean koko = KokoRules.isKoko(game.getRole(player));
        boolean roundActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        boolean alive = GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
        if (koko && roundActive && alive) {
            // The world tick unlocks it within half a second; a press right at the threshold should not lose that race.
            // 世界刻会在半秒内解锁；恰好在达到阈值时按键不应输给这段延迟。
            checkUnlock(player, state, roundPlayers);
        }
        KokoRules.SpeedToggleVerdict verdict = KokoRules.speedToggleVerdict(
                koko,
                roundActive,
                alive,
                AbilityLocks.isControlled(player),
                GrandWitchFearService.isPlayerFeared(player),
                state.speedUnlocked());
        switch (verdict) {
            case TOGGLE -> {
                boolean on = !state.speedOn();
                state.setSpeedOn(on);
                if (on) {
                    apply(player);
                } else {
                    removePermanentSpeed(player);
                }
                player.sendMessage(Text.translatable(on ? "message.sparkdlc.koko.speed.on"
                        : "message.sparkdlc.koko.speed.off").withColor(KokoRules.COLOR), true);
            }
            case LOCKED -> player.sendMessage(Text.translatable("message.sparkdlc.koko.speed.locked",
                    KokoRules.speedTraffic(roundPlayers)).formatted(Formatting.RED), true);
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case REFUSE -> {
            }
        }
    }

    /**
     * Unlocks Speed III once she holds the threshold and tells her how to switch it on; latches her win threshold
     * ({@link KokoRules#reachesWinTraffic}, owner 2026-12-13) once she holds it and tells her in chat (a chat line, so
     * a Speed III line on the action bar in the same tick is not overwritten). Every traffic gain (stream settlement,
     * corpse stream) calls this in the same tick, before anything could spend it, and the world tick re-checks it. The
     * caller has checked that she is a living Koko.
     * 流量达到阈值时解锁速度 III，并告诉她如何开启；流量达到获胜阈值时将其锁存（{@link KokoRules#reachesWinTraffic}，所有者
     * 2026-12-13）并在聊天栏告诉她（用聊天行，以免覆盖同一刻动作栏上的速度 III 提示）。每次获得流量（直播结算、尸体直播）都在
     * 同一刻、在任何花费之前调用这里，世界刻也会再次检查。调用方已确认她是存活的可可。
     */
    static void checkUnlock(ServerPlayerEntity player, KokoComponent state, int roundPlayers) {
        if (KokoRules.unlocksSpeed(state.speedUnlocked(), state.traffic(), roundPlayers)) {
            state.unlockSpeed();
            player.sendMessage(Text.translatable("message.sparkdlc.koko.speed.unlocked")
                    .withColor(KokoRules.COLOR), true);
        }
        if (KokoRules.reachesWinTraffic(state.winReached(), state.traffic(), roundPlayers)) {
            state.reachWin();
            player.sendMessage(Text.translatable("message.sparkdlc.koko.win_reached",
                    KokoRules.winTraffic(roundPlayers)).withColor(KokoRules.COLOR), false);
        }
    }

    /**
     * Gives the infinite Speed III unless she already holds an infinite Speed of at least that level.
     * 施加无限时长的速度 III，除非她已有至少同等级的无限速度。
     */
    static void apply(ServerPlayerEntity player) {
        StatusEffectInstance speed = player.getStatusEffect(StatusEffects.SPEED);
        if (speed != null && speed.isInfinite() && speed.getAmplifier() >= KokoRules.SPEED_AMPLIFIER) {
            return;
        }
        // Ambient, no particles, icon on. / 环境效果、无粒子、显示图标。
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, StatusEffectInstance.INFINITE,
                KokoRules.SPEED_AMPLIFIER, true, false, true));
    }

    /**
     * Takes back her Speed III (switched off, or the role reassigned: the infinite effect would otherwise follow the
     * player into the next role). Only the exact effect she is given (infinite, amplifier 2, ambient) is removed, so a
     * Speed from anything else is left alone.
     * 收回她的速度 III（被关闭，或职业重新分配：否则这份无限效果会跟着玩家进入下一个职业）。只移除她得到的那份效果（无限、
     * 等级 2、环境效果），其他来源的速度不受影响。
     */
    static void removePermanentSpeed(ServerPlayerEntity player) {
        StatusEffectInstance speed = player.getStatusEffect(StatusEffects.SPEED);
        if (speed == null) {
            return;
        }
        // Vanilla stacks a weaker-but-longer Speed as a hidden layer under the active one, and removeStatusEffect drops
        // the whole stack. So the stack is read back through the effect's own NBT, her layer is taken out wherever it
        // sits (on top, or hidden under a stronger finite Speed), and the other layers are re-added weakest first,
        // which lets vanilla re-layer them as they were.
        // 原版把较弱但更久的速度作为隐藏层叠在生效的那层之下，而 removeStatusEffect 会删掉整叠。因此通过效果自身的 NBT 读回
        // 整叠，把她那一层取出（无论在顶层，还是藏在更强的有限速度之下），再从最弱的一层起重新施加其余各层，由原版按原样重新叠放。
        List<StatusEffectInstance> layers = speedLayers(speed);
        List<StatusEffectInstance> others = new ArrayList<>(layers.size());
        for (StatusEffectInstance layer : layers) {
            if (!isHers(layer)) {
                others.add(layer);
            }
        }
        if (others.size() == layers.size()) {
            return;
        }
        player.removeStatusEffect(StatusEffects.SPEED);
        for (int i = others.size() - 1; i >= 0; i--) {
            player.addStatusEffect(others.get(i));
        }
    }

    /** The exact effect she is given: infinite, Speed III, ambient. / 她得到的那份效果：无限、速度 III、环境效果。 */
    private static boolean isHers(StatusEffectInstance effect) {
        return effect.isInfinite() && effect.getAmplifier() == KokoRules.SPEED_AMPLIFIER && effect.isAmbient();
    }

    /**
     * The active Speed followed by its hidden layers, strongest first, rebuilt from vanilla's NBT form (a hidden layer
     * is stored without the effect id under {@code hidden_effect}).
     * 生效的速度及其各隐藏层（从强到弱），由原版的 NBT 形式重建（隐藏层存放在 {@code hidden_effect} 下，不带效果 id）。
     */
    private static List<StatusEffectInstance> speedLayers(StatusEffectInstance active) {
        List<StatusEffectInstance> layers = new ArrayList<>();
        layers.add(active);
        if (!(active.writeNbt() instanceof NbtCompound outer)) {
            return layers;
        }
        String id = outer.getString(EFFECT_ID_KEY);
        NbtCompound current = outer;
        while (current.contains(HIDDEN_EFFECT_KEY, NbtElement.COMPOUND_TYPE)) {
            current = current.getCompound(HIDDEN_EFFECT_KEY);
            NbtCompound layer = current.copy();
            layer.remove(HIDDEN_EFFECT_KEY);
            layer.putString(EFFECT_ID_KEY, id);
            StatusEffectInstance parsed = StatusEffectInstance.fromNbt(layer);
            if (parsed == null) {
                break;
            }
            layers.add(parsed);
        }
        return layers;
    }
}
