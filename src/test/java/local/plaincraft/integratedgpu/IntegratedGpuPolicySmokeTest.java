package local.plaincraft.integratedgpu;

import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class IntegratedGpuPolicySmokeTest {
    private enum Reason {
        BROKEN_DRIVER_AMD_GCN,
        SLOW_AMD_AM5_IGPU_GFX1036,
        SLOW_INTEL_IGPU_ARL_S,
        RUSTICL_ENABLED_BY_DISTRO
    }

    private IntegratedGpuPolicySmokeTest() {
    }

    public static void main(String[] args) {
        LinkedHashSet<Reason> reasons = new LinkedHashSet<>(Set.of(Reason.values()));
        Set<?> filtered = IntegratedGpuPolicy.filterBlocklistReasons(reasons, OpenCLPolicy.Mode.GPU);
        if (filtered.contains(Reason.SLOW_AMD_AM5_IGPU_GFX1036)
                || filtered.contains(Reason.SLOW_INTEL_IGPU_ARL_S)) {
            throw new AssertionError("Slow integrated-GPU reasons were not removed");
        }
        if (!filtered.contains(Reason.BROKEN_DRIVER_AMD_GCN)
                || !filtered.contains(Reason.RUSTICL_ENABLED_BY_DISTRO)) {
            throw new AssertionError("Fatal or unsupported driver reasons were removed");
        }
        if (reasons.size() != 4) {
            throw new AssertionError("Input set was modified");
        }
        if (IntegratedGpuPolicy.filterBlocklistReasons(reasons, OpenCLPolicy.Mode.AUTO) != reasons) {
            throw new AssertionError("Automatic mode bypassed C2ME's integrated GPU safety checks");
        }

        IntegratedGpuPolicy.DeviceProfile integrated = profile(
                "igpu", "Intel", "Intel Iris Xe Graphics", true, false, 2048, 96, 1300);
        IntegratedGpuPolicy.DeviceProfile discrete = profile(
                "dgpu", "NVIDIA", "NVIDIA GeForce RTX 4060", false, false, 8192, 24, 2460);
        assertSelected(List.of(integrated, discrete), 1, "Discrete GPU was not preferred");

        IntegratedGpuPolicy.DeviceProfile strongerIntegrated = profile(
                "igpu2", "AMD", "AMD Radeon Graphics", true, false, 4096, 12, 2200);
        assertSelected(List.of(integrated, strongerIntegrated), 1, "Best integrated GPU was not selected");

        IntegratedGpuPolicy.DeviceProfile strongerDiscrete = profile(
                "dgpu2", "AMD", "AMD Radeon RX 7900 XTX", false, false, 24576, 96, 2500);
        assertSelected(List.of(discrete, strongerDiscrete), 1, "Best discrete GPU was not selected");

        IntegratedGpuPolicy.DeviceProfile virtual = profile(
                "virtual", "Microsoft", "Virtual Display Adapter", false, true, 16384, 128, 3000);
        assertSelected(List.of(virtual, integrated), 1, "Virtual adapter displaced integrated fallback");
        assertSelected(List.of(virtual), -1, "Virtual-only list should not select a device");
        OpenCLPolicy automatic = new OpenCLPolicy(OpenCLPolicy.Mode.AUTO, name -> name.contains("GTX 1050"));
        OpenCLPolicy gpu = new OpenCLPolicy(OpenCLPolicy.Mode.GPU, name -> false);
        OpenCLPolicy cpu = new OpenCLPolicy(OpenCLPolicy.Mode.CPU, name -> false);
        var limited = profile("low", "NVIDIA", "Example", false, false, 3072, 24, 1200);
        var lowEnd = profile("gtx", "NVIDIA", "GTX 1050", false, false, 4096, 24, 1200);
        if (automatic.accepts(strongerIntegrated) || automatic.accepts(virtual) || automatic.accepts(limited)
                || automatic.accepts(lowEnd) || !automatic.accepts(discrete)
                || !gpu.accepts(integrated) || !gpu.accepts(limited) || gpu.accepts(virtual) || cpu.accepts(discrete)) {
            throw new AssertionError("GPU selection policy did not match the startup preference");
        }
        List<Object> unreadable = new ArrayList<>(List.of(new Object()));
        IntegratedGpuPolicy.retainPreferredDevices(unreadable);
        if (!unreadable.isEmpty()) {
            throw new AssertionError("An unreadable device reached C2ME");
        }
        testMergedHandlers();
        testRuntimeFallback();
        System.out.println("IntegratedGpuPolicySmokeTest passed");
    }

    private static void testMergedHandlers() {
        String common = "com/ishland/c2me/opts/accel/opencl/common/";
        MethodNode handler = new MethodNode();
        handler.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, common + "Config", "allowIncompatibilityFallback", "Z"));
        handler.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, common + "Config", "allowGPUDevices", "Z"));
        OpenCLMixinPlugin.enableFallback(handler);
        if (handler.instructions.getFirst().getOpcode() != Opcodes.ICONST_1
                || handler.instructions.getLast().getOpcode() != Opcodes.GETSTATIC) {
            throw new AssertionError("Expected only the C2ME fallback check to change");
        }
        MethodNode getter = new MethodNode();
        getter.name = "c2me$getCLContext";
        getter.desc = "()L" + common + "gen/CLServerWorldContext;";
        getter.instructions.add(new InsnNode(Opcodes.ARETURN));
        OpenCLMixinPlugin.enableFallback(getter);
        if (!(getter.instructions.getFirst() instanceof MethodInsnNode filter)
                || !filter.name.equals("readyContext")
                || getter.instructions.get(1).getOpcode() != Opcodes.CHECKCAST
                || getter.instructions.getLast().getOpcode() != Opcodes.ARETURN) {
            throw new AssertionError("World context readiness check missing");
        }
    }

    private static void testRuntimeFallback() {
        OpenCLRuntime.World pending = () -> false;
        OpenCLRuntime.World ready = () -> true;
        if (OpenCLRuntime.readyContext(null) != null || OpenCLRuntime.readyContext(pending) != null
                || OpenCLRuntime.readyContext(ready) != ready) {
            throw new AssertionError("Only successfully compiled devices may accept tasks");
        }
        CompletableFuture<Void> cancelled = new CompletableFuture<>();
        OpenCLRuntime.observe(cancelled);
        cancelled.cancel(false);
        if (OpenCLRuntime.readyContext(ready) != ready) {
            throw new AssertionError("Task cancellation incorrectly disabled OpenCL");
        }
        CompletableFuture<Void> task = new CompletableFuture<>();
        OpenCLRuntime.observe(task);
        task.completeExceptionally(new IllegalStateException("simulated CL_DEVICE_NOT_AVAILABLE"));
        if (!task.isCompletedExceptionally() || OpenCLRuntime.readyContext(ready) != null
                || OpenCLRuntime.canEnumerate() || !"cpu".equals(System.getProperty("plaincraft.opencl.status"))) {
            throw new AssertionError("A failed OpenCL task must keep its failure and prevent new GPU work");
        }
    }

    private static IntegratedGpuPolicy.DeviceProfile profile(
            String uuid,
            String vendor,
            String name,
            boolean integrated,
            boolean virtual,
            long memoryMiB,
            int computeUnits,
            int clockMhz) {
        return new IntegratedGpuPolicy.DeviceProfile(
                uuid, vendor, name, integrated, virtual, memoryMiB, computeUnits, clockMhz);
    }

    private static void assertSelected(
            List<IntegratedGpuPolicy.DeviceProfile> profiles,
            int expectedIndex,
            String message) {
        int actualIndex = IntegratedGpuPolicy.selectPreferredProfileIndex(profiles);
        if (actualIndex != expectedIndex) {
            throw new AssertionError(message + ": expected=" + expectedIndex + ", actual=" + actualIndex);
        }
    }
}
