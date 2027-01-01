package com.angustheburger.trackmaps;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements LapTimerEngine.Listener {

    private static final int REQ_LOCATION = 42;
    private static final int SCREEN_HOME = 0;
    private static final int SCREEN_TIMING = 1;
    private static final int SCREEN_DETAIL = 2;

    private static final int PAGE_TOP = 0xFF0D1117;
    private static final int PAGE_BOTTOM = 0xFF131923;
    private static final int CARD = 0xFF171E29;
    private static final int BORDER = 0xFF2A3442;
    private static final int PREVIEW_BG = 0xFF0F141C;
    private static final int WHITE_TEXT = 0xFFF2F5F9;
    private static final int MUTED = 0xFF9AA7B8;
    private static final int HEADER = 0xFF8FA0B5;
    private static final int AMBER = 0xFFF5A524;
    private static final int N_BLUE = 0xFF5CAEE8;
    private static final int N_BLUE_DARK = 0xFF2F7EC4;
    private static final int RED = 0xFFE5484D;
    private static final int RED_BRIGHT = 0xFFFF4B46;
    private static final int SELECTED_BG = 0xFF1A2F44;
    private static final int SECONDARY_FILL = 0xFF1D2633;
    private static final int SECONDARY_BORDER = 0xFF334155;
    private static final int DIVIDER = 0xFF263140;
    private static final int GREEN = 0xFF22C55E;

    private TrackStorage storage;
    private LapTimerEngine engine;
    private int screen = SCREEN_HOME;

    private List<File> files;
    private ArrayList<String> homeSubtitles = new ArrayList<String>();
    private TextView homeFooter;
    private View timingGpsDot;
    private TextView timingGpsLabel;
    private long lastGpsFixElapsedMs;
    private boolean lastHasAccuracy;
    private float lastGpsAccuracy = -1f;
    private int gpsUsedSats;
    private int gpsVisibleSats;
    private float gpsAvgSignal;
    private boolean gpsHasSatData;
    private boolean gpsProviderEnabled = true;
    private boolean activityResumed;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable uiTicker = new Runnable() {
        @Override
        public void run() {
            if (!activityResumed || (screen != SCREEN_TIMING && !sessionRunning)) return;
            if (sessionRunning && engine != null && timerCurrent != null) {
                long current = engine.getCurrentLapMs();
                timerCurrent.setText(current == 0 ? "00:00.000" : TrackStorage.format(current));
            }
            if (lastGpsFixElapsedMs > 0
                    && SystemClock.elapsedRealtime() - lastGpsFixElapsedMs > 4000L) {
                updateGpsIndicator(screen == SCREEN_TIMING);
            }
            uiHandler.postDelayed(this, 100L);
        }
    };
    private String selectedFileName = "";
    private String selectedTrack = "";
    private TrackModel currentTrack;
    private int homeSelectedIndex = -1;

    private LinearLayout homeRoot;
    private LinearLayout timingRoot;
    private LinearLayout detailRoot;
    private TextView detailTitle;
    private LinearLayout detailRowsContainer;
    private File detailSession;
    private TextView status;

    // Home screen views.
    private ListView homeList;
    private ImageView homePreviewImage;
    private TrackCanvasView homeCanvas;
    private Button openButton;
    private Button removeButton;
    private TextView homePreviewLabel;

    // Timing screen views.
    private TextView timingTrackName;
    private Button backButton;
    private Button sessionButton;
    private ListView sessionList;
    private ImageView timingPreviewImage;
    private TrackCanvasView timingCanvas;
    private TextView timerCurrent;
    private TextView timerLast;
    private TextView timerBest;
    private TextView timerLaps;
    private CheckeredFlagView timingFlag;

    // Session state.
    private File currentSession;
    private boolean sessionRunning;
    private boolean showCheckeredAfterStop;
    private boolean permissionGranted;
    private final ArrayList<TrackStorage.LapRow> sessionLaps = new ArrayList<TrackStorage.LapRow>();

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        storage = new TrackStorage(this);
        storage.seed();
        engine = new LapTimerEngine(this, this);
        buildUi();
        refreshTracks();
        ensureEngineStarted();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Display form of a track name: hyphens (used in place of spaces in
     * filenames / legacy JSON names) are shown as spaces. */
    private static String displayTrackName(String name) {
        return name == null ? "" : name.replace('-', ' ');
    }

    private void setElevation(View view) {
        if (Build.VERSION.SDK_INT >= 21) {
            view.setElevation(dp(4));
        }
    }

    private void setLetterSpacing(TextView text, float spacing) {
        if (Build.VERSION.SDK_INT >= 21) {
            text.setLetterSpacing(spacing);
        }
    }

    private GradientDrawable cardBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setStroke(dp(1), BORDER);
        background.setCornerRadius(dp(16));
        return background;
    }

    private GradientDrawable primaryBackground() {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{N_BLUE, N_BLUE_DARK});
        background.setCornerRadius(dp(12));
        return background;
    }

    private GradientDrawable secondaryBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(SECONDARY_FILL);
        background.setStroke(dp(1), SECONDARY_BORDER);
        background.setCornerRadius(dp(12));
        return background;
    }

    private GradientDrawable previewBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(PREVIEW_BG);
        background.setCornerRadius(dp(12));
        return background;
    }

    private GradientDrawable selectedRowBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(SELECTED_BG);
        background.setStroke(dp(1), N_BLUE);
        background.setCornerRadius(dp(10));
        return background;
    }

    private LinearLayout makeCard(LinearLayout parent, float weight) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBackground());
        setElevation(card);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        // Gap between the left card and the card/column to its right, while
        // leaving the right card's outer edge aligned with the page padding.
        if (parent.getChildCount() == 0) {
            params.setMargins(0, 0, dp(10), 0);
        }
        parent.addView(card, params);
        return card;
    }

    private LinearLayout makeStackedCard(LinearLayout parent, float weight) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBackground());
        setElevation(card);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, weight);
        // Gap between stacked cards (e.g. Preview above Active Timer).
        if (parent.getChildCount() == 0) {
            params.setMargins(0, 0, 0, dp(10));
        }
        parent.addView(card, params);
        return card;
    }

    private TextView makeHeader(LinearLayout parent, String text) {
        TextView header = new TextView(this);
        header.setText(text);
        header.setTextColor(HEADER);
        header.setTextSize(15);
        header.setTypeface(null, android.graphics.Typeface.BOLD);
        setLetterSpacing(header, 0.12f);
        parent.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return header;
    }

    private TextView makeAmberHeader(LinearLayout parent, String text) {
        TextView header = makeHeader(parent, text);
        header.setTextColor(AMBER);
        return header;
    }

    private Button makeButton(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(WHITE_TEXT);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setMinHeight(dp(56));
        if (primary) {
            button.setTextSize(18);
            button.setBackground(primaryBackground());
        } else {
            button.setTextSize(17);
            button.setBackground(secondaryBackground());
        }
        return button;
    }

    private class HomeAdapter extends BaseAdapter {
        @Override
        public int getCount() { return files == null ? 0 : files.size(); }
        @Override
        public Object getItem(int position) { return files == null ? null : files.get(position); }
        @Override
        public long getItemId(int position) { return position; }
        @Override
        public boolean isEnabled(int position) { return true; }
        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(10), dp(12), dp(10));
            boolean selected = position == homeSelectedIndex;
            row.setBackground(selected ? selectedRowBackground() : null);
            View accent = new View(MainActivity.this);
            if (selected) accent.setBackgroundColor(N_BLUE);
            LinearLayout.LayoutParams accentParams = new LinearLayout.LayoutParams(dp(5), dp(32));
            accentParams.setMargins(0, 0, dp(12), 0);
            row.addView(accent, accentParams);
            LinearLayout textBlock = new LinearLayout(MainActivity.this);
            textBlock.setOrientation(LinearLayout.VERTICAL);
            row.addView(textBlock, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            String name = files.get(position).getName();
            if (name.toLowerCase(Locale.US).endsWith(".json")) name = name.substring(0, name.length() - 5);
            String titleText = displayTrackName(name);
            TextView title = new TextView(MainActivity.this);
            title.setText(titleText);
            title.setTextColor(WHITE_TEXT);
            title.setTextSize(18);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            textBlock.addView(title);
            String subtitle = position < homeSubtitles.size() ? homeSubtitles.get(position) : "";
            if (subtitle != null && subtitle.trim().length() > 0
                    && !subtitle.trim().equalsIgnoreCase(titleText.trim())) {
                TextView sub = new TextView(MainActivity.this);
                sub.setText(subtitle);
                sub.setTextColor(MUTED);
                sub.setTextSize(13);
                textBlock.addView(sub);
            }
            return row;
        }
    }

    private class SessionAdapter extends BaseAdapter {
        private List<File> cache;
        @Override
        public int getCount() {
            if (sessionRunning) return sessionLaps.size();
            if (cache == null) cache = storage == null ? new ArrayList<File>() : storage.listSessions();
            return cache.size();
        }
        @Override
        public Object getItem(int position) { return position; }
        @Override
        public long getItemId(int position) { return position; }
        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            if (sessionRunning) {
                TrackStorage.LapRow lap = sessionLaps.get(position);
                View square = new View(MainActivity.this);
                square.setBackgroundColor(N_BLUE);
                row.addView(square, new LinearLayout.LayoutParams(dp(8), dp(8)));
                TextView text = new TextView(MainActivity.this);
                String value = "LAP " + lap.lap + "    " + TrackStorage.format(lap.timeMs);
                if (lap.topSpeedKmh > 0) {
                    value += "    " + String.format(Locale.US, "%.1f km/h", lap.topSpeedKmh);
                }
                text.setText(value);
                text.setTextColor(WHITE_TEXT);
                text.setTextSize(17);
                row.addView(text, new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            } else {
                TextView text = new TextView(MainActivity.this);
                List<File> list = cache != null ? cache : storage.listSessions();
                text.setText(storage.sessionLabel(list.get(position)));
                text.setTextColor(WHITE_TEXT);
                text.setTextSize(18);
                row.addView(text, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            return row;
        }
    }

    private void buildUi() {
        LinearLayout root = (LinearLayout) getLayoutInflater().inflate(
                R.layout.activity_main, null);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable page = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{PAGE_TOP, PAGE_BOTTOM});
        root.setBackground(page);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        setContentView(root);

        LinearLayout screens = new LinearLayout(this);
        screens.setOrientation(LinearLayout.VERTICAL);
        root.addView(screens, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        buildHome(screens);
        buildTiming(screens);
        buildDetail(screens);

        status = new TextView(this);
        status.setTextColor(MUTED);
        status.setTextSize(14);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setText("GPS waiting");
        root.addView(status, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34)));

        showScreen(SCREEN_HOME);
    }

    private void buildHome(LinearLayout screens) {
        homeRoot = new LinearLayout(this);
        homeRoot.setOrientation(LinearLayout.VERTICAL);
        screens.addView(homeRoot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        topParams.setMargins(0, 0, 0, dp(10));
        homeRoot.addView(top, topParams);

        CheckeredFlagView flag = new CheckeredFlagView(this);
        top.addView(flag, new LinearLayout.LayoutParams(dp(36), dp(28)));
        TextView title = new TextView(this);
        title.setText("TRACK MAPS");
        title.setTextColor(WHITE_TEXT);
        title.setTextSize(24);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL);
        setLetterSpacing(title, 0.1f);
        top.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));

        Button importButton = makeButton("IMPORT TRACK", false);
        importButton.setMinHeight(dp(52));
        importButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { autoImportFromUsb(); }
        });
        LinearLayout.LayoutParams importParams = new LinearLayout.LayoutParams(dp(180), dp(52));
        importParams.setMargins(0, 0, dp(10), 0);
        top.addView(importButton, importParams);

        Button exportButton = makeButton("EXPORT LOG", false);
        exportButton.setMinHeight(dp(52));
        exportButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showPathDialog(true); }
        });
        top.addView(exportButton, new LinearLayout.LayoutParams(dp(180), dp(52)));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        homeRoot.addView(main, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        // Left card: track list (about 40% of the width).
        LinearLayout left = makeCard(main, 0.4f);
        makeHeader(left, "TRACKS");
        homeList = new ListView(this);
        homeList.setBackgroundColor(CARD);
        homeList.setDividerHeight(dp(1));
        homeList.setDivider(new android.graphics.drawable.ColorDrawable(DIVIDER));
        homeList.setAdapter(new HomeAdapter());
        left.addView(homeList, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        homeFooter = new TextView(this);
        homeFooter.setText("0 TRACKS");
        homeFooter.setTextColor(MUTED);
        homeFooter.setTextSize(13);
        homeFooter.setTypeface(null, android.graphics.Typeface.BOLD);
        left.addView(homeFooter, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        homeList.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (files == null || position < 0 || position >= files.size()) return;
                if (position == homeSelectedIndex && homeSelectedIndex >= 0) {
                    openTiming(position);
                } else {
                    selectHomeTrack(position);
                }
            }
        });

        // Right card: preview (about 60% of the width).
        LinearLayout right = makeCard(main, 0.6f);
        makeHeader(right, "PREVIEW");

        homePreviewLabel = new TextView(this);
        homePreviewLabel.setTextColor(WHITE_TEXT);
        homePreviewLabel.setTextSize(18);
        homePreviewLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        homePreviewLabel.setText("Select a track");
        right.addView(homePreviewLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout previewArea = new LinearLayout(this);
        previewArea.setOrientation(LinearLayout.VERTICAL);
        previewArea.setBackground(previewBackground());
        previewArea.setPadding(dp(4), dp(4), dp(4), dp(4));
        right.addView(previewArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        homePreviewImage = new ImageView(this);
        homePreviewImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        homePreviewImage.setVisibility(View.GONE);
        previewArea.addView(homePreviewImage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        homeCanvas = new TrackCanvasView(this);
        homeCanvas.setShowPosition(false);
        homeCanvas.setVisibility(View.GONE);
        previewArea.addView(homeCanvas, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        right.addView(actions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));

        removeButton = makeButton("REMOVE", false);
        removeButton.setEnabled(false);
        removeButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmRemoveTrack(); }
        });
        LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(dp(150), dp(56));
        removeParams.setMargins(0, 0, dp(10), 0);
        actions.addView(removeButton, removeParams);

        openButton = makeButton("OPEN TRACK", true);
        openButton.setEnabled(false);
        openButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (homeSelectedIndex >= 0) openTiming(homeSelectedIndex);
            }
        });
        actions.addView(openButton, new LinearLayout.LayoutParams(0, dp(56), 1));
    }

    private void buildTiming(LinearLayout screens) {
        timingRoot = new LinearLayout(this);
        timingRoot.setOrientation(LinearLayout.VERTICAL);
        screens.addView(timingRoot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        topParams.setMargins(0, 0, 0, dp(10));
        timingRoot.addView(top, topParams);

        backButton = makeButton("< BACK", false);
        backButton.setMinHeight(dp(52));
        backButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { goHome(); }
        });
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(dp(180), dp(52));
        backParams.setMargins(0, 0, dp(10), 0);
        top.addView(backButton, backParams);

        timingTrackName = new TextView(this);
        timingTrackName.setTextColor(WHITE_TEXT);
        timingTrackName.setTextSize(24);
        timingTrackName.setTypeface(null, android.graphics.Typeface.BOLD);
        timingTrackName.setGravity(Gravity.CENTER);
        top.addView(timingTrackName, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));

        LinearLayout gpsBox = new LinearLayout(this);
        gpsBox.setOrientation(LinearLayout.HORIZONTAL);
        gpsBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        gpsBox.setMinimumWidth(dp(180));
        LinearLayout.LayoutParams gpsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(52));
        gpsParams.setMargins(dp(10), 0, 0, 0);
        top.addView(gpsBox, gpsParams);
        timingFlag = new CheckeredFlagView(this);
        LinearLayout.LayoutParams flagParams = new LinearLayout.LayoutParams(dp(36), dp(28));
        flagParams.setMargins(0, 0, dp(6), 0);
        gpsBox.addView(timingFlag, flagParams);
        timingGpsDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setColor(MUTED);
        dot.setShape(GradientDrawable.OVAL);
        timingGpsDot.setBackground(dot);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
        dotParams.setMargins(0, 0, dp(6), 0);
        gpsBox.addView(timingGpsDot, dotParams);
        updateTimingFlag();
        timingGpsLabel = new TextView(this);
        timingGpsLabel.setText("GPS waiting");
        timingGpsLabel.setTextColor(MUTED);
        timingGpsLabel.setTextSize(14);
        gpsBox.addView(timingGpsLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        timingRoot.addView(main, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        // Left card: session control + sessions / laps (left half, full height).
        LinearLayout left = makeCard(main, 1.0f);
        makeHeader(left, "SESSION");
        sessionButton = makeButton("START NEW SESSION", true);
        sessionButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (sessionRunning) {
                    stopSession();
                } else {
                    startSession();
                }
            }
        });
        left.addView(sessionButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)));

        sessionList = new ListView(this);
        sessionList.setBackgroundColor(CARD);
        sessionList.setDividerHeight(dp(1));
        sessionList.setDivider(new android.graphics.drawable.ColorDrawable(DIVIDER));
        sessionList.setAdapter(new SessionAdapter());
        left.addView(sessionList, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        sessionList.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (sessionRunning) return;
                List<File> sessions = storage.listSessions();
                if (position < 0 || position >= sessions.size()) return;
                openSessionDetail(sessions.get(position));
            }
        });

        // Right half: preview on top, active timer on bottom.
        LinearLayout rightColumn = new LinearLayout(this);
        rightColumn.setOrientation(LinearLayout.VERTICAL);
        main.addView(rightColumn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f));

        LinearLayout topRight = makeStackedCard(rightColumn, 1);
        makeHeader(topRight, "PREVIEW");
        LinearLayout timingPreviewArea = new LinearLayout(this);
        timingPreviewArea.setOrientation(LinearLayout.VERTICAL);
        timingPreviewArea.setBackground(previewBackground());
        timingPreviewArea.setPadding(dp(4), dp(4), dp(4), dp(4));
        topRight.addView(timingPreviewArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        timingPreviewImage = new ImageView(this);
        timingPreviewImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        timingPreviewImage.setVisibility(View.GONE);
        timingPreviewArea.addView(timingPreviewImage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        timingCanvas = new TrackCanvasView(this);
        timingCanvas.setShowPosition(true);
        timingCanvas.setVisibility(View.GONE);
        timingPreviewArea.addView(timingCanvas, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout bottomRight = makeStackedCard(rightColumn, 1);
        makeAmberHeader(bottomRight, "ACTIVE TIMER");
        timerCurrent = new TextView(this);
        timerCurrent.setText("00:00.000");
        timerCurrent.setTextColor(WHITE_TEXT);
        timerCurrent.setTextSize(48);
        timerCurrent.setGravity(Gravity.CENTER);
        bottomRight.addView(timerCurrent, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout timerRow = new LinearLayout(this);
        timerRow.setGravity(Gravity.CENTER);
        bottomRight.addView(timerRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        timerLast = makeMetric(timerRow, "LAST");
        timerBest = makeMetric(timerRow, "BEST");
        timerLaps = makeMetric(timerRow, "LAPS");
        resetTimerDisplay();
    }

    private void buildDetail(LinearLayout screens) {
        detailRoot = new LinearLayout(this);
        detailRoot.setOrientation(LinearLayout.VERTICAL);
        screens.addView(detailRoot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        detailRoot.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)));

        Button back = makeButton("< BACK", false);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { closeDetail(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(180), LinearLayout.LayoutParams.MATCH_PARENT));

        detailTitle = new TextView(this);
        detailTitle.setTextColor(WHITE_TEXT);
        detailTitle.setTextSize(24);
        detailTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        detailTitle.setGravity(Gravity.CENTER);
        top.addView(detailTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));

        LinearLayout statsBox = new LinearLayout(this);
        statsBox.setOrientation(LinearLayout.HORIZONTAL);
        statsBox.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(statsBox, new LinearLayout.LayoutParams(dp(200), LinearLayout.LayoutParams.MATCH_PARENT));
        CheckeredFlagView statsFlag = new CheckeredFlagView(this);
        statsBox.addView(statsFlag, new LinearLayout.LayoutParams(dp(36), dp(28)));
        TextView rightLabel = new TextView(this);
        rightLabel.setText("SESSION STATS");
        rightLabel.setTextColor(HEADER);
        rightLabel.setTextSize(14);
        rightLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        rightLabel.setGravity(Gravity.CENTER);
        statsBox.addView(rightLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBackground());
        setElevation(card);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        detailRoot.addView(card, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(headerRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        makeDetailHeader(headerRow, "LAP", 0.7f);
        makeDetailHeader(headerRow, "TIME", 1.1f);
        makeDetailHeader(headerRow, "TOP SPEED", 1.1f);
        makeDetailHeader(headerRow, "AVG SPEED", 1.1f);
        makeDetailHeader(headerRow, "MAX G", 0.9f);
        makeDetailHeader(headerRow, "VARIATION", 1.1f);

        View divider = new View(this);
        divider.setBackgroundColor(DIVIDER);
        card.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1));

        ScrollView scroll = new ScrollView(this);
        card.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        detailRowsContainer = new LinearLayout(this);
        detailRowsContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(detailRowsContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button deleteSessionButton = makeButton("DELETE SESSION", false);
        deleteSessionButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmDeleteSession(); }
        });
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        deleteParams.setMargins(0, dp(10), 0, 0);
        card.addView(deleteSessionButton, deleteParams);
    }

    private TextView makeDetailHeader(LinearLayout row, String text, float weight) {
        TextView header = new TextView(this);
        header.setText(text);
        header.setTextColor(HEADER);
        header.setTextSize(14);
        header.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(header, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight));
        return header;
    }

    private TextView makeDetailValue(LinearLayout row, String text, float weight, int color, boolean bold) {
        TextView value = new TextView(this);
        value.setText(text);
        value.setTextColor(color);
        value.setTextSize(18);
        if (bold) value.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(value, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight));
        return value;
    }

    private void openSessionDetail(File session) {
        if (session == null || detailRowsContainer == null) return;
        detailSession = session;
        if (detailTitle != null) detailTitle.setText(storage.sessionLabel(session));
        detailRowsContainer.removeAllViews();
        List<TrackStorage.LapRow> rows = storage.readSession(session);
        if (rows.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No laps logged");
            empty.setTextColor(MUTED);
            empty.setTextSize(16);
            detailRowsContainer.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        } else {
            long fastest = 0;
            for (TrackStorage.LapRow row : rows) {
                if (row.timeMs > 0 && (fastest == 0 || row.timeMs < fastest)) fastest = row.timeMs;
            }
            for (TrackStorage.LapRow row : rows) {
                LinearLayout rowLayout = new LinearLayout(this);
                rowLayout.setOrientation(LinearLayout.HORIZONTAL);
                rowLayout.setGravity(Gravity.CENTER_VERTICAL);
                rowLayout.setPadding(0, dp(8), 0, dp(8));
                detailRowsContainer.addView(rowLayout, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                makeDetailValue(rowLayout, String.valueOf(row.lap), 0.7f, MUTED, false);
                makeDetailValue(rowLayout, TrackStorage.format(row.timeMs), 1.1f, WHITE_TEXT, true);
                makeDetailValue(rowLayout,
                        row.topSpeedKmh > 0 ? String.format(Locale.US, "%.1f km/h", row.topSpeedKmh) : "--",
                        1.1f, WHITE_TEXT, false);
                makeDetailValue(rowLayout,
                        row.avgSpeedKmh > 0 ? String.format(Locale.US, "%.1f km/h", row.avgSpeedKmh) : "--",
                        1.1f, WHITE_TEXT, false);
                makeDetailValue(rowLayout,
                        row.maxG > 0 ? String.format(Locale.US, "%.2f G", row.maxG) : "--",
                        0.9f, WHITE_TEXT, false);
                String variation;
                int variationColor = WHITE_TEXT;
                if (fastest > 0 && row.timeMs > 0) {
                    long delta = row.timeMs - fastest;
                    if (delta == 0) {
                        variation = "BEST";
                        variationColor = AMBER;
                    } else {
                        variation = String.format(Locale.US, "+%.3fs", delta / 1000.0);
                    }
                } else {
                    variation = "--";
                }
                makeDetailValue(rowLayout, variation, 1.1f, variationColor, deltaIsBest(row, fastest));
                View divider = new View(this);
                divider.setBackgroundColor(DIVIDER);
                detailRowsContainer.addView(divider, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 1));
            }
        }
        showScreen(SCREEN_DETAIL);
    }

    private boolean deltaIsBest(TrackStorage.LapRow row, long fastest) {
        return fastest > 0 && row.timeMs > 0 && row.timeMs == fastest;
    }

    private void closeDetail() {
        detailSession = null;
        showScreen(SCREEN_TIMING);
        refreshLeftList();
    }

    private TextView makeMetric(LinearLayout row, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        row.addView(box, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView title = new TextView(this);
        title.setText(label);
        title.setTextColor(MUTED);
        title.setTextSize(15);
        box.addView(title);

        TextView value = new TextView(this);
        value.setText("--:--.---");
        value.setTextColor(WHITE_TEXT);
        value.setTextSize(31);
        box.addView(value);

        return value;
    }

    private void updateTimingFlag() {
        if (timingFlag == null) return;
        if (sessionRunning) {
            timingFlag.setGreenFlag(true);
            timingFlag.setVisibility(View.VISIBLE);
        } else if (showCheckeredAfterStop) {
            timingFlag.setGreenFlag(false);
            timingFlag.setVisibility(View.VISIBLE);
        } else {
            timingFlag.setVisibility(View.GONE);
        }
    }

    private void resetTimerDisplay() {
        if (timerCurrent != null) timerCurrent.setText("00:00.000");
        if (timerLast != null) timerLast.setText("--:--.---");
        if (timerBest != null) timerBest.setText("--:--.---");
        if (timerLaps != null) timerLaps.setText("0");
    }

    private void setGpsDotColor(int color) {
        if (timingGpsDot == null) return;
        android.graphics.drawable.Drawable bg = timingGpsDot.getBackground();
        if (bg instanceof GradientDrawable) {
            ((GradientDrawable) bg).setColor(color);
        }
    }

    private void startUiTicker() {
        uiHandler.removeCallbacks(uiTicker);
        if (activityResumed && (screen == SCREEN_TIMING || sessionRunning)) {
            uiHandler.postDelayed(uiTicker, 100L);
        }
    }

    private void stopUiTicker() {
        uiHandler.removeCallbacks(uiTicker);
    }

    private void showScreen(int value) {
        screen = value;
        if (homeRoot != null) homeRoot.setVisibility(value == SCREEN_HOME ? View.VISIBLE : View.GONE);
        if (timingRoot != null) timingRoot.setVisibility(value == SCREEN_TIMING ? View.VISIBLE : View.GONE);
        if (detailRoot != null) detailRoot.setVisibility(value == SCREEN_DETAIL ? View.VISIBLE : View.GONE);
        if (value == SCREEN_TIMING || sessionRunning) {
            startUiTicker();
        } else {
            stopUiTicker();
        }
    }

    private void refreshTracks() {
        if (homeList == null) return;
        files = storage.list();
        homeSubtitles.clear();
        for (File f : files) {
            String subtitle = "";
            try {
                TrackModel model = storage.load(f);
                if (model != null && model.name != null) subtitle = displayTrackName(model.name);
            } catch (Exception ignored) {
            }
            homeSubtitles.add(subtitle);
        }
        if (homeList.getAdapter() == null) homeList.setAdapter(new HomeAdapter());
        else ((BaseAdapter) homeList.getAdapter()).notifyDataSetChanged();
        if (homeFooter != null) {
            homeFooter.setText(files.size() + " TRACKS");
        }

        int preserved = -1;
        if (selectedFileName != null && selectedFileName.length() > 0) {
            for (int i = 0; i < files.size(); i++) {
                if (files.get(i).getName().equals(selectedFileName)) {
                    preserved = i;
                    break;
                }
            }
        }
        if (preserved >= 0) {
            selectHomeTrack(preserved);
        } else {
            homeSelectedIndex = -1;
            if (homeList != null && homeList.getAdapter() != null) {
                ((BaseAdapter) homeList.getAdapter()).notifyDataSetChanged();
            }
            if (openButton != null) openButton.setEnabled(false);
            if (removeButton != null) removeButton.setEnabled(false);
            if (homePreviewLabel != null) homePreviewLabel.setText("Select a track");
            if (homePreviewImage != null) homePreviewImage.setVisibility(View.GONE);
            if (homeCanvas != null) {
                homeCanvas.setShowPosition(false);
                homeCanvas.setTrack(null);
                homeCanvas.setVisibility(View.GONE);
            }
            if (status != null) status.setText(files.isEmpty() ? "No tracks found" : "Select a track");
        }
    }

    private void selectHomeTrack(int index) {
        if (files == null || index < 0 || index >= files.size()) return;
        homeSelectedIndex = index;
        if (homeList != null && homeList.getAdapter() != null) {
            ((BaseAdapter) homeList.getAdapter()).notifyDataSetChanged();
        }
        File file = files.get(index);
        selectedFileName = file.getName();
        if (openButton != null) openButton.setEnabled(true);
        if (removeButton != null) removeButton.setEnabled(!storage.isBuiltIn(file));
        showPreview(file, homePreviewImage, homeCanvas, false);
        try {
            TrackModel model = storage.load(file);
            selectedTrack = displayTrackName(model.name);
            currentTrack = model;
            if (homePreviewLabel != null) homePreviewLabel.setText(displayTrackName(model.name));
        } catch (Exception e) {
            selectedTrack = "";
            currentTrack = null;
            String fallback = file.getName();
            if (fallback.toLowerCase(Locale.US).endsWith(".json")) {
                fallback = fallback.substring(0, fallback.length() - 5);
            }
            if (homePreviewLabel != null) homePreviewLabel.setText(displayTrackName(fallback));
            if (status != null) status.setText("Invalid track: " + e.getMessage());
        }
    }

    private void showPreview(File file, ImageView image, TrackCanvasView canvas, boolean showPosition) {
        if (image == null || canvas == null) return;
        try {
            File png = storage.pngFor(file);
            if (png != null) {
                android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(png.getAbsolutePath());
                if (bitmap != null) {
                    image.setImageBitmap(bitmap);
                    image.setVisibility(View.VISIBLE);
                    canvas.setVisibility(View.GONE);
                    return;
                }
            }
        } catch (Exception ignored) {
            // Fall back to the vector outline below.
        }
        image.setVisibility(View.GONE);
        canvas.setVisibility(View.VISIBLE);
        canvas.setShowPosition(showPosition);
        try {
            canvas.setTrack(storage.load(file));
        } catch (Exception e) {
            canvas.setTrack(null);
        }
    }

    private void openTiming(int index) {
        if (files == null || index < 0 || index >= files.size()) return;
        if (sessionRunning) stopSession();
        showCheckeredAfterStop = false;
        updateTimingFlag();
        File file = files.get(index);
        selectHomeTrack(index);
        if (currentTrack == null) {
            if (status != null) status.setText("Cannot open invalid track");
            return;
        }
        if (engine != null) engine.setTrack(currentTrack);
        if (timingTrackName != null) timingTrackName.setText(displayTrackName(selectedTrack));
        showPreview(file, timingPreviewImage, timingCanvas, true);
        resetTimerDisplay();
        showScreen(SCREEN_TIMING);
        refreshLeftList();
        if (status != null) status.setText(displayTrackName(selectedTrack) + "  •  GPS waiting");
    }

    private void goHome() {
        if (sessionRunning) stopSession();
        showScreen(SCREEN_HOME);
        refreshTracks();
    }

    @Override
    public void onBackPressed() {
        if (screen == SCREEN_DETAIL) {
            closeDetail();
        } else if (screen == SCREEN_TIMING) {
            goHome();
        } else {
            super.onBackPressed();
        }
    }

    private void startSession() {
        if (currentTrack == null || selectedTrack == null || selectedTrack.length() == 0) {
            if (status != null) status.setText("Select a track first");
            return;
        }
        try {
            currentSession = storage.startSession(selectedTrack, System.currentTimeMillis());
        } catch (Exception e) {
            if (status != null) status.setText("Session start failed: " + e.getMessage());
            return;
        }
        sessionRunning = true;
        showCheckeredAfterStop = false;
        sessionLaps.clear();
        if (engine != null) engine.reset();
        resetTimerDisplay();
        updateTimingFlag();
        if (sessionButton != null) sessionButton.setText("STOP SESSION");
        refreshLeftList();
        if (status != null) status.setText("Session started for " + displayTrackName(selectedTrack));
    }

    private void stopSession() {
        if (!sessionRunning) return;
        int lapCount = sessionLaps.size();
        sessionRunning = false;
        showCheckeredAfterStop = lapCount >= 1;
        currentSession = null;
        sessionLaps.clear();
        if (engine != null && currentTrack != null) engine.reset();
        resetTimerDisplay();
        updateTimingFlag();
        if (sessionButton != null) sessionButton.setText("START NEW SESSION");
        refreshLeftList();
        if (status != null) status.setText("Session stopped");
    }

    private void refreshLeftList() {
        if (sessionList == null) return;
        SessionAdapter adapter;
        if (sessionList.getAdapter() == null) {
            adapter = new SessionAdapter();
            sessionList.setAdapter(adapter);
        } else {
            adapter = (SessionAdapter) sessionList.getAdapter();
        }
        adapter.cache = null;
        adapter.notifyDataSetChanged();
    }

    private void autoImportFromUsb() {
        List<File> roots = storage.findUsbRoots();
        if (roots.isEmpty()) {
            if (status != null) status.setText("No USB drive found");
            return;
        }
        int imported = 0;
        try {
            for (File root : roots) {
                imported += storage.importUsb(root);
            }
        } catch (Exception e) {
            if (status != null) status.setText("File access failed: " + e.getMessage());
            return;
        }
        refreshTracks();
        if (status != null) {
            status.setText(imported > 0 ? "Imported " + imported + " track(s)"
                    : "No valid track zips found on USB");
        }
    }

    private void confirmRemoveTrack() {
        if (files == null || homeSelectedIndex < 0 || homeSelectedIndex >= files.size()) return;
        final File file = files.get(homeSelectedIndex);
        if (storage.isBuiltIn(file)) {
            if (status != null) status.setText("Built-in tracks cannot be removed");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Remove track?")
                .setMessage(file.getName() + " will be removed from this device.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("REMOVE", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Confirm removal")
                                .setMessage("Are you sure you want to delete " + file.getName()
                                        + "? This cannot be undone.")
                                .setNegativeButton("CANCEL", null)
                                .setPositiveButton("DELETE TRACK", new android.content.DialogInterface.OnClickListener() {
                                    public void onClick(android.content.DialogInterface confirm, int w) {
                                        boolean removed = storage.deleteTrack(file);
                                        if (removed) selectedFileName = "";
                                        refreshTracks();
                                        if (status != null) {
                                            status.setText(removed ? "Track removed" : "Could not remove track");
                                        }
                                    }
                                })
                                .show();
                    }
                })
                .show();
    }

    private void confirmDeleteSession() {
        final File session = detailSession;
        if (session == null) return;
        final String label = storage.sessionLabel(session);
        new AlertDialog.Builder(this)
                .setTitle("Delete session?")
                .setMessage(label + " will be deleted from this device.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("DELETE", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Confirm deletion")
                                .setMessage("Are you sure you want to delete this session? This cannot be undone.")
                                .setNegativeButton("CANCEL", null)
                                .setPositiveButton("DELETE SESSION", new android.content.DialogInterface.OnClickListener() {
                                    public void onClick(android.content.DialogInterface confirm, int w) {
                                        boolean deleted = storage.deleteSession(session);
                                        if (deleted) {
                                            detailSession = null;
                                            showScreen(SCREEN_TIMING);
                                            refreshLeftList();
                                        }
                                        if (status != null) {
                                            status.setText(deleted ? "Session deleted" : "Could not delete session");
                                        }
                                    }
                                })
                                .show();
                    }
                })
                .show();
    }

    private void showPathDialog(final boolean export) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(WHITE_TEXT);
        input.setBackgroundColor(CARD);
        input.setText(export ? "/storage/usb0/track_logs/" : "/storage/usb0/tracks/");
        new AlertDialog.Builder(this)
                .setTitle(export ? "Export logs to" : "Import JSON tracks from")
                .setView(input)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("GO", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            File path = new File(input.getText().toString());
                            if (export) {
                                int exported = storage.export(path);
                                if (exported == 0) {
                                    if (status != null) status.setText("No log to export");
                                } else {
                                    if (status != null) status.setText("Log exported to " + path.getAbsolutePath());
                                }
                            } else {
                                int imported = storage.importUsb(path);
                                refreshTracks();
                                if (status != null) status.setText("Imported " + imported + " track(s)");
                            }
                        } catch (Exception e) {
                            if (status != null) status.setText("File access failed: " + e.getMessage());
                        }
                    }
                })
                .show();
    }

    private void updateGpsIndicator(boolean updateStatusBar) {
        if (!gpsProviderEnabled) {
            if (timingGpsLabel != null) {
                timingGpsLabel.setText("GPS Off");
                timingGpsLabel.setTextColor(RED);
            }
            setGpsDotColor(RED);
            if (updateStatusBar && status != null) status.setText("GPS disabled");
            return;
        }
        if (lastGpsFixElapsedMs == 0) {
            if (gpsHasSatData && gpsVisibleSats > 0) {
                if (timingGpsLabel != null) {
                    timingGpsLabel.setText("Searching " + gpsUsedSats + "/" + gpsVisibleSats + " sat");
                    timingGpsLabel.setTextColor(AMBER);
                }
                setGpsDotColor(AMBER);
                if (updateStatusBar && status != null) {
                    status.setText("GPS searching  •  " + gpsUsedSats + "/" + gpsVisibleSats + " sats");
                }
            } else {
                if (timingGpsLabel != null) {
                    timingGpsLabel.setText("GPS Waiting");
                    timingGpsLabel.setTextColor(MUTED);
                }
                setGpsDotColor(MUTED);
                if (updateStatusBar && status != null) status.setText("GPS waiting");
            }
            return;
        }
        if (SystemClock.elapsedRealtime() - lastGpsFixElapsedMs > 4000L) {
            if (timingGpsLabel != null) {
                timingGpsLabel.setText("GPS Signal Lost");
                timingGpsLabel.setTextColor(RED);
            }
            setGpsDotColor(RED);
            if (updateStatusBar && status != null) status.setText("GPS signal lost");
            return;
        }
        int quality;
        if (!lastHasAccuracy) {
            quality = 2;
        } else if (lastGpsAccuracy <= 5f) {
            quality = 3;
        } else if (lastGpsAccuracy <= 10f) {
            quality = 2;
        } else if (lastGpsAccuracy <= 20f) {
            quality = 1;
        } else {
            quality = 0;
        }
        if (gpsHasSatData) {
            if (gpsUsedSats > 0 && gpsUsedSats < 4) {
                quality = 0;
            } else if ((gpsUsedSats >= 4 && gpsUsedSats < 6)
                    || (gpsAvgSignal > 0f && gpsAvgSignal < 22f)) {
                quality = Math.min(quality, 1);
            } else if (gpsAvgSignal > 0f && gpsAvgSignal < 28f) {
                quality = Math.min(quality, 2);
            }
        }
        String tier;
        int dotColor;
        int labelColor;
        if (quality == 3) {
            tier = "Strong";
            dotColor = GREEN;
            labelColor = GREEN;
        } else if (quality == 2) {
            tier = "Good";
            dotColor = GREEN;
            labelColor = WHITE_TEXT;
        } else if (quality == 1) {
            tier = "Fair";
            dotColor = AMBER;
            labelColor = AMBER;
        } else {
            tier = "Weak";
            dotColor = RED;
            labelColor = RED;
        }
        String label = tier
                + (lastHasAccuracy ? " ±" + (int) lastGpsAccuracy + "m" : "")
                + (gpsUsedSats > 0 ? " · " + gpsUsedSats + " sat" : "");
        if (timingGpsLabel != null) {
            timingGpsLabel.setText(label);
            timingGpsLabel.setTextColor(labelColor);
        }
        setGpsDotColor(dotColor);
        if (updateStatusBar && status != null) {
            String statusText = "GPS " + tier
                    + (lastHasAccuracy ? "  •  ±" + (int) lastGpsAccuracy + " m" : "")
                    + (gpsHasSatData && gpsVisibleSats > 0
                            ? "  •  " + gpsUsedSats + "/" + gpsVisibleSats + " sats" : "")
                    + (gpsAvgSignal > 0f
                            ? String.format(Locale.US, "  •  %.0f dB-Hz", gpsAvgSignal) : "");
            status.setText(statusText);
        }
    }

    @Override
    public void onGpsStatus(int usedSats, int visibleSats, float avgSignal, boolean providerEnabled) {
        gpsUsedSats = usedSats;
        gpsVisibleSats = visibleSats;
        gpsAvgSignal = avgSignal;
        gpsHasSatData = visibleSats > 0 || usedSats > 0 || avgSignal > 0f;
        gpsProviderEnabled = providerEnabled;
        updateGpsIndicator(screen == SCREEN_TIMING);
    }

    @Override
    public void onUpdate(long current, long last, long best, int count, android.location.Location loc) {
        if (loc == null) return;
        lastGpsFixElapsedMs = SystemClock.elapsedRealtime();
        lastHasAccuracy = loc.hasAccuracy();
        lastGpsAccuracy = lastHasAccuracy ? loc.getAccuracy() : -1f;
        gpsProviderEnabled = true;
        if (screen == SCREEN_TIMING && timerCurrent != null) {
            if (sessionRunning) {
                timerCurrent.setText(current == 0 ? "00:00.000" : TrackStorage.format(current));
                timerLast.setText(last == 0 ? "--:--.---" : TrackStorage.format(last));
                timerBest.setText(best == 0 ? "--:--.---" : TrackStorage.format(best));
                timerLaps.setText(String.valueOf(count));
            } else {
                resetTimerDisplay();
            }
            if ((!lastHasAccuracy || lastGpsAccuracy <= 20f)
                    && timingCanvas != null && timingCanvas.getVisibility() == View.VISIBLE) {
                timingCanvas.setPosition(loc.getLatitude(), loc.getLongitude());
            }
        }
        updateGpsIndicator(true);
    }

    @Override
    public void onLap(long timestamp, long time, int number, double topSpeedKmh,
                      double avgSpeedKmh, double maxG) {
        if (!sessionRunning || currentSession == null || selectedTrack == null || selectedTrack.length() == 0) {
            return;
        }
        try {
            storage.logLap(currentSession, selectedTrack, number, time, timestamp,
                    topSpeedKmh, avgSpeedKmh, maxG);
        } catch (Exception e) {
            if (status != null) status.setText("Log write failed");
            return;
        }
        sessionLaps.add(new TrackStorage.LapRow(number, time, topSpeedKmh, avgSpeedKmh, maxG));
        if (timerLast != null) timerLast.setText(TrackStorage.format(time));
        long bestTime = time;
        for (TrackStorage.LapRow row : sessionLaps) {
            if (row.timeMs < bestTime) bestTime = row.timeMs;
        }
        if (timerBest != null) timerBest.setText(TrackStorage.format(bestTime));
        if (timerLaps != null) timerLaps.setText(String.valueOf(sessionLaps.size()));
        refreshLeftList();
    }

    private boolean hasLocationPermission() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void ensureEngineStarted() {
        if (engine == null) return;
        if (hasLocationPermission()) {
            permissionGranted = true;
            engine.start();
            checkGpsEnabled();
        } else {
            permissionGranted = false;
            if (status != null) status.setText("Location permission needed for GPS");
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOCATION);
        }
    }

    private void checkGpsEnabled() {
        if (status == null) return;
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null && !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                status.setText("GPS disabled");
            }
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_LOCATION && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            permissionGranted = true;
            if (engine != null) engine.start();
            checkGpsEnabled();
        } else {
            permissionGranted = false;
            if (status != null) status.setText("Location permission denied - GPS unavailable");
        }
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        stopUiTicker();
        if (engine != null) engine.stop();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        if (engine != null && permissionGranted) engine.start();
        startUiTicker();
    }

    @Override
    protected void onDestroy() {
        activityResumed = false;
        stopUiTicker();
        if (engine != null) engine.stop();
        super.onDestroy();
    }
}
