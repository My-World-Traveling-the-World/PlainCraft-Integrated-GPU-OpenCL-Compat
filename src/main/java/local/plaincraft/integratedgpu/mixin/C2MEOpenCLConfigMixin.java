package local.plaincraft.integratedgpu.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.ishland.c2me.opts.accel.opencl.common.Config", remap = false)
public abstract class C2MEOpenCLConfigMixin {
    @Shadow
    @Final
    @Mutable
    public static boolean allowCPUDevices;

    @Shadow
    @Final
    @Mutable
    public static boolean allowGPUDevices;

    @Shadow
    @Final
    @Mutable
    public static boolean allowAcceleratorDevices;

    @Shadow
    @Final
    @Mutable
    public static boolean allowIncompatibilityFallback;

    @Shadow
    @Final
    @Mutable
    public static boolean disableBuiltinDeviceBlocklist;

    @Shadow
    @Final
    @Mutable
    public static boolean useDevicePrioritization;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void plaincraft$enableAutomaticGpuSelection(CallbackInfo callbackInfo) {
        allowCPUDevices = false;
        allowGPUDevices = true;
        allowAcceleratorDevices = false;
        allowIncompatibilityFallback = true;
        disableBuiltinDeviceBlocklist = false;
        useDevicePrioritization = true;
        System.out.println("[PlainCraft OpenCL GPU Selector] Automatic device policy enabled: "
                + "discrete-first, integrated-fallback, CPU=false, accelerator=false, "
                + "C2ME safety prioritization=true.");
    }
}
