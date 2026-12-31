<div align="center">

# PlainCraft OpenCL GPU Selector

**面向 Minecraft 1.21.1 的 C2ME OpenCL 设备选择与多线程 CPU 回退模组**

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-5D8731?style=flat-square)
![Loader](https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=flat-square)
![Java](https://img.shields.io/badge/Java-21%2B%20(OpenCL%2025%2B)-ED8B00?style=flat-square)
![Type](https://img.shields.io/badge/Type-Mixin-4A6FA5?style=flat-square)
![License](https://img.shields.io/badge/License-未声明-7A7A7A?style=flat-square)
[![GitHub Stars](https://img.shields.io/github/stars/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat?style=flat-square)](https://github.com/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat/stargazers)
[![GitHub Issues](https://img.shields.io/github/issues/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat?style=flat-square)](https://github.com/My-World-Traveling-the-World/PlainCraft-Integrated-GPU-OpenCL-Compat/issues)

</div>

---

## 简介

`plaincraft_integrated_gpu_opencl_compat`（`0.3.0-local`）对接 PlainCraft AutoTune 的计算偏好。配置保存在 `config/plaincraft-autotune.json`，修改 `computePreference` 后重启游戏生效。CPU 路径使用 C2ME 的区块调度和普通世界生成，线程数仍由 C2ME 与 AutoTune 管理。

| 偏好 | 设备策略 |
|---|---|
| `auto` 自动 | AutoTune 先判断硬件和可用内存。枚举时再次排除核显、显存 ≤ 3072 MiB、低端型号和虚拟设备。 |
| `gpu` GPU 优先 | 尝试物理独显，其次核显。只放行 `SLOW_AMD_AM5_IGPU_GFX1036` 和 `SLOW_INTEL_IGPU_ARL_S` 两个慢速标记，保留驱动故障黑名单。 |
| `cpu` CPU 优先 | 在 OpenCL 模块准备 Mixin 前关闭该模块，直接使用 C2ME 多线程生成。 |

AutoTune 关闭时按原选择器的独显优先、核显兜底规则选卡。缺少 AutoTune 时按实际 OpenCL 设备类型和显存筛选。`c2me.toml` 的 `[openclAccel]` 下 `enabled = false` 或 `allowGPUDevices = false` 均优先于 GPU 偏好。选择器只在当前进程内调整策略，保留用户配置文件。所有模式均排除 CPU OpenCL、专用加速器、软件及虚拟设备。

## 工作原理

1. C2ME `ModuleMixinPlugin.onLoad` 在 Fabric `preLaunch` 前加载了 OpenCL 的 `Config`。[`OpenCLMixinPlugin`](src/main/java/local/plaincraft/integratedgpu/OpenCLMixinPlugin.java) 在 Mixin 配置准备阶段以优先级 100 读取 `HardwareCompatibility.openclPolicy()`，仅控制 `c2me-opts-accel-opencl` 插件的 `isEnabled`。缺少 OpenCL 模块时跳过所有相关 Mixin。
2. [`IntegratedGpuPolicy`](src/main/java/local/plaincraft/integratedgpu/IntegratedGpuPolicy.java) 对 C2ME 通过 UUID 名单和驱动检查后的候选设备逐个读取信息，剔除读取失败的设备。按 `deviceUUID` 去重后优先选择独显，同类优先选 `memoryMiB * 1_000_000 + computeUnits * clockMhz * 1_000` 得分最高的设备。
3. 选择器在 C2ME 合并到 `MinecraftServer` 和 `ChunkMap` 的处理器中启用 `allowIncompatibilityFallback`。OpenCL 库缺失、设备枚举为空、打开驱动失败或世界代码生成异常时，C2ME 将空上下文交给常规 CPU 生成路径。
4. [`OpenCLRuntime`](src/main/java/local/plaincraft/integratedgpu/OpenCLRuntime.java) 仅向结构高度缓存和生物群系批任务提供已经编译成功的世界上下文。编译期间和编译失败的维度走 CPU，其他维度可继续使用 GPU。关闭世界时 C2ME 仍可释放原始上下文。
5. 高度缓存或批任务的异步执行出现异常后，后续提交转到 CPU，重启后重新探测。取消任务会保留 GPU。已提交任务可能已经写入区块，其异常交给 C2ME 原有处理流程，避免重放造成重复写入。原生驱动进程崩溃、永久挂起和已中断的区块任务超出此机制的恢复范围。

进程内诊断属性 `plaincraft.opencl.status` 取 `pending`（等待首次枚举）、`cpu`（暂用 CPU 或已禁用）、`gpu`（至少一个维度使用 GPU）。每个维度的编译结果以 C2ME 日志为准。

## 运行环境与构建

- Minecraft 1.21.1、Fabric Loader ≥ 0.19.3、Java ≥ 21。独立 `c2me-opts-accel-opencl` 0.4.0-alpha.0.27 模块本身要求 Java ≥ 25。
- 与 `plaincraft_legacy_gpu_compat` 互斥。目标 C2ME 版本升级时须复核 Mixin 的 `isEnabled`、`allowIncompatibilityFallback` 字段、设备枚举方法、世界上下文和任务签名。
- 使用 Java 21 和 Gradle 9.4.1 运行 `gradle check build`，输出位于 `build/libs/`。`gradle policySmokeTest` 单独运行策略、合并处理器及异步故障回退测试。

---

## 许可证

`未声明`（`src/main/resources/fabric.mod.json` 中未包含 `license` 字段，仓库内无 `LICENSE` 文件）。
---

## 🧩 云游四海生态

本项目属于 **[云游四海（PlainCraft）](https://github.com/My-World-Traveling-the-World)** Minecraft 1.21.1 Fabric 开源模组生态：

- 🌏 **[云游四海组织主页](https://github.com/My-World-Traveling-the-World)** — 全生态 44 个公开模组/组件索引与世界生成架构总览
- 🔌 **[PlainCraft-Worldgen-API](https://github.com/My-World-Traveling-the-World/PlainCraft-Worldgen-API)** — 公共世界生成与负载协同前置契约（`roadweaver_api`）
- 🌊 **[Streams-Reflowing](https://github.com/My-World-Traveling-the-World/Streams-Reflowing)** → 🏯 **[PlainCraft-Great-Wall](https://github.com/My-World-Traveling-the-World/PlainCraft-Great-Wall)** → 🛤️ **[Roadweaver-Remastered](https://github.com/My-World-Traveling-the-World/Roadweaver-Remastered)** — 主世界严格串行生成核心三部曲
