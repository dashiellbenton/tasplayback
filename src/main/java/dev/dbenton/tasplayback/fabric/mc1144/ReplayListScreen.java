package dev.dbenton.tasplayback.fabric.mc1144;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Lists recordings in {@code .minecraft/tasplayback/recordings}; plays one, or exports it as a 60 fps video. */
public final class ReplayListScreen extends Screen {
    private final Screen parent;

    public ReplayListScreen(Screen parent) {
        super(new net.minecraft.network.chat.TextComponent("TAS Replays"));
        this.parent = parent;
    }

    @Override protected void init() {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(TaspClient.get().recordingsDir())) {
            s.filter(p -> p.toString().endsWith(".tasp")).forEach(files::add);
        } catch (IOException ignored) {
        }
        files.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
        int y = 32;
        for (Path p : files.subList(0, Math.min(files.size(), (height - 64) / 24))) {
            addButton(new Button(width / 2 - 150, y, 236, 20, p.getFileName().toString(), b -> TaspClient.get().startReplay(p, ReplaySession.Mode.REALTIME)));
            addButton(new Button(width / 2 + 90, y, 60, 20, "Export", b -> TaspClient.get().startExport(p, Integer.getInteger("tasplayback.exportFps", 60))));
            y += 24;
        }
        addButton(new Button(width / 2 - 50, height - 28, 100, 20, "Back", b -> onClose()));
    }

    @Override public void render(int mx, int my, float pt) {
        renderBackground();
        super.render(mx, my, pt);
        drawCenteredString(font, title.getColoredString(), width / 2, 12, 0xFFFFFFFF);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
