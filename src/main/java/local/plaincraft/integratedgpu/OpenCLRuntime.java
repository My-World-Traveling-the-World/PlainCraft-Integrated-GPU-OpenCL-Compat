package local.plaincraft.integratedgpu;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class OpenCLRuntime {
    public interface World {
        boolean plaincraft$hasCompiledDevice();
    }

    private static final String STATUS = "plaincraft.opencl.status";
    private enum State { CPU, GPU, FAILED }
    private static volatile State state = State.CPU;

    private OpenCLRuntime() {}

    public static synchronized boolean canEnumerate() {
        if (state == State.FAILED || OpenCLPolicy.CURRENT.mode() == OpenCLPolicy.Mode.CPU) {
            return false;
        }
        state = State.CPU;
        System.setProperty(STATUS, "cpu");
        return true;
    }

    static void startup(boolean enabled) {
        System.setProperty(STATUS, enabled ? "pending" : "cpu");
    }

    public static Object readyContext(Object context) {
        if (state == State.FAILED || !(context instanceof World world) || !world.plaincraft$hasCompiledDevice()) {
            return null;
        }
        return state == State.GPU ? context : activate(context);
    }

    private static synchronized Object activate(Object context) {
        if (state == State.FAILED) {
            return null;
        }
        if (state == State.CPU) {
            state = State.GPU;
            System.setProperty(STATUS, "gpu");
        }
        return context;
    }

    public static void observe(CompletableFuture<?> task) {
        if (task.isDone() && !task.isCompletedExceptionally()) {
            return;
        }
        task.whenComplete((result, failure) -> {
            if (failure instanceof CompletionException) {
                failure = failure.getCause();
            }
            if (failure != null && !(failure instanceof CancellationException)) {
                disable(failure);
            }
        });
    }

    private static synchronized void disable(Throwable failure) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        System.setProperty(STATUS, "cpu");
        System.err.println("[PlainCraft OpenCL GPU Selector] OpenCL task failed. Subsequent tasks "
                + "will use CPU generation until restart: " + failure);
    }
}
