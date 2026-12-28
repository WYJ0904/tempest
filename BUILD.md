# Tempest 1.0.0

项目针对 Windows 上 Minecraft Java 26.4.1 的未混淆类名构建。Java 25，Fabric Loader 0.20.1，Fabric API 0.170.0+26.4.1。构建只读取本机版本描述、游戏 JAR、依赖库和 Fabric API 的内嵌模块。没有下载脚本，无需 Gradle。测试配置见 [PLAY.md](PLAY.md)。

## 本机构建

解压到可写目录，进入本文件所在目录。使用 Python 3.10 以上版本，在 PowerShell 中运行

```powershell
py -3 build.py
```

脚本默认读取 %APPDATA%\.minecraft 下的 libraries、runtime\java-runtime-epsilon、versions\26.4.1-Fabric 0.20.1。版本目录中需有与目录同名的完整合并版 JSON 和 JAR，以及 mods\fabric-api-0.170.0+26.4.1.jar。若目录不同可先设置以下环境变量。TEMPEST_JDK 指向含 bin 子目录的 JDK，MC_VERSION_DIR 指向具体版本。

```powershell
$env:MC_HOME = 'D:\Games\.minecraft'
$env:MC_VERSION_DIR = 'D:\Games\.minecraft\versions\26.4.1-Fabric 0.20.1'
$env:TEMPEST_JDK = 'D:\Java\jdk-25'
py -3 build.py
```

build/classes 为本项目的构建缓存，重建会清空其中的文件。结果为当前目录中的 Tempest-1.0.0.jar。应用到其他启动器时，如 JSON 只包含继承字段，请使用已合并依赖的配置构建。

## 代码结构

- src/tempest/Tempest.java 注册管理员指令，按服务器刻更新局部风场、自然事件和有上限的方块破坏。
- Settings.java 读取配置。Storm.java 包含服务端广播的事件、涨退曲线和风眼轨迹。
- WeatherView.java 接收事件、插值、触发原版声音与粒子，并使用游戏的 RenderPearl 创建离屏缓冲。
- mixin/WeatherPass.java 在世界渲染后、3D HUD 前插入两次绘制。扩展到其他 MC 版本时请先核对注入点和投影约定。
- resources/assets/tempest/shaders/include/common.glsl 从深度还原相机射线。core/volume.fsh 计算漏斗云、雨幕和沙尘体积。core/resolve.fsh 合成原场景、碎片、近景雨丝、闪电和洪水。
- 低、中、高档体积缓冲各边约为原分辨率的 1/4、1/3、1/2。视觉水面无方块更新。一个主世界最多一个事件，事件不持久化。

## 回归步骤

在独立且可丢弃的主世界，执行 /tempest demo，分别触发四种天气。验证 /tempest stop 清除效果、换档生效、参数越界被拒、退出重进默认不续播事件。地面实体对照可用 /tempest damage 0 和 /tempest damage 1。避免在重要存档内测试破坏。内部录屏控制器独立于本项目，发行构件不读取外部控制文件。

源码均为本项目实现。未分发 Minecraft、Fabric、Iris、Sodium、Littoral 的程序或素材。

## 隔离测试

`py -3 build.py --qa` 附加生成 `build/tempest-lab.jar`。仅在全新、隔离、不联机的测试实例安装它和主模组。测试工具会自动创建或打开 Lab 世界，读取工作目录中的 `do.txt`，执行其中的本地游戏命令并删除该指令文件。仅使用自己准备的指令，例如单行 `tempest demo`，结束时用 `tempest stop`。不要导入他人的指令文件。详细命令见 [PLAY.md](PLAY.md)。
