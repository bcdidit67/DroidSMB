# 第三方代码与分发说明

源码包含下列 UI 适配和构建工具，不携带 Android 原生运行时、系统镜像、签名文件或 APK。构建时取得的依赖不因此改用 DroidSMB 的许可证。

## 仓库内的代码

- [MIUIX](https://github.com/compose-miuix-ui/miuix/tree/v0.9.4/example/shared/src/commonMain/kotlin/component) — Copyright 2026, compose-miuix-ui contributors。示例中的液态玻璃效果源自 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) — [Copyright 2025 Kyant](https://github.com/Kyant0/AndroidLiquidGlass/blob/master/LICENSE)。上游代码按 [Apache License 2.0](LICENSES/Apache-2.0.txt) 提供。
  - [FloatingBottomBar.kt](POC/app/src/main/java/com/droid/smb/FloatingBottomBar.kt) 和 [liquid](POC/app/src/main/java/com/droid/smb/liquid/) 适配了导航栏、包名与应用样式。
  - [anim](POC/app/src/main/java/com/droid/smb/anim/) 中的拖动、手势及高光实现含上述示例对应代码。项目将手势拆出，并调整 Android 帧回调、指针处理和着色器。各文件保留上游及本项目修改的说明。
- [Gradle Wrapper](https://github.com/gradle/gradle/tree/v9.6.0) — Apache License 2.0。启动脚本和 Wrapper JAR 来自 Gradle 9.6.0。可对照官方 [Wrapper JAR SHA-256](https://services.gradle.org/distributions/gradle-9.6.0-wrapper.jar.sha256) 校验；Gradle 发行包的校验值固定在 [Wrapper 配置](POC/gradle/wrapper/gradle-wrapper.properties)。

DroidSMB 自有源文件声明 GPL-2.0-or-later。Apache-2.0 与 GPL v2-only 不兼容；在含上述 Apache 代码的组合中使用 [GPL v3](LICENSES/GPL-3.0.txt)，不将上游单独文件改为 GPL v2-only。参见 [Apache 软件基金会兼容性说明](https://www.apache.org/licenses/GPL-compatibility.html)。

## 原生运行时

[准备脚本](POC/prepare_native.py) 锁定 [Termux 主仓库 aarch64 索引](https://packages.termux.dev/apt/termux-main/dists/stable/main/binary-aarch64/Packages) 中的下列输入。包级 SHA-256 在脚本内，四个 Android 输出的 SHA-256 在 [native.sha256](POC/native.sha256)。Termux 仓库会滚动更新，请保留已核验的输入。表中许可是 Termux 配方标注，不能替代实际源码中的逐文件声明。

| 输入包 | Android 输出 | 源码及打包信息 |
| --- | --- | --- |
| `proot_5.1.107.106_aarch64.deb` | `libproot_exec.so`、`libproot_loader.so` | [PRoot v5.1.107.106](https://github.com/termux/proot/tree/v5.1.107.106) · [配方](https://raw.githubusercontent.com/termux/termux-packages/master/packages/proot/build.sh) 标注 GPL-2.0 |
| `libtalloc_2.6.0_aarch64.deb` | `libtalloc.so` | [talloc 2.6.0 源码](https://www.samba.org/ftp/talloc/talloc-2.6.0.tar.gz) · [配方](https://raw.githubusercontent.com/termux/termux-packages/master/packages/libtalloc/build.sh) 标注 GPL-3.0 |
| `libandroid-shmem_0.7_aarch64.deb` | `libandroid-shmem.so` | [libandroid-shmem v0.7](https://github.com/termux/libandroid-shmem/tree/v0.7) · [配方](https://raw.githubusercontent.com/termux/termux-packages/master/packages/libandroid-shmem/build.sh) · [BSD 3-Clause 声明](LICENSES/libandroid-shmem.txt) |

Android 将 `lib*.so` 解压到应用原生库目录。脚本重命名 PRoot 和 loader；静态 loader 内容不变。其余三个 ELF 的 RUNPATH 改为 `$ORIGIN`，并将 PRoot 依赖名和 talloc 的 SONAME 从 `libtalloc.so.2` 改为 `libtalloc.so`。只对校验通过的固定输入执行上述更改，不执行包内脚本。

## Gradle 依赖与设备端软件

直接依赖见 [app/build.gradle](POC/app/build.gradle)。MIUIX、AndroidX、Compose、Kotlin、协程和 Apache Commons Compress 等由 Gradle 获取。XZ for Java 1.9 的 Maven 元数据声明为 Public Domain。JUnit、Robolectric 和 Compose 测试组件仅用于相应测试配置。声明版本可能被依赖解析调整，发布时应以 `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` 和实际 APK 内容为准。

Debian 由用户在设备上下载或导入，Samba 和可选的 OpenSSH 通过 Debian 软件包管理器另行安装。它们不属于这里发布的源码或默认构建生成的 APK。

## 公开 APK 前另行核对

1. 逐项确认原生软件的实际授权范围、链接关系与版本兼容性，特别是 PRoot 与 talloc。不能仅凭包管理器中的版本标签作结论。
2. 对应本次二进制保存并按许可提供匹配的完整源码、补丁、构建配方和本项目适配脚本。上面的链接可能随时间改变，不是完整对应源码的交付或书面要约。
3. 核对实际打包的依赖、版权、许可证和 NOTICE，确认随发行物提供所需材料。不要直接把调试 APK 或旧版运行库作为正式发行物。
