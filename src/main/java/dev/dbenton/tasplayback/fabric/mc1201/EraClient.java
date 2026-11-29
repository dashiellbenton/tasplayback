package dev.dbenton.tasplayback.fabric.mc1201;

/** Entry point of the 1.20.1 implementation, looked up reflectively by the common bootstrap. */
public final class EraClient {
    private EraClient() {}

    public static void init() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> TaspClient.get().onShutdown(), "TASPlayback-Shutdown"));
    }
}
