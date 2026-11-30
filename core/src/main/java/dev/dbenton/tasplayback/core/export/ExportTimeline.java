package dev.dbenton.tasplayback.core.export;

/**
 * Output frames of a video export: frame {@code n} shows output time {@code n × fpsDen / fpsNum} of the
 * playback clock, from 0 up to and including the clock's duration.
 */
public final class ExportTimeline {
    public final int fpsNum, fpsDen;
    public final double duration;

    public ExportTimeline(int fpsNum, int fpsDen, double duration) {
        if (fpsNum <= 0 || fpsDen <= 0) throw new IllegalArgumentException("fps must be positive");
        if (!(duration >= 0)) throw new IllegalArgumentException("duration must be >= 0");
        this.fpsNum = fpsNum;
        this.fpsDen = fpsDen;
        this.duration = duration;
    }

    /** Number of output frames: every frame time up to the duration (a 1 µs tolerance absorbs float error). */
    public long frameCount() { return (long) Math.floor(duration * fpsNum / fpsDen + 1e-6) + 1; }

    public double timeOf(long frame) { return frame * (double) fpsDen / fpsNum; }
}
