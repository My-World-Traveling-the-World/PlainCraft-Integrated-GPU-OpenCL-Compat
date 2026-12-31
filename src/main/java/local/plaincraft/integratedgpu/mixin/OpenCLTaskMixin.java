package local.plaincraft.integratedgpu.mixin;

import java.util.concurrent.CompletableFuture;
import local.plaincraft.integratedgpu.OpenCLRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = {
        "com.ishland.c2me.opts.accel.opencl.common.gen.cache.Stage1Cache",
        "com.ishland.c2me.opts.accel.opencl.common.gen.CLServerBatchedBiomeNoiseContext"
}, remap = false)
public abstract class OpenCLTaskMixin {
    @Inject(method = {"getChunkCache", "execute"}, at = @At("RETURN"))
    private void plaincraft$observeOpenCLFailure(CallbackInfoReturnable<CompletableFuture<?>> callback) {
        OpenCLRuntime.observe(callback.getReturnValue());
    }
}
