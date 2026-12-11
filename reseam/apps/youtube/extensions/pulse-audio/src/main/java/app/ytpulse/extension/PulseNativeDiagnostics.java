package app.ytpulse.extension;

import app.ytpulse.settings.PulseSettings;

public final class PulseNativeDiagnostics {
    private static volatile int factoryCalls, injections, accepted, rejected, audioSessionId;
    private static volatile boolean androidEffectsActive;
    private static volatile long pcmBuffers, pcmFrames, processedBuffers, passthroughBuffers, failedBuffers;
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
        lastPcm = bytes + " bytes / " + frames + " frames; native requested=" + active;
    }
    public static void audioSessionChanged(int id) { audioSessionId = id; }
    public static void androidEffectsState(boolean active) { androidEffectsActive = active; }
    public static void pcmProcessed() { processedBuffers++; }
    public static void pcmPassthrough() { passthroughBuffers++; }
    public static void pcmFailed(String message) {
        failedBuffers++;
        lastError = message == null ? "unknown" : message;
    }
    public static void error(String message) {
        lastError = message == null ? "unknown" : message;
    }
    public static String snapshot() {
        return "PULSE DSP állapot\n"
            + "AudioSink hook elérte: " + (factoryCalls > 0 ? "IGEN" : "NEM") + " (" + factoryCalls + ")\n"
            + "Natív processzor bekötve: " + (injections > 0 ? "IGEN" : "NEM") + " (" + injections + ")\n"
            + "PULSE motor: " + (PulseSettings.engineEnabled.getValue() ? "BE" : "KI") + "\n"
            + "Natív DSP kapcsoló: " + (PulseSettings.nativeEngineEnabled.getValue() ? "BE" : "KI") + "\n"
            + "Natív profil inicializálva: " + (PulseSettings.nativeProfileInitialized.getValue() ? "IGEN" : "NEM") + "\n"
            + "AudioTrack session ID: " + audioSessionId + "\n"
            + "Android PULSE effektek aktívak: " + (androidEffectsActive ? "IGEN" : "NEM") + "\n"
            + "DSP aktiválási várakozás: " + PulseNativeProfile.activationDelayRemainingMs() + " ms\n"
            + "Hangformátum elfogadva/elutasítva: " + accepted + "/" + rejected + "\n"
            + "Utolsó formátum: " + lastFormat + "\n"
            + "PCM blokkok: " + pcmBuffers + " | minták: " + pcmFrames + "\n"
            + "Sikeresen feldolgozott natív blokkok: " + processedBuffers + "\n"
            + "Átengedett blokkok: " + passthroughBuffers + "\n"
            + "Hibás DSP blokkok: " + failedBuffers + "\n"
            + "Utolsó PCM: " + lastPcm + "\n"
            + "Utolsó hiba: " + lastError;
    }
}
