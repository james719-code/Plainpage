# Plainpage

**Clean scans. No ads. Nothing leaves your phone.**

An ad-free, offline document scanner for Android, in English and Filipino. It needs no account, adds no watermark and asks for one permission (Camera). The app has no internet permission at all: page detection and text recognition run on the phone using open-source models.

**[Download the latest APK](../../releases/latest)** (Android 7.0 and newer)

- `android/`: the app (Kotlin, Jetpack Compose + Material 3, CameraX, ONNX Runtime; minSdk 24)
- `web/`: the download page (React + Vite + Tailwind + shadcn/ui), deployed to GitHub Pages
- `.github/workflows/`: `pages.yml` publishes the page, `release.yml` builds and publishes the APKs

## Features
- A short welcome tour, big buttons and plain words for first-time users
- Live AI page detection: the outline turns green and a ring fills round the shutter, then it takes the photo by itself. Single and batch modes
- Auto-straighten: flattens the page, turns sideways or upside-down pages upright and levels tilted text
- Corner editing with a magnifier, reset and haptic feedback; rotate; drag pages into order; undo delete
- Original, Enhanced (shadow removal), Bold, Grayscale and B&W filters, with live previews
- Swipe between pages, pinch or double-tap to zoom
- On-device text recognition for Latin scripts: copy text, search the whole library
- Searchable PDF export (Fit / A4 / Letter, full or smaller file), or each page saved to the gallery (Pictures/Plainpage)
- Long-press in the library to select several documents and share them as PDFs in one go
- Light and dark themes; per-app language on Android 13+

## Build
```bash
cd android
bash scripts/fetch_models.sh        # downloads the text-detection model and checks the committed int8 ones, all by SHA-256
./gradlew testDebugUnitTest         # unit tests
./gradlew assembleDebug             # app/build/outputs/apk/debug/
./gradlew lintDebug                 # Android lint
```
Instrumented test (detector + OCR + PDF on a sample photo): `./gradlew connectedDebugAndroidTest`.

Benchmark every pipeline stage on a phone, with your own photos (results in logcat, tag `Bench`):
```bash
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.james.plainpage.BenchmarkInstrumentedTest \
    -e photos /sdcard/DCIM/Camera/IMG_1.jpg,/sdcard/DCIM/Camera/IMG_2.jpg \
    com.james.plainpage.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s Bench:I
```
Debug builds are debuggable, which makes ART run the app's own code several times slower than users see it. For realistic numbers, run the benchmarks against the `benchmark` build type (release settings, debug-signed, no R8): `./gradlew -PtestBuildType=benchmark assembleBenchmark assembleBenchmarkAndroidTest`, then install `app/build/outputs/apk/benchmark/` and `.../androidTest/benchmark/` as above. `ModelLoadBenchmark` times model opening, the first run after launch, OCR and live-frame detection step by step.

Local release builds (`./gradlew assembleRelease`) are signed when the `PLAINPAGE_KEYSTORE`, `PLAINPAGE_STORE_PASSWORD`, `PLAINPAGE_KEY_ALIAS` and `PLAINPAGE_KEY_PASSWORD` environment variables are set. Otherwise they come out unsigned. CI sets them from the repository secrets below.

## Download page
`web/` is a React + Vite app. CI builds it with Node 22.
```bash
cd web
npm install
npm run dev       # local server with hot reload
npm run lint      # oxlint
npm run build     # type-check, then build into web/dist
```
The download buttons, release links and the CamScanner comparison numbers are in `web/src/lib/site.ts`. The GitHub links are filled in at build time from `VITE_REPO` (`owner/name`). CI sets it to the repository, so forks work without edits. Locally the links show a `__REPO__` placeholder unless you set it yourself, for example `VITE_REPO=owner/name npm run build`.

The hero asks the GitHub API for the latest version and APK size. If the API doesn't answer, it shows plain text instead. The download links never depend on it.

## Set up on GitHub (once)
The download page needs no secrets. Releases need four.

1. **Make the repository public.** On a free plan GitHub Pages only works for public repositories, and visitors can't download release APKs from a private one.
2. **Turn on Pages:** Settings → Pages → Source → **GitHub Actions**. Do this before the first push to `main`, or re-run the failed Pages workflow afterwards. The page goes live at `https://<user>.github.io/<repo>/`.
3. **Add the signing secrets:** Settings → Secrets and variables → Actions → New repository secret.

   | Secret | Value |
   |---|---|
   | `KEYSTORE_B64` | the release keystore (`.jks`), base64-encoded |
   | `STORE_PASSWORD` | keystore password |
   | `KEY_ALIAS` | key alias inside the keystore |
   | `KEY_PASSWORD` | key password |

   No keystore yet? Make one, then back it up with its passwords somewhere outside the repo. If it is lost, phones that already have the app can't install updates over it.
   ```bash
   keytool -genkeypair -v -keystore release.jks -alias plainpage -keyalg RSA -keysize 4096 -validity 10000
   ```
   Instead of the web form, you can set the secrets with the GitHub CLI (each `gh secret set` without input asks for the value):
   ```bash
   base64 -w0 release.jks | gh secret set KEYSTORE_B64     # macOS: base64 -i release.jks | ...
   gh secret set STORE_PASSWORD
   gh secret set KEY_ALIAS
   gh secret set KEY_PASSWORD
   ```
   On Windows, encode the keystore in PowerShell instead:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks")) | gh secret set KEYSTORE_B64
   ```

`pages.yml` then rebuilds and publishes the page on every push to `main` that changes `web/`. You can also run it by hand from the Actions tab. Its download buttons give a 404 until the first release exists.

## Releasing
Push a version tag:
```bash
git tag v1.0.0
git push origin v1.0.0
```
`release.yml` runs the unit tests (a failing test stops the release), builds signed APKs and publishes a GitHub Release with:

| File | For |
|---|---|
| `Plainpage.apk` | 64-bit ARM: nearly every phone from the last decade |
| `Plainpage-32bit.apk` | older 32-bit ARM phones |
| `Plainpage-x86_64.apk` | Chromebooks and emulators |
| `SHA256SUMS.txt` | SHA-256 checksums of the three APKs |

The tag sets the version name (`v1.2.0` → `1.2.0`). The workflow's run number sets the version code, so every release counts up and installs over the last one. The download page links to these file names through `releases/latest`, so it points to the new release without a redeploy. Keep the names stable.

## Translations
English is in `res/values/strings.xml`, Filipino in `res/values-fil/strings.xml`. **The Filipino copy is a first draft and needs review by a native speaker before release.** To add a language, copy `values-fil`, translate it and add the locale to `res/xml/locales_config.xml`.

## Credits
Plainpage stands on open-source work. The same credits are in the app under Settings → About, with the full licence texts readable offline.

### On-device AI models
| Model | What it does | Architecture | Size | Licence |
|---|---|---|---|---|
| [DocAligner](https://github.com/DocsaidLab/DocAligner) lcnet100 heatmap (DocsaidLab) | finds the four page corners | LCNet backbone, one heatmap per corner, 256×256 input; int8 | 1.5 MB | Apache-2.0 |
| [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) PP-OCRv5 mobile det | finds lines of text | PP-LCNetV3 backbone, DB (Differentiable Binarization) head | 4.8 MB | Apache-2.0 |
| PaddleOCR PP-OCRv5 Latin mobile rec | reads the words | PP-LCNetV3 + SVTR, CTC output (greedy decode); int8 | 2.2 MB | Apache-2.0 |

The text-detection model is used unmodified. The corner and text-reading models are quantised to 8-bit integers (int8) by Plainpage, which makes them faster on phones and a third of the size; the networks are otherwise unchanged. How, and how accurate they are: [`android/scripts/quantize`](android/scripts/quantize/README.md). The change notice ships with the app in `assets/models/NOTICE.txt`.

### Built for Plainpage (no extra libraries)
- Perspective flattening: homography solved by Gaussian elimination (`scan/core/Homography.kt`)
- A classic edge-based corner detector that cross-checks the model (`ClassicCornerDetector.kt`)
- Auto-straighten: text-line projection profiles find skew and sideways pages, then the text reader compares the lines as-is and turned 180° (`Straighten.kt`, `AutoStraightener.kt`)
- Enhanced filter (estimated paper background divided out) and a Sauvola adaptive threshold for B&W (`Filters.kt`)
- One Euro filter (Casiez, Roussel & Vogel, CHI 2012) to keep the live outline steady (`OneEuroFilter.kt`)
- A small PDF 1.4 writer with an invisible text layer for search (`PdfWriter.kt`)

### Libraries
- [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), with its telemetry removed
- Jetpack Compose, Material 3, CameraX, AndroidX (Apache-2.0)
- Kotlin (Apache-2.0)
