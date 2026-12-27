# Track Mapper - Known Working Patterns

This file tracks patterns that WORK reliably. Always reference this before writing new code.

---

## ✅ KNOWN WORKING PATTERNS

### 1. Map Initialization (DO NOT CHANGE)
```javascript
map = L.map('map').setView([44.05, -78.67], 14);
L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
    attribution: '© Esri',
    maxZoom: 19,
    minZoom: 3
}).addTo(map);
L.control.zoom({ position: 'bottomright' }).addTo(map);
map.on('dragstart', function() { return false; });
```

---

### 2. Click Handler (WORKS - DO NOT BREAK)
```javascript
function handleMapClick(e) {
    if (!drawingMode) return;

    const latLng = L.latLng(e.latlng.lat.toFixed(6), e.latlng.lng.toFixed(6));
    points.push([latLng.lat.toFixed(6), latLng.lng.toFixed(6)]);

    // ✅ USE circleMarker for visible red dots (NOT L.marker with divIcon)
    const marker = L.circleMarker(latLng, {
        radius: 7,
        fillColor: '#e74c3c',
        color: 'white',
        weight: 2,
        opacity: 1,
        fillOpacity: 0.8
    }).addTo(map);

    marker.dragging.enable();
    
    if (!polyline || polyline.getLatLngs().length === 0) {
        polyline = L.polyline([latLng], { color: '#e74c3c', weight: 5 });
        map.addLayer(polyline);
    } else {
        const currentPoints = polyline.getLatLngs();
        const newPoints = currentPoints.concat([latLng]);
        polyline.setLatLngs(newPoints);
    }

    showStatus('✓ Point added! Points: ' + points.length);
    return false;
}
```

---

### 3. Drawing Mode Entry (WORKS - DO NOT BREAK)
```javascript
function enterDrawingMode() {
    drawingMode = true;
    points = [];

    // Clear all markers from map
    map.eachLayer(function(layer) {
        if (layer instanceof L.CircleMarker) {
            map.removeLayer(layer);
        }
    });

    if (polyline) {
        map.removeLayer(polyline);
        polyline = null;
    }

    document.body.style.cursor = 'crosshair';
    document.getElementById('map').style.cursor = 'crosshair';
    
    showStatus('📍 DRAWING MODE - Click to add points! Each red dot is draggable by default.');
}
```

---

### 4. Undo Last Point (WORKS - DO NOT BREAK)
```javascript
function undoLastPoint() {
    if (points.length === 0) {
        showStatus('Nothing to undo');
        return;
    }

    // Remove last circle marker from map
    let lastMarker = null;
    map.eachLayer(function(layer) {
        if (layer instanceof L.CircleMarker) {
            lastMarker = layer;
        }
    });

    if (lastMarker) map.removeLayer(lastMarker);

    // Remove polyline point
    const currentPoints = polyline ? polyline.getLatLngs() : [];
    const newPoints = [];
    points.forEach(function(pt, i) {
        if (i < points.length - 1) {
            newPoints.push([parseFloat(pt[0]), parseFloat(pt[1])]);
        }
    });

    if (newPoints.length > 0) {
        polyline.setLatLngs(newPoints);
    } else {
        if (polyline) map.removeLayer(polyline);
        polyline = null;
    }

    points.pop();
    showStatus('✓ Point removed! Points: ' + points.length);
}
```

---

### 5. Reset App (WORKS - DO NOT BREAK)
```javascript
function resetApp() {
    drawingMode = false;
    points = [];
    
    if (polyline) {
        map.removeLayer(polyline);
        polyline = null;
    }

    // Remove all circle markers
    map.eachLayer(function(layer) {
        if (layer instanceof L.CircleMarker) {
            map.removeLayer(layer);
        }
    });

    showStatus('Map loaded');
}
```

---

### 6. Exit Drawing Mode (WORKS - DO NOT BREAK)
```javascript
function exitDrawingMode() {
    drawingMode = false;
    
    document.body.style.cursor = 'default';
    map.on('drag', null); // Re-enable map dragging

    console.log('=== EXIT DRAWING DEBUG ===');
    const startLat = parseFloat(points[0][0]);
    const startLon = parseFloat(points[0][1]);
    const endLat = parseFloat(points[points.length - 1][0]);
    const endLon = parseFloat(points[points.length - 1][1]);

    console.log('Start point:', [startLat, startLon]);
    console.log('End point:', [endLat, endLon]);
    
    const latDiff = Math.abs(endLat - startLat);
    const lonDiff = Math.abs(endLon - startLon);
    
    const latMeters = latDiff * 111000;
    const lonMeters = lonDiff * 85372;
    const gapMeters = Math.sqrt(latMeters*latMeters + lonMeters*lonMeters);
    
    console.log('Gap in meters:', gapMeters.toFixed(3));
    
    showStatus('Closing loop... Gap: ' + gapMeters.toFixed(2) + 'm');

    if (gapMeters < 100) {
        console.log('✓ Gap acceptable (<100m), exporting track...');
        showStatus('✓ Loop closed! Exporting track.json...');
        downloadJSON();
    } else {
        console.log('✗ Gap too large:', gapMeters.toFixed(2) + 'm');
        showStatus('✗ Not closed yet. Gap: ' + gapMeters.toFixed(1) + 'm (need <100m). Click START point again.');
    }
}
```

---

### 7. Download JSON (WORKS - DO NOT BREAK)
```javascript
function downloadJSON() {
    const data = {
        name: "User-Defined Track",
        start_finish: {
            lat1: parseFloat(points[0][0]),
            lon1: parseFloat(points[0][1]),
            lat2: parseFloat(points[points.length - 1][0]),
            lon2: parseFloat(points[points.length - 1][1])
        },
        min_lap_seconds: 50,
        outline: points.map(function(p) { return [parseFloat(p[0]), parseFloat(p[1])]; })
    };

    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'track.json';
    a.click();
}
```

---

### 8. Status Display (WORKS - DO NOT BREAK)
```javascript
function showStatus(msg) {
    const statusEl = document.getElementById('status');
    statusEl.textContent = msg;
    statusEl.style.display = 'block';
    setTimeout(function() {
        statusEl.style.display = 'none';
    }, 5000);
}
```

---

## ❌ KNOWN BROKEN PATTERNS (DO NOT USE)

- `L.marker()` with `divIcon` and empty HTML div - does not render visible
- Complex smoothing functions that break the visual points
- Multiple marker layers with invisible handles
- Disabled buttons (`disabled` attribute on button elements)

---

## 📋 CHECKLIST BEFORE WRITING CODE

Before making any changes to track_mapper.html:

1. ✅ Use `L.circleMarker()` for all point markers (NOT L.marker with divIcon)
2. ✅ Each circle marker immediately enables dragging
3. ✅ Don't use drag toggle - points should always be draggable in drawing mode
4. ✅ Check existing code against this WORKING_PATTERNS.md file
5. ✅ Test after every change to verify red dots appear immediately

---

## 🎯 GOAL

- Red dot appears IMMEDIATELY at each click location
- Each red dot is draggable by default (no extra button needed)
- Undo button removes last point if mistake made
- Line connects all points smoothly
- Validation works when gap < 100m
