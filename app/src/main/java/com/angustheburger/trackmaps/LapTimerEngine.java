package com.angustheburger.trackmaps;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;

public class LapTimerEngine implements LocationListener {
    public interface Listener { void onUpdate(long current,long last,long best,int count,Location location); void onLap(long timestamp,long lapTime,int lapNumber); }
    private final LocationManager manager; private final Listener listener; private TrackModel track; private Location previous; private long lapStart,last,best,cooldownUntil; private int count;
    public LapTimerEngine(Context c,Listener l){manager=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);listener=l;}
    public void setTrack(TrackModel t){track=t;previous=null;lapStart=last=best=0;count=0;cooldownUntil=0;}
    public void start(){try{manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,this);}catch(SecurityException ignored){}}
    public void stop(){manager.removeUpdates(this);}
    @Override public void onLocationChanged(Location now){if(track==null)return;long tick=now.getTime();if(previous!=null&&intersects(previous.getLatitude(),previous.getLongitude(),now.getLatitude(),now.getLongitude())){double f=fraction(previous.getLatitude(),previous.getLongitude(),now.getLatitude(),now.getLongitude());long crossing=previous.getTime()+(long)((tick-previous.getTime())*f);if(crossing>=cooldownUntil){if(lapStart>0){last=crossing-lapStart;count++;if(best==0||last<best)best=last;listener.onLap(crossing,last,count);}lapStart=crossing;cooldownUntil=crossing+track.minLapSeconds*1000L;}}previous=now;listener.onUpdate(lapStart==0?0:tick-lapStart,last,best,count,now);}
    private double fraction(double ax,double ay,double bx,double by){double cx=track.start1.lat,cy=track.start1.lon,dx=track.start2.lat,dy=track.start2.lon;double rx=bx-ax,ry=by-ay,sx=dx-cx,sy=dy-cy,den=rx*sy-ry*sx;if(Math.abs(den)<1e-14)return 0;return ((cx-ax)*sy-(cy-ay)*sx)/den;}
    private boolean intersects(double ax,double ay,double bx,double by){double cx=track.start1.lat,cy=track.start1.lon,dx=track.start2.lat,dy=track.start2.lon,rx=bx-ax,ry=by-ay,sx=dx-cx,sy=dy-cy,den=rx*sy-ry*sx;if(Math.abs(den)<1e-14)return false;double t=((cx-ax)*sy-(cy-ay)*sx)/den,u=((cx-ax)*ry-(cy-ay)*rx)/den;return t>=0&&t<=1&&u>=0&&u<=1;}
    @Override public void onStatusChanged(String p,int s,Bundle b){} @Override public void onProviderEnabled(String p){} @Override public void onProviderDisabled(String p){}
}
