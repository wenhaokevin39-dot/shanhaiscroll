## Summary / 改动摘要
- What does this PR add or fix? / 本次 PR 新增或修复了什么内容？

## Target Mod & Tested Versions / 目标模组与测试版本
- Mod name & version (e.g. `examplemod 1.2.3`):
- Minecraft / Forge version: `1.20.1 / 47.4.11`
- Tangyuan version tested: `0.28.1`
- Tested with Oculus/Iris shaderpack? (Yes / No — specify pack & version):

## Checklist / 提交前检查清单
- [ ] Follows the 3-layer anti-backfire architecture (`MixinGuardConfig`, zero-classload preflight, `AdapterCircuitBreaker`).
- [ ] Imports ONLY `tangyuan.api.*` (MIT) and optional `fangtang.api.*` (MIT) — no core internal packages.
- [ ] `build.ps1` completed with exit code 0 using JDK 17.
- [ ] `ApiBoundaryCheck` passed.
- [ ] `MixinVerifyCheck` passed.
- [ ] `MixinPreflightCheck` passed.
- [ ] Tested in-game (or explained why runtime testing was not possible).

## Licensing Confirmation / 授权确认（必选）
- [ ] **Inbound = Outbound (GNU LGPL-3.0-only)**: I confirm that this contribution is my original work (or I have full legal authority to submit it) and that submitting this Pull Request licenses it under **GNU LGPL-3.0-only**. / 本人确认本贡献为原创（或已获得完整合法授权），提交即同意以 **GNU LGPL-3.0-only** 协议授权合并。
