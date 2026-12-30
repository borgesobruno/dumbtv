# dumbtv home

A home screen for Fire TV that does one job: show your apps and your HDMI inputs.

<p align="center">
  <img src="../docs/assets/screens/home.png" alt="dumbtv home: a clock, an Apps row and an Inputs row" width="720">
</p>

- **Under 200 KB.** Plain Java and Android views. No AndroidX, Kotlin, Compose, Play
  Services or any other library.
- **Suggestions only if you ask.** Besides its own updates (below), it goes online for
  the optional suggestions banner from TMDB (popular titles on Prime Video, Disney+,
  Max…) and for [What to watch](#what-to-watch). Neither connects until `tmdb.key=` is
  set in home.conf; then TMDB is contacted with your key, country and language, and
  YouTube when What to watch plays a trailer. Netflix's suggestions come from
  the TV itself; when Netflix posts none (signed out, or not installed), TMDB's
  popular Netflix titles stand in, and without the app OK opens them in Stremio.
- **Updates from this repo's releases.** Options › Updates checks
  `releases/latest/download/update.json` once a day (or now, from Options › Check for
  updates), downloads the newer APK, checks its SHA-256 and hands it to Android's
  installer, which asks on screen. It needs one grant, given once:
  `adb shell appops set tv.dumbtv.home REQUEST_INSTALL_PACKAGES allow`. Publish with
  `./launcher/build.sh && ./launcher/publish.sh` after bumping `version.env`;
  `update.url=` in home.conf points elsewhere.
- **TV sleep, if you want it.** Options › TV sleep sets how long the TV waits before
  its screen goes off and it sleeps (Fire OS counts a paused video as idle). It needs
  two grants, given once:
  `adb shell appops set tv.dumbtv.home WRITE_SETTINGS allow` and
  `adb shell pm grant tv.dumbtv.home android.permission.WRITE_SECURE_SETTINGS`.
- **No other permission on Fire OS 7 and 8.** It declares three more (usage access,
  task order, boot completed), each limited to Android 8.1 and earlier, for the Fire
  OS 6 Keeper below. Check: `aapt2 dump permissions dumbtv-home.apk`.
- **No ads, no account, no analytics.**
- About 60–70 MB of memory with the home screen showing, about 37 MB while an app
  plays (measured on a Fire TV Edition television with 1.4 GB of RAM).

## What to watch

With a TMDB key set, a clapperboard appears beside the + at the top right. It opens a
catalogue of films and series: rows of ideas that change from one visit to the next, and
filters by genre, theme, years, length, rating, country and service. Filters › Languages
keeps to the languages you watch (yours and English until you choose). Stay on a title
and its picture gives way, after a second, to its trailer; left alone, the trailer takes
the whole screen. The trailers of the titles around it are fetched ahead, up to five, so
that the next one starts at once. OK opens the title in the service's app or in Stremio,
hold OK for more (your list, already seen, more like this). Back goes up to the tabs,
then to All, then home.

It runs in a process of its own, `:watch`, the only one that loads a web view (for
YouTube's player). Leaving it by Back, HOME, another app or standby ends that process
and the player with it, so the home screen stays as light as before. When the TV is
short of memory it fetches fewer trailers ahead, then none, then does without trailers.
`watch=off`, or Options › What to watch, hides the button.

## Install

You need `adb` and a TV with ADB debugging on.

```sh
adb connect <tv-ip>:5555         # accept "Allow USB debugging?" on the TV
./launcher/install.sh            # download, check the SHA-256, install, take over HOME
```

The APK comes from this repository's
[releases](https://github.com/humblemuzzu/dumbtv/releases/latest), and `install.sh`
refuses it if the checksum differs from the one in `version.env`. Installing the
APK by hand works, but HOME only switches over once `install.sh` (or
`scripts/launcher.sh`) has set up the HOME hook described below.

Undo: `./launcher/install.sh --undo` gives HOME back to Amazon's launcher.

## Using it

| Remote | Does |
|---|---|
| OK | open the app, or switch to the input |
| Hold OK, or ☰ Menu | Move, Rename, Hide, App info |
| With Child lock on: hold ☰ Menu for 3 s | Options |
| Move mode | ◀ ▶ moves the tile, ▲ ▼ moves it a line in the grid, any other key drops it |
| Up from the top row | Options and Settings |
| Back on the home screen | jump to the first tile |
| On an input: Back | back to the home screen |
| On an input: ☰ Menu | show the input's name again |
| Hold HOME | Fire OS quick menu (Amazon's, unchanged) |

**Options** cycles each setting with ◀ ▶ or OK:

| Setting | Choices |
|---|---|
| Language | automatic (the TV's), English, Français, Português (Portugal) |
| Home button opens | dumbtv home, or the TV's own home screen, Amazon's or Android TV's (HOME is left alone) |
| Accent | white, blue, cyan, green, amber, red, pink, violet |
| Tiles | small, medium, large |
| Layout | rows, or a grid that wraps to as many columns as fit |
| App order | your order, or recently used: the apps row re-sorts on each return home, newest first. It counts apps opened from dumbtv home, plus apps opened any other way (voice, another app) on Fire OS 6, where the launcher already has usage access. Apps never opened keep your order after the rest |
| App names | on focus, always, never |
| Clock | system, 24-hour, 12-hour |
| Memory meter | hidden, shown: free memory under the date, with a bar of what is in use; amber, with "running low", when Android reports low memory or under 15% is free. It only shows the numbers: it closes and frees nothing, and needs no permission |
| Inputs row | shown, hidden |
| Open inputs with | Automatic, the TV's app, dumbtv home (see below) |
| Background | black, graphite, midnight, image, adaptive, adaptive tint |
| Image dim, wallpaper rotation | for image backgrounds |
| Child lock | off, on: hides Options and Settings and turns off Hold OK and ☰ Menu on tiles, so the home screen only opens apps and inputs (see below) |
| App tile style | original (default), Afterglow: uppercase names inside the tile, a brand-color fade into black, a grayscale installed app icon in the corner, and a thin focus border |

Below them: Next wallpaper, which apps and inputs appear on the home screen, a
reset for order, names and hidden tiles, and **Open Amazon's home screen**. Apps
without a TV banner, like the Appstore, start hidden; tick them to add them.

**Afterglow** changes app tiles only, in both rows and grid layouts. Select it in
Options or set `tile_style=afterglow` in `home.conf`. The name remains visible inside
each tile regardless of the App names setting; input tiles are unchanged.
Known apps use locally defined colors; other apps use the selected accent.
Corner icons come from installed apps, so no brand-logo files or downloads are
needed. Missing icons still leave the name visible. Switching back to Original
restores the normal banners and App names behavior. Background and layout remain
separate choices.

| Grid layout | Adaptive background | Adaptive tint |
|---|---|---|
| ![Grid layout](../docs/assets/screens/grid.png) | ![Adaptive background](../docs/assets/screens/adaptive.png) | ![Adaptive tint](../docs/assets/screens/tint.png) |

## HDMI inputs

**Options › Open inputs with** decides what an input tile does:

- **Automatic** (default): the TV's own app, when exactly one app other than
  Amazon's Live TV claims the input; otherwise the launcher's own screen. Amazon's
  Live TV claims every input and then opens its settings or a channel scan.
- **The TV's app**: always hand the input to the TV's app, as releases up to 1.1
  did.
- **dumbtv home**: always use the launcher's own screen. It uses Android's public
  `TvView`: the picture, the input's name for a moment, and "No signal" when nothing
  is connected. Back returns to the home screen, and HOME releases the input at
  once. Nothing new is requested to do this.

## Child lock

For a TV children use. **Options › Child lock › On** hides the Options and Settings
buttons and turns off Hold OK and ☰ Menu on tiles, so nobody can move, rename or hide
a tile, or reach App info, from the home screen. Apps and inputs open as usual.

To change something, **hold ☰ Menu for 3 seconds** on the home screen: Options opens,
and Child lock › Off brings everything back. A short press does nothing. Over adb,
`lock=off` in `home.conf` does the same.

It keeps small hands out of dumbtv home; it is not a PIN, and it cannot lock what
Fire OS owns. Holding HOME still opens Fire OS's own quick menu (on a Fire TV Edition
TV: Inputs, Apps, Picture, Sound, Sleep Timer), and a remote's app buttons, or its
Settings button where it has one, still work. A PIN on dumbtv's buttons would leave
those doors open just the same. Fire OS has its own Parental Controls
under Settings › Preferences, which use your Amazon PIN; dumbtv leaves them alone.

## The settings file

Everything lives in one text file on the TV:

```
/sdcard/Android/data/tv.dumbtv.home/files/home.conf
```

```ini
# sand sage mist white stone slate graphite moss ocean plum charcoal onyx navy forest wine, or #RRGGBB
accent=slate
# xsmall small medium large xlarge
tiles=medium
# rows grid
layout=rows
# custom recent (recent = newest first; the history stays in the app's private storage)
order=custom
# focus always never
labels=focus
# auto 24h 12h
clock=auto
# off on
memory=off
# on off
inputs=on
# auto tv home
switch=auto
# black graphite midnight image adaptive adaptive-tint ambient (the banner, blurred)
background=black
# 0 20 40 60 80, image backgrounds only
dim=40
# off visit hourly daily daytime (visit = every return to the home screen)
rotate=off
# off on
lock=off
apps.order=com.amazon.firetv.youtube,org.videolan.vlc
apps.hide=org.videolan.vlc
apps.show=com.amazon.venezia
inputs.hide=com.droidlogic.tvinput/.services.AV1InputService/HW1
name.com.droidlogic.tvinput/.services.Hdmi2InputService/HW6=PS5
# on off: the suggestions banner (Netflix's own, plus TMDB's with a key)
picks=on
# A TMDB API key or read access token (themoviedb.org > Settings > API). Empty = offline.
tmdb.key=
# on off: the What to watch button (it needs tmdb.key)
watch=on
# app stremio: where OK on a TMDB suggestion goes (hold OK for the service's app)
picks.open=app
# never 15 30 60 120 240: minutes before the TV sleeps (Options > TV sleep, needs two grants)
sleep=never
# 3 to 10, or off: seconds per suggestion
picks.speed=5
# 5 8 12 16: suggestions the banner takes turns with
picks.max=8
# scrolls fixed: the banner scrolls away with the rows, or stays while they move
header=scrolls
# 0 4 6 8 10 12 14 16 20 24 32: card corner radius in dp
corners=10
# Rows made from the remote (Options > New row), and the names of Apps and Inputs
rows=mf3k2a
row.mf3k2a.name=Stream
row.mf3k2a.apps=com.netflix.ninja,com.amazon.avod
apps.title=Apps
```

Comments go on their own line. Back it up with `adb pull`, restore it with
`adb push`; changes apply the next time the home screen comes back.

### Wallpapers

No permission is needed: the launcher reads its own folder.

- **One wallpaper:** push it as `wallpaper.jpg` (or `.jpeg`, `.png`, `.webp`) into
  the folder above and set `background=image`.
- **Several:** push them into a `wallpapers/` subfolder, with any names, and pick a
  rotation. While that folder has images, `wallpaper.jpg` is ignored.

```sh
adb shell mkdir -p /sdcard/Android/data/tv.dumbtv.home/files/wallpapers
adb push *.jpg /sdcard/Android/data/tv.dumbtv.home/files/wallpapers/
```

### Fire OS 8: where adb can write

On Fire OS 8 (Android 11) `/sdcard/Android/data/<app>` is closed to `adb`: listing,
reading and pushing all fail with `Permission denied`, so none of the commands above
work there. The launcher also looks in its own media folder, which `adb` can still
write:

```
/sdcard/Android/media/tv.dumbtv.home/home.conf
/sdcard/Android/media/tv.dumbtv.home/wallpapers/
```

```sh
adb shell mkdir -p /sdcard/Android/media/tv.dumbtv.home/wallpapers
adb push *.jpg /sdcard/Android/media/tv.dumbtv.home/wallpapers/
adb push home.conf /sdcard/Android/media/tv.dumbtv.home/home.conf
```

Wallpapers are read from both folders, in name order. A settings file pushed there
is applied once, the next time the home screen comes back, and wins over what the TV
has; what was applied is remembered, so the same push is not applied twice and a
later change in Options is not overwritten by it.

`rotate=daytime` matches wallpapers to the time of day by name: `morning` or `day`
(06:00 to 13:00), `afternoon` or `evening` (13:00 to 20:00), `night` (the rest), as
in `morning-coast.jpg`.

`background=adaptive` takes a dark colour from the focused app's artwork.
`background=adaptive-tint` keeps the wallpaper and adds a light wash of that
colour; without a wallpaper it shows graphite.

## How HOME works on Fire OS

Fire OS has no working "default launcher" setting, and Amazon's launcher is a
protected package. Measured on a Fire OS 7 television:

1. **The HOME key cannot be intercepted.** Fire OS handles it before any
   accessibility key filter runs. So `Guard`, a small accessibility service, waits
   for Amazon's home window instead. It sees window changes only and reads no
   screen content.
2. **Android delays app launches for 5 s after HOME** (`APP_SWITCH_DELAY_TIME`),
   which is why other launchers flash Amazon's home. A launch fired by
   AlarmManager comes from `system_server` and is exempt.
   `install.sh` sets `min_futurity=0` so the alarm fires at once; `--undo` removes
   it. Up to Android 11 that is `settings global alarm_manager_constants`; Android
   12 and later ignore it and read `device_config` namespace `alarm_manager`.
3. **Amazon's home is covered before it draws.** `Guard` keeps an overlay ready,
   with no surface while idle so it costs nothing during video, and removes it once
   dumbtv home is on screen.
4. **Fire OS 8 (Android 11) only lets an app with a visible window start an
   activity.** The cover is that window, so `Guard` launches once it has drawn.

HOME from an app shows about 0.3 s of black, then this home screen.

### Fire OS 6

Fire OS 6.7 refuses third-party accessibility services, so it uses `Keeper`, a
small foreground service:

1. UsageStats (`appops set tv.dumbtv.home GET_USAGE_STATS allow`, granted by
   `install.sh`) tells it when Amazon's launcher comes to the front.
2. `ActivityManager.moveTaskToFront` brings dumbtv home back. That is not an
   activity launch, so the 5 s delay does not apply: under 0.25 s with a real
   remote.
3. At boot there is no dumbtv task yet, so the first start uses an alarm.

**Options › Open Amazon's home screen** pauses the takeover until another app is
opened.

## Build it yourself

Needs JDK 17 and the Android SDK (`platforms;android-25`, `build-tools`). There is
no Gradle: `build.sh` runs aapt2, javac, d8, zipalign and apksigner directly, and
compiles against Android 7.1 so one APK runs on Fire OS 6, 7 and 8.

```sh
brew install openjdk@17
brew install --cask android-commandlinetools
sdkmanager "platforms;android-25" "build-tools;34.0.0"
./launcher/build.sh              # launcher/build/dumbtv-home.apk
./launcher/install.sh --build    # build, install, take over HOME
```

On Linux, set `ANDROID_HOME`; `build.sh` finds a JDK 17 in
`/usr/lib/jvm/java-17-openjdk` (Arch: `pacman -S jdk17-openjdk`). It prefers JDK 17
because build-tools 34's `d8` has crashed on classes from newer JDKs.

Your build is signed with a key `build.sh` creates on first run, and Android will
not update the release with it or the other way round. `install.sh` says so; back
up `home.conf`, then `adb uninstall tv.dumbtv.home`.

## Diagnostics

Logcat has everything under the tag `dumbtvtest`. For problems at boot, when the
log has rotated by the time you can read it, the Keeper can also write a file that
survives reboots:

```sh
adb shell touch /sdcard/Android/data/tv.dumbtv.home/files/debug
```

While that file exists, log lines go to `files/keeper.log` in the same folder.
Delete both to stop.

## Files

| File | What it is |
|---|---|
| `src/.../Home.java` | the home screen: clock, Apps row, Inputs row, tile menu, move mode |
| `src/.../Tile.java` | one tile, drawn in a single `onDraw`: banner or icon, focus ring |
| `src/.../Grid.java` | the grid layout |
| `src/.../FocusColor.java` | the colour for the adaptive backgrounds |
| `src/.../Catalog.java` | which apps and inputs exist, and their order |
| `src/.../Item.java` | one app or input |
| `src/.../Input.java` | the built-in input screen (`TvView`) |
| `src/.../Config.java` | reads and writes `home.conf` |
| `src/.../Options.java` | the settings screen |
| `src/.../Ui.java` | shared colours, text and sizes |
| `src/.../Guard.java` | the Fire OS 7 and 8 HOME takeover |
| `src/.../Keeper.java` | the Fire OS 6 HOME takeover |
| `src/.../Recent.java` | when each app was last opened, for App order › Recently used |
| `src/.../BootReceiver.java` | restarts the Keeper after a boot or an update |
| `build.sh` | aapt2, javac, d8, zipalign, apksigner |
| `install.sh` | download and checksum (or `--build`), install, HOME hook, `--undo` |
| `version.env` | the version and the release's SHA-256, read by the three scripts |
| `release-check.sh` | checks that the version, the built APK and the GitHub release agree |
| `tests/FocusColorTest.java` | host-side test for `FocusColor`, run by CI |
| `tests/RecentTest.java` | host-side test for the Recently used order, run by CI |

## Releasing

1. Bump `VERSION`, `VERSION_CODE` and `VERSION_NAME` in `version.env`.
2. `./build.sh`, copy `build/dumbtv-home.apk` to `build/dumbtv-home-<VERSION>.apk`,
   and put its SHA-256 in `version.env`.
3. Upload it as `dumbtv-home.apk` to a release tagged `launcher-v<VERSION>`.
4. `./launcher/release-check.sh` fails if the tag, the APK and the hash disagree.
   CI runs `--manifest` on every push.
