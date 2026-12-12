package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentTrainAccess;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Raw reads of the synced train flags, for the environment resolver: the {@code isSnowing}/{@code isFoggy}
 * getters are overridden by the environment mixin, so the resolver must not feed its own output back in
 * as an input. Client core only ever sees the plain {@link MapEnvironmentTrainAccess} interface this
 * mixin implements; server worlds never read through it — the resolver is a client-only path.
 * 同步列车标记的原始读取，供环境解析器使用：{@code isSnowing}/{@code isFoggy} 的 getter 被环境 mixin 覆盖，
 * 因此解析器绝不能把自己的输出当作输入反馈回来。客户端核心只看到本 mixin 实现的普通
 * {@link MapEnvironmentTrainAccess} 接口；服务端世界从不经此读取——解析器是纯客户端路径。
 */
@Mixin(value = TrainWorldComponent.class, remap = false)
public interface MapEnvironmentTrainAccessor extends MapEnvironmentTrainAccess {
    @Override
    @Accessor("snow")
    boolean sparkdlc$rawSnow();

    @Override
    @Accessor("fog")
    boolean sparkdlc$rawFog();
}
