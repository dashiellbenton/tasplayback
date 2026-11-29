package dev.dbenton.tasplayback.fabric.mc263;

/** Entry point of the 26.3 implementation, looked up reflectively by the common bootstrap. */
public final class EraClient {
    private EraClient() {}

    public static void init() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> TaspClient.get().onShutdown(), "TASPlayback-Shutdown"));
    }
}
