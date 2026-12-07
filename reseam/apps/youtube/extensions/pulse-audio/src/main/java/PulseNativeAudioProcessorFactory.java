/** Adds the PULSE processor without removing any existing custom processors. */
public final class PulseNativeAudioProcessorFactory {
    private PulseNativeAudioProcessorFactory() {}

    public static void configure(cbm builder) {
        if (builder == null) return;
        try {
            Layw current = builder.g;
            bnq[] all = current != null && current.b instanceof bnq[]
                ? (bnq[]) current.b
                : new bnq[0];

            // Layw appends its two built-in processors after the caller-supplied array.
            int customCount = Math.max(0, all.length - 2);
            for (int i = 0; i < customCount; i++) {
                if (all[i] instanceof PulseNativeAudioProcessor) return;
            }

            bnq[] expanded = new bnq[customCount + 1];
            if (customCount > 0) {
                System.arraycopy(all, 0, expanded, 0, customCount);
            }
            expanded[customCount] = new PulseNativeAudioProcessor();
            builder.g = new Layw(expanded);
            PulseNativeAudioProcessor.ensureNativeProfileInitialized();
        } catch (Throwable ignored) {
            // A failed optional PULSE injection must never break YouTube playback.
        }
    }
}