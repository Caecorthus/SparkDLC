package dev.caecorthus.sparkdlc.client.mapedit;

/**
 * Plain client-core view of the raw synced train flags. The mixin accessor implements this interface,
 * so the environment resolver never references a mixin type — the layering boundary stays one-way.
 * 同步列车标记原始值的普通客户端核心视图。mixin 访问器实现这个接口，因此环境解析器从不引用 mixin
 * 类型——分层边界保持单向。
 */
public interface MapEnvironmentTrainAccess {
    boolean sparkdlc$rawSnow();

    boolean sparkdlc$rawFog();
}
