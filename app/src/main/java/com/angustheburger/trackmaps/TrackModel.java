package com.angustheburger.trackmaps;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class TrackModel {
    public static class Point { public final double lat, lon; public Point(double a,double o){lat=a;lon=o;} }
    public final String name;
    public final Point start1, start2;
    public final int minLapSeconds;
    public final List<Point> outline;
    public TrackModel(String n, Point a, Point b, int min, List<Point> points){name=n;start1=a;start2=b;minLapSeconds=min;outline=points;}
    public static TrackModel parse(String json) throws Exception {
        JSONObject root=new JSONObject(json), line=root.getJSONObject("start_finish");
        String name=root.getString("name");
        if(name==null||name.trim().length()==0)throw new IllegalArgumentException("Track name is missing or empty");
        Point s1=new Point(line.getDouble("lat1"),line.getDouble("lon1"));
        Point s2=new Point(line.getDouble("lat2"),line.getDouble("lon2"));
        checkCoord(s1.lat,s1.lon);checkCoord(s2.lat,s2.lon);
        if(s1.lat==s2.lat&&s1.lon==s2.lon)throw new IllegalArgumentException("Start/finish points are identical");
        int min=root.optInt("min_lap_seconds",30);
        if(min<1)throw new IllegalArgumentException("min_lap_seconds must be at least 1");
        JSONArray arr=root.getJSONArray("outline");
        if(arr.length()<2)throw new IllegalArgumentException("Outline must have at least 2 points");
        ArrayList<Point> points=new ArrayList<Point>();
        for(int i=0;i<arr.length();i++){JSONArray p=arr.getJSONArray(i);if(p.length()<2)throw new IllegalArgumentException("Outline point "+i+" must have lat and lon");Point pt=new Point(p.getDouble(0),p.getDouble(1));checkCoord(pt.lat,pt.lon);points.add(pt);}
        return new TrackModel(name,s1,s2,min,points);
    }
    private static void checkCoord(double lat,double lon){if(lat<-90||lat>90)throw new IllegalArgumentException("Latitude out of range: "+lat);if(lon<-180||lon>180)throw new IllegalArgumentException("Longitude out of range: "+lon);}
}
