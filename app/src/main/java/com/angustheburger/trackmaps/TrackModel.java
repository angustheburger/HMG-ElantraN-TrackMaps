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
        ArrayList<Point> points=new ArrayList<Point>(); JSONArray arr=root.getJSONArray("outline");
        for(int i=0;i<arr.length();i++){JSONArray p=arr.getJSONArray(i);points.add(new Point(p.getDouble(0),p.getDouble(1)));}
        return new TrackModel(root.getString("name"),new Point(line.getDouble("lat1"),line.getDouble("lon1")),new Point(line.getDouble("lat2"),line.getDouble("lon2")),root.optInt("min_lap_seconds",30),points);
    }
}
