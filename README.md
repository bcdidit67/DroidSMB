# DroidSMB

DroidSMB 把 Android 手机上的一个目录共享给局域网内的电脑。它在应用私有目录中通过 PRoot 运行 Debian 和 Samba，支持 SMB2/SMB3。使用默认端口 **4450 不需要 Android root**。内置终端、日志和可选的 SSH 服务，方便管理 Debian 环境。

**状态：实验性 · 0.1a（versionCode 27）· Android 8.0+ · ARM64**

这里提供源码，不附带已签名的发行版、Debian 系统镜像或 Samba。此版本使用可校验的 Termux 原生依赖和新的矢量图标。PRoot 与旧版不同，尚需在 ARM64 真机验证服务启停、文件读写、后台运行和 SSH 登录。请先用非重要文件测试，不要开放到公网。

[从源码构建](#从源码构建) · [开始共享](#开始共享) · [排查](#排查) · [参与开发](CONTRIBUTING.md) · [第三方声明](THIRD_PARTY_NOTICES.md)

## 从源码构建

建议使用 Linux。准备 JDK 21、Python 3.9+（含 `lzma`）、GNU binutils（`ar`），以及 Android SDK Platform 37.0、Build-Tools 36.0.0、Platform-Tools。设置 `JAVA_HOME`、`ANDROID_HOME`。用 Android Studio 时打开 [POC](POC/) 目录。

```sh
cd POC
python3 prepare_native.py
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

1. [原生准备脚本](POC/prepare_native.py) 仅在构建机运行。从 Termux 主站或清华镜像获取锁定的三个 ARM64 包，先核对包的 SHA-256，再读取四个指定文件，适配 Android 库名并核对[输出摘要](POC/native.sha256)。不安装 `.deb`，不需要 root。原生文件留在本地，Gradle 打包前会再次检查。
2. 首次运行 Gradle 需要联网获取工具及依赖。Wrapper 固定为 9.6.0，AGP 9.3.2，Kotlin 插件 2.3.21，目标 JVM 17。可先用 `./gradlew :app:verifyNativeRuntime` 单独检查原生依赖。
3. 调试包在 `app/build/outputs/apk/debug/app-debug.apk`，包名 `com.droid.smb`。不同机器的调试签名通常不同，**不要为覆盖安装而卸载含有重要数据的旧版**。可改用 `./gradlew -PparallelDebug :app:assembleDebug` 构建独立的 `com.droid.smb.preview`，两者数据不互通。

**离线或镜像已轮换？** 若已有[指定版本的三个包](THIRD_PARTY_NOTICES.md#原生运行时)，保留原始文件名，改用 `python3 prepare_native.py --deb-dir /path/to/debs`。这只替代原生依赖的下载，不替代 Gradle 缓存。已有不同版本的原生文件时先自行备份并移出 `app/src/main/jniLibs/arm64-v8a`。不要跳过校验或直接改用同名新包。

## 开始共享

1. 准备 Android 8.0 及以上的 ARM64 设备。建议预留至少 1 GB 空间，并使用可信网络。APK 不附带 Debian 或 Samba。
2. 首次打开时，从清华、阿里云、中科大镜像下载 Debian 12 Bookworm ARM64，或导入来源可信的 `rootfs.tar.xz`。自动模式以各站实际 HTTPS 索引响应时间排序，不是 ICMP ping；可手动指定首选站点。下载的文件必须匹配该站该构建的 SHA-256，校验值缺失或不符会换源。本地导入没有远程校验，请自行核实来源。
3. 如果已经解压过 rootfs，直接走「设置 → Debian 环境 → 安装 Samba」，或点主页状态卡。**不用重置或重新下载。** 进入终端时会先修复 DNS、配置服务启动策略，并将默认 Debian 软件源切换到清华。rootfs 下载偏好不改变 apt 镜像。
4. 点「打开终端执行」只会预填命令。确认内容后，点「执行」或键盘发送键：

   ```sh
   apt update && apt install -y samba && echo SMB_INSTALL_DONE
   ```

   请等 apt 配置软件包完成。应用在前台检查 `smbd`、`smbpasswd` 和 dpkg 包状态，不需要点「我已完成」。命令失败时请保留终端错误输出，不必重置 Debian。
5. 在「共享」选择目录，默认共享应用私有的 `share`。在「设置 → SMB 账户与连接」查看用户名和密码。初始用户名为 `pocuser`，密码按安装随机生成。覆盖升级不会自动改名或重置密码。
6. 在主页开启「SMB 服务」。支持自定义端口的客户端可连接 `smb://<手机局域网地址>:4450/poc`。Windows 文件资源管理器通常使用 445；已获得 root 授权的设备可选择启用 445 → 4450 重定向，再访问 `\\<手机局域网地址>\poc`。自动重定向默认关闭。仅在可信局域网内共享，用完停止服务，勿将 SMB 端口暴露到互联网。

## 设置与终端

设置首页按「连接」「工具与环境」分组，与主页使用相同的边界回弹。二级页带进出转场，点顶栏返回箭头或使用系统返回键回到分类。主题、取色、模糊、悬浮底栏和缩放在「外观与显示」；镜像、安装进度与重置在「Debian 环境」。

- **快捷命令**：点终端右上角「快捷」展开 MIUIX 分组菜单。上方可启停、清屏、发送 Ctrl+C、暂停/恢复滚动；向上滑动菜单浏览下方命令，系统返回键可收起菜单。默认提供当前目录、应用共享目录、磁盘空间、Debian 版本、Samba 版本与刷新软件包索引。点选只预填，若已写草稿会询问是否替换。请检查后再执行。
- **自定义**：从「快捷 → 管理快捷命令」或「设置 → 终端与快捷命令」进入。可添加、编辑、删除及恢复默认列表，最多 12 条；每条为单行命令，最多 512 个字符。命令保存在本机，勿写入密码、私钥或令牌。终端中的 `/mnt/share` 指应用默认共享目录，不随「共享」页选定的其他路径变化。
- **修改 SMB 登录**：先停止 SMB，再到「SMB 账户与连接 → 修改账户」。仅改名可将密码留空；也可设置 8–64 字符的新密码或生成随机密码。新凭据在下一次启动 SMB 时生效，共享名仍为 `poc`。请断开客户端旧连接再登录。当前管理一个 SMB 账户，不修改 Debian 登录用户；改名通过 smbd 专用 PRoot 映射和独立密码库实现，不覆写现有共享配置。若用户名、UID 或共享用户规则冲突，保留原配置，不要重置环境。

## 从电脑 SSH 登录手机 Debian（实验性）

1. 手机和电脑连接同一可信局域网。在「设置 → SSH 远程终端」检查环境。未安装 OpenSSH 时点「填入安装命令」，在终端确认并执行，完成后返回并刷新。安装与启动是两个独立操作，APK 不附带 OpenSSH。
2. 在电脑上准备 Ed25519 密钥对。没有时可在电脑运行 `ssh-keygen -t ed25519`，不要覆盖已有密钥。将 **公钥**（`.pub` 中以 `ssh-ed25519` 开头的一行）粘贴到手机；切勿传输私钥。默认端口 2222，可选 1024–65535（4450 除外）。
3. 检查公钥与局域网地址，手动确认启动。只绑定选定的私有 IPv4，不使用 SMB 密码，不允许密码登录或端口转发。按页面给出的 `ssh -p <端口> root@<局域网地址>` 在电脑连接；首次信任前请比对手机显示的主机指纹。若不匹配请停止，不要忽略告警。
4. 登录是 Debian 内的 root，并非 Android 系统 root。PRoot **不是安全隔离边界**，登录者可能访问应用可读写的数据。SSH 默认关闭，不随 SMB 启停，也不自动恢复。用完立即从该页停止，并确认电脑会话已断开；换网络后重新检查。尚需在目标 Android/PRoot 环境验证交互登录与后台行为。

## 排查

- **安装中断，提示创建 `status-old` 被拒绝**：v23 起 PRoot 启用硬链接兼容模式。请保留现有数据升级，重新打开终端；确认没有其他 apt/dpkg 任务后点「填入恢复命令」并检查、执行。检测到未提交的 dpkg 日志时，预填命令为 `dpkg --configure -a && apt update && apt install -y samba && echo SMB_INSTALL_DONE`。第一步如失败，请保留第一条错误，不要删除锁文件、`status` 或 `updates`，也不要重置 rootfs。
- **无法解析域名**：停止终端再启动，以刷新当前网络的 IPv4 DNS；取不到时使用 `223.5.5.5`。在「日志 → PROOT」搜索 `ROOTFS_NET_OK` 或 `NET_PREP_`。终端是管道会话而非完整 PTY，Ctrl+C 由前台程序决定是否处理。
- **启动后看不到共享**：检查 `SMBCONF_CREATED`、`POC_USER_READY` 和 `SMBD_EXIT`。apt 自带的 `smb.conf` 若不含 `[poc]` 会被保留，此时使用独立的 `droidsmb.conf`。目录权限和系统存储限制仍然生效。
- **smbd 启动后约 1–2 秒自动退出**：v24 已修复。Samba 4.17 的前台模式会监视继承的 stdin，应用只写入 `smbpasswd` 所需的两行并 flush，不会提前关闭管道；请安装 v24 或更新版本后再排查日志。
- **日志**：显示当天四个模块的最近记录，支持搜索、仅看异常、暂停刷新及长按选取。分享日志前仍需自行检查路径和其他隐私信息。
- **重置**：先停止 SMB、SSH 和终端，再到「设置 → Debian 环境 → rootfs 管理」确认。此操作会删除 Debian 内的软件、SSH 主机密钥、配置以及保存在里面的文件。不要把它当作继续安装的入口。

## 权限与反馈

- 网络权限用于下载、检测网络和提供局域网服务。前台服务、通知与唤醒锁用于服务运行和状态提示，不保证系统不会回收进程。
- 共享应用私有的 `share` 目录不需要授予所有文件访问权限。选择其他目录时，访问范围受 Android 版本和授权限制。只共享确实需要的目录，避免共享存储根目录。
- 反馈前请阅读[参与开发](CONTRIBUTING.md)。不要公开密码、密钥、设备地址、完整日志或含有私人文件名的截图。

## 许可

DroidSMB 自有代码遵循 **GPL-2.0-or-later**，见 [GPL v2](LICENSE) 和各文件声明。含 Apache-2.0 代码的组合按「或更高版本」中的 [GPL v3](LICENSES/GPL-3.0.txt) 处理，第三方部分保留原许可。源码和 APK 的分发内容不同，二进制再发布前请阅读[第三方声明与分发清单](THIRD_PARTY_NOTICES.md)。
