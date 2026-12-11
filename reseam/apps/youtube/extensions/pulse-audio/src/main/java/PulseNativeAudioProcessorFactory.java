import android.util.Log;
import app.ytpulse.settings.PulseSettings;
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
        if (builder == null) {
            return;
        }
        // When PULSE is disabled, keep Media3's processor chain completely untouched.
        try {
            if (!PulseSettings.engineEnabled.getValue() || !PulseSettings.nativeEngineEnabled.getValue()) {
                Log.i(TAG, "Native processor skipped: PULSE engine disabled");
                return;
            }
        } catch (Throwable settingsError) {
            Log.w(TAG, "Could not read PULSE engine state; leaving native processor out", settingsError);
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

            Log.i(TAG, "Factory entered: rawProcessors=" + length
                + " inferredCustom=" + customCount);

            Class<?> processorClass = Class.forName("PulseNativeAudioProcessor", true, loader);
            for (int i = 0; i < customCount; i++) {
                Object item = Array.get(existingArray, i);
                if (item != null && processorClass.isInstance(item)) {
                    Log.i(TAG, "Processor already present at index=" + i);
                    return;
                }
            }

            // The array's runtime component type is bnq, even though the
            // containing field is declared as Object in this YouTube build.
            Class<?> componentClass = existingArray.getClass().getComponentType();
            if (componentClass == null || !componentClass.isInterface()) {
                throw new IllegalStateException("Unable to resolve runtime audio processor component type");
            }
            Object expanded = Array.newInstance(componentClass, customCount + 1);
            for (int i = 0; i < customCount; i++) {
                Array.set(expanded, i, Array.get(existingArray, i));
            }
            Object processor = processorClass.getDeclaredConstructor().newInstance();
            Array.set(expanded, customCount, processor);

            // Use the exact one-argument bnq[] constructor present in the
            // inspected YouTube 20.05.46 chain class. Never select an arbitrary
            // three-Object constructor from this heavily overloaded class.
            Constructor<?> chainConstructor = chainClass.getDeclaredConstructor(expanded.getClass());
            chainConstructor.setAccessible(true);
            Object replacement = chainConstructor.newInstance(expanded);
            chainField.set(builder, replacement);

            Log.i(TAG, "Processor injected: suppliedCount=" + (customCount + 1)
                + " preservedBuiltIns=2 total=" + (customCount + 3));
            processorClass.getMethod("ensureNativeProfileInitialized").invoke(null);
        } catch (Throwable error) {
            Throwable cause = error;
            while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
            Log.e(TAG, "Processor injection failed", error);
            // Optional injection must never break YouTube playback.
        }
    }
}