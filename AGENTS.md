# 食序开发约定

先读 [README](README.md) 和 [当前状态](STATUS.md)，再查 [产品与技术约定](MEMORY.md) 和 [变更历史](HISTORY.md)。与实测不符时，以代码和复测结果为准，修正对应入口。

- 用中文沟通。在 AndroidLab 目录内运行命令。先检查 git status -sb、git branch -vv 和远端地址。多个会话共用同一工作树和手机，先确认分工，避免同时安装、触控或覆盖未提交改动。
- 保持界面简洁，优先复用现有组件、食谱及数据库。涉及数据结构时检查旧版本迁移、备份恢复、历史记录和统计。
- 每阶段运行 ./dev.ps1 build（若 PowerShell 策略拦截，用 `powershell -ExecutionPolicy Bypass -File ./dev.ps1 build`）。涉及界面时用 adb devices 核对目标，运行 `powershell -ExecutionPolicy Bypass -File ./dev.ps1 run -Serial <设备序列号>` 覆盖安装，自行检查真机界面、滚动、键盘及手势导航区。
- 保留应用 ID、签名、已有记录和配置。验证优先停在草稿，写入测试使用隔离数据。不得清库或卸载来解决升级问题。
- 不提交密钥、设备标识、用户饮食记录、个人截图、签名文件或本机构建目录。临时文件用项目 .scratch，验证后清理自己创建的文件。
- 按实际结果更新 STATUS.md，重要里程碑写入 HISTORY.md。区分构建、单元测试、真机和真实 API 验证。发布时保留上游署名及 GPL v3 许可。

## Agent skills

### Issue tracker

GitHub issues on `Qsd6917/MealFlow` via `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Default five canonical triage labels (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context layout (`GLOSSARY.md` and `docs/adr/`). See `docs/agents/domain.md`.
