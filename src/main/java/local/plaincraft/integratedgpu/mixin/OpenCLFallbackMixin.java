package local.plaincraft.integratedgpu.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;

// OpenCLMixinPlugin examines C2ME's merged handlers after their generated names are assigned.
@Mixin({MinecraftServer.class, ChunkMap.class})
public abstract class OpenCLFallbackMixin {
}
