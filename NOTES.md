# Vyoo (Android / Android TV)

Native Jetpack Compose client for [Kyoo](https://github.com/zoriya/Kyoo) (API of v5.5 or later), targeting both Android phones/tablets and Android TV from a single per-ABI APK.

Keep this file up to date: it is how the next session knows the app.

## Distribution
- Meant for **IzzyOnDroid** (no self-updater, no Google Play Services / proprietary or tracking dependencies, per-ABI splits, reproducible builds, Fastlane metadata under `fastlane/metadata/android/en-US/`).
- Stack: AGP 9.4.1 with built-in Kotlin 2.4.21 (do NOT apply `kotlin-android`), Compose BOM 2026.12.00 + Material 3 Expressive, `androidx.tv:tv-material` 1.1.0, Navigation 3, Metro DI, Room 3 (`BundledSQLiteDriver`, schemas in `app/schemas/`), WorkManager, typed DataStore (JSON), OkHttp 5, Coil 3 (`coil-network-okhttp`), `kotlinx-serialization-json`, Timber.

## Player & Subtitle Engine Decision
- **Engine:** AndroidX Media3 ExoPlayer `1.11.1` (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-datasource-okhttp`, `media3-session`, `media3-ui-compose`, `media3-ui` for its `SubtitleView`) + `io.github.peerless2012:ass-media:0.6.0-rc01` (libass Media3 extension) + `org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1`.
- **Why ExoPlayer + `ass-media` + `media3-ffmpeg-decoder` instead of bundling `libmpv`:**
  - `dev.jdtech.mpv:libmpv:1.1.0` adds ~49 MB universal (~12–15 MB per ABI), duplicates FFmpeg + libass, requires maintaining a custom Media3 `BasePlayer` shim with device-specific AAudio/MediaCodec workarounds, and lacks native `OkHttp` same-origin redirect/custom-header plumbing.
  - `ass-media:0.6.0-rc01` targets Media3 `1.11.1` directly and renders full styled/positioned/animated ASS/SSA via `libass` (`AssRenderType.OVERLAY_OPEN_GL` default — off-UI-thread, HDR/Dolby Vision safe; optional `OVERLAY_CANVAS` fallback and `dropAllAnimations` toggle for low-end TV boxes).
  - Embedded MKV ASS tracks and embedded MKV font attachments are extracted automatically by `AssMatroskaExtractor`.
  - For Kyoo HLS streams (`master.m3u8`) and external `.ass` files, `SubtitleFontCache` fetches Kyoo's extracted fonts (`VideoInfo.fonts`, `/video/.../attachment/...`, disk-cached in `cacheDir/vyoo_fonts/`) and `VyooPlayerController` injects them via `assHandler.addFont(name, bytes)` after `setMediaItem()` and before `prepare()`.
  - `media3-ffmpeg-decoder:1.9.0+1` adds software decoding for AC-3, E-AC-3, DTS, DTS-HD, TrueHD, FLAC, Opus, Vorbis, ALAC, PCM, AAC, and MP3 (~1.4 MB/ABI).
  - The video is Media3's Compose `PlayerSurface`; `ass-media` only needs a `SubtitleView`, laid over it with the same `resizeWithContentScale` (`player/ui/VideoSurface.kt`), not a `PlayerView`.
  - Non-ASS subtitles (SRT, WebVTT, etc.) render via Media3 `SubtitleView` with full in-app `CaptionStyleCompat` styling (continuous font size & vertical position sliders, full HSV/hex color picker for text/outline/background, outline/shadow/raised/depressed edge style, background opacity, built-in typefaces + custom `.ttf`/`.otf` font import stored in `filesDir/custom_fonts/`) on both phones and Android TV — with live preview in Settings and inside the player HUD.
  - Direct Play (`/api/videos/{slug}/direct?clientId=...`) is the default; if ExoPlayer hits a codec/decoder error (e.g. Hi10P 10-bit H.264 on devices without decoder support), playback automatically falls back to Kyoo HLS (`/api/videos/{slug}/master.m3u8?clientId=...`) at the same timestamp, and users can switch between Original and HLS variants at any time.
- **Critical R8 keep rules (`app/proguard-rules.pro`):**
  - `AssMatroskaExtractor` accesses `MatroskaExtractor.extractorOutput` and `MatroskaExtractor.subtitleSample` via reflection; both fields are explicitly kept.
  - `DefaultRenderersFactory` loads `androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer` via `Class.forName`; `androidx.media3.decoder.ffmpeg.**` is kept.
  - `io.github.peerless2012.ass.**` JNI bindings are kept. kotlinx.serialization, WorkManager and OkHttp bring their own rules.

## App Architecture (`app/src/main/kotlin/dev/valonso/vyoo/`)

Data flows one way: `data/api` → repositories (`data/repo`, `data/downloads`) → view models → composables. Composables never call an API. Screens and their view models live together in a package per feature (`ui/home`, `ui/library`, …).

### Wiring
- `di/AppGraph.kt` — the Metro graph. Composables get view models with `graphViewModel { homeViewModel() }` (through `LocalAppGraph`), as a defaulted screen parameter, so they are created when their page is first shown and live as long as its navigation entry. View models that need arguments (`ShowDetail`, `Person`, `Studio`) and `VyooPlayerController` use Metro assisted factories.
- `VyooApp.kt` — `Application`: the graph, Coil sharing the authenticated `OkHttpClient` (with its own dispatcher, for more than 5 posters at once), the notification channel, and a progress sync on start if something is pending.
- `MainActivity.kt` → `ui/navigation/VyooNavHost.kt` (every page and where it leads) with `Navigator.kt` around the Navigation 3 back stack. Routes are in `VyooRoutes.kt`.
- `ui/UserMessages.kt` — `UserMessages` (a view model's snackbar notices), `launchReporting` (tells the user if it fails) and `EditRunner` (one edit at a time, its progress and error in an `EditState` for the dialog that asked for it).
- `ui/RefreshWhileShown.kt` — how pages reload when they come back to the front, also from the player.
- `ui/CompositionLocals.kt` — `LocalArtwork`: URLs of posters, backdrops, thumbnails and avatars for the active server and artwork preference (`data/api/Artwork.kt`).

### Data
- `data/model/` — API models. Fixed vocabularies are enums (`ShowKind`, `EntryKind`, `WatchStatusValue`, `AiringStatus`, `ChapterKind`…); values the app doesn't know decode as the default or null.
- `data/api/KyooHttp.kt` — the one place that sends requests: `get`, `getPage` (follows a `next` link), `getAll`, `getList` (bare array or page), `send`, `read`. Reads are aborted when their coroutine is cancelled; writes run to completion. The typed APIs on top are `AuthApi`, `CatalogApi`, `VideoApi` and `AdminApi`.
- Every request is tagged with the `ServerSession` it was made for. `boundTo(session)` gives an API for another server than the active one: sign-in and the workers use that. Untagged requests (Coil, ExoPlayer) use `SessionHolder`, the active server. `SessionAuthInterceptor` (`HttpClient.kt`) adds the token and custom headers on the server's own origin only; it is a network interceptor, so it decides again on every redirect.
- `data/db/` — Room 3 database (`Entities.kt`, `Daos.kt`, `VyooDatabase.kt` with converters). Until the first release there are no migrations: another version of the schema starts empty.
- `data/prefs/` — `AppSettings` is one serializable class kept as JSON in a typed DataStore (`SettingsStore`, which applies changes in memory at once and saves them behind, so sliders can write on every move). To add a setting, add a property with a default, and a range in `coerced()` if it has one. `AccountSettings.kt` is the table of settings shared with the Kyoo account.
- `data/repo/ServerRepository.kt` — servers and accounts, probing, and every way to sign in; the only writer of `SessionHolder`. Signing in again to the same account updates its server instead of adding another.
- `data/repo/AccountRepository.kt` — the active server's `/auth/users/me`. `refresh()` (on start, on each server switch, on opening Settings) applies the account's `claims.settings` to this device, except for what the user changed while it was loading. `SettingsViewModel.update {}` writes locally and then PATCHes the shared settings that changed; unknown keys are kept. An account with no settings yet gets this device's.
- `data/repo/ContentSources.kt` — the session, offline mode and collection setting as one flow. List view models collect it in `refreshWhileShown()`, which their screen runs while it is on: that is how they load, and reload when the server changes.
- `data/repo/TitleRemapper.kt` — replaces a title matched wrong: finds or adds the right one (polling `/scanner/scan` until the scanner is done), links the files to the same episodes in it, then deletes the old one. The page asks first if some files don't fit. Same name and year: the server changes the old title itself, and nothing is deleted.
- Episode numbers sent to the server: season 0 is a special, no season counts from the first episode of the series. Specials and movies in a series carry the season they are watched in, so they are listed both there and under Specials.
- `data/repo/CatalogEvents.kt` — changes made on a title's page (removed, watch status), for the lists already showing it.
- "Continue watching" is the server's `nextup`: whatever is on the watchlist, not dropped, with an episode to go on with. Its shows come without `nextEntry`, so play the entry, not the show. Deleting the watch status takes a title off it; what was watched is kept apart and stays.
- `data/downloads/` — `DownloadRepository` (queue, find, remove), `Downloader` (one video with its artwork, chapters, external subtitles and fonts), `ResumableDownload` (Range + If-Range on the ETag, conversion polling, restart on 416), `DownloadWorker` (notification; retries up to 5 times when the connection drops), `ProgressRepository` (reports what was watched, or queues it for `ProgressSyncWorker` with its date, by which the server keeps newer progress from other devices; `accepted` emits when the server took a report, which Home and the title page refresh on).
- Download quality (Settings → Storage, synced as `defaultDownloadQuality`; "Ask every time" opens a sheet on the title page): below Original the worker GETs the transcoder's `/video/<base64url path>/download/<quality>?id=<serverDownloadId>`, polls while it answers 202 (progress in `preparePercent`, Retry-After), then DELETEs the job so the server frees the file. A quality no lower than the file's own height downloads the original.
- `ui/Pager.kt` — `Pager` loads any paged list into a `Paged` state. View models expose it as a `PagedList`, which `LoadMoreEffect` and `pagingFooter` (`ui/components/PosterGrid.kt`) drive from a grid. `ui/library/ShowGridPage.kt` is the page shared by Library and Watchlist.
- Backups leave out the database (it holds tokens) and downloads.

### Player (`player/`)
- `VyooPlayerController` — loads a `PlaybackItem` (`Online` or `Offline`), falls back to HLS, reports progress, moves on to the next episode, and warms that one with `/api/videos/{slug}/prepare` 3 minutes before the end. What belongs to one playback is in its private `Playback` class, replaced as a whole on each load. Helpers: `ExoPlayerFactory`, `TrackSelection` + `TrackLists` (what to play and how it is labelled; choices are remembered per show in `TrackPreferences`), `ChapterSkipper`, `MediaItems`, `OffsetTextRenderer` (subtitle delay), `SeekThumbnails` (sprite kept compressed, frames decoded on demand; online only).
- `EpisodeList` — the episodes that can be picked in the player: a season at a time from the server, or those downloaded when playing a download.
- `PlayerActivity` — window, orientation, picture-in-picture (Jetpack `core-pip`, in beta).
- `player/ui/` — `PlayerScreen` only lays out layers. State without UI is in `PlayerInteraction.kt` (HUD visibility, scrubbing, double-tap bursts, speed hold), `RemoteScrubber.kt` (hold to scrub, `SeekAcceleration`, 130 ms throttle) and `PlayerScreenState.kt` (which also decides what shows: `playerOverlays`). `PlayerKeys.kt` handles remote and keyboard, `TvPlayerFocus.kt` the TV focus. Phone menus are sheets (`PhonePlayerSheet`), TV ones a side panel (`TvPlayerPanel`), over the same `PanelOptions`.
- Progress and the scrub target change constantly: read them only in the draw lambdas of what shows them. Position is polled only while it or the buffer moves.
- A key press the player uses has its release used too (`PlayerScreenState.usedKey`): TV buttons click on the release of OK, whoever had the press.
- `subtitles/` — styling of text subtitles, imported fonts (`CustomFontStore`, `filesDir/custom_fonts/`), and Kyoo's extracted fonts for ASS (`SubtitleFontCache`, `cacheDir/vyoo_fonts/`).

### UI rules
- Icons are Material Symbols (outlined, 24 px, mostly filled) as `res/drawable/ic_*.xml`, from `google/material-design-icons`, without the `android:tint` line.
- Phones get their bar or rail from `NavigationSuiteScaffold`; the splash screen stays until the active server is known.
- Palette shared with vyoo-desktop's `theme.toml` (`ui/theme/VyooTheme.kt`, `VyooColors`). TV is always dark. `LocalIsTv` chooses between the two interfaces; builds that aren't for users (`BuildConfig.CAN_FORCE_TV`) take `--ez force_tv true`.
- Phones and TV share the pages but not always their parts: the home hero, the episode rows, the downloads and the episodes in the player are made for each (`PhoneHero` and `TvHero`, `PhoneEpisodeRow` and `TvEpisodeRow`, `PhoneDownloads` and `TvDownloads`, `PhoneEpisodesPanel` and `TvEpisodesPanel`). What can be done with something besides playing it is in an `ActionSheet`, from a button next to it or a long press.
- Artwork at the top of a page is `HeroArtwork` on phones and `TvHeroArtwork` on TV, darkened only where text goes, with `TitleLogo` on it. It stays dark in the light theme, as logos are made for that. Home goes behind the top bar: a page that does takes `LocalTopBarInset` into account and says when there is artwork there with `TopBarOverArtworkEffect`.
- TV focus: solid `Accent` is for what has focus, resting primary buttons use `AccentContainer`. Artwork cards scale 1.04× and get a border; rows, chips and buttons don't scale. `TvFocusRegistry` + `Modifier.tvFocusItem` remember the focused item across the sidebar and page changes; `DefaultFocusEffect` sets where it starts.
- Menus on TV open with a long press of OK too. Whatever opens that way needs `ignoresHeldKey()`, or letting go of OK presses the first thing in it.
- A new search drops the results of the one before, and shows the skeleton until its own come: kept, they would jump around when replaced. Skeletons have the headings of what they stand in for, so nothing moves.
- A list on TV that can lose the item with focus goes through `rememberListKeepingFocus`: once focus is on something that is gone, it ends up in the sidebar.
- TV Back: along a shelf → its first card → the sidebar → "Exit Vyoo?". Focus never leaves a page by its top, bottom or right edge. The sidebar grows over the page without laying it out again.
- Shared pieces, all in `ui/components/`: `TvAccentButton` (every button on TV), `ArtworkCard`, `Shelf`, `TvStepDial`, `PageBackdrop`, `PasswordField`, `GroupRow`/`CheckRow`. Use them before writing another.
- Title page: hero and buttons are one item, so focusing Play never scrolls the artwork away; Down from Play goes to the first episode. The title shows as soon as it is known and its sections fill in after.
- Settings: on phones a list of destinations that open as pages, on TV a side rail. Account and Sessions need a loaded account; Administration needs one of its tabs' permissions (`scanner.trigger`, `users.read`, `apikeys.read`). Linking an SSO provider (not on TV) signs in on its page in an Auth Tab, or in any other browser through `SsoRedirectActivity` (`ui/settings/SsoLink.kt`). It ends at `kyoo://oidc-link`: servers must allow the `kyoo` scheme in `EXTRA_OIDC_REDIRECT_URLS`, as their `docker-compose.yml` does.
- Every destructive action is confirmed (`ConfirmDialog`; `destructive = false` for the others); deleting the account needs the username typed.
- No `·`-joined meta strings: use commas or separate lines.

### Text and languages
- In English (`res/values/strings.xml`) and Spanish (`res/values-es/strings.xml`); no text for the user is written in Kotlin. Counts are `plurals`. Adding a language also takes adding it to `localeFilters` in `app/build.gradle.kts`; the list in Android's settings is generated.
- Composables use `stringResource`. What has no resources at hand (view models, models, errors, menu actions) gives a `UiText` (`util/UiText.kt`), read with `asString()` where it is shown, so it follows the language. Enums hold the `@StringRes` of their label.
- `stringResource` arguments must be put into words first: a `UiText` or a resource id given as `%s` compiles, but shows as is. In `textOf`, a `UiText` argument is fine.
- Failures the user is told about are a `UserException` or `KyooApiException`, and `Throwable.userMessage()` says them. Names of keys must not be those of Compose's own strings (`state_on`, `selected`...): lint tells.
- What is saved with a download (its title, subtitle and errors) stays in the language it was saved in.

### Tests (`app/src/test/`)
JVM unit tests, in the package of what they test. `TestSupport.kt` has `TestServer`, a rule with a real local server (OkHttp's MockWebServer), and an in-memory settings store. What needs Android runs on Robolectric (`@RunWith(RobolectricTestRunner::class)`), such as the DAOs, on a real SQLite.

### Baseline profile
**Not recorded yet**: until it is, the APK only has the profiles its libraries bring. A baseline profile lists the code Android compiles ahead of time on install. It goes to `app/src/release/generated/baselineProfiles/`, to be checked in, so ordinary builds don't need a device. `:baselineprofile` records it by walking through the phone and TV interfaces against a fake server it runs itself (`FakeKyoo`). It looks for the texts in English, so the device has to be in it. After changing screens much, with an Android 13+ device or a rooted emulator (`adb root`, Google APIs image without Magisk) connected:
```bash
./gradlew :app:generateBaselineProfile
```

## Build, Signing & Reproducibility (IzzyOnDroid)
### Exact reproducible release build steps
1. Ensure a clean git worktree at the release commit/tag.
2. Build unsigned release APKs (per-ABI splits: `arm64-v8a`, `armeabi-v7a`, `x86_64`):
   ```bash
   ./gradlew clean :app:assembleRelease
   ```
   Outputs appear in `app/build/outputs/apk/release/`:
   - `app-arm64-v8a-release-unsigned.apk`
   - `app-armeabi-v7a-release-unsigned.apk`
   - `app-x86_64-release-unsigned.apk`
3. Verify reproducibility by running `./gradlew clean :app:assembleRelease` a second time and comparing `sha256sum` on all three APKs (or using `apksigcopier` / `diffoscope` against signed release APKs).
4. For signed release builds, supply keystore credentials via environment variables (never commit keys):
   ```bash
   VYOO_KEYSTORE_PATH=/path/to/release.jks \
   VYOO_KEYSTORE_PASSWORD=... \
   VYOO_KEY_ALIAS=... \
   VYOO_KEY_PASSWORD=... \
   ./gradlew clean :app:assembleRelease
   ```
   (Gradle properties `vyoo.signing.storeFile`, `vyoo.signing.storePassword`, `vyoo.signing.keyAlias`, `vyoo.signing.keyPassword` are also supported.)
5. Gradle wrapper integrity: `gradle/wrapper/gradle-wrapper.properties` pins `gradle-9.8.2-bin.zip` with `distributionSha256Sum`. `dependenciesInfo` (`includeInApk`/`includeInBundle`) and `vcsInfo.include` are disabled for deterministic IzzyOnDroid builds.

### Releases
`.github/workflows/release.yml` runs semantic-release on every push to `main`. The version comes from the conventional commit messages since the last tag (`fix:` patch, `feat:` minor, `!` or `BREAKING CHANGE:` major), so do not edit `versionCode` or `versionName` by hand. `.releaserc.json` has the steps:
1. `bump-version.py` sets `versionName`, and `versionCode` as `major * 10000 + minor * 100 + patch`. It writes `fastlane/…/changelogs/<versionCode>.txt` from the commit messages, unless a hand-written one is there already.
2. `build-apks.sh` builds and signs the APKs. If that fails, nothing is tagged.
3. The version is committed as `chore(release): …` and tagged, and the APKs go to the GitHub release.

The signing key is in the repository's secrets: `VYOO_KEYSTORE_BASE64`, `VYOO_KEYSTORE_PASSWORD`, `VYOO_KEY_ALIAS` and `VYOO_KEY_PASSWORD`. Android only updates an app signed with the same key, so losing it means users have to reinstall. Do not rewrite commits that a tag points to.

### Development & verification commands
```bash
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
./gradlew :app:assembleRelease
```
