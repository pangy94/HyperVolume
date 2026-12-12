# Changelog

## 3.2.0
- In-app rolling diagnostics: last 40 state snapshots (state/why/play/pri/tgt/focus/vol/fg), viewable in About → 运行诊断 and included in exported logs.

## 3.1.3
- Navigation announcements are no longer treated as TTS; they follow normal media rules and no longer force music to 0.
- WeChat-only voice/announcement/call handling.

## 3.1.0
- Added “微信语音/播报时后台静音” option: WeChat voice/announcement/call can set other media to 0.

## 3.0.0
- Control logic rewritten as an explicit state machine: IDLE / MUSIC_ONLY / DUCKED / CALL / TTS / SUSPENDED.
- Three-level audio confidence (A/B/C), foreground full-screen priority, focus tie-break, pause/stop grace.
- Smootherstep gain fades, desired/applied tables, retry/restart/route-change recovery.

## 2.x
- MIUIX UI, user-app picker, system-volume write guard, animated About hero, HyperVolume branding.
