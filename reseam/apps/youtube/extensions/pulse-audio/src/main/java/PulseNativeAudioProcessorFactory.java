import android.util.Log;

/** Adds the PULSE processor without removing any existing custom processors. */
public final class PulseNativeAudioProcessorFactory {
    private static final String TAG = "YTPULSE_NATIVE";
    private PulseNativeAudioProcessorFactory() {}

    public static void configure(cbm builder) {
        if (builder == null) {
            app.ytpulse.extension.PulseNativeDiagnostics.error("AudioSink builder was null");
            return;
        }
        try {
            Layw current = builder.g;
            bnq[] all = current != null && current.b instanceof bnq[]
                ? (bnq[]) current.b
                : new bnq[0];

            // Layw appends its two built-in processors after the caller-supplied array.
            int customCount = Math.max(0, all.length - 2);
            app.ytpulse.extension.PulseNativeDiagnostics.factoryEntered(all.length, customCount);
            Log.i(TAG, "Factory entered: rawProcessors=" + all.length + " inferredCustom=" + customCount);
            for (int i = 0; i < customCount; i++) {
                if (all[i] instanceof PulseNativeAudioProcessor) {
                    Log.i(TAG, "Processor already present at index=" + i);
                    return;
                }
            }

            bnq[] expanded = new bnq[customCount + 1];
            if (customCount > 0) {
                System.arraycopy(all, 0, expanded, 0, customCount);
            }
            expanded[customCount] = new PulseNativeAudioProcessor();
            builder.g = new Layw(expanded);
            app.ytpulse.extension.PulseNativeDiagnostics.processorInjected(expanded.length);
            Log.i(TAG, "Processor injected: suppliedCount=" + expanded.length + " expectedTotalWithBuiltIns=" + (expanded.length + 2));
            PulseNativeAudioProcessor.ensureNativeProfileInitialized();
        } catch (Throwable error) {
            app.ytpulse.extension.PulseNativeDiagnostics.error("factory: " + error.toString());
            Log.e(TAG, "Processor injection failed", error);
            // A failed optional PULSE injection must never break YouTube playback.
        }
    }
}