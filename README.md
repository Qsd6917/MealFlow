<img src="images/mealflow.svg" width="88" alt="食序">

# 食序 · MealFlow

[English](README_EN.md)

一个简洁的 Android 饮食记录应用。打开「记一餐」就能粘贴食材清单，也可以从常用食物中选择、手动填写热量或使用可选的 AI 辅助。

## 从一份清单开始

```text
100g香菇 鸡蛋两个
豆腐200g每百克223千焦
小葱25g 姜丝适量
```

选择「智能解析」「仅本地」或「AI 解析」，点击「生成预览」。智能模式可能向配置的 AI 服务发送输入内容，离线请选「仅本地」。所有识别结果需手动确认，待补项可明确选择不计热量。

在清单前加上「白菜豆腐汤：」或在预览时填写菜名，即可合并记录。可调整食用比例，也可填写成品重量和实际食用重量。首页点餐次和菜名查看明细。没有注明每百克的标注按整份处理。不能确定重量的毫升数和「适量」不会自动当成克。鸡蛋按每个约 50 克估算，可修改。

- **今日**展示四餐、摄入量和营养素。个人目标可选，饮水与运动可展开。
- **自定义**支持按每百克、整份或仅名称与热量记录。包装值优先，小型内置食物表只提供参考。缺少营养数据时统计可能偏低。
- **趋势**支持按周和近 30 天回看。设置中提供数据导入和导出。

## 隐私

清单解析和自定义记录不需要账号或 API Key。AI 功能由用户自行配置，调用时会把输入的文字或照片发送给所选服务商，可能产生费用。请勿公开密钥、签名文件、个人备份或带个人信息的截图。识别与能量估算仅供个人记录。

## 构建

需要 JDK 17、Android SDK Platform 35、Build Tools 35.0.0 和 Platform Tools。使用 Android Studio 打开根目录，或设置 JAVA_HOME 和 ANDROID_HOME。首次构建需要联网。最低 Android 8.0。

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows 使用 PowerShell 运行 `./dev.ps1 check` 检查环境，`./dev.ps1 build` 编译并测试，`./dev.ps1 run` 安装到已授权真机并启动。多设备时追加 `-Serial 设备序列号`。调试包位于 `app/build/outputs/apk/debug/`。应用 ID 为 `dev.qdy.mealdiary`。不要用不同签名覆盖已有安装。

## 许可与致谢

本项目基于 [cdz-hy/NutriTracker](https://github.com/cdz-hy/NutriTracker/tree/60fae82dc1a62cd64c11f8788021a5276b28e9e2) 修改，沿用 [GNU GPL v3](LICENSE)。感谢上游作者及贡献者。2026-12-18 起由 Qsd6917 修改导航、首页、食材解析、批量入账、趋势展示和构建流程。images 目录中的旧版截图来自上游，界面以当前构建为准。
