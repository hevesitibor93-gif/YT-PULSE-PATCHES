import android.util.Log;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/**
 * Adds PULSE to YouTube's processor chain using reflection only.
 * No obfuscated YouTube classes are part of this method's Java signature.
 */
public final class PulseNativeAudioProcessorFactory {
    private static final String TAG = "YTPULSE_NATIVE";
    private PulseNativeAudioProcessorFactory() {}

    public static void configure(Object builder) {
        app.ytpulse.extension.PulseNativeDiagnostics.factoryEntered(0, 0);
        if (builder == null) {
            app.ytpulse.extension.PulseNativeDiagnostics.error("AudioSink builder was null");
            return;
        }
        try {
            ClassLoader loader = builder.getClass().getClassLoader();

            // The inspected YouTube 20.05.46 builder uses field g. Prefer its
            // runtime name, then fall back to the Layw type name without linking it.
            Field chainField;
            try {
                chainField = builder.getClass().getDeclaredField("g");
            } catch (NoSuchFieldException missingObfuscatedName) {
                chainField = null;
                for (Field field : builder.getClass().getDeclaredFields()) {
                    if ("Layw".equals(field.getType().getName())) {
                        chainField = field;
                        break;
                    }
                }
                if (chainField == null) throw missingObfuscatedName;
            }
            chainField.setAccessible(true);
            Object current = chainField.get(builder);
            Class<?> chainClass = chainField.getType();

            Field processorsField = null;
            if (current != null) {
                // In YouTube 20.05.46, ayw stores its processor array in
                // field b declared as Object, so inspect runtime values rather
                // than the declared field type.
                for (Field field : current.getClass().getDeclaredFields()) {
                    field.setAccessible(true);
                    Object value = field.get(current);
                    if (value != null && value.getClass().isArray()
                            && value.getClass().getComponentType() != null
                            && "bnq".equals(value.getClass().getComponentType().getName())) {
                        processorsField = field;
                        break;
                    }
                }
            }
            if (processorsField == null) {
                throw new NoSuchFieldException("No runtime bnq[] processor value found in "
                    + chainClass.getName());
            }
            processorsField.setAccessible(true);
            Object existingArray = current == null ? null : processorsField.get(current);
            int length = existingArray == null ? 0 : Array.getLength(existingArray);
            if (existingArray == null || length < 2) {
                throw new IllegalStateException(
                    "Expected Media3 custom processors followed by its two built-in processors; found "
                    + length);
            }
            int customCount = length - 2;
            Object silenceSkippingProcessor = Array.get(existingArray, length - 2);
            Object sonicProcessor = Array.get(existingArray, length - 1);

            Log.i(TAG, "Factory entered: rawProcessors=" + length
                + " inferredCustom=" + customCount
                + " preservingBuiltIns=true");

            Class<?> processorClass = Class.forName("PulseNativeAudioProcessor", true, loader);
            if (existingArray != null) {
                for (int i = 0; i < customCount; i++) {
                    Object item = Array.get(existingArray, i);
                    if (item != null && processorClass.isInstance(item)) {
                        Log.i(TAG, "Processor already present at index=" + i);
                        return;
                    }
                }
            }

            // The field is declared as Object in ayw, but its runtime value is bnq[].
            // Field.getType().getComponentType() is therefore null; use the actual array class.
            Class<?> componentClass = existingArray != null
                ? existingArray.getClass().getComponentType()
                : processorsField.getType().getComponentType();
            if (componentClass == null || !componentClass.isInterface()) {
                throw new IllegalStateException("Unable to resolve runtime audio processor component type");
            }
            Object expanded = Array.newInstance(componentClass, customCount + 1);
            for (int i = 0; i < customCount; i++) {
                Array.set(expanded, i, Array.get(existingArray, i));
            }
            Object processor = processorClass.getDeclaredConstructor().newInstance();
            Array.set(expanded, customCount, processor);

            // Preserve the exact existing built-in instances. The one-argument
            // DefaultAudioProcessorChain constructor creates fresh silence-skip
            // and Sonic processors, which can disturb the player's EOS/clock state.
            Object replacement = null;
            for (Constructor<?> candidate : chainClass.getDeclaredConstructors()) {
                Class<?>[] parameters = candidate.getParameterTypes();
                if (parameters.length == 3
                        && parameters[0].isInstance(expanded)
                        && parameters[1].isInstance(silenceSkippingProcessor)
                        && parameters[2].isInstance(sonicProcessor)) {
                    candidate.setAccessible(true);
                    replacement = candidate.newInstance(
                        expanded, silenceSkippingProcessor, sonicProcessor);
                    break;
                }
            }
            if (replacement == null) {
                throw new NoSuchMethodException(
                    "No three-argument chain constructor found to preserve existing built-ins");
            }
            chainField.set(builder, replacement);

            app.ytpulse.extension.PulseNativeDiagnostics.processorInjected(customCount + 1);
            Log.i(TAG, "Processor injected: suppliedCount=" + (customCount + 1)
                + " preservedBuiltIns=2 total=" + (customCount + 3));
            processorClass.getMethod("ensureNativeProfileInitialized").invoke(null);
        } catch (Throwable error) {
            Throwable cause = error;
            while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
            app.ytpulse.extension.PulseNativeDiagnostics.error(
                "factory: " + error.toString() + (cause != error ? " | root: " + cause.toString() : ""));
            Log.e(TAG, "Processor injection failed", error);
            // Optional injection must never break YouTube playback.
        }
    }
}