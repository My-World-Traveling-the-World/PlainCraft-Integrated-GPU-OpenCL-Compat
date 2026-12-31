package local.plaincraft.integratedgpu.mixin;

import local.plaincraft.integratedgpu.IntegratedGpuPolicy;
import local.plaincraft.integratedgpu.OpenCLRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(targets = "com.ishland.c2me.opts.accel.opencl.common.enumeration.OpenCLDeviceLocator", remap = false)
public abstract class OpenCLDeviceSelectionMixin {
    private static final String CONFIG = "Lcom/ishland/c2me/opts/accel/opencl/common/Config;";

    @Inject(method = "enumerateAll", at = @At("HEAD"), cancellable = true)
    private static void plaincraft$checkPolicy(CallbackInfoReturnable<List<?>> callback) {
        if (!OpenCLRuntime.canEnumerate()) {
            callback.setReturnValue(List.of());
        }
    }

    @Redirect(method = "enumeratePlatformDevices", at = @At(value = "FIELD", target = CONFIG + "allowCPUDevices:Z"))
    private static boolean plaincraft$excludeCpuDevices() {
        return false;
    }

    @Redirect(method = "enumeratePlatformDevices", at = @At(value = "FIELD", target = CONFIG + "allowAcceleratorDevices:Z"))
    private static boolean plaincraft$excludeAcceleratorDevices() {
        return false;
    }

    @Redirect(method = "enumeratePlatformDevices", at = @At(value = "FIELD", target = CONFIG + "disableBuiltinDeviceBlocklist:Z"))
    private static boolean plaincraft$keepDriverChecks() {
        return false;
    }

    @Redirect(method = "isAvailable", at = @At(value = "FIELD", target = CONFIG + "allowIncompatibilityFallback:Z"))
    private static boolean plaincraft$allowMissingOpenCL() {
        return true;
    }

    @Inject(method = "postprocessDeviceList", at = @At("TAIL"))
    private static void plaincraft$selectPreferredGpu(List<?> devices, CallbackInfo callbackInfo) {
        IntegratedGpuPolicy.retainPreferredDevices(devices);
    }
}
