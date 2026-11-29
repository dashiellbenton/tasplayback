package dev.dbenton.tasplayback.fabric.mc1144;

/** Entry point of the 1.14.4 implementation, looked up reflectively by the common bootstrap. */
public final class EraClient {
    private EraClient() {}

    public static void init() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> TaspClient.get().onShutdown(), "TASPlayback-Shutdown"));
    }
}
