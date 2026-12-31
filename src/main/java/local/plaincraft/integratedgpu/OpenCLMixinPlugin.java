package local.plaincraft.integratedgpu;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.Config;

public final class OpenCLMixinPlugin implements IMixinConfigPlugin {
    private static final String MODULE = "com.ishland.c2me.opts.accel.opencl.";
    private static final String COMMON = "com/ishland/c2me/opts/accel/opencl/common/";
    private static final String WORLD = COMMON + "gen/CLServerWorldContext";
    private Boolean apply;

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // All plugins have completed onLoad. Config priority 100 prepares us before C2ME (1000).
        if (apply == null) {
            apply = prepareOpenCL();
            OpenCLRuntime.startup(apply);
        }
        return apply;
    }

    private static boolean prepareOpenCL() {
        if (!FabricLoader.getInstance().isModLoaded("c2me-opts-accel-opencl")) {
            return false;
        }
        try {
            // This overload looks up the registered configuration in Mixin's config cache.
            Config config = Config.create("c2me-opts-accel-opencl.mixins.json",
                    MixinEnvironment.getCurrentEnvironment(), null);
            IMixinConfigPlugin plugin = config.getConfig().getPlugin();
            if (!plugin.getClass().getName().equals(MODULE + "MixinPlugin")) {
                throw new IllegalStateException("Unexpected C2ME OpenCL plugin " + plugin);
            }
            Field enabled = plugin.getClass().getSuperclass().getDeclaredField("isEnabled");
            enabled.setAccessible(true);
            boolean allowGpu = Class.forName(MODULE + "common.Config").getField("allowGPUDevices").getBoolean(null);
            if (!enabled.getBoolean(plugin) || !allowGpu || OpenCLPolicy.CURRENT.mode() == OpenCLPolicy.Mode.CPU) {
                enabled.setBoolean(plugin, false);
                System.out.println("[PlainCraft OpenCL GPU Selector] C2ME OpenCL disabled, using parallel CPU generation.");
                return false;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            // The device locator also checks the policy before calling LWJGL.
            System.err.println("[PlainCraft OpenCL GPU Selector] Early module check failed: " + failure);
        }
        return true;
    }

    @Override
    public void postApply(String target, ClassNode type, String mixin, IMixinInfo info) {
        if (!mixin.endsWith(".OpenCLFallbackMixin")) {
            return;
        }
        for (MethodNode method : type.methods) {
            enableFallback(method);
        }
    }

    static void enableFallback(MethodNode method) {
        // C2ME's Config has already been initialized by its plugin. Change only the fallback
        // checks in its merged server/world handlers, without rewriting the user's TOML.
        for (var instruction : method.instructions.toArray()) {
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
                    && field.owner.equals(COMMON + "Config") && field.name.equals("allowIncompatibilityFallback")
                    && field.desc.equals("Z")) {
                method.instructions.set(field, new InsnNode(Opcodes.ICONST_1));
            }
            // Both the stage-1 cache and batched noise use this getter. The close handler
            // reads the field directly and can still release an unfinished/failed context.
            if (instruction.getOpcode() == Opcodes.ARETURN && method.name.equals("c2me$getCLContext")
                    && method.desc.equals("()L" + WORLD + ";")) {
                method.instructions.insertBefore(instruction, new MethodInsnNode(Opcodes.INVOKESTATIC,
                        "local/plaincraft/integratedgpu/OpenCLRuntime", "readyContext",
                        "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                method.instructions.insertBefore(instruction, new TypeInsnNode(Opcodes.CHECKCAST, WORLD));
            }
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> ownTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode type, String mixin, IMixinInfo info) {}
}
