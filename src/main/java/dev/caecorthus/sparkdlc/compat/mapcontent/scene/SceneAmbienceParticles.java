/*
 * Behavioral port of StarRailExpress's sandstorm particle type — licensed GPL-3.0 by their
 * authors; original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/**
 * The scene sandstorm particle type registration. It lives in the shared source because particle
 * types are a server-synced registry: the type must exist identically on both ends even though
 * every spawn happens on the client, exactly like the original. The particle itself is spawned
 * only by the client sandstorm visual — the server never emits it.
 * 场景风沙粒子类型注册。它放在共享源码里，因为粒子类型是服务端同步注册表：尽管每个生成都发生在
 * 客户端，类型必须在两端一致存在，与原作一致。粒子本身只由客户端风沙视觉生成——服务端从不发射它。
 */
public final class SceneAmbienceParticles {
    /** The desert sandstorm particle, mirroring the original {@code trainmurdermystery:sand}. / 沙漠风沙粒子，对应原作 trainmurdermystery:sand。 */
    public static final SimpleParticleType SCENE_SAND = Registry.register(
            Registries.PARTICLE_TYPE,
            SparkDLC.id("scene_sand"),
            FabricParticleTypes.simple(true));

    private SceneAmbienceParticles() {
    }

    /**
     * Forces the static registration; call once from common mod init. The client factory binding is
     * a separate step owned by the scene ambience client registration.
     * 触发静态注册；在公共初始化调用一次。客户端工厂绑定是独立的一步，由场景氛围客户端注册负责。
     */
    public static void register() {
        // Static initializer performs the registration. / 静态初始化器完成注册。
    }
}
