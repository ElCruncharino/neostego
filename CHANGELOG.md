# Changelog

All notable changes in the NeoStego fork relative to upstream OpenStego are
recorded here. NeoStego is a downstream fork of
[OpenStego](https://www.openstego.com) by Samir Vaidya and remains licensed
under the GNU General Public License, version 2.

The on-disk steganography format is unchanged: files produced by older
OpenStego versions remain readable, and unencrypted NeoStego output stays
compatible with upstream OpenStego (enforced by regression tests).

## [Unreleased]

## [1.4.3] — 2026-12-23

A small fix to the French text. No change to the app or the on-disk format.

### Fixed
- **French command-line help:** fixed a doubled "sur" and a straight apostrophe in "l'entrée standard", which the help text rendered incorrectly. Thanks to Sylvie Pierrard of [Gratilog.net](https://www.gratilog.net) for finding them.

### Changed
- Android `versionCode` is now 8.

## [1.4.2] — 2026-12-23

A packaging fix for the Linux RPM. The app itself is unchanged, and the on-disk format is unchanged.

### Fixed
- **Linux RPM installed files only root could read:** the app's jars were installed with mode 0600, so the app failed to start for other users. The jars now install with normal read permissions.
- **Linux RPM claimed shared system directories:** the package listed /usr/bin and /usr/share as its own, so rpm refused to install on systems where the filesystem package owns them.

### Changed
- Android `versionCode` is now 7.

## [1.4.1] — 2026-12-23

A French interface, plus fixes. Thanks to Sylvie Pierrard of
[Gratilog.net](https://www.gratilog.net) for the French translation and for
reporting the problems below. The on-disk format is unchanged.

### Added
- French translation for the desktop (Swing and Compose), Android and the core
  messages. Pick Français in Settings. Android lists it with English, Chinese
  and Japanese.
- Chinese and Japanese for the new input messages and file filters.

### Fixed
- **BMP output failed for watermarks:** saving a DWT-SVD watermark as BMP failed
  with "Image can not be encoded with compression type BI_RGB and 32 bits per
  pixel". Transparent images now save without the alpha channel.
- **English input messages in the Compose app:** validation messages and file
  picker filter labels ignored the language. They now come from the shared core
  messages and are translated.
- **Help text gave the wrong default cipher:** it said AES-128. The default is
  AES-256, as the setting shows.
- **Labels stayed in the old language:** after a language change, core labels
  such as the watermark algorithm descriptions kept the old language until a
  restart. On desktop they now update right away.

### Changed
- Android `versionCode` is 6.

## [1.4.0] — 2026-12-10

Stronger encryption defaults for hidden data. Newer encrypted files use a
new format that older NeoStego versions cannot open.

### Changed
- **Encrypted output uses a stronger position seed.** The password now
  feeds Argon2id (a memory-hard password function) instead of plain MD5, so
  guessing passwords from a stego file costs much more. This is header
  version 3. Unencrypted output and files made by older versions are
  unchanged and still open.
- **AES-256 is the default** for encryption in the desktop, command-line,
  Compose and Android apps. AES-128 is still available.

### Compatibility
- Files encrypted with 1.4.0 do not open in 1.3.x or older. Update before
  you share them with anyone on an older version.
- Files made by 1.3.x and older still open in 1.4.0, with no action needed.

### Fixed
- **Android build works on the current Compose animation library**, which
  needs compile API 37.1.
- **Android no longer asks for the INTERNET permission**, even through
  bundled libraries.

## [1.3.1] — 2026-09-14

### Fixed
- **Improved Chinese translation grammar and terminology** — adopted a
  community-contributed rewrite (#51) simplifying jargon, refining
  "watermark" vs. "watermark signature" terminology, and using more natural
  phrasing throughout. Also removed 6 dead string resources left over from
  the 1.3.0 Hide-screen redesign.

## [1.3.0] — 2026-09-12

Android/desktop feature parity and a redesigned Hide flow on Android.

### Added
- **Android split-across-images now supports every image algorithm** —
  previously limited to Adaptive and LSB matching; SI-UNIWARD, J-UNIWARD, and
  F5 can now split a payload across multiple covers too, matching desktop.
- **Android's Hide screen is cover-first** — pick a cover image or WAV file
  first, and the app detects its real format and only offers hiding methods
  it actually supports (checking file content, not the extension). Methods
  without enough capacity for the file being hidden gray out with an
  explanation instead of failing after the fact.
- **Password confirmation on Android's Hide screen** — matches Swing and
  compose-desktop's existing re-entry check; both fields share one box and a
  single Show/Hide toggle, and confirmation is skipped once the password is
  shown in plaintext.

### Changed
- **"Store original file name" now defaults on** on Android, matching the
  CLI and desktop UIs.
- **"Compress payload"'s description no longer mentions GZIP** (compression
  has used dictionary-primed DEFLATE since 1.2.0).

### Fixed
- **Swing's Hide silently encrypted with a blank password** instead of
  leaving the file unencrypted, disagreeing with the CLI and both Compose
  UIs.
- **Swing's Reveal crashed on an empty embedded filename** instead of
  falling back to a generic name.
- **Android's split-image reveal had no oversize/out-of-memory guard**,
  unlike single-image reveal.
- **compose-desktop's watermark signature key field was unmasked plaintext.**
- **compose-desktop's save dialog didn't confirm overwrites or enforce the
  file extension** in its non-native (Windows/macOS) fallback picker, and
  could show untranslated text in that prompt on first use.
- Swing's About dialog title and OK button weren't localized; both Compose
  About screens were missing the Meerwald watermarking acknowledgement;
  Android's watermark JPEG-quality slider didn't match desktop's 1-100 range.

## [1.2.3] — 2026-09-11

### Fixed
- **Split-image reveal could still crash with a wrong password** — a related
  but distinct gap from 1.2.1's fix: `LSBDataHeader` throws its errors under
  the "LSB" label namespace, but only the `LSBPlugin` family ever registered
  it, so a header mismatch while only the Adaptive plugin had been used
  (exactly what split-reveal does, since it tries Adaptive first) hit an
  unregistered error code and crashed building the error message instead of
  reporting it. Fixed at both the registration gap and by hardening the
  message-building code so a missing registration can no longer crash the
  app regardless of cause.

## [1.2.2] — 2026-09-10

### Fixed
- **Watermark signature password field wrongly labeled "optional"** — the
  Generate tab of the Watermark screen requires a password (the app already
  rejects an empty one before generating), but the field was labeled the same
  "Password (optional)" used on the Hide/Reveal screens, where a password
  genuinely is optional. It now reads "Password" on that screen.

## [1.2.1] — 2026-09-10

A crash-fix release for Android. No change to the on-disk steganography format.

### Fixed
- **Split-image reveal with a wrong password crashed instead of showing an
  error** — on Android's release build, the specific code path used by
  "reassemble from multiple images" reveal never registered the localized
  error-message labels, because that registration relied on invoking an
  intentionally empty method to trigger class loading, and the optimizer
  correctly treats a call to a truly empty method as removable dead code.
  Regular single-image reveal was unaffected. Building the wrong-password
  message now works regardless of that optimization.

## [1.2.0] — 2026-09-10

A localization and hardening release. No change to the on-disk steganography
format for existing data (compressed payloads gain a new, backward-compatible
method).

### Added
- **Chinese and Japanese localization** — the desktop (Swing and Compose) and
  Android UIs are now fully translated into Simplified Chinese and Japanese,
  with an in-app language switcher (System / English / Chinese / Japanese).

### Changed
- **Smaller compressed payloads** — message compression now uses zlib DEFLATE
  primed with a preset dictionary built from the project's own localized
  strings (6-byte overhead vs. GZIP's 18, plus a head start on typical text
  payloads) instead of GZIP. Files compressed with the old method still
  extract correctly; only new embeds use the new one.

### Fixed
- **Multi-image reveal of a split file no longer silently corrupts** —
  extracting only one image of a file spread across several covers used to
  return corrupted output with no error. It now reports a clear "incomplete
  split" error, and Android's reveal screen gained a multi-select mode to
  reassemble all the parts, mirroring the existing desktop flow.
- **CLI crash on flag-only plugin options** — some plugin command-line flags
  crashed with a `ClassCastException` instead of being accepted.

### Security
- **Hardened parsing of untrusted stego file headers** — bounds PBKDF2
  iteration count/key size, fixes a filename/encryption-algorithm header
  overflow, and validates channel-bit count, data length, and adaptive-plugin
  capacity before trusting them, so a malformed or malicious stego file can
  no longer crash the extractor.

## [1.1.2] — 2026-06-27

A usability fix for extraction error messages. No change to the on-disk
steganography format or algorithms.

### Fixed
- **Confusing extraction error on the wrong password** — extracting from a
  PNG (or any non-audio file) with an incorrect password could report
  *"invalid or unsupported audio file: not a RIFF/WAVE container"*. Because a
  stego file does not record which algorithm produced it, extraction tries the
  data-hiding plugins in turn, and the WAV plugin's format error was the one
  left showing. Extraction now routes by the container's magic bytes, so the
  WAV/JPEG plugins are never tried against a PNG, and the surfaced error
  reflects the right format (and names a wrong password as a likely cause).

### Changed
- **Unified auto-detecting extraction** — the desktop (Swing and Compose) and
  Android front-ends now share one container-aware extraction routine in
  `:core` (`AutoExtractor`). As a result, Android can extract every
  spatial-image algorithm the desktop writes (previously only Adaptive and
  Random-LSB), so files embedded on one platform extract on the other.

## [1.0.5] — 2026-06-23

Linux packaging fixes for the runtime-bundled jpackage installers and a
smoother GUI. No change to the on-disk steganography format or algorithms.

### Fixed
- **Linux installer icon** — the jpackage `.rpm`/`.deb` shipped jpackage's
  generic default Java icon instead of the NeoStego logo (no `--icon` was
  passed). They now ship the branded logo, register the scalable icon in the
  FreeDesktop hicolor theme (`Icon=neostego`), and refresh the icon-theme and
  desktop-database caches on install/removal.
- **`neostego` command-line tool on Linux** — the jpackage `.rpm`/`.deb` now
  install a `/usr/bin/neostego` symlink, so the documented CLI works after a
  bundled-runtime install (previously only the non-jpackage packages provided
  it).
- **Menu entry survives rpm upgrades** — jpackage's generated `%preun`
  unregistered the desktop entry on every upgrade (rpm runs the new `%post`
  before the old `%preun`), leaving the app with no launcher. The uninstall is
  now guarded to run only on a real removal.

### Changed
- **Smoother window resizing** — the main window's background gradient is now
  cached and only re-rendered when the panel size changes, and the Linux
  launchers enable the Java2D XRender pipeline (`-Dsun.java2d.xrender=true`),
  which avoids the laggy full-window re-blit on every resize tick (most
  noticeable under XWayland).

## [1.0.3] — 2026-06-20

JPEG-cover steganography additions, an Android UI redesign, broad embedding
speed-ups, and a watermark crash fix. No change to the on-disk steganography
format or algorithms.

### Added
- **Plain J-UNIWARD mode** — a new algorithm option that runs the UNIWARD cost
  model against an *already-compressed* JPEG cover (no uncompressed precover).
  It uses the raw UNIWARD cost (no side-information scaling); extraction is the
  same parity-based path as SI-UNIWARD. SI-UNIWARD remains the preferred choice
  when the uncompressed original is available.
- **F5 plugin** — the classic Westfeld (2001) JPEG matrix-encoding scheme, for
  embedding into an existing JPEG cover. Its algorithm core and Blake2b PRNG are
  a near-verbatim port from **Secret Space Encryptor (SSE)** under the MIT
  License (Blake2b is CC0); see [NOTICE](NOTICE) and
  [docs/ALGORITHMS.md](docs/ALGORITHMS.md). Both new options are exposed in the
  desktop CLI/GUI and the Android app.
- **"System" theme mode** that follows the OS light/dark appearance.

### Changed
- **Android UI redesign** — a full Material 3 Expressive refresh (floating
  navigation toolbar, sectioned cards, cover-derived theming) plus an embed-map
  animation that visualises which regions of the image carry hidden data.
- **Faster embedding across the adaptive schemes** — the Syndrome-Trellis Codes
  inner loop (shared by Adaptive, J-UNIWARD and SI-UNIWARD), the UNIWARD cover
  residual filtering (now parallelised), and the HILL cost's box blur (now an
  O(1)-per-pixel running sum) were all sped up. STC and UNIWARD output is
  bit-identical to before; HILL changes only steer where edits go, never
  recoverability.
- **Multithreaded UNIWARD cost computation** — the per-block JPEG cost map is now
  computed in parallel. The result is bit-identical to the sequential path, so
  stego output is unchanged; only embedding speed on large images improves.

### Fixed
- **DWT-SVD watermark** — fixed an out-of-memory crash when embedding a signature
  into a large image on Android, and made verification dramatically faster
  (largest-singular-value-only power iteration plus hoisting redundant work out
  of the crop-alignment search), especially when checking un-watermarked images.

## [1.0.1] — 2026-06-16

Accessibility, contrast, and build-toolchain release. No changes to the
on-disk steganography format or algorithms.

### Accessibility
- **Desktop:** the data-hiding / watermarking navigation buttons are keyboard-
  focusable again (with Alt mnemonics and screen-reader descriptions); all
  icon-only browse buttons and the JPEG-quality slider have accessible names;
  added the missing label/field associations on the Extract panel; the About
  image has alt text.
- **Android:** the password field, file-picker cards, and algorithm radio rows
  expose proper TalkBack semantics, roles, and ≥48dp touch targets; the
  watermark verdict is conveyed by an icon as well as colour.

### Contrast (WCAG)
- Replaced hardcoded UI colours with theme-aware values. The watermark verdict
  now renders on its own contrast-checked container (AA-compliant in light and
  dark), independent of the dynamic Material You palette.

### Build & tooling
- The Windows installer is now an **MSI** (built with WiX) instead of an Inno
  Setup EXE: silent-installable by default (better for winget and unattended
  deployment) with a stable upgrade code so versions upgrade in place.
- Upgraded to Gradle 9.5, Android Gradle Plugin 9.1 (built-in Kotlin) and
  Nebula ospackage 12.3; cleared all build deprecation warnings.
- Added Spotless formatting (palantir-java-format + ktlint), enforced via
  `check`.

## [1.0.0] — 2026

First NeoStego release. Forked from OpenStego at `upstream/master`.

### Branding
- Rebranded the application, UI text, and resources to **NeoStego** with an
  original logo. The OpenStego name is retained only where it credits the
  upstream project (in-app credit line, About screen, this changelog).
- Project homepage now points to the NeoStego repository rather than
  openstego.com.

### Security & cryptography
- New encrypted output uses PBKDF2-HMAC-SHA256 (random salt, high iteration
  count) with AES-GCM authenticated encryption. Data encrypted by older
  versions is still decrypted automatically; pass `--legacyencrypt` (CLI) to
  write the original format when interoperability is required.
- Passwords are handled as `char[]` end-to-end and wiped after use; decrypted
  data is wiped after saving.

### New data-hiding algorithms
- `RandomLSBMatch` — LSB matching (±1) instead of LSB replacement, defeating
  the structural artifacts that RS / Sample-Pair / Chi-square steganalysis
  rely on, while remaining readable by the normal extractor.
- `Adaptive` — content-adaptive embedding combining the HILL cost function
  with Syndrome-Trellis Codes (STC), with an optional CMD sub-lattice variant
  (default). Concentrates ±1 changes in textured regions to minimize
  embedding distortion. Default algorithm in the Android app.
- `SI-UNIWARD` (`JpegUniward`) — JPEG-domain content-adaptive steganography on
  a pure-Java JPEG coefficient codec.
- Adaptive and UNIWARD embedding is tiled to bound peak memory on large covers.

### New watermarking algorithm
- `DWTSVD` — a robust, blind, multi-bit DWT–SVD watermark (QIM on the largest
  singular value, Reed–Solomon error correction, password-keyed scrambling and
  repetition tiling), made robust to global brightness scaling and small crops.
  It is now the default for digital watermarking. The legacy spread-spectrum
  DWT plugins (Dugad/Kim/Xie) are retained.

### Formats & image handling
- New audio (WAV PCM) data-hiding plugin.
- WebP cover support.
- Preserve ICC color profiles; fix transparency-to-JPEG handling; GUI
  JPEG-quality control for watermarking.
- Normalize Exif orientation in the shared decode path so output is upright.
- Allow semicolons in filenames.

### Desktop UI
- Modern cross-platform look-and-feel via FlatLaf, with selectable Light/Dark
  themes remembered between runs.
- Native OS file dialogs, drag-and-drop onto fields, password reveal button,
  per-algorithm guidance and a capacity indicator in the embed UI.
- Lossy re-encoding warnings.

### Android
- New Android app (Kotlin / Jetpack Compose) sharing the `:core` module, with a
  modern UI, algorithm selector, share-sheet image import, and feature parity
  with the desktop client.

### Architecture & build
- Split the project into `:core` and `:desktop` Gradle modules; moved `main()`
  out of the core API.
- Decoupled the data-hiding algorithms from AWT via a `PixelImage` /
  `ImageCodec` abstraction so the core runs on Android.
- Command-line parsing moved to picocli; config stored in the platform-native
  per-user location.

### Testing & evaluation
- Reproducible BOSSbase / StegExpose benchmark harness, plus SRM+FLD-ensemble,
  DCTR, and CNN steganalysis evaluation harnesses.
- Compatibility regression tests that assert format interoperability with
  upstream OpenStego.

### Upstream issues addressed
Includes fixes/features tracked upstream as #5, #23, #24, #58, #60, #62, #63,
#67, and #69.
