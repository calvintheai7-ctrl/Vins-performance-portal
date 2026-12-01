package com.brich.performanceportal;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.animation.ValueAnimator;

public class MainActivity extends Activity {
    private WebView webView;
    private FrameLayout root;
    private View launchOverlay;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long launchStartedAt;
    private boolean pageLoaded = false;
    private boolean launchDismissed = false;
    private static final String HOME = "https://vin-opal.vercel.app/";
    private static final long MIN_LAUNCH_MS = 2100L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(7, 21, 47));
        getWindow().setNavigationBarColor(Color.rgb(6, 16, 42));

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(6, 16, 42));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(6, 16, 42));
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setDatabaseEnabled(true);
        webView.getSettings().setLoadsImagesAutomatically(true);
        webView.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        webView.getSettings().setSupportMultipleWindows(false);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost();
                if (host != null && (host.equals("vin-opal.vercel.app") || host.endsWith(".supabase.co"))) {
                    return false;
                }
                if ("https".equalsIgnoreCase(uri.getScheme())) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                dismissLaunchWhenReady();
            }
        });

        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        launchOverlay = createLaunchOverlay();
        root.addView(launchOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        launchStartedAt = SystemClock.uptimeMillis();
        handler.postDelayed(this::dismissLaunchWhenReady, 8000L);

        if (savedInstanceState == null) {
            webView.loadUrl(HOME);
        } else {
            webView.restoreState(savedInstanceState);
            pageLoaded = true;
            dismissLaunchWhenReady();
        }
    }

    private View createLaunchOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(21, 59, 112), Color.rgb(10, 29, 61), Color.rgb(5, 13, 32)});
        background.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        background.setGradientRadius(dp(520));
        background.setGradientCenter(0.5f, 0.42f);
        overlay.setBackground(background);

        ParticleView particles = new ParticleView();
        overlay.addView(particles, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        contentParams.leftMargin = dp(24);
        contentParams.rightMargin = dp(24);
        overlay.addView(content, contentParams);

        ImageView mark = new ImageView(this);
        mark.setImageResource(com.brich.performanceportal.R.drawable.ic_brich_premium);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(dp(142), dp(142));
        markParams.bottomMargin = dp(13);
        content.addView(mark, markParams);
        mark.setAlpha(0f);
        mark.setScaleX(0.68f);
        mark.setScaleY(0.68f);
        mark.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(90).setDuration(760)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();

        TextView name = new TextView(this);
        name.setText("BRICH");
        name.setTextColor(Color.rgb(244, 248, 255));
        name.setTextSize(31);
        name.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        name.setLetterSpacing(0.24f);
        name.setGravity(Gravity.CENTER);
        content.addView(name);

        TextView tagline = new TextView(this);
        tagline.setText("PERFORMANCE PORTAL");
        tagline.setTextColor(Color.rgb(255, 213, 107));
        tagline.setTextSize(10);
        tagline.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        tagline.setLetterSpacing(0.25f);
        tagline.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tagParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagParams.topMargin = dp(7);
        content.addView(tagline, tagParams);

        View track = new View(this);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Color.argb(55, 255, 255, 255));
        trackBg.setCornerRadius(dp(4));
        track.setBackground(trackBg);
        LinearLayout.LayoutParams trackParams = new LinearLayout.LayoutParams(dp(82), dp(3));
        trackParams.topMargin = dp(25);
        content.addView(track, trackParams);

        View progress = new View(this);
        GradientDrawable progressBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(75, 220, 255), Color.rgb(255, 213, 107)});
        progressBg.setCornerRadius(dp(4));
        progress.setBackground(progressBg);
        FrameLayout progressFrame = new FrameLayout(this);
        progressFrame.addView(progress, new FrameLayout.LayoutParams(dp(38), dp(3), Gravity.LEFT));
        trackFrame(track, progressFrame);

        TextView footer = new TextView(this);
        footer.setText("TUATUAGYE BUSINESS INTELLIGENCE");
        footer.setTextColor(Color.rgb(159, 182, 214));
        footer.setTextSize(9);
        footer.setLetterSpacing(0.18f);
        footer.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams footerParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        footerParams.bottomMargin = dp(30);
        overlay.addView(footer, footerParams);

        ValueAnimator pulse = ValueAnimator.ofFloat(0f, 1f);
        pulse.setDuration(760);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(a -> {
            float x = (float) a.getAnimatedValue();
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) progress.getLayoutParams();
            p.leftMargin = (int) (dp(44) * x);
            progress.setLayoutParams(p);
            particles.invalidate();
        });
        pulse.start();
        overlay.setTag(pulse);
        return overlay;
    }

    private void trackFrame(View track, FrameLayout frame) {
        // Keep the animated progress bar clipped inside the rounded track.
        if (track.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) track.getParent();
            int index = parent.indexOfChild(track);
            parent.removeViewAt(index);
            parent.addView(frame, index, track.getLayoutParams());
            frame.setBackground(track.getBackground());
            frame.setClipToOutline(true);
        }
    }

    private void dismissLaunchWhenReady() {
        if (launchDismissed || launchOverlay == null || !pageLoaded) return;
        long remaining = MIN_LAUNCH_MS - (SystemClock.uptimeMillis() - launchStartedAt);
        if (remaining > 0) {
            handler.postDelayed(this::dismissLaunchWhenReady, remaining);
            return;
        }
        launchDismissed = true;
        Object tag = launchOverlay.getTag();
        if (tag instanceof ValueAnimator) ((ValueAnimator) tag).cancel();
        launchOverlay.animate().alpha(0f).setDuration(320).withEndAction(() -> {
            if (root != null && launchOverlay != null) root.removeView(launchOverlay);
            launchOverlay = null;
        }).start();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private class ParticleView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[][] points = {
                {-118,-92},{-78,-142},{-22,-166},{52,-148},{116,-96},{145,-24},
                {124,78},{64,136},{-8,154},{-86,126},{-142,54},{-154,-18},
                {-46,-112},{88,-52},{32,108},{-112,-4},{-30,72},{105,35}
        };
        private final long started = SystemClock.uptimeMillis();

        ParticleView() { super(MainActivity.this); setLayerType(View.LAYER_TYPE_HARDWARE, null); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cycle = ((SystemClock.uptimeMillis() - started) % 1750L) / 1750f;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.405f;
            float radius = dp(35) + dp(115) * cycle;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(Color.argb((int)(105 * (1f-cycle)), 100, 217, 255));
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < points.length; i++) {
                float delay = (i % 5) * 0.055f;
                float p = Math.max(0f, Math.min(1f, (cycle - delay) / 0.78f));
                if (p <= 0f || p >= 1f) continue;
                float x = cx + dp(points[i][0]) * p;
                float y = cy + dp(points[i][1]) * p;
                int alpha = (int)(235 * (1f - p));
                paint.setColor(Color.argb(alpha, 100, 224, 255));
                paint.setShadowLayer(dp(9), 0, 0, Color.argb(alpha, 42, 160, 255));
                canvas.drawCircle(x, y, dp(2.5f) * (1f + p), paint);
                paint.clearShadowLayer();
            }
            postInvalidateDelayed(24);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (launchOverlay != null && launchOverlay.getTag() instanceof ValueAnimator) {
            ((ValueAnimator) launchOverlay.getTag()).cancel();
        }
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
