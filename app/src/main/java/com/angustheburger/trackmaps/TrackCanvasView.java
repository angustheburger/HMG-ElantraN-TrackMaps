package com.angustheburger.trackmaps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

public class TrackCanvasView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outlinePath = new Path();
    private TrackModel track;
    private boolean showPosition = true;
    private double gpsLat = Double.NaN, gpsLon = Double.NaN, minLat, maxLat, minLon, maxLon;
    private double midLon = 0, midLat = 0, cosLat = 1.0;
    private float scale = 1f, centerX = 0f, centerY = 0f;

    public void setShowPosition(boolean show) { showPosition = show; invalidate(); }

    public TrackCanvasView(Context c) {
        super(c);
        setBackgroundColor(0xFF0F141C);
    }

    public void setTrack(TrackModel t) {
        gpsLat = gpsLon = Double.NaN;
        track = t;
        if (t != null) {
            minLat = maxLat = t.start1.lat;
            minLon = maxLon = t.start1.lon;
            for (TrackModel.Point p : t.outline) {
                minLat = Math.min(minLat, p.lat);
                maxLat = Math.max(maxLat, p.lat);
                minLon = Math.min(minLon, p.lon);
                maxLon = Math.max(maxLon, p.lon);
            }
            minLat = Math.min(minLat, t.start2.lat);
            maxLat = Math.max(maxLat, t.start2.lat);
            minLon = Math.min(minLon, t.start2.lon);
            maxLon = Math.max(maxLon, t.start2.lon);
            double dy = (maxLat - minLat) * .12 + 0.0001, dx = (maxLon - minLon) * .12 + 0.0001;
            minLat -= dy; maxLat += dy; minLon -= dx; maxLon += dx;
            midLat = (minLat + maxLat) / 2.0;
            midLon = (minLon + maxLon) / 2.0;
            cosLat = Math.cos(Math.toRadians(midLat));
            recomputeScale();
        } else {
            outlinePath.reset();
        }
        invalidate();
    }

    private void recomputeScale() {
        outlinePath.reset();
        if (track == null) return;
        cosLat = Math.cos(Math.toRadians(midLat));
        double spanX = (maxLon - minLon) * cosLat, spanY = (maxLat - minLat);
        float availW = Math.max(1, getWidth() - 48), availH = Math.max(1, getHeight() - 48);
        if (spanX <= 0 || spanY <= 0) { scale = 1f; return; }
        scale = (float) Math.min(availW / spanX, availH / spanY);
        centerX = getWidth() / 2f;
        centerY = getHeight() / 2f;
        if (track.outline != null && track.outline.size() >= 2) {
            TrackModel.Point first = track.outline.get(0);
            outlinePath.moveTo(x(first.lon), y(first.lat));
            for (int i = 1; i < track.outline.size(); i++) {
                TrackModel.Point p = track.outline.get(i);
                outlinePath.lineTo(x(p.lon), y(p.lat));
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        recomputeScale();
    }

    public void setPosition(double lat, double lon) {
        gpsLat = lat;
        gpsLon = lon;
        invalidate();
    }

    private float x(double lon) {
        return (float) (centerX + (lon - midLon) * cosLat * scale);
    }

    private float y(double lat) {
        return (float) (centerY - (lat - midLat) * scale);
    }

    private void drawOutline(Canvas c, int color, float width, int alpha) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        paint.setAlpha(alpha);
        c.drawPath(outlinePath, paint);
        paint.setAlpha(255);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (track == null) return;
        drawOutline(c, 0xFF8FB4D9, 10f, 50);
        drawOutline(c, 0xFFE6EAF0, 5f, 255);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFF5CAEE8);
        paint.setAlpha(255);
        c.drawLine(x(track.start1.lon), y(track.start1.lat),
                x(track.start2.lon), y(track.start2.lat), paint);
        if (showPosition && !Double.isNaN(gpsLat)) {
            float gx = x(gpsLon), gy = y(gpsLat);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF6AB7EC);
            paint.setAlpha(55);
            c.drawCircle(gx, gy, 22f, paint);
            paint.setAlpha(110);
            c.drawCircle(gx, gy, 16f, paint);
            paint.setAlpha(255);
            c.drawCircle(gx, gy, 10f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(0xFFF2F5F9);
            c.drawCircle(gx, gy, 10f, paint);
        }
    }
}
