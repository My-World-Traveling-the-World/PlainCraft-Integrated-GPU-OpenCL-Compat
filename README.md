# PlainCraft OpenCL GPU Selector

Minecraft 1.21.1 Fabric add-on for deterministic C2ME OpenCL device selection.

- Enumerates the actual OpenCL devices used by C2ME.
- Uses the best physical discrete GPU when one is available.
- Falls back to the best physical integrated GPU when no discrete GPU is available.
- Excludes virtual/software adapters and never enables CPU OpenCL devices.
- Leaves task count, queue priority, and batch sizing to PlainCraft AutoTune so discrete GPUs keep their tuned throughput and integrated-only systems retain conservative settings.
- Bypasses only the slow-device blocks for AMD AM5 `gfx1036` and Intel ARL-S integrated GPUs.
- Keeps the broken AMD GCN driver and unexpected Rusticl blocklists intact.
- Logs every candidate, the selected device class, UUID, memory, compute units, clock, and fallback mode.
- Must not be installed together with `plaincraft-legacy-gpu-compat`.

The mod runs on Java 25 because the current C2ME OpenCL module requires Java 25.
