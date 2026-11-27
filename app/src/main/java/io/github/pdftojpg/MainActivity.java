package io.github.pdftojpg;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int PICK_PDF = 1;
    private static final int GREEN = 0xff14594e;

    private Button pick;
    private TextView status;
    private ProgressBar progress;
    private Conversion job;

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        buildScreen();
        job = (Conversion) getLastNonConfigurationInstance();
        if (job != null) {
            job.screen = this;
            refresh();
        } else if (saved == null) {
            accept(getIntent());
        }
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xfff5f9f7);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_VERTICAL);
        column.setPadding(dp(24), dp(24), dp(24), dp(24));
        scroll.addView(column);

        TextView title = new TextView(this);
        title.setText("PDF to JPG");
        title.setTextSize(32);
        title.setTextColor(GREEN);
        column.addView(title);

        TextView destination = new TextView(this);
        destination.setText("One JPG per page\nPictures / PDF to JPG");
        destination.setTextSize(16);
        destination.setTextColor(0xff344942);
        destination.setPadding(0, dp(8), 0, dp(18));
        column.addView(destination);

        pick = new Button(this);
        pick.setText("Choose PDF");
        pick.setAllCaps(false);
        pick.setTextColor(Color.WHITE);
        pick.setBackgroundTintList(ColorStateList.valueOf(GREEN));
        pick.setOnClickListener(view -> {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf");
            startActivityForResult(picker, PICK_PDF);
        });
        column.addView(pick, new LinearLayout.LayoutParams(-1, dp(52)));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(GREEN));
        progress.setIndeterminateTintList(ColorStateList.valueOf(GREEN));
        progress.setVisibility(View.GONE);
        column.addView(progress, new LinearLayout.LayoutParams(-1, dp(12)));

        status = new TextView(this);
        status.setText("You can also share a PDF to this app.");
        status.setTextSize(14);
        status.setTextColor(0xff344942);
        status.setPadding(0, dp(12), 0, 0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        column.addView(status);
        setContentView(scroll);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_PDF && result == RESULT_OK && data != null) {
            start(data.getData());
        }
    }

    private void accept(Intent intent) {
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            start(intent.getData());
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Object stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            ClipData clip = intent.getClipData();
            Uri uri = stream instanceof Uri ? (Uri) stream : null;
            if (uri == null && clip != null && clip.getItemCount() > 0) {
                uri = clip.getItemAt(0).getUri();
            }
            start(uri);
        }
    }

    private void start(Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme())) {
            status.setText("Couldn’t open the shared file. Choose a PDF to try again.");
            return;
        }
        job = new Conversion(this, uri);
        refresh();
        job.start();
    }

    private void refresh() {
        pick.setEnabled(job.finished);
        progress.setVisibility(job.finished ? View.GONE : View.VISIBLE);
        progress.setIndeterminate(job.total == 0);
        if (job.total > 0) {
            progress.setMax(job.total);
            progress.setProgress(job.saved);
        }
        status.setText(job.message);
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return job;
    }

    @Override
    protected void onDestroy() {
        if (job != null) job.screen = null;
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class Conversion {
        private final Handler main = new Handler(Looper.getMainLooper());
        private final PdfExporter exporter;
        private final Uri input;
        private MainActivity screen;
        private String message = "Opening PDF…";
        private int total;
        private int saved;
        private boolean finished;

        Conversion(MainActivity screen, Uri input) {
            this.screen = screen;
            this.input = input;
            exporter = new PdfExporter(screen.getApplicationContext());
        }

        void start() {
            new Thread(() -> {
                try {
                    exporter.export(input, (count, pages) -> main.post(() -> {
                        total = pages;
                        saved = count;
                        message = "Saved " + count + " of " + pages + " pages";
                        if (screen != null) screen.refresh();
                    }));
                    main.post(() -> finish("Saved " + saved + (saved == 1 ? " JPG." : " JPGs.")
                            + "\nFind them in Pictures / PDF to JPG."));
                } catch (Exception error) {
                    main.post(() -> finish(error.getMessage() +
                            (saved == 0 ? "" : "\n" + saved + " pages already saved in Pictures / PDF to JPG.")));
                }
            }, "PDF export").start();
        }

        private void finish(String result) {
            finished = true;
            message = result;
            if (screen != null) screen.refresh();
        }
    }
}
