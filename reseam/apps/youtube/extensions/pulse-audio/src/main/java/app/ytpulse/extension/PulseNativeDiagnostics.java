package app.ytpulse.extension;

public final class PulseNativeDiagnostics {
    private static volatile int factoryCalls, injections, accepted, rejected;
    private static volatile long pcmBuffers, pcmFrames, activeBuffers;
    private static volatile long outputBuffers, outputBytes, eosCalls, endedChecks, endedTrue;
    private static volatile long configureCalls, flushCalls, pcmAfterEos, endedChecksAfterEos, endedTrueAfterEos;
    private static volatile int outputBytesAtEos;
    private static volatile String lastLifecycle = "startup";
    private static volatile String lastFormat = "not reached";
    private static volatile String lastPcm = "not reached";
    private static volatile String lastError = "none";

    private PulseNativeDiagnostics() {}

    public static void factoryEntered(int raw, int custom) { factoryCalls++; }
    public static void processorInjected(int count) { injections++; }
    public static void acceptedFormat(int rate, int channels, int encoding) {
        accepted++;
        configureCalls++;
        lastLifecycle = "configure(" + rate + "," + channels + "," + encoding + ")";
        lastFormat = rate + " Hz / " + channels + " ch / encoding " + encoding;
    }
    public static void rejectedFormat(String reason) {
        rejected++;
        lastFormat = "REJECTED: " + reason;
    }
    public static void pcmReceived(int bytes, int frames, boolean active) {
        pcmBuffers++;
        if (eosCalls > 0) { pcmAfterEos++; lastLifecycle = "PCM after EOS"; }
        pcmFrames += frames;
        lastPcm = bytes + " bytes / " + frames + " frames";
        if (active) activeBuffers++;
    }
    public static void outputBufferTaken(int bytes) {
        outputBuffers++;
        lastLifecycle = "getOutput(" + bytes + " bytes)";
        outputBytes += Math.max(0, bytes);
    }
    public static void flush(int pendingBytes) { flushCalls++; lastLifecycle = "flush(" + pendingBytes + " pending bytes)"; }
    public static void endOfStream(int pendingBytes) { eosCalls++; outputBytesAtEos = pendingBytes; lastLifecycle = "EOS(" + pendingBytes + " pending bytes)"; }
    public static void endedCheck(boolean ended, boolean inputEnded, int pendingBytes) {
        endedChecks++;
        if (ended) endedTrue++;
        if (eosCalls > 0) { endedChecksAfterEos++; if (ended) endedTrueAfterEos++; }
        lastLifecycle = "isEnded=" + ended + " inputEnded=" + inputEnded + " pending=" + pendingBytes;
    }
    public static void error(String message) {
        lastError = message == null ? "unknown" : message;
    }
    public static String snapshot() {
        return "Native DSP runtime\n"
            + "Factory calls: " + factoryCalls + " | injections: " + injections + "\n"
            + "Formats accepted/rejected: " + accepted + "/" + rejected + "\n"
            + "Last format: " + lastFormat + "\n"
            + "PCM buffers: " + pcmBuffers + " | frames: " + pcmFrames + "\n"
            + "Active DSP buffers: " + activeBuffers + "\n"
            + "Output buffers/bytes: " + outputBuffers + "/" + outputBytes + "\n"
            + "EOS calls: " + eosCalls + " | ended checks/true: " + endedChecks + "/" + endedTrue + "\n"
            + "After EOS: checks/true=" + endedChecksAfterEos + "/" + endedTrueAfterEos + " | PCM=" + pcmAfterEos + " | flush=" + flushCalls + " | configure=" + configureCalls + "\n"
            + "Output pending at EOS: " + outputBytesAtEos + " bytes\n"
            + "Last lifecycle: " + lastLifecycle + "\n"
            + "Last PCM: " + lastPcm + "\n"
            + "Last error: " + lastError;
    }
}
