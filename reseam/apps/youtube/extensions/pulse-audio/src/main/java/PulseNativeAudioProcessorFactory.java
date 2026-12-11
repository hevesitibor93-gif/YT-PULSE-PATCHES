import android.util.Log;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/** Injects PULSE into the verified YouTube 21.45.90 Media3 processor chain. */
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

            // Verified in 21.45.90 smali: dul.f is dun; dun.a is dec[];
            // dun.b and dun.c are the two built-in processors appended by its constructor.
            Field chainField = builder.getClass().getDeclaredField("f");
            chainField.setAccessible(true);
            Object chain = chainField.get(builder);
            if (chain == null) throw new IllegalStateException("dul.f processor chain is null");

            Class<?> chainClass = chain.getClass();
            Field processorsField = chainClass.getDeclaredField("a");
            Field builtInOneField = chainClass.getDeclaredField("b");
            Field builtInTwoField = chainClass.getDeclaredField("c");
            processorsField.setAccessible(true);
            builtInOneField.setAccessible(true);
            builtInTwoField.setAccessible(true);

            Object existingArray = processorsField.get(chain);
            if (existingArray == null || !existingArray.getClass().isArray()) {
                throw new IllegalStateException("dun.a is not a processor array");
            }
            int length = Array.getLength(existingArray);
            if (length < 2) throw new IllegalStateException("Expected two built-in processors; found " + length);
            int customCount = length - 2;

            Class<?> processorClass = Class.forName("PulseNativeAudioProcessor", true, loader);
            for (int i = 0; i < customCount; i++) {
                Object item = Array.get(existingArray, i);
                if (item != null && processorClass.isInstance(item)) {
                    Log.i(TAG, "Native processor already present at index=" + i);
                    return;
                }
            }

            Class<?> componentClass = existingArray.getClass().getComponentType();
            if (componentClass == null || !"dec".equals(componentClass.getName())) {
                throw new IllegalStateException("Unexpected processor interface: " + componentClass);
            }

            // Rebuild only the custom portion, then let dun's verified constructor
            // append the original built-ins in their original order.
            Object expandedCustom = Array.newInstance(componentClass, customCount + 1);
            for (int i = 0; i < customCount; i++) {
                Array.set(expandedCustom, i, Array.get(existingArray, i));
            }
            Object processor = processorClass.getDeclaredConstructor().newInstance();
            Array.set(expandedCustom, customCount, processor);

            Constructor<?> constructor = chainClass.getDeclaredConstructor(
                expandedCustom.getClass(),
                builtInOneField.getType(),
                builtInTwoField.getType()
            );
            constructor.setAccessible(true);
            Object replacement = constructor.newInstance(
                expandedCustom,
                builtInOneField.get(chain),
                builtInTwoField.get(chain)
            );
            chainField.set(builder, replacement);

            app.ytpulse.extension.PulseNativeDiagnostics.processorInjected(customCount + 1);
            Log.i(TAG, "21.45.90 processor injected: custom=" + (customCount + 1)
                + " originalBuiltInsPreserved=2 total=" + (customCount + 3));
            processorClass.getMethod("ensureNativeProfileInitialized").invoke(null);
        } catch (Throwable error) {
            Throwable cause = error;
            while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
            app.ytpulse.extension.PulseNativeDiagnostics.error(
                "factory: " + error.toString() + (cause != error ? " | root: " + cause.toString() : "")
            );
            Log.e(TAG, "Native processor injection failed; original chain preserved", error);
        }
    }
}
