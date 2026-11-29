package dev.dbenton.tasplayback.core.export;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FramePipeTest {
    @Test
    @EnabledOnOs({ OS.LINUX, OS.MAC })
    void framesArriveInOrderAndComplete(@TempDir Path dir) throws IOException {
        Path out = dir.resolve("frames.bin");
        FramePipe p = FramePipe.start(Arrays.asList("sh", "-c", "cat > '" + out + "'"), 2);
        for (int i = 0; i < 50; i++) {
            byte[] f = new byte[1000];
            Arrays.fill(f, (byte) i);
            p.write(f);
        }
        assertEquals(0, p.finish());
        byte[] all = Files.readAllBytes(out);
        assertEquals(50_000, all.length);
        for (int i = 0; i < 50; i++) assertEquals((byte) i, all[i * 1000 + 999]);
        assertEquals(50, p.framesWritten());
    }

    @Test
    @EnabledOnOs({ OS.LINUX, OS.MAC })
    void encoderThatExitsEarlyIsReported() throws IOException {
        FramePipe p = FramePipe.start(Arrays.asList("sh", "-c", "echo broken >&2; exit 3"), 1);
        IOException e = assertThrows(IOException.class, () -> {
            for (int i = 0; i < 1000; i++) p.write(new byte[1 << 16]);
            p.finish();
        });
        assertTrue(e.getMessage().contains("broken") || e.getMessage().contains("exit"), e.getMessage());
        p.close();
    }

    @Test
    void timelineCoversTheDurationInclusive() {
        ExportTimeline t = new ExportTimeline(60, 1, 2.0);
        assertEquals(121, t.frameCount());
        assertEquals(2.0, t.timeOf(120), 1e-12);
        assertEquals(1, new ExportTimeline(30, 1, 0).frameCount());
        assertEquals(30, new ExportTimeline(30000, 1001, 1.0).frameCount()); // 29.97 fps: frame 30 (1.001 s) is past the end
    }
}
