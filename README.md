# HMG-ElantraN-TrackMaps

Offline GPS lap timer for Hyundai/Kia Gen5W Android head units.

## Features

- **Precision Lap Timing**: Real-time GPS-based lap detection using start/finish line crossing
- **Headunit Optimized**: Fullscreen UI with large readable metrics, landscape orientation
- **Offline Operation**: No internet connection required - works anywhere
- **Visual Track Overlay**: Track outline with live GPS position indicator
- **USB Management**: Import/export tracks via USB drive or NEMESIS Manager

## Supported Hardware

- Hyundai/Kia Gen5W Android head units (via NEMESIS bypass)
- Any Android device (tablet/phone) running Android 5.0+ (API 21+)

## Track System

The app loads track data from JSON files placed in the `assets/tracks/` directory. Each track file follows this format:

```json
{
  "name": "Track Name",
  "alternateNames": ["Alias1", "Alias2"],
  "start_finish": {
    "lat1": <latitude>,
    "lon1": <longitude>,
    "lat2": <latitude>,
    "lon2": <longitude>
  },
  "min_lap_seconds": <expected_min_lap_time>,
  "outline": [
    ["lat", "lon"],
    ...
  ]
}
```

Add your own track JSON files to customize which circuits appear in the app.

## Installation

### Via NEMESIS Manager (Recommended)

1. Clone or download this repository
2. Build APK: `gradle assembleDebug`
3. Zip `NEMESIS.data` and `app/` directory with paths preserved
4. Copy ZIP to USB drive, install via head unit's NEMESIS Manager

### Direct APK Installation

1. Build APK as above
2. Transfer `app/build/outputs/apk/debug/app-debug.apk` to USB
3. Open on head unit from File Manager

## Usage

1. Launch app from app drawer
2. Select track from spinner dropdown
3. App enters fullscreen landscape mode
4. Drive and laps are detected automatically

## Build Requirements

- Java 17 or newer
- Gradle 8.11.1+
- Android SDK 28 (API 28)

## License

This project is provided for use on HMG-ElantraN (Hyundai/Kia Gen5W head unit) systems and compatible devices.

Contributions: Track data submissions are welcome - add your track JSON files following the format above before building.

---

**Minimum Android API**: 19 (KitKat)  
**Target SDK**: 28 (Pie)
