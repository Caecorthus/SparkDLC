package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.util.List;

/**
 * Tallies of one consumed import scan, completed only when the batch of work it queued reaches
 * its terminal outcome. Every counter counts committed inputs only (inputs carry their
 * {@code .ready} marker; anything else is invisible by design):
 *
 * <ul>
 *   <li>{@code scanned} — committed inputs discovered by the scan;</li>
 *   <li>{@code imported} — inputs that fully completed the import pipeline in this batch:
 *   materialized, registered and cataloged (including cataloged {@code BROKEN} configurations —
 *   those are surfacing findings, not import mechanics failures);</li>
 *   <li>{@code queued} — inputs newly admitted into the execution pipeline by this scan;</li>
 *   <li>{@code failed} — inputs rejected, malformed or whose pipeline execution failed terminally;
 *   {@code failures} carries one {@code id/reason} line per failure.</li>
 * </ul>
 *
 * <p>Not counted anywhere by design: inputs skipped because the same id is already cataloged, in
 * the pipeline, registered or materialized (deliberate no-ops of the idempotent pipeline — never
 * successes, never failures) and persisted drafts (data secured, outcome deferred to a later
 * re-check). 一次已消费导入扫描的计数，仅当其排队的工作批次到达终局才完成。全部计数只针对已提交输入：
 * scanned 发现数、imported 本批次完整走完导入流水线并注册编目数、queued 新入队数、failed 拒绝/畸形/
 * 执行终败数；failures 逐条记录失败原因。已存在的同 id 输入安全跳过不计入；持久化草稿结局递延不计入。
 */
public record MapImportScanStatus(int scanned, int imported, int queued, int failed,
                                  List<String> failures, List<String> waiting) {

    public MapImportScanStatus(int scanned, int imported, int queued, int failed, List<String> failures) {
        this(scanned, imported, queued, failed, failures, List.of());
    }

    /** Compact constructor without failure lines, for callers that report counts only. */
    public MapImportScanStatus(int scanned, int imported, int queued, int failed) {
        this(scanned, imported, queued, failed, List.of());
    }

    public MapImportScanStatus {
        if (scanned < 0 || imported < 0 || queued < 0 || failed < 0) {
            throw new IllegalArgumentException("scan tallies cannot be negative");
        }
        failures = List.copyOf(failures);
        waiting = List.copyOf(waiting);
    }
}
