package local.plaincraft.integratedgpu;

import java.lang.reflect.Method;
import java.util.function.Predicate;

record OpenCLPolicy(Mode mode, Predicate<String> lowEndGpu) {
    enum Mode { AUTO, GPU, CPU, DEFAULT }

    static final OpenCLPolicy CURRENT = detect();

    private static OpenCLPolicy detect() {
        try {
            Class<?> bridge = Class.forName("local.plaincraftautotune.HardwareCompatibility");
            String policy = (String) bridge.getMethod("openclPolicy").invoke(null);
            Mode mode = switch (policy) {
                case "auto" -> Mode.AUTO;
                case "gpu" -> Mode.GPU;
                case "default" -> Mode.DEFAULT;
                default -> Mode.CPU;
            };
            if (mode == Mode.AUTO) {
                Method lowEnd = bridge.getMethod("isLowEndGpu", String.class);
                return new OpenCLPolicy(mode, name -> isLowEnd(lowEnd, name));
            }
            return new OpenCLPolicy(mode, name -> false);
        } catch (ClassNotFoundException missing) {
            // Older packs may not have AutoTune. Still check actual device memory and type.
            return new OpenCLPolicy(Mode.AUTO, name -> false);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            System.err.println("[PlainCraft OpenCL GPU Selector] AutoTune unavailable, using CPU: " + failure);
            return new OpenCLPolicy(Mode.CPU, name -> true);
        }
    }

    private static boolean isLowEnd(Method method, String name) {
        try {
            return (boolean) method.invoke(null, name);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            System.err.println("[PlainCraft OpenCL GPU Selector] Cannot classify " + name + ": " + failure);
            return true;
        }
    }

    boolean accepts(IntegratedGpuPolicy.DeviceProfile profile) {
        if (mode == Mode.CPU || profile.virtualOrSoftware()) {
            return false;
        }
        return mode != Mode.AUTO || (!profile.integrated()
                && profile.memoryMiB() > 3072
                && !lowEndGpu.test(profile.name()));
    }
}
