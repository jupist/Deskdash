<h1 align="center">Deskdash</h1>

<p align="center">
  An always-on dashboard for the tablet or phone on your desk.<br>
  Clock, calendar, weather, music, alarm and more, as tiles you arrange yourself.
</p>

<p align="center">
  <a href="https://github.com/jupist/Deskdash/releases">Download</a> ·
  <a href="#install">Install</a> ·
  <a href="#build">Build</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

![The Deskdash dashboard: clock, agenda, weather, now playing, important dates and a checklist](docs/hero.png)

## Arrange it in seconds

Press and hold any tile, then drag it where you want it; the tiles around it make room. Drag a corner to resize, tap a tile for its settings, and undo any step. Save different arrangements as presets and switch between them.

<p align="center"><img src="docs/edit.gif" alt="Holding the weather tile, moving it into the empty corner and widening the agenda" width="720"></p>

## Change it from your phone

The tablet sits across the room; your phone is in your hand. Put Deskdash on both, pair once with a six-digit code, and the phone becomes the tablet's remote. It shows the tablet's own dashboard: hold a tile to rearrange, tap one to change it, and open the tablet's settings to switch its theme, weather place, alarm, important dates or night hours. Every change lands on the tablet as you make it.

There's no account and no server. The two find each other on your Wi-Fi and talk directly, over an encrypted connection only paired phones can open. If a phone is mostly a remote, set it to open straight onto the tablet.

<p align="center"><img src="docs/remote.gif" alt="On the phone, holding the weather tile and dropping it lower; the tablet's dashboard rearranges to match" width="760"></p>

## Make it yours

Six colour themes, each in dark or light (one follows your wallpaper). Four font sets, or your own font files. Hide the top bar for a cleaner screen, and use any mix of the 19 tiles at any size. Or start from a ready-made preset for a study desk, work, bedside, kitchen or music.

![Four dashboards in different themes, fonts and layouts](docs/themes.png)

## Three styles and a photo frame

**Classic** is the look above. **Cells** draws the clock, charts and meters in squares, like a departure board. **Dots** is black and white with dotted figures, and red for the present moment. Each style keeps its own arrangement, so you can switch in *Settings › Appearance* and back again without losing anything.

**Photo mode** fills the screen with a folder of your photos, with the time, weather and next event on top. Start it by hand, after a while without a touch, or as the screensaver.

![The Cells style, the Dots style in dark and light, and photo mode](docs/styles.png)

## At home on any screen

Layouts adapt to phones and tablets, in landscape or portrait. After the hours you choose, night mode dims everything down to a large clock with your next alarm and event. Tap the weather for the next 24 hours and the week ahead.

![A phone layout, the night clock and the weather forecast](docs/screens.png)

## Tiles

| | |
|---|---|
| **Time** | Clock (digital or analog), world clocks, your day as one line, and the days left until the important dates you add (or pick from your calendar) |
| **Calendar** | One agenda from device calendars, iCal links, `.ics` files and Google Calendar |
| **Weather** | Current conditions, hourly and 7-day forecast for your location or any place |
| **Music** | Now playing with art and controls for the music app you choose |
| **Alarm & timers** | Alarm with repeat days and snooze; timer, stopwatch and focus sessions. They ring over the lock screen and survive reboots. |
| **Everyday** | Checklist (its own items, a Google Tasks list or a Todoist project), sticky note, quote of the day, photo frame |
| **Apps** | Favourite apps, recently used apps, app shortcuts |
| **System** | Battery, storage and network; volume and brightness; ambient rain or noise |

It's also built to stay on: it keeps the screen awake while charging, can be your home screen or screensaver, protects against burn-in, and works offline. There's no account or tracking, and your whole setup exports to a single backup file.

## Install

Download the APK from [Releases](https://github.com/jupist/Deskdash/releases) and open it on your device. Deskdash needs Android 8.0 or newer.

A short setup on first launch covers theme, location, calendars and permissions; you can skip any step and find everything later in **Settings**. A few optional extras:

- **Home screen:** set Deskdash as your home app so it's always there. The ⋮⋮⋮ button opens your other apps.
- **Screensaver:** *Settings › Display & power › Screensaver* shows the dashboard while the device charges.
- **Remote control:** on the tablet, turn on *Settings › Remote control › Edit from another device* and tap **Pair**. On the phone, the same page lists the tablet; tap it and enter the code. Both need to be on the same Wi-Fi (guest networks usually keep devices apart).
- **Samsung:** add Deskdash to *Battery › Background usage limits › Never sleeping apps* so alarms aren't delayed.
- **Tasks:** *Settings › Tasks* connects Todoist (paste your API token from Todoist's *Settings › Integrations › Developer*) or Google Tasks; then pick a list in a Checklist tile's settings.
- **Updates:** Deskdash isn't in an app store, so *Settings › About* tells you when a new version is on GitHub and takes you to it. Opening Settings checks at most once a day; you can turn that off.

> [!NOTE]
> **Signing in with Google won't work in the downloaded APK.** Google hasn't verified the app, so it only lets in accounts the developer has added by hand; anyone else sees "access blocked". This affects Google Tasks and *Connect Google account* only. For Google Calendar you don't need it: calendars synced to the device show up by themselves, or paste the calendar's iCal link. Todoist works for everyone. To use Google sign-in, [build the app with your own OAuth client](docs/GOOGLE_CALENDAR.md).

## Build

You need JDK 17 or newer and the Android SDK (platform 36).

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # or set ANDROID_HOME
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Release builds use the debug key unless you add a git-ignored `keystore.properties` next to `settings.gradle.kts`:

```properties
storeFile=deskdash.jks
storePassword=…
keyAlias=deskdash
keyPassword=…
```

`./gradlew test lintRelease` runs the unit tests and lint, as CI does on every push.

## Code

Kotlin and Jetpack Compose in a single activity, using Compose foundation only (no Material).

| Package | Contents |
|---|---|
| `board/` | Grid model, layout fitting, presets and the drag-and-resize editor |
| `modules/` | The tiles; each is a `Module` with its content and settings |
| `calendar/` | Device, iCal and Google sources merged into one event list |
| `tasks/` | Google Tasks and Todoist lists for the Checklist tile |
| `alarm/` | Alarm and timer scheduling, the ringing service and the alarm screen |
| `ui/` | Theme, shared components, settings, night screen and onboarding |
| `remote/` | Remote control: local network discovery, pairing and the encrypted connection |
| `data/`, `system/`, `media/` | Settings, weather, backup, permissions, location and media sessions |

Weather comes from [Open-Meteo](https://open-meteo.com) and place search from [Photon](https://photon.komoot.io). [CREDITS.md](CREDITS.md) lists all data, sound and font sources.
