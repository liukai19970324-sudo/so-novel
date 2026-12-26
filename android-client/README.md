# So Novel 安卓客户端

在 [so-novel](https://github.com/liukai19970324-sudo/so-novel) 的 Web 模式基础上做的安卓客户端。

它把 So Novel 的 WebUI 装进一个原生 Android 应用中：记住服务器地址、顶部菜单（刷新 / 浏览器打开 / 切换服务器）、文件上传选择器，以及把导出的 EPUB/TXT 直接下载到手机。

> **重要：需要先在电脑 / NAS / Docker 上启动 So Novel 的 Web 服务。**
> So Novel 的后端是 Java 21 + Jetty + Javet(V8)，不能直接塞进普通 APK，所以安卓端作为客户端连接你的服务，搜索、解析、导出仍然由服务端完成。

## 下载安装

- 直接下载：[so-novel-android-client-v1.0.0.apk](https://github.com/liukai19970324-sudo/so-novel/releases/download/android-client-v1.0.0/so-novel-android-client-v1.0.0.apk)
- 或打开 [Releases](https://github.com/liukai19970324-sudo/so-novel/releases/tag/android-client-v1.0.0)
- 手机安装 APK（需要允许“安装未知来源应用”）

最低 Android 8.0（API 26）。

## 第一步：在电脑上启动 Web 服务

以 Windows 服务端为例：

1. 下载 [So Novel 服务端 Release](https://github.com/freeok/so-novel/releases)（`sonovel-windows.tar.gz`），解压
2. 用记事本打开 `config.ini`，找到：

   ```ini
   [web]
   enabled = 0
   port = 7765
   ```

   把 `enabled = 0` 改成 `enabled = 1`，保存

3. 双击 `sonovel.exe`
4. 在电脑浏览器打开 <http://localhost:7765>，能看到 So Novel 页面就说明成功了
5. 查看电脑的局域网 IP：命令行运行 `ipconfig`，找到 `IPv4 地址`，例如 `192.168.1.100`

也可以在 Docker 里运行：

```bash
docker run -d --name sonovel -p 7765:7765 \
  -e JAVA_OPTS='-Dmode=web' \
  -v /sonovel/downloads:/sonovel/downloads \
  ghcr.io/freeok/sonovel:latest
```

> 确认手机和电脑连接同一个 Wi-Fi；
> Windows 防火墙如果弹出提示，要允许 So Novel / Java 访问专用网络。

## 第二步：手机连接

1. 打开 So Novel 安卓客户端
2. 服务器地址填：`http://192.168.1.100:7765`（换成你电脑的 IP）
3. 点“连接并保存”

连接成功后进入 WebUI，可以搜索、下载、查看已下载书籍。

## 客户端功能

- 首次进入显示连接页面，自动保存服务器地址，下次直接进入
- 顶部菜单：刷新页面 / 在浏览器中打开 / 切换服务器 / 使用说明
- 点击书籍下载链接时，交给 Android 系统下载器，保存到 **下载/SoNovel**，有完成通知
- 支持网页里的文件上传（例如导入规则 / 配置文件）
- 返回键优先在网页内后退
- 支持 HTTP 局域网地址（`usesCleartextTraffic`）
- 无 AndroidX、无第三方依赖，APK 体积小

## 常见问题

**连接失败 / 一直转圈**

- 电脑浏览器能不能打开 `http://localhost:7765`？
- `config.ini` 的 `[web] enabled` 是否改成 `1` 并重启了 `sonovel.exe`？
- 手机浏览器试 `http://电脑IP:7765`，如果不通就是局域网/防火墙问题
- 确认地址里带端口 `7765`
- Docker 部署时确认映射了 `-p 7765:7765`

**下载的书在哪？**

手机文件管理器的 `下载/SoNovel` 文件夹；下拉通知栏可以看到系统下载进度。该下载是“服务端已导出的成书 → 手机”，不会重新抓取。

**为什么不能脱离电脑单独用？**

后端依赖 Java 21、Jetty、Javet(V8) 等桌面 JVM 组件，Android 上无法直接运行；如果以后上游提供纯移动端书源引擎，可以再替换这一层。本客户端已把连接、下载、文件选择等移动端体验补齐。

## 从源码构建

项目是纯 Android Java（无 AndroidX）。

本次 APK 是本地用 JDK 17 + Android SDK 34 + Gradle 8.9 构建的：

```bash
cd android-client
gradle assembleRelease
# 输出：app/build/outputs/apk/release/app-release.apk
```

仓库里附带了一份现成的 GitHub Actions 配置：`android-client/ci/build-android-client.yml`。
把它复制到 `.github/workflows/build-android-client.yml` 并提交后即可自动构建 APK、
创建 `android-client-v1.0.0` Release；这一步需要 GitHub 授权带 `workflow` 权限。

## 目录结构

```
android-client/
├── app/src/main/AndroidManifest.xml
├── app/src/main/java/com/liukai/sonovel/MainActivity.java   # 全部逻辑
├── app/src/main/res/drawable/ic_launcher.xml                 # 图标
├── app/build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```
