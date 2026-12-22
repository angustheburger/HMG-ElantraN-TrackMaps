package com.angustheburger.trackmaps;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements LapTimerEngine.Listener {
    private TrackStorage storage; private LapTimerEngine engine; private TrackCanvasView canvas; private TextView current,last,best,count,status; private Spinner tracks; private List<File> files; private String selectedTrack="";
    @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);storage=new TrackStorage(this);storage.seed();buildUi();engine=new LapTimerEngine(this,this);refreshTracks();engine.start();}
    private void buildUi(){LinearLayout root=(LinearLayout)getLayoutInflater().inflate(com.angustheburger.trackmaps.R.layout.activity_main,null);setContentView(root);root.setPadding(18,12,18,12);LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,new LinearLayout.LayoutParams(-1,64));tracks=new Spinner(this);top.addView(tracks,new LinearLayout.LayoutParams(0,-1,1));Button imp=button("IMPORT USB");top.addView(imp,new LinearLayout.LayoutParams(180,-1));imp.setOnClickListener(new View.OnClickListener(){public void onClick(View v){showPathDialog(false);}});Button exp=button("EXPORT LOG");top.addView(exp,new LinearLayout.LayoutParams(180,-1));exp.setOnClickListener(new View.OnClickListener(){public void onClick(View v){showPathDialog(true);}});tracks.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?>p){}public void onItemSelected(android.widget.AdapterView<?>p,View v,int pos,long id){if(files!=null&&pos<files.size())select(pos);}});
        LinearLayout metrics=new LinearLayout(this);metrics.setGravity(Gravity.CENTER);root.addView(metrics,new LinearLayout.LayoutParams(-1,112));current=metric(metrics,"CURRENT");last=metric(metrics,"LAST");best=metric(metrics,"BEST");count=metric(metrics,"LAPS");canvas=new TrackCanvasView(this);root.addView(canvas,new LinearLayout.LayoutParams(-1,0,1));status=new TextView(this);status.setTextColor(Color.LTGRAY);status.setTextSize(16);status.setGravity(Gravity.CENTER_VERTICAL);root.addView(status,new LinearLayout.LayoutParams(-1,34));}
    private TextView metric(LinearLayout row,String label){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);row.addView(box,new LinearLayout.LayoutParams(0,-1,1));TextView title=new TextView(this);title.setText(label);title.setTextColor(Color.rgb(125,155,170));title.setTextSize(15);box.addView(title);TextView value=new TextView(this);value.setText("--:--.---");value.setTextColor(Color.WHITE);value.setTextSize(31);box.addView(value);if("CURRENT".equals(label))return current=value;if("LAST".equals(label))return last=value;if("BEST".equals(label))return best=value;return count=value;}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setTextSize(16);b.setTextColor(Color.WHITE);return b;}
    private void refreshTracks(){files=storage.list();ArrayList<String> names=new ArrayList<String>();for(File f:files)names.add(f.getName().replace(".json",""));tracks.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));if(files.size()>0)select(0);}
    private void select(int i){try{TrackModel t=storage.load(files.get(i));selectedTrack=t.name;canvas.setTrack(t);engine.setTrack(t);current.setText("--:--.---");last.setText("--:--.---");best.setText("--:--.---");count.setText("0");status.setText(t.name+"  •  GPS waiting");}catch(Exception e){status.setText("Invalid track: "+e.getMessage());}}
    private void showPathDialog(final boolean export){final EditText input=new EditText(this);input.setSingleLine(true);input.setText(export?"/storage/usb0/track_logs/":"/storage/usb0/tracks/");new AlertDialog.Builder(this).setTitle(export?"Export logs to":"Import JSON tracks from").setView(input).setNegativeButton("CANCEL",null).setPositiveButton("GO",new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){try{File path=new File(input.getText().toString());if(export){storage.export(path);status.setText("Log exported to "+path.getAbsolutePath());}else{int n=storage.importUsb(path);refreshTracks();status.setText("Imported "+n+" track(s)");}}catch(Exception e){status.setText("File access failed: "+e.getMessage());}}}).show();}
    @Override public void onUpdate(long c,long l,long b,int n,android.location.Location loc){current.setText(c==0?"--:--.---":TrackStorage.format(c));last.setText(l==0?"--:--.---":TrackStorage.format(l));best.setText(b==0?"--:--.---":TrackStorage.format(b));count.setText(String.valueOf(n));canvas.setPosition(loc.getLatitude(),loc.getLongitude());status.setText("GPS  ±"+(int)loc.getAccuracy()+" m");}
    @Override public void onLap(long timestamp,long time,int number){try{storage.log(selectedTrack,number,time,timestamp);}catch(Exception e){status.setText("Log write failed");}}
    @Override protected void onDestroy(){if(engine!=null)engine.stop();super.onDestroy();}
}
