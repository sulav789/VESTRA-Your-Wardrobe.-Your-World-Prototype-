<div align="center">

<img src="docs/banner.svg" alt="VESTRA. Your Wardrobe. Your World." width="100%" />

**An offline digital wardrobe and 2D dressing studio for Android**

![Status](https://img.shields.io/badge/Status-Prototype-f59e0b)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-4285F4?logo=jetpackcompose&logoColor=white)

[Architecture](#architecture--module-boundaries) · [Dressing engine](#2d-dressing-engine-dressing-engine) · [Limitations](#honest-scope--technical-limitations) · [Build](#build-test--release-instructions) · [Contributing](CONTRIBUTING.md)

</div>

## Highlights

- Keep your clothes in a digital wardrobe on your own phone.
- Calibrate a body model and layer garments on it.
- Adjust position, size and layer order, with undo and redo.
- Save and export outfits. No account needed.

---

## Architecture & Module Boundaries

```text
vestra/
├── app/                 # Jetpack Compose UI, Navigation (5 tabs + Onboarding), ViewModels, SAF Export
├── core/
│   ├── model/           # Pure Kotlin domain models, unit converters, landmark & anchor schemas
│   ├── designsystem/    # VESTRA Material 3 palette, serif/sans typography, restrained cards & banners
│   ├── imaging/         # Safe bitmap decoding, EXIF orientation, alpha/bounds analysis, local file store, LRU cache
│   └── data/            # Room DB (migrations + schemas), DAOs, repositories, optional ChatGPT prompt builder
└── dressing-engine/     # Independent 2D Canvas composition engine (zero Compose/Room/network dependencies)
```

### Key Architectural Principles
1. **Zero AI Integration**: No OpenAI, Gemini, Claude, or remote image-generation APIs exist in the codebase. Optional `"CREATE MY BODY MODEL"` and `"CREATE CLOTHING ASSET"` buttons prepare safely URL-encoded prompts for external manual use in ChatGPT and always support direct manual photo/PNG import.
2. **Local-First Privacy**: Local guest profiles require no account. Reference photos, digital body models, garments, and saved outfits live strictly in app-private storage (`filesDir/vestra/`) and Room SQLite (`vestra_local.db`).
3. **Engine Independence**: `:dressing-engine` depends only on `:core:model` and Android graphics (`Canvas`, `Matrix`, `Bitmap`, `Paint`, `Shader`), making every positioning, warping, and layering algorithm unit-testable.

---

## 2D Dressing Engine (`:dressing-engine`)

1. **Body Landmark System (`BodyLandmarks`)**:
   - 16 normalized `[0..1]` anatomical landmarks (`NECK_CENTER`, `LEFT_SHOULDER`, `RIGHT_SHOULDER`, `LEFT_ELBOW`, `RIGHT_ELBOW`, `LEFT_WRIST`, `RIGHT_WRIST`, `CHEST_CENTER`, `WAIST_CENTER`, `CROTCH_CENTER`, `LEFT_HIP`, `RIGHT_HIP`, `LEFT_KNEE`, `RIGHT_KNEE`, `LEFT_ANKLE`, `RIGHT_ANKLE`).
   - Users can calibrate landmarks interactively via `BodyLandmarkEditorDialog`.
2. **Garment Anchor Metadata (`GarmentMetadata`)**:
   - Category-specific normalized anchor maps across all 13 wardrobe categories (`T-shirts`, `Shirts`, `Trousers`, `Jeans`, `Shorts`, `Jackets`, `Hoodies`, `Sweaters`, `Coats`, `Dresses`, `Skirts`, `Shoes`, `Accessories`), automatically mapped into detected foreground content bounds on import and editable anytime.
3. **Automatic Positioning (`AnchorMatcher`)**:
   - Computes translation, proportional X/Y scaling, and shoulder/waist rotation deltas from garment anchors to calibrated body landmarks.
4. **2D Mesh Deformation (`MeshDeformer`)**:
   - Subdivides deformable garments into a `10×12` grid rendered via `Canvas.drawBitmapMesh`. Semantic anchor correspondences pull nearby vertices smoothly using bounded Gaussian RBF falloff weights.
5. **Layering & Occlusion (`OcclusionMasker`)**:
   - Configurable z-order layering (`BODY_BASE` → `BASE_TOP` → `MID_TOP` → `FULL_BODY` → `BOTTOM` → `FOOTWEAR` → `OUTERWEAR` → `ACCESSORY`), plus waist tuck-in clipping (`PorterDuff.Mode.DST_OUT`) and soft border feathering for opaque imports.
6. **Manual Adjustments & Undo/Redo (`TransformHistory`)**:
   - Direct canvas tap-select, drag/pinch/rotate gestures, fine sliders, layer ordering, tuck toggles, reset, and multi-step Undo/Redo.

---

## Honest Scope & Technical Limitations
- **2D Mesh vs. 3D Simulation**: `MeshDeformer` uses 2D anchor-driven grid warping (`drawBitmapMesh`), not 3D cloth physics or back/side synthesis.
- **No ML Segmentation**: Imported photos without transparency can optionally use VESTRA's local corner-seeded flood-fill background remover (`LocalImageAnalyzer.removeUniformBorderBackground`), which works best on uniform studio backgrounds and may leave artifacts on busy scenes.
- **External Asset Creation**: Opening ChatGPT externally never auto-uploads private photos or auto-returns images; users attach/generate manually, save to device, and import via Android Photo Picker.
- **Non-Medical Representation**: Body profiles and 2D models are visual wardrobe canvases, not medically accurate or physically measured 3D scans.

---

## Build, Test & Release Instructions

### Prerequisites
- **JDK 17** (`JAVA_HOME` configured)
- **Android SDK** (`compileSdk 35`, `minSdk 26`, `build-tools 35.0.0`, `platform-tools`)

### Run All Unit & Compose Robolectric Tests
```powershell
.\gradlew.bat testDebugUnitTest --no-daemon
```

### Build Debug APK
```powershell
.\gradlew.bat :app:assembleDebug --no-daemon
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Signed Release APK & AAB
1. Generate an upload/release keystore (keep outside version control):
   ```powershell
   keytool -genkey -v -keystore vestra-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias vestra
   ```
2. Create `keystore.properties` in the project root (ignored by `.gitignore`):
   ```properties
   storeFile=vestra-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=vestra
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Build release APK and Play Store AAB:
   ```powershell
   .\gradlew.bat :app:assembleRelease :app:bundleRelease --no-daemon
   ```
   Outputs:
   - `app/build/outputs/apk/release/app-release.apk`
   - `app/build/outputs/bundle/release/app-release.aab`

---

## Author

**Sulav Thakur** · [GitHub](https://github.com/sulav789)
