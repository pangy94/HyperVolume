# Changelog

## 3.3.0
- Application ID changed to io.github.pangy94.hypervolume for the LSPosed module
  repository. The old com.hypervolume build must be uninstalled before installing
  this version, and the LSPosed scope must be enabled again.
- Heartbeat now carries the module package; the app ignores heartbeat data written by
  another package/old build, so a stale module cannot make the new app look active.
- Includes the 3.2.4 landscape volume-gesture fix.

## 3.2.4
- Fix in-app landscape volume gestures (Douyin/video apps): allow relative
  `adjustStreamVolume` / `adjustSuggestedStreamVolume` calls while still blocking
  apps from forcing an absolute STREAM_MUSIC value.
- Hardware keys and the system volume panel keep working.

## 3.2.3
- Remove internal error line (`底层: ...`) from the home screen; diagnostics remain
  available in About → 运行诊断 and in exported logs.

## 3.2.2
- Four distinct status labels: 模块未加载 / 总开关关闭 / 压低已关闭 / 已生效.
- “模块未加载” now means no module heartbeat (LSPosed disabled, wrong scope, or
  process not injected), instead of the ambiguous “未生效”.

## 3.2.1
- Turning off “后台播放压低” now shows “压低已关闭” instead of the incorrect green
  “已生效”.

## 3.2.0
- In-app rolling diagnostics: last 40 state snapshots (state/why/play/pri/tgt/focus/vol/fg),
  viewable in About → 运行诊断 and included in exported logs.

## 3.1.3
- Navigation announcements are no longer treated as TTS; they follow normal media
  rules and no longer force music to 0.
- WeChat-only voice/announcement/call handling.

## 3.1.0
- Added “微信语音/播报时后台静音”: WeChat voice/announcement/call can set other
  media to 0.

## 3.0.0
- Control logic rewritten as an explicit state machine: IDLE / MUSIC_ONLY / DUCKED /
  CALL / TTS / SUSPENDED.
- Three-level audio confidence (A/B/C), foreground full-screen priority, focus
  tie-break, pause/stop grace.
- Smootherstep gain fades, desired/applied tables, retry/restart/route-change recovery.

## 2.x
- MIUIX UI, user-app picker, system-volume write guard, animated About hero,
  HyperVolume branding.
