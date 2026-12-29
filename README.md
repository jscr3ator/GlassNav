# GlassNav

Liquid glass for bottom tabs **inside Android apps**. Tap a tab to move the lens, or hold and drag it across the row. Icons, labels, badges and navigation actions stay the app's own.

| | |
| --- | --- |
| ![Liquid glass tab bar in X](docs/screenshots/x.png) | ![Lifted lens over Reels in Instagram](docs/screenshots/instagram.png) |
| ![Lens over Search in Spotify](docs/screenshots/spotify.png) | ![Glass tab bar in Reddit](docs/screenshots/reddit.png) |

![Tapping and dragging between Dawn, Tide, Dusk and Night in the standalone preview](docs/preview.gif)

[Releases](https://github.com/jscr3ator/GlassNav/releases) · [Full preview screen](docs/preview.png) · [Build and test](docs/development.md) · [Report an issue](https://github.com/jscr3ator/GlassNav/issues/new)

## Setup

Requires **Android 13+**. The GlassNav APK's own **Glass** preview needs no root. For other apps you need an active LSPosed-compatible framework (LSPosed, Vector, etc.) backed by root — see below if you don't have one.

1. Install the signed GlassNav APK from [Releases](https://github.com/jscr3ator/GlassNav/releases).
2. In your framework manager, enable **GlassNav** under Modules and scope it to one ordinary app (F-Droid is a good first test).
3. Force-stop that app and reopen it. Tap or drag across its bottom tabs.
4. Add apps one at a time. Remove an app from scope and restart it if its bar looks wrong; disable GlassNav entirely if an app crashes.

**Scope carefully.** Xposed modules run inside the apps you select — keep System Framework, System UI, root managers, banking and password apps out of scope.

### Need root? (KernelSU)

GlassNav's framework sits on top of **[KernelSU](https://github.com/tiann/KernelSU)**. If your bootloader unlocks normally, flash a KernelSU-patched boot image and install an LSPosed-compatible manager as usual.

Some devices (notably recent Samsung models) don't unlock at all. For those, **[DirtyFrag](https://github.com/mitschud/DirtyFrag)** pairs a kernel exploit with a KernelSU manager to grant **temporary, reboot-cleared root** with no bootloader unlock — handy for testing GlassNav without a permanent root install. It's third-party, device-specific and not affiliated with GlassNav: read its own README before using it, and only on a device you own.

## How it finds tabs

GlassNav looks near the bottom of the window for aligned, selectable controls — checking spacing, size, view names and which one is selected. Compose and custom views are read through Android's accessibility node provider. Taps go straight to the app; a drag ends with GlassNav asking the destination to perform its own click, re-checking the target first since the app can swap it mid-gesture.

## Compatibility

A beta — app updates can change what GlassNav recognizes. It refracts the live backdrop where one is drawn behind the row, falls back to a filtered or tinted panel where video or a reserved strip gets in the way, and leaves the bar untouched on secure windows or separately-drawn surfaces (Flutter, WebView). See [test results and limitations](docs/development.md#verification) for specifics.

## Privacy

No Android permissions requested. Detection reads on-screen geometry and label text in memory; rendering uses the app's own graphics layers. No network client, analytics or accessibility service. Logs can include package names and error types — strip identifying details before sharing them.

## Credits and license

Apache-2.0, see [LICENSE](LICENSE). The lens adapts [Kyant's AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) algorithm, as used in [miuix](https://github.com/compose-miuix-ui/miuix) and [KernelSU Manager](https://github.com/tiann/KernelSU/tree/64b69190d1afabf23262391cb55149ce078904ff/manager/app/src/main/java/me/weishu/kernelsu/ui/component). See [third-party notices](assets/NOTICE.txt).
