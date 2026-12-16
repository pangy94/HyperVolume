# Changelog

## 3.5.3
- Add a quick restart button at the top-right of Home. Tapping it opens a floating
  bottom card with a "系统框架" checkbox; confirming soft-restarts the framework via
  root, so a changed LSPosed scope takes effect without rebooting the whole phone.
- The restart card is now a floating inset card (rounded on all corners, margins on
  every side) instead of a full-width bottom sheet; it shows a single-line warning
  and only the one scope that HyperVolume actually uses.
- Remove the About → 支持 → 重启作用域 row; the quick restart entry now lives only
  at the top-right of Home.
- Remove the unused `android` scope from `scope.list` and clean README/help text so
  the install guide only asks for the System Framework scope.
- Bump to 3.5.3 (versionCode 82).

## 3.5.2
- Add a "重启作用域" option under About → 支持. It uses root to soft-restart the
  Android framework (zygote / system_server) so a newly selected LSPosed scope takes
  effect without rebooting the whole phone. The phone kernel is not rebooted, but all
  apps close while the framework reloads. First use requires granting HyperVolume
  superuser access in the root manager (e.g. ReSukiSU / KernelSU); otherwise it
  reports failure and a manual reboot is still required.

## 3.5.1
- Restore the 3.3.0 interface (Home / About pages, styles and wording); the
  HyperOS-style redesign from 3.5.0 is withdrawn.
- Keep the background update check from 3.5.0 (GitHub release metadata, at most once
  per 6 hours). About → 支持 has a permanent "检测版本更新" row showing the current
  version; when a newer release exists it gains a "有更新" badge, and tapping it opens
  an update dialog whose "前往 GitHub 更新" button opens the corresponding GitHub
  release page in a browser. No banner is shown.
- Query both the official Xposed repository and the personal GitHub repository and
  keep whichever release is newest, so a build published only on GitHub is still
  detected even when the official repository lags behind.
- Ducking behaviour is unchanged from 3.3.0.

## 3.5.0
- New HyperOS-style interface with two pages (Home / About); light and dark themes
  reworked, spacing and corner radii unified.
- The app now checks GitHub for a newer release in the background on launch (at most
  once per 6 hours) and shows a banner on Home when one exists; About offers a manual
  check and a direct link to the download page. The module itself does not access the
  network.
- The Home hero shows at a glance whether the module is active, how many apps are
  playing, and how many are ducked.
- Ducking behaviour is unchanged from 3.3.0.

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
