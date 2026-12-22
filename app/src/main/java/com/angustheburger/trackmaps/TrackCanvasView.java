package com.angustheburger.trackmaps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public class TrackCanvasView extends View {
    private final Paint paint=new Paint(3);
    private TrackModel track;
    private double gpsLat=Double.NaN,gpsLon=Double.NaN,minLat,maxLat,minLon,maxLon;
    public TrackCanvasView(Context c){super(c);setBackgroundColor(Color.rgb(10,15,20));}
    public void setTrack(TrackModel t){track=t;if(t!=null){minLat=maxLat=t.start1.lat;minLon=maxLon=t.start1.lon;for(TrackModel.Point p:t.outline){minLat=Math.min(minLat,p.lat);maxLat=Math.max(maxLat,p.lat);minLon=Math.min(minLon,p.lon);maxLon=Math.max(maxLon,p.lon);}minLat=Math.min(minLat,t.start2.lat);maxLat=Math.max(maxLat,t.start2.lat);minLon=Math.min(minLon,t.start2.lon);maxLon=Math.max(maxLon,t.start2.lon);double dy=(maxLat-minLat)*.12+0.0001,dx=(maxLon-minLon)*.12+0.0001;minLat-=dy;maxLat+=dy;minLon-=dx;maxLon+=dx;}invalidate();}
    public void setPosition(double lat,double lon){gpsLat=lat;gpsLon=lon;invalidate();}
    private float x(double lon){return (float)(24+(lon-minLon)/(maxLon-minLon)*(getWidth()-48));}
    private float y(double lat){return (float)(getHeight()-24-(lat-minLat)/(maxLat-minLat)*(getHeight()-48));}
    @Override protected void onDraw(Canvas c){super.onDraw(c);if(track==null)return;paint.setColor(Color.rgb(57,210,190));paint.setStrokeWidth(5);paint.setStyle(Paint.Style.STROKE);for(int i=1;i<track.outline.size();i++){TrackModel.Point a=track.outline.get(i-1),b=track.outline.get(i);c.drawLine(x(a.lon),y(a.lat),x(b.lon),y(b.lat),paint);}paint.setColor(Color.WHITE);paint.setStrokeWidth(8);c.drawLine(x(track.start1.lon),y(track.start1.lat),x(track.start2.lon),y(track.start2.lat),paint);if(!Double.isNaN(gpsLat)){paint.setStyle(Paint.Style.FILL);paint.setColor(Color.rgb(255,75,70));c.drawCircle(x(gpsLon),y(gpsLat),12,paint);}}
}
