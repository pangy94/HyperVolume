# Privacy

HyperVolume is an offline LSPosed module.

- It does **not** collect, transmit, or sell any data.
- The app reads the installed **user applications** only to let you choose which apps are in the ducking range.
- Diagnostics stay on your device, in Android Settings.System keys multi_volume_diag_v1 and multi_volume_log_v1.
- Exporting a diagnostic log only happens when you tap “导出日志”; the file is written where you choose.
- The module has no network permission.

Removing the app stops new diagnostics. Existing Settings.System entries can be cleared with:
db shell settings delete system multi_volume_diag_v1
db shell settings delete system multi_volume_log_v1
