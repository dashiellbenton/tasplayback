package dev.dbenton.tasplayback.fabric.mc263;

import dev.dbenton.tasplayback.core.frame.FrameRecord;
import dev.dbenton.tasplayback.fabric.mc263.mixin.CameraInvoker;
import dev.dbenton.tasplayback.fabric.mc263.mixin.MouseHandlerAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;

/** Small static entry points for mixins that need package-private state. */
public final class TaspHooks {
    private TaspHooks() {}

    public static void overlay(GuiGraphicsExtractor g) {
        Overlay.render(Minecraft.getInstance(), g);
    }

    public static void overrideCamera(Camera camera) {
        ReplaySession r = TaspClient.get().replay();
        if (r == null || r.current == null) return;
        FrameRecord f = r.current;
        CameraInvoker inv = (CameraInvoker) camera;
        inv.tasp$setRotation(f.yaw, f.pitch);
        inv.tasp$setPosition(f.eyeX, f.eyeY, f.eyeZ);
    }

    /** Wall-clock milliseconds for UI animations: the recorded frame's capture time during replay. */
    public static long uiMillis(long vanilla) {
        ReplaySession r = TaspClient.get().replay();
        if (r == null || r.current == null || r.current.wallNanos == 0) return vanilla;
        return r.current.wallNanos / 1_000_000L;
    }

    // ------------------------------------------------------------------ sound (SoundEngineEraMixin)

    public static void soundPlay(SoundInstance instance, Sound sound, float volume, float pitch) {
        RecordingSession r = TaspClient.get().recording();
        if (r != null) r.onSoundPlay(Minecraft.getInstance(), instance, sound, volume, pitch);
    }

    public static void soundUpdate(TickableSoundInstance instance, float volume, float pitch) {
        RecordingSession r = TaspClient.get().recording();
        if (r != null) r.onSoundUpdate(Minecraft.getInstance(), instance, volume, pitch);
    }

    public static void soundStop(SoundInstance instance) {
        RecordingSession r = TaspClient.get().recording();
        if (r != null) r.onSoundStop(Minecraft.getInstance(), instance);
    }

    public static void soundStopAll() {
        RecordingSession r = TaspClient.get().recording();
        if (r != null) r.onSoundStopAll(Minecraft.getInstance());
    }

    /** During replay only the recorded sounds play; the replayed world's own sounds are noted and dropped. */
    public static boolean suppressSound(SoundInstance instance) {
        ReplaySession r = TaspClient.get().replay();
        if (r == null || instance instanceof ReplaySound) return false;
        r.sounds.onLiveSound(instance);
        return true;
    }

    static void applyMouse(Minecraft mc, FrameRecord f) {
        MouseHandlerAccessor m = (MouseHandlerAccessor) mc.mouseHandler;
        double sx = f.windowW > 0 ? (double) mc.getWindow().getScreenWidth() / f.windowW : 1;
        double sy = f.windowH > 0 ? (double) mc.getWindow().getScreenHeight() / f.windowH : 1;
        m.tasp$setX(f.mouseX * sx);
        m.tasp$setY(f.mouseY * sy);
    }
}
