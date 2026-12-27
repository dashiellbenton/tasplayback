package dev.dbenton.tasplayback.core.export;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Streams raw frames into an external encoder process (normally {@link FfmpegCommand}) from a writer
 * thread. {@link #write} blocks when the encoder falls behind: export is offline, so back-pressure on the
 * render thread is the intended behaviour (unlike recording, which must never block).
 */
public final class FramePipe implements Closeable {
    private static final byte[] END = new byte[0];

    private final Process process;
    private final BlockingQueue<byte[]> queue;
    private final Thread writer, errReader;
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
    private volatile IOException failure;
    private long framesQueued, framesWritten;
    private boolean closed;

    private FramePipe(Process process, int queueFrames) {
        this.process = process;
        this.queue = new ArrayBlockingQueue<>(queueFrames);
        this.writer = new Thread(this::pump, "TASPlayback-FramePipe");
        this.errReader = new Thread(this::drainErr, "TASPlayback-FramePipe-err");
        writer.setDaemon(true);
        errReader.setDaemon(true);
        writer.start();
        errReader.start();
    }

    /** Starts {@code command} (argument vector, no shell); its stdout is discarded. */
    public static FramePipe start(List<String> command, int queueFrames) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(command);
        // Java 8 has no Redirect.DISCARD
        pb.redirectOutput(new java.io.File(System.getProperty("os.name", "").startsWith("Windows") ? "NUL" : "/dev/null"));
        return new FramePipe(pb.start(), queueFrames);
    }

    private void pump() {
        try (OutputStream out = process.getOutputStream()) {
            while (true) {
                byte[] f = queue.take();
                if (f == END) break;
                out.write(f);
                synchronized (this) { framesWritten++; }
            }
        } catch (IOException e) {
            failure = e;
            queue.clear();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void drainErr() {
        byte[] b = new byte[4096];
        try (InputStream in = process.getErrorStream()) {
            int n;
            while ((n = in.read(b)) > 0) synchronized (stderr) { if (stderr.size() < 1 << 16) stderr.write(b, 0, n); }
        } catch (IOException ignored) {
            // the process is gone; its exit code tells the rest
        }
    }

    /** Queues one frame (the array is handed over, not copied). Throws once the encoder has failed. */
    public void write(byte[] frame) throws IOException {
        if (closed) throw new IllegalStateException("pipe closed");
        if (failure != null) throw new IOException("encoder stopped reading: " + stderrText(), failure);
        try {
            while (!queue.offer(frame, 100, TimeUnit.MILLISECONDS)) {
                if (failure != null || !process.isAlive()) throw new IOException("encoder exited early: " + stderrText(), failure);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
        framesQueued++;
    }

    public long framesQueued() { return framesQueued; }

    public synchronized long framesWritten() { return framesWritten; }

    public String stderrText() {
        synchronized (stderr) { return new String(stderr.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).trim(); }
    }

    /** Ends the input and waits for the encoder. Returns its exit code. Blocking: call off the render thread. */
    public int finish() throws IOException {
        if (!closed) {
            closed = true;
            try {
                queue.put(END);
                writer.join();
                int code = process.waitFor();
                errReader.join(2000);
                if (failure != null) throw new IOException("writing frames failed: " + stderrText(), failure);
                return code;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted", e);
            }
        }
        return process.exitValue();
    }

    /** Aborts: kills the encoder without waiting for the queued frames. */
    @Override public void close() {
        closed = true;
        queue.clear();
        queue.offer(END);
        process.destroyForcibly();
    }
}
