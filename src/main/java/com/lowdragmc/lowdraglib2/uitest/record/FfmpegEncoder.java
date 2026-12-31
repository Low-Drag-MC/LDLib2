package com.lowdragmc.lowdraglib2.uitest.record;

import com.lowdragmc.lowdraglib2.LDLib2;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * An ffmpeg process fed raw I420 frames on stdin from a dedicated writer thread.
 *
 * <p>Frames travel in a fixed pool of buffers. When ffmpeg falls behind, {@link #acquire()} blocks the
 * render thread until a buffer comes back, which only slows the take down: video time is stepped per
 * frame, so the output is unaffected.
 *
 * <p>ffmpeg writes a fragmented file next to the output, which plays up to its last fragment however the
 * recording ends: ffmpeg crashing, the game being killed. Once ffmpeg is done, the writer thread repackages it,
 * without encoding again, into the ordinary seekable mp4 the take asked for and deletes it.
 */
final class FfmpegEncoder {

    private static final byte[] END = new byte[0];
    private static final int WRITE_BYTES = 1 << 18;
    private static final long RETRY_NANOS = 10_000_000_000L;
    private static final Map<String, String> RESOLVED_CODECS = new ConcurrentHashMap<>();

    private final Process process;
    private final RecordSettings settings;
    private final BlockingQueue<byte[]> free;
    private final BlockingQueue<byte[]> work = new LinkedBlockingQueue<>();
    private final Path fragments;
    private final Path output;
    private final Path log;
    private volatile IOException failure;
    private volatile Process repackaging;
    private volatile boolean killed;
    private volatile boolean finished;
    private volatile long acquireWaitNanos;
    private boolean inputClosed;

    private FfmpegEncoder(Process process, RecordSettings settings, Path fragments, Path output, Path log,
                          int frameBytes, int poolSize) {
        this.process = process;
        this.settings = settings;
        this.fragments = fragments;
        this.output = output;
        this.log = log;
        this.free = new ArrayBlockingQueue<>(poolSize);
        for (int i = 0; i < poolSize; i++) {
            free.add(new byte[frameBytes]);
        }
        var writer = new Thread(this::run, "ldlib2-uitest-encoder");
        writer.setDaemon(true);
        writer.start();
    }

    /** @param poster where to write frame {@code posterFrame} as a PNG, or {@code null} for no still */
    static FfmpegEncoder start(RecordSettings settings, int fps, int width, int height, Path output, Path log,
                               int poolSize, Path poster, long posterFrame) throws IOException {
        var codec = resolveCodec(settings);
        var fragments = fragmentsOf(output);
        Files.deleteIfExists(output);
        var command = new ArrayList<>(List.of(settings.ffmpeg(), "-hide_banner", "-loglevel", "warning", "-y",
                "-f", "rawvideo", "-pix_fmt", "yuv420p", "-video_size", width + "x" + height,
                "-framerate", String.valueOf(fps),
                // On the input: ffmpeg 7+ negotiates colour through the filter graph and drops
                // primaries and transfer given only as output options.
                "-color_range", "tv", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709",
                "-i", "pipe:0"));
        command.addAll(codecArguments(codec, settings.quality()));
        command.addAll(List.of("-pix_fmt", "yuv420p",
                "-g", String.valueOf(fps * 2),
                "-movflags", "+frag_keyframe+delay_moov+default_base_moof",
                // a fragment a second, each on disk at once: ffmpeg would keep the seconds of a small frame in memory
                "-frag_duration", "1000000", "-flush_packets", "1", fragments.toString()));
        if (poster != null) {
            if (posterFrame > 0) command.addAll(List.of("-vf", "select='gte(n," + posterFrame + ")'"));
            command.addAll(List.of("-frames:v", "1", "-update", "1", poster.toString()));
        }
        var process = launch(settings, new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(log.toFile()));
        LDLib2.LOGGER.info("[uitest] encoding {}x{}@{} with {} -> {}", width, height, fps, codec, output);
        return new FfmpegEncoder(process, settings, fragments, output, log, width * height * 3 / 2, poolSize);
    }

    /** Where a take is written while it records: {@code menu.mp4} is {@code menu.recording.mp4} until it is done. */
    static Path fragmentsOf(Path output) {
        var name = output.getFileName().toString();
        return output.resolveSibling(name.substring(0, name.lastIndexOf('.')) + ".recording.mp4");
    }

    private static List<String> codecArguments(String codec, int quality) {
        var q = String.valueOf(quality);
        return switch (codec) {
            // p4: 4K UI footage at ~120 fps on an RTX 4080 with SSIM 0.999; p5 halves that for no visible gain
            case "h264_nvenc", "hevc_nvenc", "av1_nvenc" ->
                    List.of("-c:v", codec, "-preset", "p4", "-tune", "hq", "-rc", "vbr", "-cq", q, "-b:v", "0");
            case "libx264", "libx265" -> List.of("-c:v", codec, "-preset", "veryfast", "-crf", q);
            default -> List.of("-c:v", codec, "-crf", q);
        };
    }

    /** The encoder {@code auto} stands for on this machine, probed once per ffmpeg executable. */
    static String resolveCodec(RecordSettings settings) throws IOException {
        if (!"auto".equalsIgnoreCase(settings.codec())) return settings.codec();
        var cached = RESOLVED_CODECS.get(settings.ffmpeg());
        if (cached != null) return cached;
        var codec = encodes(settings, "h264_nvenc") ? "h264_nvenc" : "libx264";
        RESOLVED_CODECS.put(settings.ffmpeg(), codec);
        return codec;
    }

    /** Encodes one frame the way a take feeds them, so a build without some optional input cannot fool it. */
    private static boolean encodes(RecordSettings settings, String codec) throws IOException {
        var probe = launch(settings, new ProcessBuilder(settings.ffmpeg(), "-hide_banner", "-loglevel", "error",
                "-f", "rawvideo", "-pix_fmt", "yuv420p", "-video_size", "256x256", "-framerate", "1", "-i", "pipe:0",
                "-frames:v", "1", "-c:v", codec, "-f", "null", "-")
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD));
        try (var stdin = probe.getOutputStream()) {
            stdin.write(new byte[256 * 256 * 3 / 2]);
        } catch (IOException ignored) {
            // ffmpeg already refused; its exit code says so
        }
        try {
            if (!probe.waitFor(15, TimeUnit.SECONDS)) {
                probe.destroyForcibly();
                return false;
            }
            return probe.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            probe.destroyForcibly();
            return false;
        }
    }

    private static Process launch(RecordSettings settings, ProcessBuilder builder) throws IOException {
        try {
            return builder.start();
        } catch (IOException e) {
            throw new IOException("could not start ffmpeg '" + settings.ffmpeg() + "'. Install it "
                    + "(e.g. winget install Gyan.FFmpeg) or point -PldRecordFfmpeg at the executable.", e);
        }
    }

    private void run() {
        try {
            feed(process.getOutputStream());
            int code = process.waitFor();
            if (code != 0 && failure == null) failure = new IOException("ffmpeg exited with code " + code + ", see " + log);
            if (!killed) repackage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            finished = true;
        }
    }

    private void feed(OutputStream stdin) throws InterruptedException {
        while (true) {
            var frame = work.take();
            if (frame == END) break;
            if (failure == null) {
                try {
                    writeFrame(stdin, frame, process::isAlive, RETRY_NANOS);
                } catch (IOException e) {
                    failure = describe(e);
                }
            }
            free.add(frame);
        }
        try {
            stdin.close();
        } catch (IOException e) {
            if (failure == null) failure = describe(e);
        }
    }

    /**
     * Writes a frame in pieces, trying a piece again for up to {@code retryNanos} while ffmpeg is alive.
     *
     * <p>Handing Windows a whole 4K frame, 12 MB, in one write makes it buffer all of it in kernel memory, and
     * under load it refuses: "Insufficient system resources exist to complete the requested service". A refused
     * piece has not been written at all, so writing it again neither loses nor repeats a byte.
     */
    static void writeFrame(OutputStream stdin, byte[] frame, BooleanSupplier alive, long retryNanos)
            throws IOException, InterruptedException {
        for (int offset = 0; offset < frame.length; offset += WRITE_BYTES) {
            int length = Math.min(WRITE_BYTES, frame.length - offset);
            long refusedAt = 0;
            while (true) {
                try {
                    stdin.write(frame, offset, length);
                    break;
                } catch (IOException e) {
                    if (!alive.getAsBoolean()) throw e;
                    long now = System.nanoTime();
                    if (refusedAt == 0) {
                        refusedAt = now;
                        LDLib2.LOGGER.warn("[uitest] ffmpeg's pipe refused a write, trying again: {}", e.getMessage());
                    } else if (now - refusedAt >= retryNanos) {
                        throw e;
                    }
                    Thread.sleep(20);
                }
            }
        }
    }

    /** What went wrong in terms of the ffmpeg process: a pipe breaks a moment before the exit code is known. */
    private IOException describe(IOException cause) throws InterruptedException {
        if (process.waitFor(2, TimeUnit.SECONDS)) {
            return new IOException("ffmpeg exited with code " + process.exitValue() + " during the take, see " + log, cause);
        }
        return new IOException("ffmpeg is still running but takes no more frames (" + cause.getMessage() + "), see " + log, cause);
    }

    /** Turns the fragmented file into the output, whatever state ffmpeg left it in; keeps it if that fails. */
    private void repackage() throws InterruptedException {
        if (!Files.isRegularFile(fragments)) return;
        try {
            var process = launch(settings, new ProcessBuilder(settings.ffmpeg(), "-hide_banner", "-loglevel", "error", "-y",
                    "-i", fragments.toString(), "-c", "copy", "-movflags", "+faststart", output.toString())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile())));
            repackaging = process;
            if (killed) process.destroyForcibly();
            process.getOutputStream().close();
            if (process.waitFor() != 0) {
                throw new IOException("ffmpeg exited with code " + process.exitValue() + " repackaging it, see " + log);
            }
            Files.deleteIfExists(fragments);
        } catch (IOException e) {
            LDLib2.LOGGER.warn("[uitest] could not make {}; what was recorded is in {}", output, fragments, e);
            if (failure == null) failure = e;
        }
    }

    /** A buffer to fill with the next frame. Blocks while ffmpeg is behind. */
    byte[] acquire() throws IOException {
        long started = System.nanoTime();
        try {
            while (true) {
                if (failure != null) throw failure;
                if (!process.isAlive()) {
                    failure = new IOException("ffmpeg exited with code " + process.exitValue() + " during the take, see " + log);
                    throw failure;
                }
                var frame = free.poll(100, TimeUnit.MILLISECONDS);
                if (frame != null) return frame;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted waiting for the encoder", e);
        } finally {
            acquireWaitNanos += System.nanoTime() - started;
        }
    }

    void submit(byte[] frame) {
        work.add(frame);
    }

    /** Ends the stream; ffmpeg then finishes the file on its own. Poll {@link #isFinished()}. */
    void closeInput() {
        if (inputClosed) return;
        inputClosed = true;
        work.add(END);
    }

    /** Stops ffmpeg at once. What it had written so far stays, as the fragmented file. */
    void kill() {
        killed = true;
        closeInput();
        process.destroyForcibly();
        var second = repackaging;
        if (second != null) second.destroyForcibly();
    }

    boolean isFinished() {
        return finished;
    }

    /** Why the video is not what was recorded, or {@code null}. Final once {@link #isFinished()}. */
    @Nullable
    IOException failure() {
        return failure;
    }

    long acquireWaitNanos() {
        return acquireWaitNanos;
    }

    Path log() {
        return log;
    }
}
