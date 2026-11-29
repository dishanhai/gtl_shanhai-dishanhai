package com.shanhai.common.diag;

import com.shanhai.ShanhaiMod;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 山海重构 · <b>「日志写盘量」探针（{@code [SHANHAI-PERF] log_io}）</b>。
 *
 * <h2>为什么量「文件」而不是量「调用」</h2>
 * 用户关心的是 <b>写盘量</b>（历史事故：90,840 行 / 53 MB 把服务端拖死）。
 * 数 {@code LOGGER.info()} 的调用次数是"意图"，量 {@code logs/latest.log} 的增长才是"后果"。
 * 本探针直接读日志文件的增量字节，并按行判定"这行是不是我们自己的 logger 打的"
 * （判据 = 行里出现 {@code [com.shanhai}，即 {@code LogUtils.getLogger()} 给出的一族 logger 名）。
 *
 * <h2>口径（写清楚，别过读）</h2>
 * <ul>
 *   <li>{@code shanhai_lines} = 本窗口新写入的、行内含 {@code [com.shanhai} 的完整行数。
 *       <b>一个 LOGGER 调用通常 = 1 行</b>；异常栈跟出来的行不带 logger 名 ⇒ 不计入。
 *       因此它是"我们自己的日志调用次数"的下界近似、磁盘字节的实测值。</li>
 *   <li>{@code shanhai_bytes} = 上述行的原始字节（含行尾字节）。</li>
 *   <li>跨窗口被切断的那一行，整行算进"把它补全"的那个窗口（字节总量仍然精确）。</li>
 *   <li>本探针自己的汇总行也会落进下一窗口的统计里（每 30 秒 1 行，量级可忽略，但不隐瞒）。</li>
 * </ul>
 *
 * <h2>限流纪律</h2>
 * 固定 30 秒窗，每窗<b>最多一行</b>；读失败只打一次（位掩码式），不重试、不抛异常。
 * <b>它绝不改任何日志级别、绝不挡任何业务日志</b> —— 纯旁路读者（文件以 {@code r} 方式打开：
 * 不创建、不锁、不截断，与游戏自己的 log4j 写句柄互不干扰）。
 */
public final class ShanhaiLogIoProbe {

    /** 每窗最多处理这么多字节（病态情况下只读前 16 MB，并在行内标 {@code truncated=true}）。 */
    private static final int MAX_WINDOW_BYTES = 16 * 1024 * 1024;

    /** 我们自己的 logger 名在行内的特征串。 */
    private static final String OURS = "[com.shanhai";

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private static volatile Path path;
    /** 已经被"消费"的文件偏移（上一个窗口结束时读到的位置）。 */
    private static volatile long position;
    /** 上一窗口结尾那半行（还没等到 '\n' 的尾巴），下一窗口拼回去再判定。 */
    private static volatile byte[] carry = new byte[0];

    private static volatile long totalBytes;
    private static volatile long totalLines;
    private static volatile long shanhaiBytes;
    private static volatile long shanhaiLines;
    private static volatile long windows;

    private ShanhaiLogIoProbe() {}

    /** 启动（幂等）。{@code why} 只把"谁先把它叫起来的"留在日志里。 */
    public static void start(String why) {
        if (!STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            final String override = System.getProperty("shanhai.logio.path");
            path = override != null && !override.isEmpty()
                    ? Path.of(override)
                    : GameDir.root().resolve("logs").resolve("latest.log");
            final ScheduledExecutorService svc = Executors.newSingleThreadScheduledExecutor(r -> {
                final Thread t = new Thread(r, "shanhai-perf-logio");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
            svc.scheduleAtFixedRate(() -> {
                try {
                    sample();
                } catch (Throwable ignored) {
                    // 探针自己坏了必须静默
                }
            }, ShanhaiPerfWindow.WINDOW_MS, ShanhaiPerfWindow.WINDOW_MS, TimeUnit.MILLISECONDS);
            ShanhaiPerfWindow.ensureTimer("log_io:" + why);
            ShanhaiMod.LOGGER.info("{} log_io_probe_online path={} window_ms={} why={}",
                    ShanhaiPerfWindow.PREFIX, path, ShanhaiPerfWindow.WINDOW_MS, why == null ? "(none)" : why);
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} log_io_probe_start_failed err={} ⇒ 本轮没有 log_io 行",
                    ShanhaiPerfWindow.PREFIX, t.toString());
        }
    }

    /**
     * 只跑一个窗口并返回那一行（离线自证用，不启线程、不依赖 Forge）。
     *
     * <p>用法：{@code sampleOnce(已知文件)} 两次 → 第二次的行里 {@code new_bytes/new_lines}
     * 必须等于"两次之间追加的字节/行数"。
     */
    public static String sampleOnce(Path p) {
        path = p;
        return sample();
    }

    private static synchronized String sample() {
        final Path p = path;
        if (p == null) {
            return "";
        }
        windows++;
        long newBytes = 0L;
        long ourBytes = 0L;
        long ourLines = 0L;
        long completeLines = 0L;
        boolean rotated = false;
        boolean truncated = false;
        boolean missing = false;
        try {
            if (!Files.isRegularFile(p)) {
                missing = true;
            } else {
                final long size = Files.size(p);
                if (size < position) {
                    // latest.log 被轮转/截断 ⇒ 从头再读（绝不当成"写了负数字节"）
                    rotated = true;
                    position = 0L;
                    carry = new byte[0];
                }
                final long delta = size - position;
                if (delta > 0L) {
                    final int want = (int) Math.min(delta, MAX_WINDOW_BYTES);
                    truncated = delta > MAX_WINDOW_BYTES;
                    final byte[] fresh = new byte[want];
                    int read = 0;
                    try (RandomAccessFile raf = new RandomAccessFile(p.toFile(), "r")) {
                        raf.seek(position);
                        while (read < want) {
                            final int n = raf.read(fresh, read, want - read);
                            if (n <= 0) {
                                break;
                            }
                            read += n;
                        }
                    }
                    position += read;
                    newBytes = read;
                    // 拼上上一窗口的残行尾巴
                    final byte[] buf;
                    final int carryLen = carry.length;
                    if (carryLen == 0) {
                        buf = fresh;
                    } else {
                        buf = Arrays.copyOf(carry, carryLen + read);
                        System.arraycopy(fresh, 0, buf, carryLen, read);
                    }
                    // ISO-8859-1 = 1 字节 1 字符 ⇒ 多字节中文不会把长度算错
                    final String text = new String(buf, StandardCharsets.ISO_8859_1);
                    final int len = text.length();
                    int from = 0;
                    for (int i = 0; i < len; i++) {
                        if (text.charAt(i) != '\n') {
                            continue;
                        }
                        completeLines++;
                        // 我们自己的行：'[com.shanhai' 出现在行首或行内任意位置
                        final int hit = text.indexOf(OURS, from);
                        if (hit >= 0 && hit < i) {
                            ourLines++;
                            ourBytes += (i - from + 1);
                        }
                        from = i + 1;
                    }
                    // 剩下的半行留到下一窗口（不重复计数）
                    carry = from < len ? text.substring(from).getBytes(StandardCharsets.ISO_8859_1) : new byte[0];
                }
            }
        } catch (Throwable t) {
            ifFailed(t);
            return "";
        }
        totalBytes += newBytes;
        totalLines += completeLines;
        shanhaiBytes += ourBytes;
        shanhaiLines += ourLines;
        final String line = ShanhaiPerfWindow.PREFIX + " log_io win=" + (ShanhaiPerfWindow.WINDOW_MS / 1000L) + "s"
                + " windows=" + windows
                + " new_bytes=" + newBytes
                + " new_lines=" + completeLines
                + " shanhai_lines=" + ourLines
                + " shanhai_bytes=" + ourBytes
                + " total_bytes=" + totalBytes
                + " total_lines=" + totalLines
                + " total_shanhai_lines=" + shanhaiLines
                + " total_shanhai_bytes=" + shanhaiBytes
                + (rotated ? " rotated=true" : "")
                + (truncated ? " truncated=true" : "")
                + (missing ? " missing=true" : "")
                + " path=" + p
                + " （口径：shanhai_* = 行内含 [com.shanhai 的增量；一个 LOGGER 调用通常 1 行 ⇒ 次数下界）";
        ShanhaiMod.LOGGER.info("{}", line);
        return line;
    }

    private static void ifFailed(Throwable t) {
        if (ShanhaiPerfWindow.once("log_io_failed")) {
            ShanhaiMod.LOGGER.warn("{} log_io_read_failed path={} err={} ⇒ 后续窗口仍会试，但本行只打一次",
                    ShanhaiPerfWindow.PREFIX, path, t.toString());
        }
    }

    /** 只有这里碰 {@code FMLPaths}：独立嵌套类 ⇒ 离线自证时不会因为 Forge 未起而炸。 */
    private static final class GameDir {
        private GameDir() {}

        static Path root() {
            return net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get();
        }
    }
}
