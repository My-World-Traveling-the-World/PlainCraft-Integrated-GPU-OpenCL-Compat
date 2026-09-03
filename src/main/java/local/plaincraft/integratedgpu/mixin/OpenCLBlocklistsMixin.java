package local.plaincraft.integratedgpu.mixin;

import local.plaincraft.integratedgpu.IntegratedGpuPolicy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(targets = "com.ishland.c2me.opts.accel.opencl.common.workarounds.Blocklists", remap = false)
public abstract class OpenCLBlocklistsMixin {
    @Inject(method = "getBlockListReasons", at = @At("RETURN"), cancellable = true)
    private static void plaincraft$allowSlowIntegratedGpuReasons(
            @Coerce Object metadata,
            CallbackInfoReturnable<Set<?>> callbackInfo) {
        Set<?> original = callbackInfo.getReturnValue();
        Set<?> filtered = IntegratedGpuPolicy.filterBlocklistReasons(original);
        if (filtered != original) {
            callbackInfo.setReturnValue(filtered);
            System.out.println("[PlainCraft OpenCL GPU Selector] Integrated-GPU fallback candidate allowed; fatal driver blocklists remain active.");
        }
    }
}
