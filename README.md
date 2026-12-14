# InkLayer — Write Anywhere.

A native Android app (Kotlin + Jetpack Compose) that lets you draw with the S Pen over any other
app via a real `TYPE_APPLICATION_OVERLAY` floating layer, built and targeted for the Samsung
Galaxy Tab S8+.

## Project layout

```
app/src/main/java/com/inklayer/app/
  core/         InkStroke/InkPoint/DrawingTool models, JSON stroke serialization
  drawing/      DrawingEngine (undo/redo, pure JVM), OverlayDrawingView (stylus MotionEvent handling), StrokeRenderer
  overlay/      OverlayService (foreground service), OverlayManager (WindowManager + mode switching),
                FloatingButton, FloatingToolbar, OverlayMode (Writing/Browse)
  sticky/       StickyNoteWindow (draggable/resizable floating note), StickyNoteWindowManager
  vocabulary/   Vocabulary list/add/edit Compose screens
  capture/      CaptureConsentActivity (MediaProjection consent), ScreenCaptureService (single-frame capture + composite)
  data/         Room entities/DAOs/AppDatabase, repositories (Annotation, StickyNote, Vocabulary)
  settings/     DataStore-backed SettingsRepository
  presentation/ MainActivity, NavHost, Home/Library/StickyNotes/Settings screens, Material3 theme
```

## Build

Requires a JDK with `jlink` (a full JDK, not a JRE) — this environment used
`C:\Program Files\Java\jdk-23`, pointed to via `org.gradle.java.home` in `gradle.properties`.
Android SDK platform 36 / build-tools 36.1.0 were already installed locally.

```
./gradlew.bat :app:assembleDebug
./gradlew.bat :app:testDebugUnitTest
```

The APK only contains arm64 native code (the tablet's processor) to keep it small. To run it on a PC
emulator, add `-Pemulator` to the build command.

The debug APK is also copied to `./out/InkLayer-debug.apk`.

## Install on the Galaxy Tab S8+

1. Enable "Install unknown apps" for your file manager / ADB, then install:
   `adb install out/InkLayer-debug.apk`
2. Launch InkLayer. Tap **Grant Overlay Permission** — this opens
   Settings → Apps → InkLayer → "Display over other apps". Enable it and return to InkLayer.
3. Tap **Turn on InkLayer**. A small pen bubble appears above whatever app you open next.
4. Tap the bubble to open the toolbar and write with the S Pen. The toolbar always stays on top
   of the ink layer, so the pen can switch tools at any time.
5. **Draw / Touch** switches between writing and using the app underneath (scroll, tap).
   Your ink stays visible. Holding the S Pen side button erases.
6. **✕** hides the toolbar and ink, and shows the bubble again. Your ink comes back when you
   reopen it. To stop InkLayer, long-press the bubble, use **⋯ → Turn off InkLayer**, use the
   notification's **Turn off** button, or tap **Turn off** on the home screen.
7. **⋯ → Save screenshot** first shows Android's "Start recording or casting?" consent dialog.
   MediaProjection requires it, so it appears every time.

## What is implemented and real (not stubbed)

- Real `WindowManager` overlay windows (floating button, full-screen drawing surface, toolbar),
  not a simulated in-Activity canvas.
- Explicit Writing/Browse modes via `FLAG_NOT_TOUCHABLE` toggling, because Android 12+ does not
  allow one overlay to both capture stylus input and pass finger/stylus touches through at once.
- A dependency-free `DrawingEngine` (stroke model, undo/redo, radius-based eraser) covered by
  JVM unit tests, driven by a `MotionEvent`-handling `OverlayDrawingView` that distinguishes
  stylus/eraser tool types from finger touches.
- Structured, editable `InkStroke` persistence (JSON in Room), never flattened to a bitmap except
  at explicit Save time.
- MediaProjection-based screen capture composited with the live strokes into a saved PNG +
  Room-tracked metadata, via a dedicated consent Activity + foreground capture service.
- Independent floating sticky notes: their own WindowManager windows, drag, resize, pin,
  minimize, color, and Room persistence restored when the overlay service restarts.
- Offline vocabulary manager (Room): add/edit/delete, search, language filter, learned toggle.
- Meaning card (select text in any app → **Save to InkLayer**): free on-device translation with ML Kit
  (each language is downloaded once), and **Ask Google AI**, which opens Google AI Mode in a browser
  sheet with the question filled in. No API key; the text is sent to Google only when that is tapped.
  English words are explained in English by default: **Get meaning** looks the word up in the free
  online dictionary dictionaryapi.dev (no key; the word is sent only when that is tapped). "Explain in"
  is remembered separately for English, Arabic, and German/other text.
- **Select text** tool: circle, underline or tap text on the screen with the pen and it opens in the
  meaning card. Uses the app's own text through the accessibility service (any language); pictures and
  scans go through on-device ML Kit text recognition, which reads Latin letters only (not Arabic).
  Apps that do not report letter positions (Chrome) give the whole paragraph for Arabic.
- Small toolbar (Settings → Toolbar & bubble): when you start writing, or after 6 s unused, the toolbar
  shrinks to a pill at the nearest screen edge, then fades. Drag the pill to move it; its place is
  remembered. During full-screen video (guessed from hidden system bars + sound playing) only a thin
  line stays at the edge; tap it to get the pill back. Lasso, temporary pen and redo are in the ⋯ menu.
- Settings via DataStore: floating button position, default pen color/width, toolbar orientation,
  theme, boot-start preference (flag is persisted; see "Not yet wired" below).
- Unit tests for the drawing engine (stroke recording, undo/redo/clear, eraser intersection,
  stroke loading) and stroke JSON round-tripping; a Room-backed `VocabularyRepositoryTest` is
  written as an instrumentation test (`app/src/androidTest`).

## Explicitly NOT verified on physical hardware

No Galaxy Tab S8+ (or any Android device/emulator) was available in this environment — only the
build toolchain was. The following need real-device verification before this is production-ready:

- Actual S Pen behavior: pressure curves, tilt reporting, hover, the hardware eraser button, and
  how much palm rejection the Tab S8+ driver actually provides (the app does not attempt its own
  palm-rejection heuristics beyond "ignore non-stylus pointers").
- Whether `FLAG_NOT_TOUCHABLE` reliably lets touches fall through to Chrome/Busuu/YouTube etc. on
  One UI, and how fast the Writing⇄Browse toggle feels in practice.
- The MediaProjection consent flow end-to-end on Android 14/15 (One UI's exact dialog wording and
  timing), and whether the composited screenshot has the right orientation/DPI after rotation.
- Foreground service survival across app-switching, Samsung's background-process limits, and
  battery/doze behavior over a real session.
- Sticky note windows surviving configuration changes and multi-window/DeX mode.
- The `androidTest` Room test (`VocabularyRepositoryTest`) has not been run — it needs a device or
  emulator; only the JVM unit tests above were actually executed in this environment.

## Known simplifications (by design, to fit scope)

- Colour and size come from a fixed preset palette (8 colours, 4 sizes) in the toolbar's style panel.
- Vocabulary quick-add from the toolbar opens the main app's Add Word screen (a real Activity
  launch) rather than an inline overlay form; sticky notes, by contrast, are genuine always-on
  overlay windows as the spec requires.
- `startOverlayOnBoot` is stored but no `BOOT_COMPLETED` receiver is registered yet.
