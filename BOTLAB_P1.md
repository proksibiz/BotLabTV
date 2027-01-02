# BotLab TV — Phase 1

Branch `botlab-tv-p1`, based on upstream NuvioTV `1.2.0` (`b1033f1ab6055b042081c66c7761e8a28e94fe30`). Kept separate from BotLab Mobile and BotLab Web.

Debug build identity: applicationId `my.botlab.androidtv.p1`, label `BotLab TV P1`, so it can sit alongside an installed NuvioTV release without overwriting it.

## 1. Live TV (native Android TV)

- Drawer entry **Live TV** (`Screen.LiveTv`, root route with bottom/drawer behaviour matching Home).
- Personal sources stored per `(profile, backend/account UUID)` in `ProfileDataStoreFactory`, namespace `live_tv_<accountUuid>`:
  - HTTP(S) M3U URL, or an on-device M3U file via Storage Access Framework (`OpenDocument`, persistable read permission).
  - XMLTV EPG URL, plain `.xml` or `.xml.gz` (gzip auto-detected by magic bytes as well as header). Playlist `url-tvg` / `x-tvg-url` is used when no explicit guide URL is set.
- Parser:
  - `#EXTINF` attributes (`tvg-id`, `tvg-name`, `tvg-logo`, `group-title`) and `#EXTVLCOPT:http-user-agent` / `http-referrer` headers.
  - Only `http://` and `https://` streams are playable entries; caps apply during parsing so huge lists are bounded.
  - XMLTV parser rejects `<!DOCTYPE>` / external entities before SAX parsing.
  - EPG matching: exact `tvg-id` first; then conservative display-name/alias matching that never guesses when an alias is ambiguous or collides with another explicit channel ID.
- UI states: loading, not configured (`UNSET`), empty playlist (`EMPTY`), network/parse error (`ERROR`, with retry), and ready with non-blocking guide state (`ABSENT`, `LOADING`, `ERROR`, `EMPTY`, `READY`). EPG failure never blocks watching channels.
- D-pad:
  - Channels tab: group rail on the left, searchable channel list with Now/Next, OK plays.
  - Guide tab: next-24h programme strip per channel, horizontally scrollable.
  - Sources tab: URL fields and file picker. Remote Back from Sources/Guide returns to Channels (`BackHandler`) instead of leaving Live TV.

## 2. Channel playback and Enhanced Glass player

- Channel playback passes `contentType = "channel"` (`LivePlaybackUiPolicy` already treats `channel` as live).
- Channel payloads (`url`, `headers`, `logo`, `name`) travel in memory via `liveTunes: TuneStore<LiveChannel>`, **not** inside navigation route strings or logs.
- `LiveChannelSession` holds the visible channel list, owner (`profile` + account UUID) and current index. It resets on profile change, Live TV reload or source change.
- Remote keys in Live playback (`onChannelStep` non-null):
  - `CH+` / `CH-` zap channels (key repeat accelerates delta), never skip chapters.
  - D-pad Left/Right when controls are hidden also zaps channels; OK shows controls (does not pause unintentionally).
  - Back always exits player back to Live TV (`tuneHandle != null` short-circuit in `NuvioNavHost`).
- Glass styling (charcoal translucent pills, focus rings, TV remote focus order):
  - Top-left clock pill (plus channel badge for live).
  - Top-right glass tool group + separate glass Back button.
  - Centre circular glass play/pause button; bottom-left glass control dock and bottom-right glass time pill.
  - Focus restoration fix: focus is only restored to controls that are actually attached to the composition (`onGloballyPositioned` / `isAttached` guards).

## 3. Smart Streams

- `StreamAutoPlayMode.SMART` added alongside `MANUAL`, `FIRST_STREAM` and `REGEX_MATCH`.
- `SmartStreamProfile` + `SmartStreamDevice.snapshot`:
  - Current HDMI/display output height (`Display.mode.physicalHeight`), HDR10 / Dolby Vision / HLG capability, hardware decoder limits via `MediaCodecList` (cached), RAM, link downstream bandwidth, audio language preference and runtime target.
- `SmartStreamRanking` scores resolution compatibility, codec decode support, audio language, source quality/addon trust and size/throughput sanity rather than blindly taking the first addon response.
- Three surfaces:
  1. **Stream list Best Match chip** — presentation-only filter chip at the front of addon chips, never passed into repository/addon filter state. Focus is preserved by stream key when streams re-rank. Labeled so it cannot collide with a real addon name.
  2. **Smart Auto-Play** — selected in Settings → Playback (both Essential and full Playback settings). Disables link-cache reuse for Smart (toggle greyed out while Smart is active) so stale source picks are not reused blindly. Instant timeout gets a 1.5s comparison window; bounded/unlimited semantics retained, with hard watchdog returning the user to the manual stream list if sources never settle.
  3. **Next episode + source fallback** — passes `smartProfile` into `selectAutoPlayStream` and `nextSourceFallbackCandidate`, ranks fallback stream lists for Smart, and avoids early watched-addon/filename-only bypasses that would ignore compatibility.

## Verification status

Pure-JVM tests (K2 compiler + JUnit4 on JDK17) run green (19 tests) for:

- `SmartStreamRankingTest`
- `LiveTvTest`
- `EnhancedPlayerPolicyTest`

Interactive glass-player HTML mockup lives in `/home/ubuntu/botlab/nuvio-app/phase-p1-preview/index.html` (`vod.png`, `live.png` screenshots beside it).

Android Gradle compilation and Android unit tests run on VPS `my` (`/home/server/BotLabTV-P1`, SDK `/opt/android-sdk`). Hardware remote testing on a physical TV box has not been performed from this environment.
