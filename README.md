# HyperVolume（HyperOS / Android 17）

一个只做一件事的 LSPosed 模块：**多应用同时发声时，最后开始播放的那个应用保持正常音量，其他正在播放的应用被压低。** 只有一个应用发声时完全不干预。

- 适用：Android 16/17 + HyperOS / AOSP
- 框架：libxposed API 102（LSPosed 2.1+ / Vector）
- 版本：3.3.0（控制状态机 + 微信语音静音选项，MIUIX 双页界面）

## 规则（3.0 状态机）

有效音频采用三级置信度：A = 有播放器增益且 >0；B = 取不到增益但持有焦点且前台可见；C = 仅 started、无焦点、不可见 → 忽略（预加载/静音播放器不参与）。

1. 只有音乐发声：**不压低**；
2. 前台 App 静音/未播放：**不压低**，不以“前台”本身触发；
3. 前台 App 从静音切到有效音频：后台音乐平滑压低；
4. 多应用同时发声：**最近开始发声且前台全屏活跃**的应用为主，其余压低；前台全屏优先于焦点，焦点优先于开始时间；
5. 主应用暂停/切歌：1.5 秒内不重选；真正停止后重新选主，没有其他音频则恢复；
6. 小窗/PiP 不算前台，仍是发声候选；只有主屏没有音频应用时才可能成为主；
7. 通话：除通话语音外，其他媒体播放器增益降到 0；结束后按当前音频重新计算恢复；
8. 微信语音播报/语音消息：默认平滑压低；导航播报不再特殊处理，按普通应用规则；打开「微信语音/播报时后台静音」后，微信语音/播报/通话时其他媒体直接降到 0；与通话重叠时通话优先；
9. 系统提示音（通知/截图）、系统 UI、桌面不参与判断；
10. 独占/无法枚举播放器：进入 SUSPENDED，不强行改音量。

**百分比是相对增益**：「后台音量压低至 50%」= 把后台播放器当前输出压到一半，不是把系统媒体音量调成 50%；系统音量档位全程不动。App 自行改系统媒体音量会被拦截。

## 界面（MIUIX 风格）

两页 + 居中紧凑胶囊底栏（参考 HyperNavBar 的 GlassNavigationBar 尺寸，184dp 宽、28dp 圆角）：

- **主页**：大标题、浅色状态卡（圆形状态标记、模块状态、版本徽标、播放中/已压低统计、模块总开关）、
  后台压低卡（开关、微信语音/播报静音开关、压低至数值、20/50/80% 快捷档、压低范围（仅用户安装应用）、运行状态）、运行诊断（关于页，含最近 40 条状态记录与日志导出）；
- **关于**：使用说明、LSPosed 作用域检查、应用版本、模块 API、设备机型（HyperOS marketname，如「小米 17 Pro」）、
  Android 版本、模块状态；
- 底栏只放「主页 / 关于」两个 tab，选中项浅蓝胶囊；页面滚动内容避让底栏；
- 压低数值可点击手动输入（5–80），滑杆拖动与快捷档使用系统 SEGMENT_TICK 震动，并跟随系统触感开关；关闭系统震动时不再反馈。

## 包名

- 包名：io.github.pangy94.hypervolume
- 从旧版 com.hypervolume 升级需要先卸载旧版，再安装 3.3.0，并在 LSPosed 重新勾选作用域。

## 安装

1. 安装 `dist/HyperVolume-3.3.0.apk`；
2. LSPosed → 模块 → 启用「HyperVolume」；
3. 作用域勾选 **系统框架**（`system`）和 **Android 系统**（`android`）；
4. **首次启用重启一次**；
5. 打开 App，顶部显示「已生效」即成功。

> 后续更新无需重启：模块启用 `autoHotReload`，覆盖安装新 APK 后 LSPosed 2.1+ 会在 system_server 内热替换并重装 Hook。

## 实现

`system_server` 内轮询 `AudioPlaybackConfiguration`，按 A/B/C 置信度得到有效音频集合；状态机在 IDLE / MUSIC_ONLY / DUCKED / CALL / TTS / SUSPENDED 之间迁移，每个 tick 从快照全量计算目标，再用 `PlayerProxy.setVolume()` 的绝对增益和 smootherstep 曲线渐变写入。

- 主应用选择：前台全屏 > 焦点 > 最近 activation；1.5 秒停止宽限，避免切歌/暂停误判；
- 压低/恢复/通话/TTS 走同一渐变通道，desired/applied 双表，重复 tick 幂等；
- 只改播放器自身增益，不写 `STREAM_MUSIC` 档位；普通 App 写系统媒体音量会被拦截；
- 播放器注册表读取失败时回退到 `AudioManager#getActivePlaybackConfigurations()`；
- 路由切换、播放器重建、热重载都有重新枚举与包级继承兜底；全部反射调用异常写入诊断。

## 构建与测试

```powershell
py -3 tools\build_apk.py
# dist/HyperVolume-3.2.4.apk

tools\jdk\bin\javac.exe -encoding UTF-8 -classpath "build/classes;tools/android-sdk/platforms/android-37.2/android.jar" -d build/test-classes tools/tests/LogicTest.java
tools\jdk\bin\java.exe -cp "build/test-classes;build/classes;tools/android-sdk/platforms/android-37.2/android.jar" LogicTest

tools\jdk\bin\javac.exe -encoding UTF-8 -classpath "build/classes;tools/downloads/json-20240303.jar" -d build/test-classes tools/tests/ConfigJsonTest.java
tools\jdk\bin\java.exe -cp "build/test-classes;build/classes;tools/downloads/json-20240303.jar" ConfigJsonTest
```

- `DuckPolicy`：21 项决策测试；
- `Config`：24 项 JSON/夹取测试。

## 限制

- 需要系统开启「允许多声音同时发声」，否则前台应用会让后台音乐暂停；
- AAudio 播放器可能没有 `PlayerProxy`，无法压低；
- 系统/应用自身调整媒体音量（例如部分视频应用启动时恢复自己的音量）不属于本模块控制；
- 只调整播放器增益，不修改音量档位/曲线，停用后无残留。

## 目录

```
app/src/main/java/com/multivol/adaptive/
  MainActivity.java      MIUIX 双页 UI（主页/关于）
  Config.java            极简配置（开关 + 压低比例）
  DuckPolicy.java        纯决策逻辑
  ConfigProvider.java    只读配置通道
  xposed/Engine.java     system_server 轮询与套用
  xposed/DuckController.java  播放器发现与 setVolume 增益
  xposed/HookInstaller.java   AudioService 注入
  xposed/ModuleEntry.java     入口与热重载
tools/build_apk.py       离线构建
tools/tests/             桌面 JVM 测试
docs/                    兼容与测试记录
```
