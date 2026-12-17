# GlassNav

Liquid glass for bottom tabs **inside Android apps**. Tap a tab to move the lens, or hold and drag it across the row. The app keeps its icons, labels, badges and navigation actions. The system gesture bar stays unchanged.

<img src="docs/preview.png" alt="GlassNav standalone preview with four tabs above a lake" width="270">

[Releases](https://github.com/jscr3ator/GlassNav/releases) · [Build and test](docs/development.md) · [Report an issue](https://github.com/jscr3ator/GlassNav/issues/new)

## Try it

**Android 13+** is required. The standalone preview works without root. Its **Glass** switch affects only the preview.

For other apps, you need an active LSPosed or Vector installation with legacy Xposed module support. With temporary root, the framework must be active in the current session.

1. Install the signed GlassNav APK from Releases. Open GlassNav to try the preview.
2. Open the framework manager, enable **GlassNav** under **Modules**, and select one ordinary app in the correct Android profile. F-Droid is a good first test.
3. Save work in that app, force-stop it in Android settings, then reopen it. Tap or drag across its bottom tabs.
4. Add other apps individually. If the bar looks wrong, remove that app from scope and restart it. If an app crashes, disable the module before opening the app again.

**Scope carefully.** Xposed modules run inside the apps you select. Leave System Framework, System UI, root managers, banking apps, password managers and other sensitive apps out of scope. Save work before force-stopping an app. A reboot may end temporary root.

## Compatibility

This is a beta. Android has no universal marker for in-app navigation. GlassNav checks position, spacing, tab roles and selection. It can recognize native views, Compose tabs and some custom controls that expose virtual tabs. App updates can change these signals.

| Layout | What to expect |
| --- | --- |
| Feed drawn behind the row | The lens refracts the live backdrop. |
| Feed ends above the row | The glass can reflect a filtered strip of the nearby page. A uniform page may look flat. |
| Video overlapping the row | The renderer can switch to a tint to avoid exposing cutouts. |
| Secure or software-rendered window | GlassNav skips the effect. |
| Flutter, WebView or separately drawn controls | The app may keep its original bar. |

The previous 0.9.23 build showed glass in 11 apps on a Galaxy S25+ running Android 17, including Instagram, Spotify, YouTube, Canvas Student and LibreTube. That was one device and a limited set of screens. The current beta has separate [test results and limitations](docs/development.md#verification).

## Privacy

The APK requests no Android permissions. Rendering uses the app's own graphics layers. Detection reads UI geometry, tab state, artwork and label measurements in memory. GlassNav uses touch coordinates and can read the gravity sensor during a hold. It has no network client, analytics, screen recorder or separate accessibility service.

Android logs can include package names, bar dimensions, rendering mode and error types. Remove identifying details before sharing logs or screenshots.

## Credits and license

GlassNav is licensed under [Apache-2.0](LICENSE). The lens adapts [Kyant's AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) algorithm, as used in [miuix](https://github.com/compose-miuix-ui/miuix) and [KernelSU Manager](https://github.com/tiann/KernelSU/tree/64b69190d1afabf23262391cb55149ce078904ff/manager/app/src/main/java/me/weishu/kernelsu/ui/component). See [third-party notices](assets/NOTICE.txt).
