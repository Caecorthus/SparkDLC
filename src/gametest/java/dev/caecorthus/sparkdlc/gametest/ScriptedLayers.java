package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.doctor4t.wathe.api.event.KillPlayer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A test shield of scripted absorbing layers that answers in BOTH modes exactly as a converted protection does
 * (2026-12-03, mode parity): one rule registered with the protections under a {@code sparkdlc_gametest} id, which the
 * pool's dispatcher asks, and its classic kill hook, a {@code KillPlayer.BEFORE} listener that is
 * {@code ClassicProtection.before(id)}, which the classic adapter asks on the attack's one pierce budget. Each layer of
 * a scripted victim absorbs one attack; an unscripted victim passes. Every attack it absorbed or was pierced through is
 * recorded, so a test can tell what the attack was (its origin, its pierce, its reason, its mode): a weapon that struck
 * through {@code Attacks.strike} shows its declared origin and pierce in classic mode too, where an implicit kill call
 * has none. Registered once, kept for the server's life.
 * 一面由脚本设定若干吸收层的测试护盾，在两种模式下都与已转换的保护完全一样地作答（2026-12-03，模式互通）：一条以
 * {@code sparkdlc_gametest} id 注册到各项保护中的规则（血量池的分发器询问它），以及它的原模式击杀钩子：一个即
 * {@code ClassicProtection.before(id)} 的 {@code KillPlayer.BEFORE} 监听器（原模式适配器在攻击唯一的穿透额度上询问它）。脚本受害者的
 * 每一层吸收一次攻击；没有脚本的受害者放行。它吸收过或被击穿过的每次攻击都会被记录，因此测试能看出这次攻击是什么（来源位置、穿透、
 * 死因、模式）：经 {@code Attacks.strike} 出手的武器在原模式下同样带有其声明的来源位置与穿透，而隐式的击杀调用没有。只注册一次，在
 * 服务器的整个生命周期内保留。
 */
final class ScriptedLayers {
    static final Identifier ID = Identifier.of("sparkdlc_gametest", "scripted_layers");
    private static final Map<UUID, Integer> LAYERS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<Seen>> SEEN = new ConcurrentHashMap<>();
    private static boolean registered;

    /** One attack the layers answered. / 这些层作答过的一次攻击。 */
    record Seen(boolean classic, int pierce, @Nullable Vec3d origin, Identifier reason,
                @Nullable ServerPlayerEntity killer) {
    }

    private ScriptedLayers() {
    }

    /** Gives {@code victim} {@code layers} layers and forgets what it saw. / 给 {@code victim} 设定层数并清空记录。 */
    static void give(ServerPlayerEntity victim, int layers) {
        register();
        LAYERS.put(victim.getUuid(), layers);
        SEEN.put(victim.getUuid(), new ArrayList<>());
    }

    static int left(ServerPlayerEntity victim) {
        return LAYERS.getOrDefault(victim.getUuid(), 0);
    }

    /** The attacks the layers of {@code victim} answered, in order. / {@code victim} 的这些层作答过的攻击，按顺序。 */
    static List<Seen> seen(ServerPlayerEntity victim) {
        return List.copyOf(SEEN.getOrDefault(victim.getUuid(), List.of()));
    }

    /** Takes the script off {@code victim}. / 去掉 {@code victim} 的脚本。 */
    static void clear(ServerPlayerEntity victim) {
        LAYERS.remove(victim.getUuid());
        SEEN.remove(victim.getUuid());
    }

    private static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        Protections.registerShield(ID, ScriptedLayers::answer);
        KillPlayer.BEFORE.register(ClassicProtection.before(ID));
    }

    private static ProtectionAnswer answer(Attack attack) {
        UUID victim = attack.victim().getUuid();
        Integer layers = LAYERS.get(victim);
        if (layers == null || layers <= 0) {
            return ProtectionAnswer.pass();
        }
        LAYERS.put(victim, layers - 1);
        List<Seen> seen = SEEN.get(victim);
        if (seen != null) {
            seen.add(new Seen(attack.classic(), attack.pierce(), attack.origin(), attack.deathReason(),
                    attack.killer()));
        }
        return ProtectionAnswer.absorbed();
    }
}
