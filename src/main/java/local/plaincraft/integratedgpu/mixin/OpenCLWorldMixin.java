package local.plaincraft.integratedgpu.mixin;

import java.util.ArrayList;
import local.plaincraft.integratedgpu.OpenCLRuntime;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "com.ishland.c2me.opts.accel.opencl.common.gen.CLServerWorldContext", remap = false)
public abstract class OpenCLWorldMixin implements OpenCLRuntime.World {
    @Shadow @Final private ArrayList<?> openDevices;

    @Override
    public boolean plaincraft$hasCompiledDevice() {
        // C2ME inserts a device under this monitor only after successful asynchronous compilation.
        synchronized (openDevices) {
            return !openDevices.isEmpty();
        }
    }
}
