package dev.dbenton.tasplayback.legacy;

import dev.dbenton.tasplayback.core.export.ExportTimeline;
import dev.dbenton.tasplayback.core.export.FfmpegCommand;
import dev.dbenton.tasplayback.core.export.FramePipe;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Video export on 1.12.2: the replay is stepped to output frame {@code n} at time {@code n / fps}, each
 * finished frame (world, GUI and the replay cursor) is read back with {@code glReadPixels} from the bound
 * framebuffer and piped as raw RGBA into ffmpeg, which muxes the offline sound mix rendered beforehand.
 */
final class LegacyVideoExport {
    enum State { MIXING_AUDIO, RENDERING, ENCODING, DONE, FAILED }

    final Path recording, output;
    private final Path wav;
    private final int fpsNum, fpsDen;
    private volatile State state = State.MIXING_AUDIO;
    private volatile String error;
    private ExportTimeline timeline;
    private FramePipe pipe;
    private int width, height;
    private ByteBuffer readBuf;
    private long frame;
    private boolean advanced;
    private long startNanos;

    private LegacyVideoExport(Path recording, int fpsNum, int fpsDen) {
        String name = recording.getFileName().toString().replaceFirst("\\.tasp$", "");
        this.recording = recording;
        this.output = recording.resolveSibling(name + ".mp4");
        this.wav = recording.resolveSibling(name + ".wav");
        this.fpsNum = fpsNum;
        this.fpsDen = fpsDen;
    }

    static LegacyVideoExport start(Minecraft mc, Path recording, int fps) {
        LegacyVideoExport e = new LegacyVideoExport(recording, fps, 1);
        Thread t = new Thread(() -> {
            try {
                LegacySoundExport.export(mc, recording, false);
                e.state = State.RENDERING;
            } catch (IOException | RuntimeException ex) {
                e.fail("sound mix failed: " + ex);
            }
        }, "TASPlayback-ExportAudio");
        t.setDaemon(true);
        t.start();
        return e;
    }

    State state() { return state; }
    boolean rendering() { return state == State.RENDERING; }
    double frameSeconds() { return fpsDen / (double) fpsNum; }

    private void fail(String msg) {
        error = msg;
        state = State.FAILED;
        TASPlaybackLegacy.LOGGER.error("Video export: {}", msg);
        if (pipe != null) pipe.close();
    }

    double nextTime(double duration) {
        if (timeline == null) timeline = new ExportTimeline(fpsNum, fpsDen, duration);
        advanced = true;
        return timeline.timeOf(frame);
    }

    /** Called with the finished frame still in the bound framebuffer. */
    void capture(Minecraft mc) {
        // only a frame the replay was advanced to (the sound mix may finish between the advance and the render)
        if (state != State.RENDERING || !advanced) return;
        advanced = false;
        int srcW = mc.displayWidth, srcH = mc.displayHeight;
        if (pipe == null && !openPipe(srcW & ~1, srcH & ~1)) return;
        int w = Math.min(width, srcW), h = Math.min(height, srcH);
        if (readBuf == null || readBuf.capacity() < w * h * 4) readBuf = BufferUtils.createByteBuffer(width * height * 4);
        readBuf.clear();
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readBuf);
        // rows stay bottom-up (ffmpeg flips them); a window resized mid-export is cropped or padded with black
        byte[] out = new byte[width * height * 4];
        for (int y = 0; y < h; y++) {
            readBuf.position(y * w * 4);
            readBuf.get(out, y * width * 4, w * 4);
        }
        for (int i = 3; i < out.length; i += 4) out[i] = (byte) 255;
        try {
            pipe.write(out);
        } catch (IOException ex) {
            fail("writing frame failed: " + ex.getMessage());
            return;
        }
        frame++;
        if (frame >= timeline.frameCount()) state = State.ENCODING;
    }

    private boolean openPipe(int w, int h) {
        width = w;
        height = h;
        FfmpegCommand cmd = new FfmpegCommand()
                .ffmpeg(System.getProperty("tasplayback.ffmpeg", "ffmpeg"))
                .size(w, h).fps(fpsNum, fpsDen).flipVertical(true)
                .audio(wav.toString()).extraOutputArg("-shortest")
                .output(output.toString());
        try {
            Files.deleteIfExists(output);
            pipe = FramePipe.start(cmd.build(), 8);
            startNanos = System.nanoTime();
            TASPlaybackLegacy.LOGGER.info("Video export: {}x{} at {} fps, {} frames -> {}", w, h, fpsNum, timeline.frameCount(), output);
            return true;
        } catch (IOException | RuntimeException ex) {
            TASPlaybackLegacy.LOGGER.error("ffmpeg start failed", ex);
            fail("cannot start ffmpeg (" + cmd.describe() + "): " + ex);
            return false;
        }
    }

    /** Read-back is synchronous here, so the encoder can be closed as soon as the last frame is queued. */
    boolean readyToFinish() { return state == State.ENCODING; }

    /** Blocking: waits for ffmpeg. Call off the render thread. */
    void finish() {
        try {
            int code = pipe.finish();
            if (code != 0) { fail("ffmpeg exited with " + code + ": " + pipe.stderrText()); return; }
            state = State.DONE;
            TASPlaybackLegacy.LOGGER.info("Video export: wrote {} ({} frames in {} s)", output, pipe.framesWritten(),
                    String.format("%.1f", (System.nanoTime() - startNanos) / 1e9));
        } catch (IOException ex) {
            fail(ex.getMessage());
        }
    }

    void abort() {
        if (pipe != null) pipe.close();
        if (state != State.DONE) { error = "cancelled"; state = State.FAILED; }
    }

    String status() {
        switch (state) {
            case MIXING_AUDIO: return "Exporting: mixing sound...";
            case RENDERING: return String.format("Exporting: frame %d / %d", frame, timeline == null ? 0 : timeline.frameCount());
            case ENCODING: return "Exporting: finishing video...";
            case DONE: return "Exported " + output.getFileName();
            default: return "Export failed: " + error;
        }
    }
}
