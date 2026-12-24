# 雾镜的视角反光与折射

[交互对照](compare.html) 使用自绘晚霞。移动鼠标、触摸拖动或聚焦画面后用方向键改变视角。对照「曲面反光」和「自有场景折射」时，重点看海平线穿过 2 的斜线、8 的下半圈，以及太阳掠过玻璃边缘的位置。网页上的时间固定为 10:28，以便同角度对照。

## 天空时钟 1.4

[正式实现](../../app/src/main/java/com/justin/skyclock/content/GlassFace.kt) 已集成双层 PBR 表盘。每个字形由一层抛光外壳和一层半透明内面组成。内面用折射率 1.48 计算正视时的折射方向，再用等效法线采样自绘光场，近似侧视时的折光变化。两层都随引擎视角变化，不使用循环扫光。局部环境贴图仅作为光源。数字中仍然可以看到原来的 PICO 环境，但不会将海平线或其他应用窗口扭曲成网页示例的样子。

真机运行日志确认十个模型和局部环境光成功加载，默认尺寸下的三维包围盒位于窗口内。主应用支持通过启动参数 previewFace 临时预览指定表盘。选择菜单中的表盘才保存偏好。以下记录保留了早期独立单层实验和着色器对比方法。

## 研究结论

保留共享空间和现有平面窗。让数字有真实的曲面和厚度，交给 PICO 的双眼渲染器计算高光。头部左右移动时，视点相对数字的位置会变，高光会沿着曲面移动。原地只转动视线，眼睛位置变化很小时，高光也应变化很小。应避免将转头角度直接映射成扫光进度。

| 目标 | PICO 6.3.4 的路径 | 验证状态 |
| --- | --- | --- |
| 视角变化时反光移动 | SpatialView、平滑曲面、透明 PBR 与系统环境光 | 独立 APK 已编译，未上机 |
| 海景穿过数字产生弯折 | Shader Graph 计算折射方向，再采样应用自有图像 | 网页对照已验证计算方式，尚未导出 PICO 材质 |
| 折射系统塞舌尔、艺术画廊或别的应用 | 需要系统提供合成背景的采样或异形折射能力 | 当前公开接口未找到支持，不作此承诺 |

[项目版本声明](../../gradle/libs.versions.toml#L5) 为 6.3.4，工作区的 [.pico-env.json](../../../.pico-env.json) 选中 6.3。版本检测结果一致。本次会话未连接知识图谱的 query_graph，核对依据为 PICO 官网、随 SDK 安装的 6.3 文档、公开签名和实际项目编译。

## 空间表盘

原来的[雾镜](../../app/src/main/java/com/justin/skyclock/content/FlatGlassFace.kt) 将静态 PNG 和一次性扫光画在平面上。[实验版](GlassFace.kt) 在同一处嵌入 SpatialView，保留原有工具栏、点击语义、计时逻辑与缩放范围。五个槽位只在时间变化时替换有变化的模型。无需由应用按帧保存或获取用户的头部数据。PICO 的 [HMD Tracking](https://developer.picoxr.com/document/spatial-sdk/hmd-tracking/) 只在 Full Space 提供原始位姿。[进入 Stage](https://developer.picoxr.com/zh/document/spatial-sdk/learn-about-spatial-containers-and-space-states/) 会使其他应用退到后台，因此不用于这个悬浮钟。

[mesh.mjs](mesh.mjs) 沿项目原有的贝塞尔字形生成一体曲面，连笔和交叉处合并为一次表面。主体厚度在缩放前约 30 毫米。生成器逐字检查法线长度、索引、面朝向、闭合边和尺寸。平面窗默认的深度大于数字厚度，实验版将数字背面靠近交互平面，并按窗口实测范围等比缩放。材质的起始参数如下。

```kotlin
val glass = PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
    setBaseColor(Color4(.73f, .86f, .97f, 1f))
    setMetallic(0f)
    setRoughness(.14f)
    setOpacity(.32f)
    setCullingMode(MaterialCullingMode.BACK)
}
```

[透明混合](https://developer.picoxr.com/spatial-api/6.2.8/spatialpack/core/com.pico.spatial.core.ecs.resource/-physically-based-material/set-blending-mode.html) 让高光在低不透明度下仍然可见。该线上页面为较早版，项目 6.3 随附的 BlendingMode 说明 对此定义相同。[系统 IBL](https://developer.picoxr.com/document/spatial-sdk/image-based-lighting/) 提供环境照明，不能据此保证像镜子一样映出其他窗口及其内容。

## 折射的边界

本机 SceneCapture 说明 要求采集者和目标实体同窗。系统磨砂材质提供模糊和高光控制。[模型导入](https://developer.picoxr.com/document/spatial-sdk/model/) 支持 KHR_materials_ior。上述能力均未提供逐像素采样合成桌面的公开接口。

如应用自行提供环境图，可在 Spatial Editor 为同一组网格制作着色器。用 [View Direction](https://developer.picoxr.com/document/spatial-toolkit/spatial-editor-shader-graph-ViewDirection/) 和同一坐标空间的表面法线，取由眼睛指向表面的入射方向。用 [Refract](https://developer.picoxr.com/document/spatial-toolkit/spatial-editor-shader-graph-Refract/) 与空气到玻璃的折射率比约 1 / 1.48 得到折射方向。再沿折射方向采样应用自有的环境贴图，以菲涅耳系数在边缘加强反射，低权重叠回半透明表面，保持其他区域透出原场景。PICO [ShaderGraphMaterial](https://developer.picoxr.com/zh/document/spatial-sdk/shader-graph-material/) 需要 Spatial Editor 导出的 AssetBundle。为保留系统环境，建议柔和的抽象环境光纹理，不把一整张海景贴进画廊。

网页用相同的数字网格，按折射方向偏移自绘背景采样，带轻微色散。它用于观察视觉区别，属于单次折射近似。APK 仅含曲面反光实验，不包含这张海景或网页着色器。

## 重现和验收

在 SkyClock 目录使用 Node.js、JDK 21 和本工程 Android SDK 运行以下命令。第一行只生成网格与自包含网页，第二行还会复制独立项目到 build/optics/probe 并编译测试包。脚本不会安装或启动应用。

```sh
node design/optics/mesh.mjs
node design/optics/build-probe.mjs
```

[实验 APK](../../build/optics/SkyClock-Optics.apk) 名为「雾镜实验」，包名 com.justin.skyclock.optics，首次打开默认使用雾镜。原包 com.justin.skyclock 保持不变。构建、七项原有 JVM 测试、静态布局检查和 APK 签名校验通过。测试不覆盖 PICO 引擎的最终成像。网页已在正视、侧视和两种材质模式下渲染检查。

后续真机验收要看左右平移时 0 和 8 的高光是否连续、静止时是否稳定、放在高处时四档尺寸有没有裁切，以及打开工具栏时视差和点击范围是否一致。还要检查从其他表盘反复切换、番茄钟连续换秒和亮暗场景可读性。若引擎加载或布局失败，实验版会回退为原平面雾镜，并在 SkyClockOptics 日志下记录原因。出现回退时不能将一次性扫光计作视角反光。
