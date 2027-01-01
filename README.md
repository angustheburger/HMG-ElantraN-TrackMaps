# HMG-ElantraN-TrackMaps

Offline GPS lap timer for Hyundai/Kia Gen5W Android head units (via NEMESIS) and compatible Android devices. Landscape orientation, Circuit Dark UI. No internet connection is required and there is no background service — timing runs only while the app is open.

> **Disclaimer:** This app is intended strictly for use on **closed-course racetracks and sanctioned motorsports events only**. Do not use it on public roads or highways. Drivers are solely responsible for obeying all local laws, maintaining full attention on driving, and operating their vehicle safely. Use at your own risk.

## Screenshots

### Home

![Home screen](screenshots/home.png)

### Timing (idle)

![Timing screen (idle)](screenshots/timing_idle.png)

### Timing (active)

![Timing screen (active)](screenshots/timing_active.png)

### Session Detail

![Session Detail screen](screenshots/session_detail.png)

## Features

- **GPS lap timing**: laps are detected from start/finish line crossings, with accuracy, distance, and minimum-lap-time filters.
- **Per-lap stats**: lap time, top speed, average speed, highest G-force, and variation from the fastest lap.
- **Track previews**: a PNG preview is shown when present; otherwise the track outline is drawn on a canvas, with the live GPS position during a session.
- **Sessions**: timed sessions are saved as CSV logs, with a full-screen per-lap detail view.
- **USB import/export**: import track ZIPs from inserted USB drives and export the aggregate lap log.
- **Head-unit optimized**: fullscreen, large readable metrics in landscape.

## Screens

### 1. Home

- Track list with a preview card for the selected track.
- **OPEN TRACK** opens the selected track in the Timing screen (tap a track once to preview it, tap again or press OPEN TRACK to open it).
- **IMPORT TRACK** scans inserted USB root directories for `.zip` files. Each ZIP must contain a matching `<name>.json` + `<name>.png` pair, with validated JSON; if either file is missing, the ZIP is skipped entirely.
- **REMOVE** removes an imported track. Built-in tracks cannot be removed.

### 2. Timing

- **START NEW SESSION** / **STOP SESSION** controls.
- Live current, last, and best lap times plus lap count.
- Prior session list when idle; live lap list while a session is running.
- Track preview with live GPS position.

### 3. Session Detail

- Reached by tapping a prior session while idle.
- Per-lap table showing lap, time, top speed, average speed, max G, and variation from the fastest lap (the fastest lap is highlighted as `BEST`).
- **DELETE SESSION** button.

Deleting a track or a session requires double confirmation (two dialogs) and cannot be undone.

## Per-Lap Stats and Speed Source

- **Average speed** is GPS lap distance divided by lap time.
- **Max G** comes from the head-unit accelerometer, using a low-pass gravity compensation so steady-state gravity is removed.
- **Speed source**: the app first tries head-unit vehicle telemetry via reflection — `com.hkmc.bcm.BCMManager.getSpeed_KMHUnit` / `com.hkmc.VehicleInfoManager.getVehicleSpeed` — sampled every 100 ms. When telemetry is unavailable it falls back to GPS speed.
- The manifest declares optional `uses-library` entries for `automotive` and `com.hkmc.ext.hcan`.

## Track System

Tracks are stored as JSON files. The only built-in seeded track is Canadian Tire Motorsports Park (`Canadian-Tire-Motorsports-Park.json`, in `app/src/main/assets/tracks/`). A preview PNG named the same as the JSON basename (e.g. `Canadian-Tire-Motorsports-Park.png`) is shown if present; otherwise the outline is drawn on a canvas.

```json
{
  "name": "Track Name",
  "alternateNames": ["Alias1", "Alias2"],
  "start_finish": {
    "lat1": 0.0,
    "lon1": 0.0,
    "lat2": 0.0,
    "lon2": 0.0
  },
  "min_lap_seconds": 0,
  "outline": [
    [0.0, 0.0],
    [0.0, 0.0]
  ]
}
```

## Track Mapper

A desktop Electron application for creating and editing GPS track outlines, included in this repository under `dev/TrackMapper/`. Use it to draw custom circuits that can be imported into the app via USB ZIP.

### 1. Launch and Draw

Open `dev/track_mapper.html` in a browser (internet required for map tiles).

- Click **Start Drawing**, then click points on the map around your circuit.
- Each click adds a red point. Drag points to adjust.
- **Undo Last Point** removes the most recent point. **Start Fresh** clears everything.
- The first point is the timing line anchor; the second point sets the travel direction. They must be distinct.
- **Tip:** Use **Track Coordinates** to enter the map's latitude and longitude to centre it into the rough area. Valid ranges are latitude `-90` to `90` and longitude `-180` to `180`.

### 2. Validate and Export

- Drag the final point within 100 m of the first point. You need **at least 3 points**.
- Click **Preview PNG** — this generates the track preview image.
- In the preview window, edit the **Track Name**. This name becomes the filename (spaces → hyphens, punctuation removed).
- Click **Final Export**. This downloads a ZIP containing the track JSON and PNG.

> *Alternative:* Click **Stop / Validate** to validate first, then open the preview. Use **Preview → rename → Final Export** if you only want the ZIP.

### 3. JSON Schema (what the app expects)

The app reads these exact keys. Extra keys are ignored.

```json
{
  "name": "My-Track",
  "start_finish": {
    "lat1": 44.054398413140675,
    "lon1": -78.6744002856569,
    "lat2": 44.05435558685933,
    "lon2": -78.67441971434309
  },
  "min_lap_seconds": 50,
  "outline": [[44.054377, -78.67441], [44.05425, -78.673868], [44.054377, -78.67441]]
}
```

**Required keys and rules:**

| Key | Type / format | Rules |
|---|---|---|
| `name` | string | Must be present and non‑empty after trimming. |
| `start_finish` | object | Required. Contains numeric `lat1`, `lon1`, `lat2`, `lon2`. |
| `start_finish.lat1` / `lat2` | number | Latitude, ‑90 to 90. |
| `start_finish.lon1` / `lon2` | number | Longitude, ‑180 to 180. |
| `start_finish` endpoints | pair of coordinates | The two endpoints must not be identical. |
| `outline` | array | Required, ≥2 entries. Each entry is `[lat, lon]` — latitude first. Every point must be in range. |
| `min_lap_seconds` | integer | Optional; defaults to 30 if absent. If present, must be ≥1. Track Mapper writes 50. |

### 4. ZIP the Track

Final Export creates `My‑Track.zip` with exactly two files at the root:

```text
My‑Track.zip
├── My‑Track.json
└── My‑Track.png
```

- The `.json` and `.png` stems must match case‑insensitively.
- **No sub‑folders** — both files must be at the ZIP root.
- PNG content is not validated — only the filename pairing matters.

### 5. Import to the App

- Copy the `.zip` directly to the **root of a USB drive** (not inside a folder).
- Insert the drive into the head unit, open the app, tap **IMPORT TRACK**.
- The app scans USB roots, validates the JSON, and if the PNG is present, copies both to the app's track directory.
- The new track appears in the list with the name from the JSON.

### 6. Quick Checklist

- [ ] JSON has required keys: `name`, `start_finish.{lat1,lon1,lat2,lon2}`, `min_lap_seconds`, `outline[[lat,lon],…]`
- [ ] PNG named `<json_basename>.png` (e.g., `My‑Track.png`)
- [ ] ZIP root contains only `*.json` + `*.png` (no folders)
- [ ] ZIP on USB root (not in a subfolder)
- [ ] App recognizes the track after import

## Logs

Lap results are written as CSV in the app's files directory:

- `logs/laps.csv` — aggregate log of all laps.
- `logs/sessions/*.csv` — one file per session.

Header (used everywhere):

```text
timestamp,track,lap,time_ms,time,top_speed_kmh,avg_speed_kmh,max_g
```

**EXPORT LOG** copies `laps.csv` to a specified path (default: `/storage/usb0/track_logs/`).

## Supported Hardware

- Hyundai/Kia Gen5W Android head units (via NEMESIS bypass)
- Any compatible Android device with API 19+ (minSdk 19)

## Installation

### Via NEMESIS Manager (Recommended)

1. Clone or download this repository.
2. Build the debug APK: `gradle assembleDebug`
3. Zip `NEMESIS.data` and the `app/` directory with paths preserved.
4. Copy the ZIP to a USB drive and install it via the head unit's NEMESIS Manager.

### Direct APK Installation

1. Build the APK as above.
2. Transfer `app/build/outputs/apk/debug/app-debug.apk` to a USB drive.
3. Open it on the head unit from File Manager.

## Usage

1. Launch the app from the app drawer.
2. On **Home**, tap a track to preview it, then tap it again or press **OPEN TRACK**.
3. On **Timing**, press **START NEW SESSION** to begin timing. Laps are detected automatically as the start/finish line is crossed.
4. Press **STOP SESSION** to end the session. When idle, tap a prior session to open **Session Detail** and review per-lap stats.

## Build Requirements

- JDK 17 or newer
- Gradle 8.11+ (no `gradlew` wrapper is included in the repo)
- Android SDK Platform 28
- Android Gradle Plugin 8.9.1

Build command:

```sh
gradle assembleDebug
```

## License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

You are free to use, modify, and redistribute this software under the terms of the GPLv3 as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without even the implied warranty of **MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE**. See the [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.en.html) for more details.

Contributions: track data submissions are welcome — add track JSON files following the format above before building.

---

**Minimum Android API**: 19 (KitKat)  
**Target / Compile SDK**: 28 (Pie)
