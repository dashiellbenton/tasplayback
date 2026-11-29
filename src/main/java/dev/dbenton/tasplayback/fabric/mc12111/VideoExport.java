package dev.dbenton.tasplayback.fabric.mc12111;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.dbenton.tasplayback.core.export.ExportTimeline;
import dev.dbenton.tasplayback.core.export.FfmpegCommand;
import dev.dbenton.tasplayback.core.export.FramePipe;
import dev.dbenton.tasplayback.fabric.TASPlaybackFabric;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Video export (PLAN.md §6.5): the replay is stepped to output frame {@code n} at time {@code n / fps} of the
 * playback clock, each rendered frame is read back from the GPU asynchronously (a texture-to-buffer copy, so
 * later frames cannot change it) and piped as raw RGBA into ffmpeg, which muxes the offline sound mix.
 *
 * <p>The sound mix is rendered first on a worker thread; frames start once it is ready. Output size is the
 * framebuffer size at the first frame (rounded down to even numbers for yuv420p).
 */
final class VideoExport {
    enum State { MIXING_AUDIO, RENDERING, ENCODING, DONE, FAILED }

    final Path recording, output;
    private final Path wav;
    private final int fpsNum, fpsDen;
    private volatile State state = State.MIXING_AUDIO;
    private volatile String error;
    private ExportTimeline timeline;
    private FramePipe pipe;
    private int width, height;
    private long frame;
    private boolean advanced;
    private int pending;
    private long startNanos;

    private VideoExport(Path recording, int fpsNum, int fpsDen) {
        String name = recording.getFileName().toString().replaceFirst("\\.tasp$", "");
        this.recording = recording;
        this.output = recording.resolveSibling(name + ".mp4");
        this.wav = recording.resolveSibling(name + ".wav");
        this.fpsNum = fpsNum;
        this.fpsDen = fpsDen;
    }

    static VideoExport start(Minecraft mc, Path recording, int fps) {
        VideoExport e = new VideoExport(recording, fps, 1);
        Thread t = new Thread(() -> {
            try {
                SoundExport.export(mc, recording, false);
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
    double frameSeconds() { return fpsDen / (double) fpsNum; }
    String error() { return error; }
    boolean rendering() { return state == State.RENDERING; }

    private void fail(String msg) {
        error = msg;
        state = State.FAILED;
        TASPlaybackFabric.LOGGER.error("Video export: {}", msg);
        if (pipe != null) pipe.close();
    }

    /** Output time of the frame to render next (called before the replay advances). */
    double nextTime(double duration) {
        if (timeline == null) timeline = new ExportTimeline(fpsNum, fpsDen, duration);
        advanced = true;
        return timeline.timeOf(frame);
    }

    /** Called after a frame was rendered at {@link #nextTime}: queues its read-back. */
    void capture(Minecraft mc) {
        // only a frame the replay was advanced to (the sound mix may finish between the advance and the render)
        if (state != State.RENDERING || !advanced) return;
        advanced = false;
        RenderTarget target = mc.getMainRenderTarget();
        GpuTexture tex = target.getColorTexture();
        if (tex == null) return;
        if (pipe == null && !openPipe(target.width & ~1, target.height & ~1)) return;
        int srcW = target.width, srcH = target.height, px = tex.getFormat().pixelSize();
        if (px != 4) { fail("unsupported framebuffer format " + tex.getFormat()); return; }
        GpuBuffer buf = RenderSystem.getDevice().createBuffer(() -> "TASPlayback export frame", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
                (long) srcW * srcH * px);
        CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
        pending++;
        enc.copyTextureToBuffer(tex, buf, 0L, () -> {
            try (GpuBuffer.MappedView view = enc.mapBuffer(buf, true, false)) {
                if (state == State.RENDERING || state == State.ENCODING) pipe.write(crop(view.data(), srcW, srcH));
            } catch (IOException | RuntimeException ex) {
                fail("writing frame failed: " + ex.getMessage());
            } finally {
                buf.close();
                pending--;
            }
        }, 0);
        frame++;
        if (frame >= timeline.frameCount()) state = State.ENCODING;
    }

    /** Rows stay bottom-up (ffmpeg flips them); a window resized mid-export is cropped or padded with black. */
    private byte[] crop(ByteBuffer src, int srcW, int srcH) {
        byte[] out = new byte[width * height * 4];
        int w = Math.min(width, srcW), rows = Math.min(height, srcH);
        for (int y = 0; y < rows; y++) {
            src.position(y * srcW * 4);
            src.get(out, y * width * 4, w * 4);
        }
        src.position(0);
        for (int i = 3; i < out.length; i += 4) out[i] = (byte) 255;
        return out;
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
            TASPlaybackFabric.LOGGER.info("Video export: {}x{} at {} fps, {} frames -> {}", w, h, fpsNum, timeline.frameCount(), output);
            return true;
        } catch (IOException | RuntimeException ex) {
            fail("cannot start ffmpeg (" + cmd.describe() + "): " + ex);
            return false;
        }
    }

    /** True once every frame is captured and read back; then {@link #finish} closes the encoder. */
    boolean readyToFinish() { return state == State.ENCODING && pending == 0; }

    /** Blocking: waits for ffmpeg. Call off the render thread. */
    void finish() {
        try {
            int code = pipe.finish();
            if (code != 0) { fail("ffmpeg exited with " + code + ": " + pipe.stderrText()); return; }
            state = State.DONE;
            TASPlaybackFabric.LOGGER.info("Video export: wrote {} ({} frames in {} s)", output, pipe.framesWritten(),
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
