package com.mvvideo.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 0.47.20: mesmo com o usuário fora do Via Láxia, o aplicativo continua
 * operando em segundo plano deixando vídeos prontos: uma tarefa
 * periódica do Android (JobScheduler, sem biblioteca nova) atualiza o
 * cache local do feed e as miniaturas dos próximos vídeos. Ao abrir,
 * o feed usa esse cache na hora, sem travar esperando o Firebase.
 *
 * Respeita bateria e rede: só roda com rede e bateria não baixa, de
 * poucas em poucas horas; em rede medida (dados móveis) baixa poucas
 * miniaturas, no Wi-Fi baixa a leva inteira. NÃO baixa centenas de
 * vídeos inteiros — só informações e miniaturas leves; os próximos
 * vídeos tocam pela pré-carga que já existe dentro do feed.
 */
public class FeedPreloadJobService extends JobService {
    private static final int JOB_ID = 47020;
    private static final long PERIOD_MS = 4L * 60L * 60L * 1000L;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile boolean stopped;

    /** Agenda (ou mantém) a tarefa periódica; chamar é barato. */
    static void schedule(Context context) {
        try {
            JobScheduler scheduler = (JobScheduler) context
                    .getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;
            if (scheduler.getPendingJob(JOB_ID) != null) return;
            JobInfo job = new JobInfo.Builder(JOB_ID,
                    new ComponentName(context, FeedPreloadJobService.class))
                    .setPeriodic(PERIOD_MS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true)
                    .build();
            scheduler.schedule(job);
        } catch (Exception ignored) {
            // Sem tarefa em segundo plano o app continua igual: o
            // cache também é atualizado toda vez que o feed carrega.
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        stopped = false;
        if (!running.compareAndSet(false, true)) {
            jobFinished(params, false);
            return false;
        }
        // Identidade do aparelho (anônima se ainda não houver conta),
        // igual à abertura do app: sem ela o Firebase não entrega o feed.
        AccountSync.ensureAnonymousIdentity(new AccountSync.Callback() {
            @Override public void onSuccess(String message) {
                refreshCache(params);
            }
            @Override public void onError(String message) {
                finish(params, true);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopped = true;
        running.set(false);
        return true; // tenta de novo na próxima janela
    }

    private void refreshCache(JobParameters params) {
        RemoteVideos.fetchApproved(new RemoteVideos.FetchCallback() {
            @Override
            public void onResult(List<VideoStore.VideoItem> videos) {
                if (stopped) return;
                // Cache do feed pronto para a próxima abertura.
                RemoteVideos.saveFeedCache(
                        FeedPreloadJobService.this, videos);
                new Thread(() -> {
                    downloadThumbnails(videos);
                    finish(params, false);
                }).start();
            }
            @Override
            public void onError(String message) {
                finish(params, true);
            }
        });
    }

    // Miniaturas dos próximos vídeos guardadas no aparelho, no mesmo
    // lugar/nome que o feed já usa: ao abrir, aparecem na hora atrás
    // do player, sem tela escura nem espera.
    private void downloadThumbnails(List<VideoStore.VideoItem> videos) {
        int limit = isMetered() ? 10 : 30;
        File dir = new File(getCacheDir(), "thumbs");
        int done = 0;
        for (VideoStore.VideoItem video : videos) {
            if (stopped || done >= limit) return;
            String thumbUrl = thumbnailUrl(video);
            if (thumbUrl.isEmpty()) continue;
            File file = new File(dir,
                    Math.abs(thumbUrl.hashCode()) + ".jpg");
            if (file.isFile() && file.length() > 0) { done++; continue; }
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection)
                        new URL(thumbUrl).openConnection();
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);
                Bitmap bitmap = BitmapFactory
                        .decodeStream(conn.getInputStream());
                if (bitmap != null) {
                    dir.mkdirs();
                    FileOutputStream out = new FileOutputStream(file);
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
                    out.close();
                    done++;
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
    }

    private String thumbnailUrl(VideoStore.VideoItem video) {
        if (video == null) return "";
        if (video.thumbnailUrl != null
                && video.thumbnailUrl.startsWith("https://")) {
            return video.thumbnailUrl;
        }
        String uri = video.uri == null ? "" : video.uri;
        String marker = "/embed/";
        int at = uri.indexOf(marker);
        if (at >= 0) {
            String id = uri.substring(at + marker.length());
            int cut = id.indexOf('?');
            if (cut >= 0) id = id.substring(0, cut);
            if (!id.isEmpty()) {
                return "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
            }
        }
        return "";
    }

    private boolean isMetered() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkCapabilities caps = cm.getNetworkCapabilities(
                    cm.getActiveNetwork());
            return caps == null || !caps.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (Exception ignored) {
            return true;
        }
    }

    private void finish(JobParameters params, boolean retry) {
        running.set(false);
        if (!stopped) jobFinished(params, retry);
    }
}
