# HMG-ElantraN-TrackMaps

Offline GPS lap timer for Hyundai/Kia Gen5W Android head units. Add your own tracks!

## Features

- **Precision Lap Timing**: Real-time GPS-based lap detection using track crossing algorithm
- **Headunit Optimized**: Fullscreen UI with minimal distractions, large readable metrics
- **Offline Operation**: No internet connection required - works in tunnels/mountains
- **Track Overlay**: Visual track outline with live GPS position on canvas view
- **USB Import/Export**: Manage tracks via USB drive or NEMESIS Manager
- **NEMESIS Bypass Compatible**: Installs directly on Gen5W head units without root

## Supported Tracks

Add your own track JSON files to `assets/tracks/` and rebuild. Examples include:

| Track | Length | Turns | Min Lap Time | Source |
|-------|--------|-------|--------------|--------|
| Sample Circuit | Variable | Variable | 30s | Test/Development |

## Quick Start

### Building from Source (Required for Custom Tracks)

**All users must build the APK locally after cloning.** Do not use pre-built binaries.

1. **Clone or download this repository** to your build machine:
   ```bash
   git clone https://github.com/angustheburger/HMG-ElantraN-TrackMaps.git
   cd HMG-ElantraN-TrackMaps
   ```

2. **Build the APK** (requires Java 17, Gradle 8.11.1+, Android SDK 28):
   ```bash
   gradle assembleDebug
   ```

3. **Prepare installation package**:
   ```powershell
   # Copy the built APK to app/ directory (required for NEMESIS)
   copy "app\build\outputs\apk\debug\app-debug.apk" "app\TrackTimer.apk" -Force
   
   # Create zip with preserved paths
   Compress-Archive -Path "NEMESIS.data","app" -DestinationPath "TrackTimer-NEMESIS.zip" -Force -LiteralPath
   ```

4. **Install on head unit**:
   - Copy `TrackTimer-NEMESIS.zip` to USB drive
   - Insert USB into head unit
   - Open NEMESIS Manager → Install from USB
   - Follow installation prompts

### Adding Custom Tracks

Before building, add your track JSON files:

1. **Navigate to tracks directory**:
   ```bash
   cd app/src/main/assets/tracks
   ```

2. **Add your track data** (place `.json` files here):
   - Example format files shown below
   - Any additional tracks in the same format

3. **Rebuild APK** to include new tracks:
   ```bash
   gradle clean assembleDebug
   ```

4. **Package and install** as shown above

### Alternative: Direct APK Installation

If you prefer direct installation (no NEMESIS):

1. Build APK as shown above
2. Copy `app/build/outputs/apk/debug/app-debug.apk` directly to USB drive
3. On head unit: File Manager → Open `.apk` file directly
4. Grant permissions if prompted

## Usage

### Starting a Lap Session

1. Launch **HMG-ElantraN-TrackMaps** from app drawer
2. Use track spinner to select desired circuit
3. App enters fullscreen landscape mode
4. Drive along the track
5. Laps are detected automatically when you cross start/finish line

### Track Data Format

The app expects JSON files in `assets/tracks/` directory with this structure:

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
  "min_lap_seconds": <expected_min_lap>,
  "outline": [
    ["lat", "lon"],
    ...
  ]
}
```

Add your track JSON files to this directory before building the APK.

### Adding New Tracks

1. Create JSON file matching format above
2. Place in `app/src/main/assets/tracks/` for future builds
3. Or: Import `.json` files via USB while app is running
4. Track will appear in spinner dropdown automatically

## Headunit-Specific Considerations

### Optimized for Automotive Use

- **Fullscreen Mode**: Hides system UI and navigation bars
- **Landscape Orientation**: Locks to landscape for dashboard mounting
- **Audio-Friendly**: Clean metric display works with voice commands
- **Low Resource Usage**: Minimal background processing

### Audio Feedback Needed

This app is designed for headunits but currently lacks audio notifications. For lap alerts:

**Option A**: Use head unit's built-in notification sound settings  
**Option B**: Consider adding beep sounds in future builds  
**Option C**: Monitor status text for lap completion messages

### GPS Accuracy Display

Status bar shows current GPS accuracy (± meters). Typical driving conditions:
- **Open highway**: ±2-5m (optimal)
- **Urban canyon**: ±10-30m
- **Tunnel/parking garage**: Signal lost - app waits for recovery

## File Structure

```
YOUR-PROJECT-DIRECTORY/
├── NEMESIS.data              # Metadata for bypass installation
├── README.md                 # This documentation
├── AGENTS.md                 # Development guidelines (optional)
├── .gitignore                # Git ignore rules
│
├── app/
│   ├── build.gradle          # App-level Gradle config
│   ├── src/
│   │   └── main/
│   │       ├── AndroidManifest.xml
│   │       ├── java/com/angustheburger/trackmaps/
│   │       │   ├── MainActivity.java
│   │       │   ├── LapTimerEngine.java
│   │       │   ├── TrackCanvasView.java
│   │       │   ├── TrackStorage.java
│   │       │   └── TrackModel.java
│   │       └── res/
│   │           └── layout/
│   │               └── activity_main.xml
│   │
│   └── assets/tracks/        # JSON track data files
│       ├── [your-track-name].json  ← Add your tracks here
│       └── sample_track.json    ← Development test track
│
└── app/build/outputs/apk/debug/   # Built APK location (after build)
    └── app-debug.apk
```

**Note**: Replace `[your-project-directory]` with your cloned repository path. The `app/tracks/` directory accepts any `.json` files matching the track format.

## Build Requirements

### Software Dependencies

- **JDK**: Java 17 or newer
- **Gradle**: 8.11.1 or newer
- **Android SDK**: API level 28 (Android 9) or newer
- **Build Tools**: Android SDK Build-tools

### Windows Build Command

```powershell
cd "YOUR-PROJECT-DIRECTORY"  # Replace with your cloned repo path
gradlew assembleDebug
```

Replace `YOUR-PROJECT-DIRECTORY` with the actual path where you cloned this repository.

### Linux/Mac Build Command

```bash
cd /path/to/HMG-ElantraN-TrackMaps
gradle assembleDebug
```

### APK Output Location

After successful build, copy from:
```
app/build/outputs/apk/debug/app-debug.apk → app/TrackTimer.apk
```

## Troubleshooting

### App Won't Load on Head Unit

**Symptoms**: Black screen or crash on launch

| Issue | Solution |
|-------|----------|
| APK architecture mismatch | Rebuild with `x86` CPU architecture for some head units |
| Missing permissions | Check AndroidManifest.xml has location/storage permissions |
| Corrupt assets folder | Restore from git or re-copy track JSON files |

### GPS Not Working

**Symptoms**: Status shows "GPS waiting" or accuracy >50m

| Issue | Solution |
|-------|----------|
| Head unit not requesting location permission | Check Settings → Apps → Track Timer → Permissions |
| GPS provider disabled in system | Settings → Location → Select GPS/GPS+Network |
| Tunnels/bad signal | Drive to area with sky visibility |

### Lap Detection Not Triggering

**Symptoms**: No lap counted at start/finish line crossing

| Issue | Solution |
|-------|----------|
| Track coordinates incorrect | Verify your track JSON geometry matches actual circuit |
| GPS drift in tunnels | Wait until signal returns, then lap will be detected |
| Wrong start/finish point | Check that lat1/lon1 and lat2/lon2 define correct line |

### NEMESIS Installation Failed

**Symptoms**: Error during bypass installation

- Try direct APK install instead of NEMESIS zip
- Rebuild APK with clean Gradle cache: `gradle clean assembleDebug`
- Check USB drive is FAT32/exFAT (not NTFS/HFS+)

## Track Coordinates

Follow the "Adding Custom Tracks" section to add your own circuits. Each track JSON should include:

- **name**: Track display name
- **alternateNames**: Common aliases or nicknames
- **start_finish**: Start/finish line coordinates (lat1/lon1, lat2/lon2)
- **min_lap_seconds**: Expected minimum lap time in seconds
- **outline**: Array of coordinate points forming the track perimeter

## License & Attribution

This project is provided for use on HMG-ElantraN (Hyundai/Kia Gen5W head unit) systems. Track data contributions are welcome - follow the "Adding Custom Tracks" section above to add your own circuits.

## Support & Issues

For technical issues:
1. Check this README for troubleshooting steps
2. Verify build requirements are met
3. Ensure track JSON format matches specification
4. Try clean Gradle rebuild: `gradle clean assembleDebug`

---

**Last Updated**: December 2026  
**Track Data Source**: Provided by contributors (see "Adding Custom Tracks" section)  
**Minimum Android API**: 19 (KitKat)  
**Target SDK**: 28 (Pie/Android 9)
