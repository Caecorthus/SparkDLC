package dev.caecorthus.sparkdlc.item.areagrenade;

/**
 * Start-up of the Slime and Incendiary Grenades beyond their item and entity registrations: the {@code sparkdlc:slimed}
 * effect, then the areas' end-of-world-tick step and their round-finalize and server-stop cleanup
 * ({@link AreaGrenadeAreas}). Called once from the end of {@code SparkDLC.onInitialize}, after every older listener.
 * 粘液弹与燃烧弹在物品与实体注册之外的启动：先注册 {@code sparkdlc:slimed} 效果，再注册区域的世界刻末步骤及其在回合收尾与服务器
 * 停止时的清理（{@link AreaGrenadeAreas}）。在 {@code SparkDLC.onInitialize} 末尾调用一次，位于所有更早的监听器之后。
 */
public final class AreaGrenadeService {
    private AreaGrenadeService() {
    }

    public static void register() {
        AreaGrenadeEffects.register();
        AreaGrenadeAreas.register();
    }
}
