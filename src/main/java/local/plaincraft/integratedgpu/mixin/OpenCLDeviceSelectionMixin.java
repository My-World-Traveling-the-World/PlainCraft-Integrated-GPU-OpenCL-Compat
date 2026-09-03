package local.plaincraft.integratedgpu.mixin;

import local.plaincraft.integratedgpu.IntegratedGpuPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(targets = "com.ishland.c2me.opts.accel.opencl.common.enumeration.OpenCLDeviceLocator", remap = false)
public abstract class OpenCLDeviceSelectionMixin {
    @Inject(method = "postprocessDeviceList", at = @At("HEAD"))
    private static void plaincraft$removeVirtualDevicesBeforeC2mePriority(
            List<?> devices,
            CallbackInfo callbackInfo) {
        IntegratedGpuPolicy.removeVirtualOrSoftwareDevices(devices);
    }

    @Inject(method = "postprocessDeviceList", at = @At("TAIL"))
    private static void plaincraft$selectPreferredGpu(List<?> devices, CallbackInfo callbackInfo) {
        IntegratedGpuPolicy.retainPreferredDevices(devices);
    }
}
