package com.angustheburger.trackmaps;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

public class LapTimerEngine implements LocationListener, SensorEventListener {
    public interface Listener {
        void onUpdate(long current, long last, long best, int count, Location location);
        void onLap(long timestamp, long lapTime, int lapNumber, double topSpeedKmh,
                   double avgSpeedKmh, double maxG);
    }

    private final LocationManager manager;
    private final Listener listener;
    private final SensorManager sensorManager;
    private final Sensor accelerometer;
    private final VehicleTelemetry telemetry;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TrackModel track;

    private boolean hasPrev;
    private double prevLat, prevLon;
    private long prevTime;

    private long lapStart, last, best, cooldownUntil;
    private int count;
    private boolean sensorRegistered;

    private double lapDistanceM;
    private double lapTopSpeedKmh;
    private double lapMaxG;
    private double currentMaxG;
    private final double[] gravity = new double[3];
    private boolean hasGravity;
    private final Runnable speedSampler = new Runnable() {
        public void run() {
            sampleCarSpeed();
            handler.postDelayed(this, 100);
        }
    };

    public LapTimerEngine(Context c, Listener l) {
        manager = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        sensorManager = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        accelerometer = sensorManager != null
                ? sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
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
        currentMaxG = 0;
        hasGravity = false;
    }

    public void reset() {
        if (track != null) setTrack(track);
    }

    private void resetLapAccumulators() {
        lapDistanceM = 0;
        lapTopSpeedKmh = 0;
        lapMaxG = 0;
        currentMaxG = 0;
    }

    public void start() {
        if (manager == null) return;
        try {
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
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
    }

    public void stop() {
        handler.removeCallbacks(speedSampler);
        if (manager != null) {
            try {
                manager.removeUpdates(this);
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

    @Override
    public void onLocationChanged(Location now) {
        if (track == null || now == null) return;
        if (now.hasAccuracy() && now.getAccuracy() > 50f) return;
        long tick = SystemClock.elapsedRealtime();
        double lat = now.getLatitude(), lon = now.getLongitude();
        if (hasPrev) {
            long dt = tick - prevTime;
            double dist = haversine(prevLat, prevLon, lat, lon);
            if (dt > 0) {
                double allowed = Math.max(150.0, 60.0 * (dt / 1000.0));
                if (dist > allowed) return;
            }
            // Distance/speed update BEFORE the crossing check so the
            // crossing segment counts toward the finishing lap.
            lapDistanceM += dist;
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
            if (intersects(prevLat, prevLon, lat, lon)) {
                double f = fraction(prevLat, prevLon, lat, lon);
                long crossing = prevTime + (long) ((tick - prevTime) * f);
                if (crossing >= cooldownUntil) {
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
                    lapStart = crossing;
                    cooldownUntil = crossing + track.minLapSeconds * 1000L;
                }
            }
        }
        prevLat = lat;
        prevLon = lon;
        prevTime = tick;
        hasPrev = true;
        listener.onUpdate(lapStart == 0 ? 0 : tick - lapStart, last, best, count, now);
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
        double x = event.values[0], y = event.values[1], z = event.values[2];
        // Low-pass filter estimates gravity, then subtract it so parked/steady
        // driving reads ~0 G instead of the static ~1 G magnitude.
        final double alpha = 0.8;
        if (!hasGravity) {
            gravity[0] = x;
            gravity[1] = y;
            gravity[2] = z;
            hasGravity = true;
        } else {
            gravity[0] = alpha * gravity[0] + (1 - alpha) * x;
            gravity[1] = alpha * gravity[1] + (1 - alpha) * y;
            gravity[2] = alpha * gravity[2] + (1 - alpha) * z;
        }
        double dx = x - gravity[0], dy = y - gravity[1], dz = z - gravity[2];
        double magnitude = Math.sqrt(dx * dx + dy * dy + dz * dz) / SensorManager.GRAVITY_EARTH;
        currentMaxG = magnitude;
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

    private double fraction(double ax, double ay, double bx, double by) {
        double cx = track.start1.lat, cy = track.start1.lon, dx = track.start2.lat, dy = track.start2.lon;
        double rx = bx - ax, ry = by - ay, sx = dx - cx, sy = dy - cy, den = rx * sy - ry * sx;
        if (Math.abs(den) < 1e-14) return 0;
        return ((cx - ax) * sy - (cy - ay) * sx) / den;
    }

    private boolean intersects(double ax, double ay, double bx, double by) {
        double cx = track.start1.lat, cy = track.start1.lon, dx = track.start2.lat, dy = track.start2.lon;
        double rx = bx - ax, ry = by - ay, sx = dx - cx, sy = dy - cy, den = rx * sy - ry * sx;
        if (Math.abs(den) < 1e-14) return false;
        double t = ((cx - ax) * sy - (cy - ay) * sx) / den;
        double u = ((cx - ax) * ry - (cy - ay) * rx) / den;
        return t >= 0 && t <= 1 && u >= 0 && u <= 1;
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}
}
