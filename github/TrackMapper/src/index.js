let map, trackPoints = [], currentLat = 0, currentLon = 0, drawing = false;

// Initialize map centered on a common raceway location
function initMap() {
  map = L.map('map').setView([44.05, -78.67], 13);
  
  // Use free tile layer
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap contributors'
  }).addTo(map);
}

// Set initial view to common racing location (CTMP area)
function loadMapFromOSM() {
  map.setView([44.05, -78.67], 13);
  
  // Try to detect OSM road network
  L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png', {
    attribution: '&copy; CARTO'
  }).addTo(map);
}

function enterDrawMode() {
  drawing = true;
  trackPoints = [];
  currentLat = map.getCenter().lat;
  currentLon = map.getCenter().lon;
  
  map.off('click', clickHandler);
  map.on('click', clickHandler);
  
  alert('Click along the track edge. Click again to close the loop.');
}

function clickHandler(e) {
  if (!drawing) return;
  
  const lat = e.latlng.lat.toFixed(6);
  const lon = e.latlng.lng.toFixed(6);
  
  // Snap to existing roads if within tolerance (simple version: just add point)
  trackPoints.push([lat, lon]);
  
  // Show last point on map as red dot
  const marker = L.marker([currentLat, currentLon]).addTo(map);
  
  console.log('Point added:', { lat, lon });
}

function validateTrack() {
  if (trackPoints.length < 3) {
    alert('Not enough points drawn. Minimum 3 points required.');
    return;
  }
  
  const start = trackPoints[0];
  const end = trackPoints[trackPoints.length - 1];
  const distance = Math.sqrt(Math.pow(end.lat - start.lat, 2) + Math.pow(end.lon - start.lon, 2));
  
  if (distance > 0.0001) { // About 10 meters at this zoom level
    alert('Track is not closed! Start and end points differ by ' + distance.toFixed(4) + ' degrees.');
    return;
  }
  
  alert('Track validated successfully! Drawing: ' + trackPoints.length + ' points');
}

function exportJSON() {
  if (trackPoints.length === 0) {
    alert('No track drawn yet. Click "Start Drawing Track" first.');
    return;
  }
  
  const trackData = {
    name: "User-Defined Track",
    alternateNames: [],
    start_finish: {
      lat1: trackPoints[0][0],
      lon1: trackPoints[0][1],
      lat2: trackPoints[trackPoints.length - 1][0],
      lon2: trackPoints[trackPoints.length - 1][1]
    },
    min_lap_seconds: 50,
    outline: trackPoints
  };
  
  const blob = new Blob([JSON.stringify(trackData, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'track.json';
  a.click();
  
  alert('Track exported as track.json');
}

// Listen for file input
document.getElementById('fileInput').addEventListener('change', function(e) {
  const file = e.target.files[0];
  if (!file) return;
  
  const reader = new FileReader();
  reader.onload = function(e) {
    console.log('File loaded:', file.name);
    // Parse OSM or load JSON here
    alert(file.name + ' loaded. Content parsed in console.');
  };
  reader.readAsText(file);
});

// Initialize on load
initMap();
map.setView([44.05, -78.67], 13);
