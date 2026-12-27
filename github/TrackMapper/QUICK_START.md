# Track Mapper - Quick Start Guide

## Running the App Locally

```powershell
cd TrackMapper
npm start
```

The app will open in a browser-like window showing OpenStreetMap.

## How to Use:

1. **Load Map**: Click "Load OSM Track Data" to view area around CTMP
2. **Draw Track**: Click "Start Drawing Track", then click along track edge on map
3. **Close Loop**: Click again when back at start/finish line to close the polygon
4. **Export**: Click "Export JSON" to download track as `track.json`
5. **Import OSM File**: Use file input button to load existing `.osm` data

## Exported JSON Format:

The app exports tracks in format compatible with HMG-ElantraN-TrackMaps app:

```json
{
  "name": "User-Defined Track",
  "alternateNames": [],
  "start_finish": {
    "lat1": 44.046353,
    "lon1": -78.669682,
    "lat2": 44.042658,
    "lon2": -78.67279
  },
  "min_lap_seconds": 50,
  "outline": [
    ["lat1", "lon1"],
    ...
  ]
}
```

## Building for Distribution:

To create installer for other users:

```powershell
# Build for current platform
npm run make

# Output location: dist/ directory
```

## Advanced Features (Future):

- Load OSM way segments from `.osm` or `.osm.pbf` files
- Snap-to-road detection (automatically follow road network)
- Calculate track length from coordinates
- Add thumbnail images for track selection
- Bulk export multiple tracks to Excel/CSV format

## Tips:

1. Save your work frequently by exporting JSON periodically
2. Use zoom level 13-16 for accurate drawing on most circuits
3. Click slowly along road centerline, not just outer edge
4. Keep USB drive with exported tracks separate from build files
