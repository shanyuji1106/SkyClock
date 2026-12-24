# 天空时钟

PICO Space Pro 共享空间应用，基于 PICO Spatial SDK 6.3.4。应用名为「天空时钟」，包名为 com.justin.skyclock。可直接看[云丝慢流和换字预览](design/motion.mp4)，也可单独看[云迹开场书写](design/cloud.html)。两段预览的背景仅用于展示，头显透出原场景。

## 使用

打开应用时会显示主栏，十秒无操作后自动收起。点数字可重新打开。表盘和大小菜单会保持展开，点「完成」收起或点「返回」回到主栏。展开期间点到数字不会关闭菜单。工具栏采用三组独立的 PICO 薄磨砂胶囊，选中底为可滑动的半透明中性色。时间模式把时间与番茄钟、表盘与大小、收起分开。番茄钟模式把计时操作放在中间，右侧合并设置和收起。番茄钟进度条仍用系统常规磨砂材质。工具栏不参与数字的尺寸计算。把指针移到窗口底边唤出系统控制条，再把它拖到想看的高度和角度。先试「大」，放到天空后再按需要调「超大」或「巨幕」。

- **时间** 显示系统时区的 24 小时时间，精确到分。与倒计时共用一组数字。
- **番茄钟** 点「开始专注」计时 25 分钟。可暂停、继续、重置。到时停在 00:00，提示完成，点「开始休息」进入 5 分钟休息。休息结束可再开始专注。重置总是回到专注起点。
- 切回时间或让头显休眠，番茄钟都会继续计时，系统校时不影响运行中的倒计时。应用不可见时停止刷新，回到前台立即更新。头显重启、无法识别开机次数或首次从旧版恢复时，按保存的系统截止时间恢复。结束提示仅在番茄钟界面显示，无系统通知或声音。
- **表盘** 点选后立即生效并记住。若旧表盘已下架，升级后首次打开会显示云朵并展开表盘菜单。云朵适合塞舌尔，以灰蓝色的细云丝书写。[雾镜](design/optics/README.md) 采用双层立体数字。左右移动头部时，外沿反射环境光，内层产生有视差的折光感。系统背景保持透明可见。冰川是宽圆肩的冰蓝磨砂曲面，暮金是中央带浅槽的暖金属曲面。两者都随视角和照明变化。
- **云朵动态** 数字的笔画和冒号的云心保持原位，外缘细云丝随风缓慢舒展。首次打开时，时间像手写一样浮现。换分钟时，只有变化的数字散开再聚拢，用时 1.92 秒。番茄钟缩小换字幅度，用时 0.42 秒。打开工具栏期间，前景云丝与主层合并绘制，让出指针命中区域。
- **大小** 四档依次请求 990 × 374、1800 × 680、2250 × 850、2700 × 1020 dp。也可拖动系统窗口边角等比缩放。实际尺寸由系统决定。

## 窗口研究

根据 [PICO 的窗口声明文档](https://developer.picoxr.com/document/spatial-sdk/register-window-containers/) 和本机 SDK 6.3 随附文档，系统平面窗口默认宽高 1280 × 720 dp。本机 6.3.4 模板在启动 Activity 的元数据里明确写了 1080 × 640 dp，因此模板运行时会覆盖系统默认值。[空间容器说明](https://developer.picoxr.com/zh/document/spatial-sdk/learn-about-spatial-containers-and-space-states/)给出典型初始距离约 1.75 米。共享空间默认窗口的首次摆位归系统管理，无法在启动配置中指定仰角。用户手动摆到前上方 45°，时钟不会跟着头部转动。

[AndroidManifest.xml](app/src/main/AndroidManifest.xml) 的 pico.spatial.windowcontainer.defaultsize 设为 1800x680，单位 dp。resizetype 为 2，结合 [Main.kt](app/src/main/java/com/justin/skyclock/Main.kt) 的 windowConstraints 指定最小和最大尺寸。resizerestriction 为 1 以保持比例，worldscaletype 为 1 让系统随距离调整物理尺寸。materialbackground 为 0 使环境可透出，captionbar 为 1 让控制条自动隐藏。运行中手动选档位时将 dp 换算成 px 再请求系统缩放。初版实机读到宽 1800 dp、高 680 dp、320 dpi，对应 3600 × 1360 px。2700 dp 是本项目根据设计指南选定的最大宽度。

## 构建

使用 JDK 17 和 Android SDK 35。在项目根目录用 Gradle Wrapper 编译和运行单元测试，无需连接头显。发布包由平台签名。

```sh
./gradlew testDebugUnitTest assembleDebug
./gradlew lintDebug assembleDebugAndroidTest
./gradlew assembleRelease
```

FaceCheck 是用于设备端离屏绘制的 Instrumentation 测试，单独安装测试包后执行，会重新启动目标进程。它核查三个立体表盘的网格数据、二维回退图和天空表盘前后两层的绘制结果。材质和双眼深度需要在共享空间中确认。计时逻辑的 JVM 单元测试随构建脚本执行。

表盘、底图和图标的来源见 [artwork.md](design/artwork.md)。正常安装直接使用已生成的资源。修改 Cirrus.kt 的路径后，使用 Node.js 和 ImageMagick 依次更新纹理与预览。最后一步另需 JDK 21 和支持 libx264 的 FFmpeg。

```sh
node design/cirrus.mjs
node design/wisps.mjs
node design/pearl.mjs
node design/optics/mesh.mjs
node design/optics/studio.mjs
node design/preview.mjs
./design/render-motion.sh
```
