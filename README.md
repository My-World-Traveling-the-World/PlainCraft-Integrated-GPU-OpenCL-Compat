<div align="center">

# PlainCraft OpenCL GPU Selector

**面向 Minecraft 1.21.1 的 C2ME OpenCL 确定性 GPU 设备选择与核显兜底兼容模组**

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-5D8731?style=flat-square)
![Loader](https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-25%2B%20(Runtime)-ED8B00?style=flat-square)
![Type](https://img.shields.io/badge/Type-Mixin-4A6FA5?style=flat-square)
![License](https://img.shields.io/badge/License-未声明-7A7A7A?style=flat-square)
[![GitHub Stars](https://img.shields.io/github/stars/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat?style=flat-square)](https://github.com/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat/stargazers)
[![GitHub Issues](https://img.shields.io/github/issues/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat?style=flat-square)](https://github.com/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat/issues)

</div>

---

## 简介

`plaincraft_integrated_gpu_opencl_compat`（`0.2.0-local`）是针对 `c2me-opts-accel-opencl` 的 Fabric 兼容插件，用于在双显卡、核显平台或存在虚拟显示驱动的环境下，提供**独显优先、核显兜底、拒绝 CPU/虚拟 OpenCL 设备**的确定性设备选择策略，同时不接管任务并发数、队列优先级或批处理大小（交由 PlainCraft AutoTune / C2ME 各自处理）。

---

## 工作原理

模组通过 3 个 `remap = false` 的 Mixin（[`plaincraft_integrated_gpu_opencl_compat.mixins.json`](src/main/resources/plaincraft_integrated_gpu_opencl_compat.mixins.json)）作用于 C2ME OpenCL 模块内部类：

1. **自动策略固化（`C2MEOpenCLConfigMixin`）**
   在 `com.ishland.c2me.opts.accel.opencl.common.Config` 静态初始化结束时强制设定：
   - `allowGPUDevices = true`、`allowIncompatibilityFallback = true`、`useDevicePrioritization = true`
   - `allowCPUDevices = false`、`allowAcceleratorDevices = false`、`disableBuiltinDeviceBlocklist = false`
2. **精细化黑名单放行（`OpenCLBlocklistsMixin`）**
   在 `Blocklists.getBlockListReasons` 返回时调用 `IntegratedGpuPolicy.filterBlocklistReasons`：
   - 仅放行 `SLOW_AMD_AM5_IGPU_GFX1036` 与 `SLOW_INTEL_IGPU_ARL_S` 两类慢速核显屏蔽原因。
   - **完整保留**诸如 AMD GCN 破损驱动（`BROKEN_DRIVER_*`）、Rusticl 异常黑名单等致命兼容性拦截。
3. **虚拟设备剔除与主备选卡（`OpenCLDeviceSelectionMixin` + `IntegratedGpuPolicy`）**
   在 `OpenCLDeviceLocator.postprocessDeviceList` 的 `HEAD` 与 `TAIL` 阶段分别执行：
   - 反射调用 C2ME `CLUtil` 读取设备的 `CL_DEVICE_VENDOR`、`CL_DEVICE_NAME`、`CL_DEVICE_HOST_UNIFIED_MEMORY`、`CL_DEVICE_GLOBAL_MEM_SIZE`、`CL_DEVICE_MAX_COMPUTE_UNITS` 与 `CL_DEVICE_MAX_CLOCK_FREQUENCY`。
   - 剔除名称/厂商包含 `virtual`、`remote`、`microsoft basic`、`swiftshader`、`llvmpipe`、`software rasterizer`、`portable computing language`、`pocl` 的虚拟或软件设备。
   - 按 `deviceUUID` 去重后，若存在物理独显则仅保留得分最高的独显（`discrete-primary`）；若无独显则回退保留得分最高的物理核显（`integrated-fallback`）。
   - 评分公式：`memoryMiB * 1_000_000L + computeUnits * clockMhz * 1_000L`（相同时按设备名排序）。

```mermaid
flowchart LR
    A["OpenCL 枚举候选设备"] --> B["移除虚拟 / 软件适配器"]
    B --> C{"Blocklists 过滤"}
    C -- "仅放行 gfx1036 / ARL-S 慢速标记" --> D["保留致命驱动与 Rusticl 黑名单"]
    D --> E{"存在物理独显?"}
    E -- "是" --> F["选择最高分独显 (discrete-primary)"]
    E -- "否" --> G{"存在物理核显?"}
    G -- "是" --> H["选择最高分核显 (integrated-fallback)"]
    G -- "否" --> I["返回空列表交由 C2ME 兼容回退"]
```

---

## 运行环境与依赖

依据 [`src/main/resources/fabric.mod.json`](src/main/resources/fabric.mod.json)：

| 项目 | 要求 | 说明 |
|---|---|---|
| **Minecraft** | `1.21.1` | — |
| **Fabric Loader** | `>=0.19.3` | — |
| **Java** | `>=25`（运行期声明） | `fabric.mod.json` 显式声明 `"java": ">=25"`，以匹配当前 C2ME OpenCL 模块的 Java 25 运行时要求；Gradle 编译字节码目标为 `Java 21` |
| **前置依赖（Depends）** | `c2me-opts-accel-opencl: *` | 必填 |
| **互斥冲突（Breaks）** | `plaincraft_legacy_gpu_compat: *` | **不可**与 `plaincraft-legacy-gpu-compat` 同时安装 |

> 本模组**不使用**独立配置文件或 JVM `-D` 系统属性；运行时会在标准输出打印 `[PlainCraft OpenCL GPU Selector]` 日志，包含每个候选设备画像、剔除的虚拟设备及最终选型结果。

---

## 构建与验证

标准 Fabric Loom Gradle 工程：

```powershell
# 运行包含策略冒烟测试（IntegratedGpuPolicySmokeTest）在内的完整检查与构建
.\gradlew.bat check build
```

仅运行策略单元测试：

```powershell
.\gradlew.bat policySmokeTest
```

输出产物位于 `build/libs/`。

---

## 已知限制

1. **Java 25 运行期强制要求**：`fabric.mod.json` 声明 `"java": ">=25"`，在 Java 21 运行时启动将被 Fabric Loader 拒绝加载。
2. **对 C2ME 内部类名的反射与 Mixin 耦合**：依赖 `com.ishland.c2me.opts.accel.opencl.common` 下的 `Config`、`Blocklists`、`OpenCLDeviceLocator` 与 `CLUtil` 类及方法签名；C2ME OpenCL 模块大版本重构时需同步核对目标签名。
3. **核显/独显识别启发式**：除 `CL_DEVICE_HOST_UNIFIED_MEMORY` 外，还基于厂商与设备名称关键字（如 `intel arc`、`radeon rx`、`intel uhd`、`gfx1036` 等）辅助分类。

---

## 许可证

`未声明`（`src/main/resources/fabric.mod.json` 中未包含 `license` 字段，仓库内无 `LICENSE` 文件）。
---

## 🧩 云游四海生态

本项目属于 **[云游四海（PlainCraft）](https://github.com/My-World-Traveling-the-World)** Minecraft 1.21.1 Fabric 开源模组生态：

- 🌏 **[云游四海组织主页](https://github.com/My-World-Traveling-the-World)** — 全生态 44 个公开模组/组件索引与世界生成架构总览
- 🔌 **[PlainCraft-Worldgen-API](https://github.com/My-World-Traveling-the-World/PlainCraft-Worldgen-API)** — 公共世界生成与负载协同前置契约（`roadweaver_api`）
- 🌊 **[Streams-Reflowing](https://github.com/My-World-Traveling-the-World/Streams-Reflowing)** → 🏯 **[PlainCraft-Great-Wall](https://github.com/My-World-Traveling-the-World/PlainCraft-Great-Wall)** → 🛤️ **[Roadweaver-Remastered](https://github.com/My-World-Traveling-the-World/Roadweaver-Remastered)** — 主世界严格串行生成核心三部曲
