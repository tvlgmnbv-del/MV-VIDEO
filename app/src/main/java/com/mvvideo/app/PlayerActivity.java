package com.mvvideo.app;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

public class PlayerActivity extends Activity {
    private VideoView videoView;
    private Button toggle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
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
                    + "&enablejsapi=1&origin=https://com.mvvideo.app",
                    headers);
            setContentView(webView);
            return;
        }

        MediaController controller = new MediaController(this);
        controller.setAnchorView(videoView);
        videoView.setMediaController(controller);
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
    protected void onPause() {
        super.onPause();
        if (videoView != null && videoView.isPlaying()) {
            videoView.pause();
            toggle.setText("Tocar");
        }
    }
}
