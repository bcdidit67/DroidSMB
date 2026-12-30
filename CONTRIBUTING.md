# 参与 DroidSMB

欢迎提交可复现的问题、文档勘误和小范围改动。涉及共享范围、网络监听、root 权限或数据迁移的改动，请先说明用途和影响。

## 报告问题

请提供应用版本、Android 版本、CPU 架构、是否使用 root、复现步骤、期望与实际结果。连接问题可补充客户端类型、端口以及失败发生在启动、登录还是读写阶段。只摘录必要且脱敏的日志行。

请勿上传密码、私钥、公钥全文、设备地址、个人路径、完整终端记录、rootfs、签名文件或未遮盖的截图。涉及隐私或安全的问题优先使用托管平台的私密报告功能；若未开启，请先请求私下联系，不要在公开讨论区披露敏感细节。

## 本地验证

按 [README](README.md#从源码构建) 准备 SDK 和原生依赖，在 `POC/` 下运行：

```sh
# 修改界面时运行。Robolectric 使用 Android 16 沙箱，首次需联网，不连接手机。
./gradlew -PuiTests :app:testDebugUnitTest --tests '*MiuixInteractionTest'

# 以普通配置测试并打包，勿在 APK 构建时加 -PuiTests。
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

真机验证请使用独立测试数据和可信局域网。可用 `-PparallelDebug` 隔离现有安装；不要为运行测试卸载用户应用或重置已有 Debian 环境。报告中请区分本地测试与真机结果。

## 提交前

- 一次改动聚焦一个问题，说明行为差异、验证命令与未覆盖的场景。修改关键逻辑时尽量补回归测试。
- 保留上游版权与许可证声明。引入代码或图片时提供来源、版本、授权和修改说明，更新[第三方声明](THIRD_PARTY_NOTICES.md)。
- 变更原生依赖时同时核对包与输出摘要，在新目录中验证构建，并在 ARM64 设备重测。不要提交下载的包、生成的 `.so`、SDK 配置、签名或构建产物。
- 在仓库根执行 `git diff --cached --check` 和 `git diff --cached --stat`，检查实际准备提交的内容。
