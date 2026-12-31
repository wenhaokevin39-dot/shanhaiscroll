# Contributing to ShanhaiScroll / 参与贡献山海书简

Thank you for helping expand mod compatibility through **ShanhaiScroll**!
感谢你参与完善 **山海书简（ShanhaiScroll）** 的外部模组适配层！

---

## 1. License & Inbound = Outbound / 授权协议与双向一致原则

**ShanhaiScroll** is licensed under **GNU LGPL-3.0-only**.

By submitting a Pull Request, patch, or other contribution to this repository, you agree that (**Inbound = Outbound**):
1. Your contribution is your own original work, or you have full legal authority to submit it under **GNU LGPL-3.0-only**;
2. Your contribution is licensed under **GNU LGPL-3.0-only** (no additional CLA required);
3. You have **not** copied code from incompatible licenses or closed-source mods.

提交 Pull Request、补丁或其他贡献即表示你同意（**Inbound = Outbound**）：
1. 你的贡献为本人原创，或你已获得将其以 **GNU LGPL-3.0-only** 授权提交的完整合法权限；
2. 你的贡献以 **GNU LGPL-3.0-only** 协议授权合并（无需额外签署 CLA）；
3. 你的贡献未复制来自不兼容协议或闭源模组的代码。

---

## 2. Strict One-Way API Boundary / 严格单向 API 边界

To preserve the clean three-track license boundary:
- Adapters in `ShanhaiScroll` may **ONLY** import:
  - `tangyuan.api.*` (**MIT**)
  - Optional `fangtang.api.*` (**MIT**)
- **Never** import internal packages from Tangyuan core (`tangyuan.gl.*`, `tangyuan.vanilla.*`, `tangyuan.hud.*`, etc.), Fangtang core, or other All-Rights-Reserved modules.
- LGPL-3.0 community contributions in `ShanhaiScroll` **never** flow back into All-Rights-Reserved core modules.
- This boundary is enforced automatically by `shanhaiscroll.verify.ApiBoundaryCheck`.

为维持清晰的三轨授权边界：
- `ShanhaiScroll` 内的适配器**仅允许**导入 `tangyuan.api.*`（**MIT**）以及可选的 `fangtang.api.*`（**MIT**）；
- **严禁**导入汤圆核心内部包或任何 All Rights Reserved 模块的内部实现；
- `ShanhaiScroll` 中的 LGPL-3.0 社区贡献**绝不会**回流进入核心闭源模块；
- 构建脚本会通过 `shanhaiscroll.verify.ApiBoundaryCheck` 自动强制检查此边界。

---

## 3. Three-Layer Anti-Backfire Rules / 三层防反噬规范

Every new adapter or target-mod mixin MUST follow ShanhaiScroll's safety architecture:
1. **`MixinGuardConfig` Gating**: Every optional mod adapter must be toggleable via config so users/packs can disable a single mod's adapter cleanly.
2. **Zero-Classload Preflight (`MixinPreflightCheck` / `TangyuanMixinPlugin` style gating)**: Check target mod/class availability safely without eagerly loading optional mod classes when absent or incompatible.
3. **`AdapterCircuitBreaker`**: Catch runtime anomalies, log clearly, and latch the affected adapter OFF (falling back to vanilla rendering for that mod) without crashing the client or impacting other adapters.

新增任何模组适配器或 Mixin 时，必须遵循三层防反噬规范：
1. **`MixinGuardConfig`**：所有可选模组适配均须可独立开关；
2. **零类加载预检**：在确认目标模组与目标类存在前不得提前加载可选依赖类；
3. **`AdapterCircuitBreaker`**：运行时异常必须捕获、记录日志并熔断单个适配器（回退至目标模组原版渲染），不得拖垮客户端或其他适配器。

---

## 4. Build & Required Verification (JDK 17) / 构建与必跑检查

Always use **JDK 17** (`C:\Program Files\Java\jdk-17\bin` on Windows):

```powershell
$env:PATH = "C:\Program Files\Java\jdk-17\bin;$env:PATH"
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

Before opening a PR, verify that all automated checks pass:
- **`ApiBoundaryCheck`** — Confirms strict `tangyuan.api.*` / optional `fangtang.api.*` boundary.
- **`MixinVerifyCheck`** — Confirms all mixins, target classes, and hooks resolve cleanly.
- **`MixinPreflightCheck`** — Confirms zero-classload gating and preflight safety.
- **`CubeJsonCheck`** — Validates cube JSON parsing invariants (if relevant).
- **Jar cleanliness** — Zero test/verify classes, `pack.mcmeta`, `icon.png`, and `META-INF/LICENSE` present.
