package app.ytpulse.extension;

public final class PulseNativeDiagnostics {
    private static volatile int factoryCalls, injections, accepted, rejected;
    private static volatile long pcmBuffers, pcmFrames, activeBuffers;
    private static volatile String lastFormat = "not reached";
    private static volatile String lastPcm = "not reached";
    private static volatile String lastError = "none";

    private PulseNativeDiagnostics() {}

    public static void factoryEntered(int raw, int custom) { factoryCalls++; }
    public static void processorInjected(int count) { injections++; }
    public static void acceptedFormat(int rate, int channels, int encoding) {
        accepted++;
        lastFormat = rate + " Hz / " + channels + " ch / encoding " + encoding;
    }
    public static void rejectedFormat(String reason) {
        rejected++;
        lastFormat = "REJECTED: " + reason;
    }
    public static void pcmReceived(int bytes, int frames, boolean active) {
        pcmBuffers++;
        pcmFrames += frames;
        lastPcm = bytes + " bytes / " + frames + " frames";
        if (active) activeBuffers++;
    }
    public static void error(String message) {
        lastError = message == null ? "unknown" : message;
    }
    public static String snapshot() {
        return "PULSE DSP állapot\\n"
            + "AudioSink hook elérte: " + (factoryCalls > 0 ? "IGEN" : "NEM") + " (" + factoryCalls + ")\\n"
            + "Natív processzor bekötve: " + (injections > 0 ? "IGEN" : "NEM") + " (" + injections + ")\\n"
            + "Hangformátum elfogadva/elutasítva: " + accepted + "/" + rejected + "\\n"
            + "Utolsó formátum: " + lastFormat + "\\n"
            + "PCM blokkok: " + pcmBuffers + " | minták: " + pcmFrames + "\\n"
            + "Natív DSP által feldolgozott blokkok: " + activeBuffers + "\\n"
            + "Utolsó PCM: " + lastPcm + "\\n"
            + "Utolsó hiba: " + lastError;
    }
}
