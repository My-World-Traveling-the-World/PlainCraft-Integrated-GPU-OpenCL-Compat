package local.plaincraft.integratedgpu;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class IntegratedGpuPolicy {
    private static final int CL_DEVICE_MAX_COMPUTE_UNITS = 0x1002;
    private static final int CL_DEVICE_MAX_CLOCK_FREQUENCY = 0x100C;
    private static final int CL_DEVICE_GLOBAL_MEM_SIZE = 0x101F;
    private static final int CL_DEVICE_NAME = 0x102B;
    private static final int CL_DEVICE_VENDOR = 0x102C;
    private static final int CL_DEVICE_HOST_UNIFIED_MEMORY = 0x1035;

    private static final Set<String> ALLOWED_SLOW_DEVICE_REASONS = Set.of(
            "SLOW_AMD_AM5_IGPU_GFX1036",
            "SLOW_INTEL_IGPU_ARL_S");

    private IntegratedGpuPolicy() {
    }

    public static Set<?> filterBlocklistReasons(Set<?> reasons) {
        if (reasons == null || reasons.isEmpty()) {
            return reasons;
        }

        LinkedHashSet<Object> filtered = new LinkedHashSet<>();
        boolean changed = false;
        for (Object reason : reasons) {
            String name = reason instanceof Enum<?> enumReason ? enumReason.name() : String.valueOf(reason);
            if (ALLOWED_SLOW_DEVICE_REASONS.contains(name)) {
                changed = true;
            } else {
                filtered.add(reason);
            }
        }
        return changed ? Collections.unmodifiableSet(filtered) : reasons;
    }

    public static List<?> selectPreferredDevices(List<?> devices) {
        if (devices == null || devices.isEmpty()) {
            System.out.println("[PlainCraft OpenCL GPU Selector] No supported OpenCL GPU candidates were enumerated.");
            return devices;
        }

        try {
            List<DeviceEntry> entries = new ArrayList<>();
            for (Object metadata : devices) {
                DeviceProfile profile = OpenClAccess.readProfile(metadata);
                entries.add(new DeviceEntry(metadata, profile));
                System.out.println("[PlainCraft OpenCL GPU Selector] Candidate: " + profile.describe());
            }

            Map<String, DeviceEntry> uniquePhysicalDevices = new LinkedHashMap<>();
            for (DeviceEntry entry : entries) {
                DeviceProfile profile = entry.profile();
                if (profile.virtualOrSoftware()) {
                    System.out.println("[PlainCraft OpenCL GPU Selector] Excluded virtual/software device: "
                            + profile.name() + ".");
                    continue;
                }
                DeviceEntry previous = uniquePhysicalDevices.get(profile.uuid());
                if (previous == null || compareProfiles(profile, previous.profile()) > 0) {
                    uniquePhysicalDevices.put(profile.uuid(), entry);
                }
            }

            List<DeviceEntry> physicalDevices = new ArrayList<>(uniquePhysicalDevices.values());
            int selectedIndex = selectPreferredProfileIndex(
                    physicalDevices.stream().map(DeviceEntry::profile).toList());
            if (selectedIndex < 0) {
                System.out.println("[PlainCraft OpenCL GPU Selector] No physical GPU remained after filtering; "
                        + "C2ME's compatibility fallback will decide whether startup can continue.");
                return List.of();
            }

            DeviceEntry selected = physicalDevices.get(selectedIndex);
            String mode = selected.profile().integrated() ? "integrated-fallback" : "discrete-primary";
            System.out.println("[PlainCraft OpenCL GPU Selector] Selected " + mode + " device: "
                    + selected.profile().describe() + "; excluded=" + (devices.size() - 1) + ".");
            return List.of(selected.metadata());
        } catch (Throwable throwable) {
            System.err.println("[PlainCraft OpenCL GPU Selector] Device classification failed; preserving C2ME's "
                    + "enumerated device list. Cause: " + throwable);
            return devices;
        }
    }

    public static void removeVirtualOrSoftwareDevices(List<?> devices) {
        if (devices == null || devices.isEmpty()) {
            return;
        }
        try {
            List<Object> rejected = new ArrayList<>();
            for (Object metadata : devices) {
                DeviceProfile profile = OpenClAccess.readProfile(metadata);
                if (profile.virtualOrSoftware()) {
                    rejected.add(metadata);
                    System.out.println("[PlainCraft OpenCL GPU Selector] Removed virtual/software device before "
                            + "C2ME prioritization: " + profile.describe() + ".");
                }
            }
            if (!rejected.isEmpty()) {
                devices.removeAll(rejected);
            }
        } catch (Throwable throwable) {
            System.err.println("[PlainCraft OpenCL GPU Selector] Pre-prioritization virtual-device filtering "
                    + "failed; C2ME will keep its original device list. Cause: " + throwable);
        }
    }

    @SuppressWarnings("unchecked")
    public static void retainPreferredDevices(List<?> devices) {
        List<?> selected = selectPreferredDevices(devices);
        if (selected == devices) {
            return;
        }
        List<Object> mutableDevices = (List<Object>) devices;
        mutableDevices.clear();
        mutableDevices.addAll(selected);
    }

    static int selectPreferredProfileIndex(List<DeviceProfile> profiles) {
        if (profiles == null || profiles.isEmpty()) {
            return -1;
        }

        boolean hasDiscrete = profiles.stream()
                .anyMatch(profile -> !profile.virtualOrSoftware() && !profile.integrated());
        int selectedIndex = -1;
        for (int index = 0; index < profiles.size(); index++) {
            DeviceProfile profile = profiles.get(index);
            if (profile.virtualOrSoftware() || (hasDiscrete && profile.integrated())) {
                continue;
            }
            if (selectedIndex < 0 || compareProfiles(profile, profiles.get(selectedIndex)) > 0) {
                selectedIndex = index;
            }
        }
        return selectedIndex;
    }

    private static int compareProfiles(DeviceProfile left, DeviceProfile right) {
        return Comparator.comparingLong(DeviceProfile::selectionScore)
                .thenComparing(DeviceProfile::name)
                .compare(left, right);
    }

    private static boolean isIntegratedGpu(String vendor, String name, boolean unifiedMemory) {
        if (unifiedMemory) {
            return true;
        }
        String normalized = (vendor + " " + name).toLowerCase(Locale.ROOT);
        if (normalized.contains("intel arc")) {
            return false;
        }
        if (normalized.contains("radeon rx") || normalized.contains("radeon pro")) {
            return false;
        }
        return normalized.contains("intel(r) uhd")
                || normalized.contains("intel uhd")
                || normalized.contains("intel(r) iris")
                || normalized.contains("intel iris")
                || normalized.contains("radeon(tm) graphics")
                || normalized.contains("amd radeon graphics")
                || normalized.contains("gfx1036");
    }

    private static boolean isVirtualOrSoftware(String vendor, String name) {
        String normalized = (vendor + " " + name).toLowerCase(Locale.ROOT);
        return normalized.contains("virtual")
                || normalized.contains("remote")
                || normalized.contains("microsoft basic")
                || normalized.contains("swiftshader")
                || normalized.contains("llvmpipe")
                || normalized.contains("software rasterizer")
                || normalized.contains("portable computing language")
                || normalized.contains("pocl");
    }

    record DeviceProfile(
            String uuid,
            String vendor,
            String name,
            boolean integrated,
            boolean virtualOrSoftware,
            long memoryMiB,
            int computeUnits,
            int clockMhz) {

        long selectionScore() {
            long memoryScore = Math.max(0L, memoryMiB) * 1_000_000L;
            long computeScore = (long) Math.max(0, computeUnits) * Math.max(0, clockMhz) * 1_000L;
            return memoryScore + computeScore;
        }

        String describe() {
            return "name=" + name
                    + ", vendor=" + vendor
                    + ", class=" + (integrated ? "integrated" : "discrete")
                    + ", memory=" + memoryMiB + "MiB"
                    + ", computeUnits=" + computeUnits
                    + ", clock=" + clockMhz + "MHz"
                    + ", uuid=" + uuid;
        }
    }

    private record DeviceEntry(Object metadata, DeviceProfile profile) {
    }

    private static final class OpenClAccess {
        private static final String CL_UTIL_CLASS =
                "com.ishland.c2me.opts.accel.opencl.common.util.CLUtil";

        private OpenClAccess() {
        }

        static DeviceProfile readProfile(Object metadata) throws ReflectiveOperationException {
            Class<?> metadataClass = metadata.getClass();
            Field devicePointerField = metadataClass.getField("devicePtr");
            Field deviceUuidField = metadataClass.getField("deviceUUID");
            long devicePointer = devicePointerField.getLong(metadata);
            String uuid = String.valueOf(deviceUuidField.get(metadata));

            Class<?> clUtil = Class.forName(CL_UTIL_CLASS);
            Method getString = clUtil.getMethod("getDeviceInfoStringUTF8", long.class, int.class);
            Method getBoolean = clUtil.getMethod("getDeviceInfoBoolean", long.class, int.class);
            Method getLong = clUtil.getMethod("getDeviceInfoLong", long.class, int.class);
            Method getInt = clUtil.getMethod("getDeviceInfoInt", long.class, int.class);

            String vendor = (String) getString.invoke(null, devicePointer, CL_DEVICE_VENDOR);
            String name = (String) getString.invoke(null, devicePointer, CL_DEVICE_NAME);
            boolean unifiedMemory = (boolean) getBoolean.invoke(
                    null, devicePointer, CL_DEVICE_HOST_UNIFIED_MEMORY);
            long memoryBytes = (long) getLong.invoke(null, devicePointer, CL_DEVICE_GLOBAL_MEM_SIZE);
            int computeUnits = (int) getInt.invoke(null, devicePointer, CL_DEVICE_MAX_COMPUTE_UNITS);
            int clockMhz = (int) getInt.invoke(null, devicePointer, CL_DEVICE_MAX_CLOCK_FREQUENCY);
            boolean integrated = isIntegratedGpu(vendor, name, unifiedMemory);
            boolean virtualOrSoftware = isVirtualOrSoftware(vendor, name);
            return new DeviceProfile(
                    uuid,
                    vendor,
                    name,
                    integrated,
                    virtualOrSoftware,
                    Math.max(0L, memoryBytes / 1024L / 1024L),
                    computeUnits,
                    clockMhz);
        }
    }
}
