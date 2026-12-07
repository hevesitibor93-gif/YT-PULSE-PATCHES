import android.util.Log;
import java.lang.reflect.Field;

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
            // Do not rely on obfuscated field names: RVX patching can change them.
            Field chainField = null;
            for (Field field : builder.getClass().getDeclaredFields()) {
                if (field.getType() == Layw.class) {
                    chainField = field;
                    break;
                }
            }
            if (chainField == null) {
                throw new NoSuchFieldException("No AudioProcessor-chain field of type Layw in "
                    + builder.getClass().getName());
            }
            chainField.setAccessible(true);
            Layw current = (Layw) chainField.get(builder);

            bnq[] all = new bnq[0];
            if (current != null) {
                Field processorsField = null;
                for (Field field : current.getClass().getDeclaredFields()) {
                    Class<?> type = field.getType();
                    if (type.isArray() && bnq.class.isAssignableFrom(type.getComponentType())) {
                        processorsField = field;
                        break;
                    }
                }
                if (processorsField == null) {
                    throw new NoSuchFieldException("No AudioProcessor[] field in Layw");
                }
                processorsField.setAccessible(true);
                Object value = processorsField.get(current);
                if (value instanceof bnq[]) all = (bnq[]) value;
            }

            // Layw appends its two built-in processors after caller-supplied processors.
            int customCount = Math.max(0, all.length - 2);
            app.ytpulse.extension.PulseNativeDiagnostics.factoryEntered(all.length, customCount);
            Log.i(TAG, "Factory entered: rawProcessors=" + all.length
                + " inferredCustom=" + customCount);

            for (int i = 0; i < customCount; i++) {
                if (all[i] instanceof PulseNativeAudioProcessor) {
                    Log.i(TAG, "Processor already present at index=" + i);
                    return;
                }
            }

            bnq[] expanded = new bnq[customCount + 1];
            if (customCount > 0) System.arraycopy(all, 0, expanded, 0, customCount);
            expanded[customCount] = new PulseNativeAudioProcessor();

            chainField.set(builder, new Layw(expanded));
            app.ytpulse.extension.PulseNativeDiagnostics.processorInjected(expanded.length);
            Log.i(TAG, "Processor injected: suppliedCount=" + expanded.length
                + " expectedTotalWithBuiltIns=" + (expanded.length + 2));
            PulseNativeAudioProcessor.ensureNativeProfileInitialized();
        } catch (Throwable error) {
            app.ytpulse.extension.PulseNativeDiagnostics.error("factory: " + error.toString());
            Log.e(TAG, "Processor injection failed", error);
            // A failed optional PULSE injection must never break YouTube playback.
        }
    }
}