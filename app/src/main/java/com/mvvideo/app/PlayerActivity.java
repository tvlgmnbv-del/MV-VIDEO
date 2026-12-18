package com.mvvideo.app;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

public class PlayerActivity extends Activity {
    private VideoView videoView;
    private Button toggle;
    private com.google.firebase.firestore.ListenerRegistration
            globalSharpnessListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        // Nitidez global (Marco): aplica a guardada e detecta
        // mudança do Firebase na hora neste player também.
        android.view.View playerRoot =
                getWindow().getDecorView();
        GlobalSharpness.apply(GlobalSharpness.current(this),
                playerRoot);
        globalSharpnessListener = GlobalSharpness.listen(this,
                (percent, exists, pendingWrites) ->
                        GlobalSharpness.apply(percent,
                                playerRoot));
        videoView = findViewById(R.id.video_view);
        toggle = findViewById(R.id.player_toggle);
        TextView title = findViewById(R.id.player_title);
        TextView caption = findViewById(R.id.player_caption);

        title.setText(getIntent().getStringExtra("title"));
        caption.setText(getIntent().getStringExtra("caption"));
        String uri = getIntent().getStringExtra("uri");
        if (uri == null || uri.isEmpty()) {
            Toast.makeText(this, "Vídeo não encontrado.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // Vídeo externo (YouTube): o VideoView não toca URL de embed;
        // mostra um mini-player WebView dentro do app.
        if (uri.startsWith("https://www.youtube.com/embed/")) {
            android.webkit.WebView webView = new android.webkit.WebView(this);
            webView.getSettings().setJavaScriptEnabled(true);
            webView.getSettings().setDomStorageEnabled(true);
            webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
            webView.setWebChromeClient(new android.webkit.WebChromeClient());
            // 0.47.13: embed direto na WebView com referer/origem do
            // aplicativo — sem isso o YouTube devolve o Erro 153
            // (EMBEDDER_IDENTITY_MISSING_REFERRER).
            String sep = uri.contains("?") ? "&" : "?";
            java.util.Map<String, String> headers =
                    new java.util.HashMap<>();
            headers.put("Referer", "https://com.mvvideo.app/");
            webView.loadUrl(uri + sep
                    + "autoplay=1&playsinline=1&rel=0&modestbranding=1"
                    + "&controls=0&fs=0&loop=1"
                    + "&enablejsapi=1&origin=https://com.mvvideo.app",
                    headers);
            // 0.47.14: toque fica com o app — sem ícones de
            // pausa/próximo do YouTube; tocar pausa/toca calado.
            final boolean[] paused = {false};
            webView.setOnTouchListener((v, event) -> {
                if (event.getAction()
                        == android.view.MotionEvent.ACTION_UP) {
                    paused[0] = !paused[0];
                    webView.evaluateJavascript(
                            "var v=document.querySelector('video');"
                            + (paused[0] ? "if(v){v.pause();}"
                                    : "if(v){v.play();}"), null);
                }
                return true;
            });
            setContentView(webView);
            return;
        }

        // 0.47.14: sem MediaController — nada de ícones de
        // pausa/próximo ao tocar; tocar no vídeo pausa/toca.
        videoView.setOnClickListener(v -> toggle.performClick());
        videoView.setVideoURI(Uri.parse(uri));
        videoView.setOnPreparedListener(mp -> {
            mp.setLooping(true);
            videoView.start();
            toggle.setText("Pausar");
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            Toast.makeText(this, "Não consegui tocar este vídeo neste aparelho.", Toast.LENGTH_LONG).show();
            return true;
        });
        toggle.setOnClickListener(v -> {
            if (videoView.isPlaying()) {
                videoView.pause();
                toggle.setText("Tocar");
            } else {
                videoView.start();
                toggle.setText("Pausar");
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (globalSharpnessListener != null) {
            globalSharpnessListener.remove();
        }
        globalSharpnessListener = null;
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (videoView != null && videoView.isPlaying()) {
            videoView.pause();
            toggle.setText("Tocar");
        }
    }
}
