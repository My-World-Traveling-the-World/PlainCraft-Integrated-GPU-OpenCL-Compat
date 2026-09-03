package local.plaincraft.integratedgpu;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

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
        Set<?> filtered = IntegratedGpuPolicy.filterBlocklistReasons(reasons);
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
        System.out.println("IntegratedGpuPolicySmokeTest passed");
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
