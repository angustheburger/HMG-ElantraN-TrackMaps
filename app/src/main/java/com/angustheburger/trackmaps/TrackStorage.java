package com.angustheburger.trackmaps;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class TrackStorage {
    private final Context context; private final File tracks,logs;
    public TrackStorage(Context c){context=c;tracks=new File(c.getFilesDir(),"tracks");logs=new File(c.getFilesDir(),"logs");tracks.mkdirs();logs.mkdirs();}
    public void seed(){File sample=new File(tracks,"sample_track.json");if(sample.exists())return;try{copy(context.getAssets().open("tracks/sample_track.json"),new FileOutputStream(sample));}catch(Exception ignored){}}
    public List<File> list(){File[] fs=tracks.listFiles();ArrayList<File> out=new ArrayList<File>();if(fs!=null)for(File f:fs)if(f.isFile()&&f.getName().toLowerCase().endsWith(".json"))out.add(f);return out;}
    public TrackModel load(File f)throws Exception{BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),"UTF-8"));StringBuilder s=new StringBuilder();String line;while((line=r.readLine())!=null)s.append(line);r.close();return TrackModel.parse(s.toString());}
    public int importUsb(File source)throws Exception{int n=0;File[] fs=source.listFiles();if(fs==null)return 0;for(File f:fs)if(f.isFile()&&f.getName().toLowerCase().endsWith(".json")){copy(new FileInputStream(f),new FileOutputStream(new File(tracks,f.getName())));n++;}return n;}
    public void log(String name,int number,long time,long timestamp)throws Exception{File f=new File(logs,"laps.csv");boolean head=!f.exists();FileOutputStream o=new FileOutputStream(f,true);String row=(head?"timestamp,track,lap,time_ms,time\n":"")+timestamp+",\""+name.replace("\"","\"\"")+"\","+number+","+time+","+format(time)+"\n";o.write(row.getBytes("UTF-8"));o.close();}
    public int export(File destination)throws Exception{destination.mkdirs();File src=new File(logs,"laps.csv");if(!src.exists())return 0;copy(new FileInputStream(src),new FileOutputStream(new File(destination,"laps.csv")));return 1;}
    public static String format(long ms){return String.format(java.util.Locale.US,"%d:%02d.%03d",ms/60000,(ms/1000)%60,ms%1000);}
    private static void copy(InputStream i,OutputStream o)throws Exception{byte[] b=new byte[4096];int n;while((n=i.read(b))>0)o.write(b,0,n);i.close();o.close();}
}
