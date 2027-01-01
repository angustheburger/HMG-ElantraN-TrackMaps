package com.angustheburger.trackmaps;

import android.annotation.TargetApi;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.GnssStatus;
import android.location.GpsSatellite;
import android.location.GpsStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

public class LapTimerEngine implements LocationListener, SensorEventListener {
    public interface Listener {
        void onUpdate(long current, long last, long best, int count, Location location);
        void onLap(long timestamp, long lapTime, int lapNumber, double topSpeedKmh,
                   double avgSpeedKmh, double maxG);
        void onGpsStatus(int usedSats, int visibleSats, float avgSignal, boolean providerEnabled);
    }

    private final LocationManager manager;
    private final Listener listener;
    private final SensorManager sensorManager;
    private final Sensor accelerometer;
    private final boolean usingLinearAccel;
    private final VehicleTelemetry telemetry;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TrackModel track;

    private double gateLat1, gateLon1, gateLat2, gateLon2;
    private double gateCosLat = 1.0;
    private boolean hasForward;
    private double fwdX, fwdY;

    private boolean hasPrev;
    private double prevLat, prevLon;
    private long prevTime;

    private long lapStart, last, best, cooldownUntil;
    private int count;
    private boolean sensorRegistered;

    private int satellitesUsed;
    private int satellitesVisible;
    private float avgSignalStrength;
    private boolean hasSatelliteData;
    private boolean providerEnabled;
    private Object gnssCallback;
    @SuppressWarnings("deprecation")
    private GpsStatus.Listener legacyGpsListener;
    @SuppressWarnings("deprecation")
    private GpsStatus legacyGpsStatus;

    private double lapDistanceM;
    private double lapTopSpeedKmh;
    private double lapMaxG;
    private final double[] gravity = new double[3];
    private final double[] smoothAccel = new double[3];
    private boolean hasGravity;
    private long lastSensorNs;
    private final Runnable speedSampler = new Runnable() {
        public void run() {
            sampleCarSpeed();
            handler.postDelayed(this, 100);
        }
    };

    public LapTimerEngine(Context c, Listener l) {
        manager = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        sensorManager = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        Sensor linear = sensorManager != null
                ? sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) : null;
        if (linear != null) {
            accelerometer = linear;
            usingLinearAccel = true;
        } else {
            accelerometer = sensorManager != null
                    ? sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
            usingLinearAccel = false;
        }
        telemetry = new VehicleTelemetry(c);
        listener = l;
    }

    public void setTrack(TrackModel t) {
        track = t;
        hasPrev = false;
        lapStart = last = best = 0;
        count = 0;
        cooldownUntil = 0;
        lapDistanceM = 0;
        lapTopSpeedKmh = 0;
        lapMaxG = 0;
        hasGravity = false;
        lastSensorNs = 0;
        gravity[0] = gravity[1] = gravity[2] = 0;
        smoothAccel[0] = smoothAccel[1] = smoothAccel[2] = 0;
        hasForward = false;
        fwdX = 0;
        fwdY = 0;
        if (t != null) {
            double lat1 = t.start1.lat, lon1 = t.start1.lon;
            double lat2 = t.start2.lat, lon2 = t.start2.lon;
            double width = haversine(lat1, lon1, lat2, lon2);
            if (width > 0 && width < 24.0) {
                double midLat = (lat1 + lat2) * 0.5;
                double midLon = (lon1 + lon2) * 0.5;
                double factor = 24.0 / width;
                double halfDLat = (lat2 - lat1) * 0.5 * factor;
                double halfDLon = (lon2 - lon1) * 0.5 * factor;
                gateLat1 = midLat - halfDLat;
                gateLon1 = midLon - halfDLon;
                gateLat2 = midLat + halfDLat;
                gateLon2 = midLon + halfDLon;
            } else {
                gateLat1 = lat1;
                gateLon1 = lon1;
                gateLat2 = lat2;
                gateLon2 = lon2;
            }
            gateCosLat = Math.cos(Math.toRadians((gateLat1 + gateLat2) * 0.5));
            if (t.outline != null && t.outline.size() >= 2) {
                TrackModel.Point p0 = t.outline.get(0);
                TrackModel.Point p1 = t.outline.get(1);
                double metersPerDeg = (Math.PI / 180.0) * 6371000.0;
                double cosLat = Math.cos(Math.toRadians(p0.lat));
                double dxM = (p1.lon - p0.lon) * cosLat * metersPerDeg;
                double dyM = (p1.lat - p0.lat) * metersPerDeg;
                double len = Math.hypot(dxM, dyM);
                if (len > 1e-6) {
                    fwdX = dxM / len;
                    fwdY = dyM / len;
                    hasForward = true;
                }
            }
        }
    }

    public long getCurrentLapMs() {
        return lapStart == 0 ? 0 : Math.max(0, SystemClock.elapsedRealtime() - lapStart);
    }

    public void reset() {
        if (track != null) setTrack(track);
    }

    private void resetLapAccumulators() {
        lapDistanceM = 0;
        lapTopSpeedKmh = 0;
        lapMaxG = 0;
    }

    public void start() {
        if (manager == null) return;
        try {
            providerEnabled = manager.isProviderEnabled(LocationManager.GPS_PROVIDER);
            if (providerEnabled) {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, this);
            }
        } catch (SecurityException ignored) {
        } catch (RuntimeException ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                registerGnssCallback();
            } else {
                registerLegacyGpsListener();
            }
        } catch (SecurityException ignored) {
        } catch (RuntimeException ignored) {
        }
        if (!sensorRegistered && sensorManager != null && accelerometer != null) {
            try {
                sensorRegistered = sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
            } catch (RuntimeException ignored) {
            }
        }
        handler.removeCallbacks(speedSampler);
        handler.postDelayed(speedSampler, 100);
        notifyGpsStatus();
    }

    public void stop() {
        handler.removeCallbacks(speedSampler);
        if (manager != null) {
            try {
                manager.removeUpdates(this);
            } catch (RuntimeException ignored) {
            }
            try {
                if (Build.VERSION.SDK_INT >= 24) {
                    unregisterGnssCallback();
                } else {
                    unregisterLegacyGpsListener();
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (sensorRegistered && sensorManager != null && accelerometer != null) {
            try {
                sensorManager.unregisterListener(this, accelerometer);
            } catch (RuntimeException ignored) {
            }
            sensorRegistered = false;
        }
    }

    private void resetSatelliteData() {
        satellitesUsed = 0;
        satellitesVisible = 0;
        avgSignalStrength = 0f;
        hasSatelliteData = false;
    }

    private void notifyGpsStatus() {
        if (listener != null) {
            listener.onGpsStatus(satellitesUsed, satellitesVisible, avgSignalStrength, providerEnabled);
        }
    }

    @TargetApi(24)
    private void registerGnssCallback() {
        if (manager == null || gnssCallback != null) return;
        GnssStatus.Callback cb = new GnssStatus.Callback() {
            @Override
            public void onSatelliteStatusChanged(GnssStatus status) {
                if (status == null) return;
                int visible = status.getSatelliteCount();
                int used = 0;
                float usedSigSum = 0f;
                int usedSigCount = 0;
                float visSigSum = 0f;
                int visSigCount = 0;
                for (int i = 0; i < visible; i++) {
                    float cn0 = status.getCn0DbHz(i);
                    if (status.usedInFix(i)) {
                        used++;
                        if (cn0 > 0f) {
                            usedSigSum += cn0;
                            usedSigCount++;
                        }
                    }
                    if (cn0 > 0f) {
                        visSigSum += cn0;
                        visSigCount++;
                    }
                }
                satellitesVisible = visible;
                satellitesUsed = used;
                if (usedSigCount > 0) {
                    avgSignalStrength = usedSigSum / usedSigCount;
                } else if (visSigCount > 0) {
                    avgSignalStrength = visSigSum / visSigCount;
                } else {
                    avgSignalStrength = 0f;
                }
                hasSatelliteData = true;
                notifyGpsStatus();
            }

            @Override
            public void onStopped() {
                resetSatelliteData();
                notifyGpsStatus();
            }
        };
        gnssCallback = cb;
        manager.registerGnssStatusCallback(cb, handler);
    }

    @TargetApi(24)
    private void unregisterGnssCallback() {
        if (manager != null && gnssCallback != null) {
            manager.unregisterGnssStatusCallback((GnssStatus.Callback) gnssCallback);
            gnssCallback = null;
        }
    }

    @SuppressWarnings("deprecation")
    private void registerLegacyGpsListener() {
        if (manager == null || legacyGpsListener != null) return;
        legacyGpsListener = new GpsStatus.Listener() {
            @Override
            public void onGpsStatusChanged(int event) {
                if (event == GpsStatus.GPS_EVENT_SATELLITE_STATUS) {
                    try {
                        legacyGpsStatus = manager.getGpsStatus(legacyGpsStatus);
                    } catch (SecurityException ignored) {
                        return;
                    } catch (RuntimeException ignored) {
                        return;
                    }
                    if (legacyGpsStatus == null) return;
                    int visible = 0;
                    int used = 0;
                    float usedSigSum = 0f;
                    int usedSigCount = 0;
                    float visSigSum = 0f;
                    int visSigCount = 0;
                    for (GpsSatellite sat : legacyGpsStatus.getSatellites()) {
                        visible++;
                        float snr = sat.getSnr();
                        if (sat.usedInFix()) {
                            used++;
                            if (snr > 0f) {
                                usedSigSum += snr;
                                usedSigCount++;
                            }
                        }
                        if (snr > 0f) {
                            visSigSum += snr;
                            visSigCount++;
                        }
                    }
                    satellitesVisible = visible;
                    satellitesUsed = used;
                    if (usedSigCount > 0) {
                        avgSignalStrength = usedSigSum / usedSigCount;
                    } else if (visSigCount > 0) {
                        avgSignalStrength = visSigSum / visSigCount;
                    } else {
                        avgSignalStrength = 0f;
                    }
                    hasSatelliteData = true;
                    notifyGpsStatus();
                } else if (event == GpsStatus.GPS_EVENT_STOPPED) {
                    resetSatelliteData();
                    notifyGpsStatus();
                }
            }
        };
        manager.addGpsStatusListener(legacyGpsListener);
    }

    @SuppressWarnings("deprecation")
    private void unregisterLegacyGpsListener() {
        if (manager != null && legacyGpsListener != null) {
            manager.removeGpsStatusListener(legacyGpsListener);
            legacyGpsListener = null;
        }
    }

    @Override
    public void onLocationChanged(Location now) {
        if (track == null || now == null) return;
        long nanos = now.getElapsedRealtimeNanos();
        long tick = nanos > 0 ? nanos / 1_000_000L : SystemClock.elapsedRealtime();
        if (hasPrev && tick <= prevTime) return;
        if (now.hasAccuracy() && now.getAccuracy() > 20f) {
            listener.onUpdate(getCurrentLapMs(), last, best, count, now);
            return;
        }
        double lat = now.getLatitude(), lon = now.getLongitude();
        if (hasPrev) {
            long dt = tick - prevTime;
            double dist = haversine(prevLat, prevLon, lat, lon);
            if (dt > 0) {
                double allowed = 30.0 + 95.0 * (dt / 1000.0);
                if (dist > allowed) {
                    // GPS jump: re-anchor to the new fix instead of keeping
                    // the stale point, which would freeze position tracking.
                    prevLat = lat;
                    prevLon = lon;
                    prevTime = tick;
                    return;
                }
            }
            boolean moving = dist >= 1.5 || (now.hasSpeed() && now.getSpeed() >= 1.0f);
            if (dt > 0) {
                double speedKmh = telemetrySpeed();
                if (Double.isNaN(speedKmh)) {
                    if (now.hasSpeed()) {
                        speedKmh = now.getSpeed() * 3.6;
                    } else {
                        speedKmh = (dist / (dt / 1000.0)) * 3.6;
                    }
                }
                if (speedKmh > lapTopSpeedKmh) lapTopSpeedKmh = speedKmh;
            }
            double f = crossingFraction(prevLat, prevLon, lat, lon);
            long crossing = f >= 0 ? prevTime + (long) ((tick - prevTime) * f) : -1;
            if (f >= 0 && crossing >= cooldownUntil) {
                if (moving) lapDistanceM += dist * f;
                if (lapStart > 0) {
                    last = crossing - lapStart;
                    count++;
                    if (best == 0 || last < best) best = last;
                    double avgSpeedKmh = last > 0
                            ? (lapDistanceM / (last / 1000.0)) * 3.6 : 0;
                    listener.onLap(System.currentTimeMillis(), last, count,
                            lapTopSpeedKmh, avgSpeedKmh, lapMaxG);
                    resetLapAccumulators();
                } else {
                    resetLapAccumulators();
                }
                if (moving) lapDistanceM += dist * (1.0 - f);
                lapStart = crossing;
                cooldownUntil = crossing + track.minLapSeconds * 1000L;
            } else {
                if (moving) lapDistanceM += dist;
            }
        }
        prevLat = lat;
        prevLon = lon;
        prevTime = tick;
        hasPrev = true;
        listener.onUpdate(getCurrentLapMs(), last, best, count, now);
    }

    private void sampleCarSpeed() {
        if (track == null || lapStart <= 0) return;
        double speedKmh = telemetrySpeed();
        if (!Double.isNaN(speedKmh) && speedKmh > lapTopSpeedKmh) {
            lapTopSpeedKmh = speedKmh;
        }
    }

    private double telemetrySpeed() {
        try {
            return telemetry.getSpeedKmh();
        } catch (Throwable ignored) {
            return Double.NaN;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (track == null || event == null || event.values == null) return;
        if (event.values.length < 3) return;
        double dtSec;
        if (lastSensorNs == 0 || event.timestamp <= lastSensorNs) {
            dtSec = 0.02;
        } else {
            dtSec = (event.timestamp - lastSensorNs) / 1_000_000_000.0;
            if (dtSec < 0.001) dtSec = 0.001;
            else if (dtSec > 0.5) dtSec = 0.5;
        }
        lastSensorNs = event.timestamp;
        double x = event.values[0], y = event.values[1], z = event.values[2];
        double dx, dy, dz;
        if (usingLinearAccel) {
            dx = x;
            dy = y;
            dz = z;
        } else {
            // Slow low-pass filter (tau = 5 s) estimates gravity so sustained
            // cornering/braking is not cancelled out.
            if (!hasGravity) {
                gravity[0] = x;
                gravity[1] = y;
                gravity[2] = z;
                hasGravity = true;
            } else {
                final double tau = 5.0;
                double alpha = tau / (tau + dtSec);
                gravity[0] = alpha * gravity[0] + (1.0 - alpha) * x;
                gravity[1] = alpha * gravity[1] + (1.0 - alpha) * y;
                gravity[2] = alpha * gravity[2] + (1.0 - alpha) * z;
            }
            dx = x - gravity[0];
            dy = y - gravity[1];
            dz = z - gravity[2];
        }
        // ~4 Hz low-pass filter smooths road/curb shocks before taking peak G.
        final double tauSmooth = 0.04;
        double beta = dtSec / (tauSmooth + dtSec);
        smoothAccel[0] += beta * (dx - smoothAccel[0]);
        smoothAccel[1] += beta * (dy - smoothAccel[1]);
        smoothAccel[2] += beta * (dz - smoothAccel[2]);
        double magnitude = Math.sqrt(
                smoothAccel[0] * smoothAccel[0]
                + smoothAccel[1] * smoothAccel[1]
                + smoothAccel[2] * smoothAccel[2]) / SensorManager.GRAVITY_EARTH;
        if (magnitude > lapMaxG) lapMaxG = magnitude;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double p = Math.PI / 180.0;
        double dLat = (lat2 - lat1) * p, dLon = (lon2 - lon1) * p;
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1 * p) * Math.cos(lat2 * p) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2.0 * 6371000.0 * Math.asin(Math.sqrt(Math.min(1.0, a)));
    }

    private double crossingFraction(double ax, double ay, double bx, double by) {
        double cx = gateLat1, cy = gateLon1, dx = gateLat2, dy = gateLon2;
        double rx = bx - ax, ry = by - ay, sx = dx - cx, sy = dy - cy, den = rx * sy - ry * sx;
        if (Math.abs(den) < 1e-14) return -1;
        double t = ((cx - ax) * sy - (cy - ay) * sx) / den;
        double u = ((cx - ax) * ry - (cy - ay) * rx) / den;
        if (t < 0 || t > 1 || u < 0 || u > 1) return -1;
        if (hasForward) {
            double moveX = (by - ay) * gateCosLat;
            double moveY = bx - ax;
            if (moveX * fwdX + moveY * fwdY <= 0.0) return -1;
        }
        return t;
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {
        if (LocationManager.GPS_PROVIDER.equals(p)) {
            providerEnabled = true;
            notifyGpsStatus();
        }
    }
    @Override public void onProviderDisabled(String p) {
        if (LocationManager.GPS_PROVIDER.equals(p)) {
            providerEnabled = false;
            resetSatelliteData();
            notifyGpsStatus();
        }
    }
}
