# 山海书简 · ShanhaiScroll (`0.18.2`)

> **基于汤圆（Tangyuan）MIT 公共 SPI 的开源外部模组适配层（LGPL-3.0-only）**  
> **Open-source external mod adapter layer built solely on Tangyuan's MIT public API (`LGPL-3.0-only`)**

---

## TL;DR

- 📜 **协议 / License**：**GNU LGPL-3.0-only** — 欢迎通过 Pull Request 贡献新的模组适配器（详见 [`CONTRIBUTING.md`](./CONTRIBUTING.md)，遵循 **Inbound = Outbound**）。
- 🔗 **前置依赖 / Required**：需要客户端安装 **[Tangyuan（汤圆）](https://github.com/wenhaokevin39-dot/tangyuan)** `0.18.0+`（推荐 `0.28.1`）。
- 🔒 **严格单向边界 / Strict API Boundary**：仅导入 `tangyuan.api.*`（**MIT**）及可选 `fangtang.api.*`（**MIT**），由 `ApiBoundaryCheck` 强制验证，零核心闭源内部依赖。

---

## 已支持的第一批适配器 / Supported Wave-1 Adapters

| Adapter ID | Target Mod | Version Range | Accelerated Content / 加速内容 |
| --- | --- | --- | --- |
| `mts` | **MTS (Immersive Vehicles)** | `[24.0.0,)` | 载具模型批量 GPU 实例化渲染（支持主通道/阴影通道与冷缓存可选桥接） |
| `tacz` | **TaCZ (Timeless and Classics Zero)** | `[1.1.0,)` | `BedrockModel` / `BedrockPart` 枪械与配件 GPU 渲染 |
| `geckolib` | **GeckoLib** | `[4.0,)` | `GeoRenderer` / `GeoBone` 实体与方块模型渲染 |
| `superbwarfare` | **SuperbWarfare (SimpleBedrockModel v2)** | `[0.8,)` | `SimpleBedrockModel` v2 载具与武器模型 GPU 实例化 |
| `touhou_little_maid` | **TouhouLittleMaid** | `[1.5,)` | `GeoMesh` / `BedrockPart` 女仆模型渲染 |
| `yes_steve_model` | **OpenYSM (`yes_steve_model`)** | `[2.6,)` | 骨骼调色板 GPU 蒙皮渲染、缓冲复用、距离自适应动画降频与遥测 |

> All target mods are **optional** soft dependencies — only installed adapters activate.  
> 所有目标模组均为**可选**软依赖，仅在对应模组存在时自动激活。

---

## 三层防反噬安全架构 / 3-Layer Anti-Backfire Architecture

为确保外部模组更新或第三方环境差异不会拖垮客户端或其他适配器，山海书简内置三层防护：

1. **配置级开关（`config/shanhaiscroll-mixins.properties` / `MixinGuardConfig`）**：每个可选模组的适配器与 Mixin 均可独立开关，方便整合包或玩家精准禁用单一目标模组适配。
2. **零类加载预检（`MixinPreflightCheck`）**：在加载任意目标 Mixin 之前以字节码/类名级方式检测目标模组与目标类是否存在，绝不提前加载缺失或版本不兼容的可选类。
3. **运行时熔断器（`AdapterCircuitBreaker`）**：单个适配器遇到异常时立即捕获日志并自动熔断回退至目标模组原版渲染，不影响汤圆核心及其他适配器正常运行。

---

## 生态链接 / Ecosystem Links

- **[`tangyuan`](https://github.com/wenhaokevin39-dot/tangyuan)** — 汤圆核心 GPU 渲染引擎（运行必需依赖）
- **[`tangyuan-api`](https://github.com/wenhaokevin39-dot/tangyuan-api)** (**MIT**) — 独立公共 SPI（`API_VERSION = "1.3"`）
- **[`mooncake`](https://github.com/wenhaokevin39-dot/mooncake)** — 基准测试与 `/mooncake diag` 诊断工具
- **Issue Tracker**：<https://github.com/wenhaokevin39-dot/shanhaiscroll/issues>
- **贡献指南**：[`CONTRIBUTING.md`](./CONTRIBUTING.md)

---

## 本地构建与校验 / Building & Verification (JDK 17)

`build.ps1` 不含任何本机私有路径。请创建已被 `.gitignore` 忽略的 `local.paths.ps1`（或传入 `-Game` / `-VersionDir` 或设置环境变量 `MC_GAME_DIR` / `MC_VERSION_DIR`）：

```powershell
$env:PATH = "C:\Program Files\Java\jdk-17\bin;$env:PATH"
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Game "<path-to-.minecraft>" -VersionDir "<path-to-version-dir>"
```

构建自动执行：`ApiBoundaryCheck`、`MixinVerifyCheck`、`MixinPreflightCheck`、`CubeJsonCheck`、`MtsProjectionCheck`、`MtsColdFallback`、`MtsColdIntegration` 与 jar 纯净度检查（确认包含 `pack.mcmeta`、`icon.png`、`META-INF/LICENSE` 且无测试类）。

---

## 授权协议 / License

Copyright (c) 2026 `Wenhao_Kevin39` and ShanhaiScroll contributors.  
Licensed under **GNU Lesser General Public License v3.0 only (`LGPL-3.0-only`)** — see [`LICENSE`](./LICENSE) (packaged in the release jar as `META-INF/LICENSE`).
