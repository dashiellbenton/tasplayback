package dev.dbenton.tasplayback.fabric.mc1144;

import dev.dbenton.tasplayback.core.frame.FrameRecord;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.gui.GuiComponent;

/**
 * Draws on top of the GUI: during replay, the recorded mouse cursor (the OS cursor never appears in the
 * framebuffer) and the replay status line; while recording, a small REC indicator.
 */
final class Overlay {
    /**
     * The cursor image as ARGB pixels, read from the mod jar: without Fabric API, mod assets never reach the
     * resource manager, so it cannot be a GUI-atlas sprite.
     */
    private static final int[] CURSOR = loadCursor();
    private static final boolean SYNC_TEST = Boolean.getBoolean("tasplayback.exportSyncTest");
    private static final boolean SHOW_CURSOR = !Boolean.getBoolean("tasplayback.noCursor");

    private Overlay() {}

    private static int[] loadCursor() {
        try (java.io.InputStream in = Overlay.class.getResourceAsStream("/assets/tasplayback/textures/gui/sprites/cursor.png")) {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(in);
            int[] px = new int[16 * 16];
            for (int y = 0; y < 16 && y < img.getHeight(); y++) {
                for (int x = 0; x < 16 && x < img.getWidth(); x++) px[y * 16 + x] = img.getRGB(x, y);
            }
            return px;
        } catch (java.io.IOException | RuntimeException e) {
            dev.dbenton.tasplayback.fabric.TASPlaybackFabric.LOGGER.warn("cursor image missing", e);
            return new int[0];
        }
    }

    static void render(Minecraft mc) {
        TaspClient c = TaspClient.get();
        ReplaySession r = c.replay();
        if (r != null) {
            if (SYNC_TEST && r.mode == ReplaySession.Mode.EXPORT && c.video() != null) {
                // A/V sync test: a white frame wherever a recorded sound starts within this output frame
                double t = r.outputTime();
                if (r.soundStartsIn(t - c.video().frameSeconds(), t)) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translatef(0f, 0f, 500f); // above tooltips (no GUI strata before 1.21.6)
                    GuiComponent.fill(0, 0, mc.window.getGuiScaledWidth(), mc.window.getGuiScaledHeight(), 0xFFFFFFFF);
                    GlStateManager.popMatrix();
                }
            }
            FrameRecord f = r.current;
            if (f != null && SHOW_CURSOR && (f.flags & FrameRecord.FLAG_MOUSE_GRABBED) == 0) {
                double scale = mc.window.getGuiScale();
                // map recorded window coordinates onto the current window (exact when sizes match)
                double sx = f.windowW > 0 ? (double) mc.window.getScreenWidth() / f.windowW : 1;
                double sy = f.windowH > 0 ? (double) mc.window.getScreenHeight() / f.windowH : 1;
                double px = f.mouseX * sx * mc.window.getWidth() / Math.max(1, mc.window.getScreenWidth());
                double py = f.mouseY * sy * mc.window.getHeight() / Math.max(1, mc.window.getScreenHeight());
                GlStateManager.pushMatrix();
                GlStateManager.translatef((float) (px / scale), (float) (py / scale), 500);
                GlStateManager.scalef((float) (1.0 / scale), (float) (1.0 / scale), 1f);
                for (int i = 0; i < CURSOR.length; i++) {
                    if ((CURSOR[i] >>> 24) != 0) GuiComponent.fill(i % 16, i / 16, i % 16 + 1, i / 16 + 1, CURSOR[i]);
                }
                GlStateManager.popMatrix();
            }
            if (!Boolean.getBoolean("tasplayback.cleanOutput") && r.mode != ReplaySession.Mode.EXPORT) {
                mc.font.drawShadow(r.status(), 4, mc.window.getGuiScaledHeight() - 12, 0xFFFFFFFF);
            }
        } else if (c.recordingIndicator() && !Boolean.getBoolean("tasplayback.cleanOutput")) {
            mc.font.drawShadow(c.isArmedOnly() ? "REC armed" : "● REC", 4, 4, c.isArmedOnly() ? 0xFFFFAA00 : 0xFFFF3030);
        }
    }
}
