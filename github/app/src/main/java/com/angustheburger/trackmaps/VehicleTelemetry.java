package com.angustheburger.trackmaps;

import android.content.Context;

import java.lang.reflect.Method;

/**
 * Reads vehicle speed from the car's own services exposed on Gen5W head units
 * that NEMESIS runs on, using reflection so the app still builds and runs on
 * other devices. Falls back to NaN when the car's services aren't available,
 * and callers use GPS speed instead.
 *
 * Mirrors the NEMESIS engine_sound VehicleProbe lookup order:
 * BCMManager.getSpeed_KMHUnit (cluster packet, 2 counts per km/h), then
 * VehicleInfoManager.getVehicleSpeed (whole km/h).
 */
public class VehicleTelemetry {
    private final Context context;
    private Object bcm;
    private Method bcmSpeed;
    private Object vehicleInfo;
    private Method vimSpeed;
    private boolean resolved;
    private long lastResolveTry;

    public VehicleTelemetry(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Vehicle speed in km/h, or NaN if the car's speed isn't available. */
    public double getSpeedKmh() {
        long now = System.currentTimeMillis();
        if (!resolved) {
            if (now - lastResolveTry < 5000L) return Double.NaN;
            lastResolveTry = now;
            resolve();
        }
        Double v = readBcmSpeed();
        if (v == null) v = readVehicleInfoSpeed();
        return v == null ? Double.NaN : v.doubleValue();
    }

    private void resolve() {
        resolved = true;
        try {
            Class<?> c = Class.forName("com.hkmc.bcm.BCMManager");
            bcm = c.getConstructor(Context.class).newInstance(context);
            bcmSpeed = c.getMethod("getSpeed_KMHUnit");
        } catch (Throwable ignored) {
            bcm = null;
            bcmSpeed = null;
        }
        if (bcmSpeed == null) {
            try {
                Class<?> c = Class.forName("com.hkmc.VehicleInfoManager");
                vehicleInfo = c.getMethod("getInstance", Context.class).invoke(null, context);
                vimSpeed = c.getMethod("getVehicleSpeed");
            } catch (Throwable ignored) {
                vehicleInfo = null;
                vimSpeed = null;
            }
        }
        if (bcmSpeed == null && vimSpeed == null) {
            resolved = false;
        }
    }

    private Double readBcmSpeed() {
        if (bcm == null || bcmSpeed == null) return null;
        try {
            Object r = bcmSpeed.invoke(bcm);
            if (r instanceof Float) {
                float raw = ((Float) r).floatValue();
                if (raw >= 0f && raw < 800f) return raw * 0.5;
            } else if (r instanceof Number) {
                double raw = ((Number) r).doubleValue();
                if (raw >= 0 && raw < 800) return raw * 0.5;
            }
        } catch (Throwable ignored) {
            bcm = null;
            bcmSpeed = null;
        }
        return null;
    }

    private Double readVehicleInfoSpeed() {
        if (vehicleInfo == null || vimSpeed == null) return null;
        try {
            Object r = vimSpeed.invoke(vehicleInfo);
            if (r instanceof Number) {
                double v = ((Number) r).doubleValue();
                if (v >= 0 && v < 400) return v;
            }
        } catch (Throwable ignored) {
            vehicleInfo = null;
            vimSpeed = null;
        }
        return null;
    }
}
