package com.mvvideo.app;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import com.google.firebase.FirebaseApp;
import com.google.firebase.crashlytics.FirebaseCrashlytics;

/**
 * Inicializa o Firebase com a configuração do projeto MV VIDEO.
 *
 * Login por e-mail/senha já está ativo e a sincronização de perfil usa o
 * Firestore conforme as regras fechadas (publicação das regras pendente).
 * Vídeos de usuários ainda não sobem: Storage pede plano Blaze.
 *
 * ANR (Marco): abertura leve. Nada pesado aqui: agendar a
 * tarefa em segundo plano vai para outra thread e o vigia de
 * ANR roda atras, so observando se a thread principal
 * responde. Se ela ficar ~5 s sem responder (o "nao esta
 * respondendo"), o vigia manda a pilha dela para o
 * Crashlytics, para aparecer no Firebase Console qual linha
 * travou. O Crashlytics tambem registra ANR sozinho no
 * Android 11+; o vigia cobre os aparelhos mais antigos.
 */
public class MvVideoApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        FirebaseApp.initializeApp(this);
        try {
            FirebaseCrashlytics.getInstance()
                    .setCrashlyticsCollectionEnabled(true);
        } catch (Throwable ignored) {
        }
        startAnrWatchdog();
        // 0.47.20: agenda a tarefa em segundo plano que deixa o
        // feed e as miniaturas prontos mesmo fora do aplicativo.
        // Fora da thread principal: abrir o app nao espera IPC
        // do JobScheduler.
        final android.content.Context app = this;
        Thread scheduler = new Thread(
                () -> FeedPreloadJobService.schedule(app),
                "vialaxia-schedule");
        scheduler.setDaemon(true);
        scheduler.start();
        // 0.47.78 (Marco): trenó/carrinho de Papai Noel removido;
        // as demais decorações do aplicativo continuam.
    }

    // Vigia de ANR: de 2 em 2 s pede um sinal para a thread
    // principal. Se o sinal nao voltar em ~5 s, ela esta
    // travada: registra no Crashlytics a pilha dela (a linha
    // culpada), no maximo uma vez por minuto para nao inundar.
    private void startAnrWatchdog() {
        final Handler mainHandler =
                new Handler(Looper.getMainLooper());
        final java.util.concurrent.atomic.AtomicLong lastBeat =
                new java.util.concurrent.atomic.AtomicLong(
                        System.currentTimeMillis());
        final java.util.concurrent.atomic.AtomicBoolean beatPending =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        Thread watchdog = new Thread(() -> {
            long lastReportAt = 0L;
            while (true) {
                try {
                    Thread.sleep(2000L);
                } catch (InterruptedException interrupted) {
                    return;
                }
                long now = System.currentTimeMillis();
                if (!beatPending.get()) {
                    beatPending.set(true);
                    mainHandler.post(() -> {
                        lastBeat.set(System.currentTimeMillis());
                        beatPending.set(false);
                    });
                    continue;
                }
                long blockedMs = now - lastBeat.get();
                if (blockedMs > 30_000L) {
                    // Processo congelado pelo sistema (app em
                    // segundo plano): nao e ANR. Recomeca limpo.
                    lastBeat.set(now);
                    beatPending.set(false);
                    continue;
                }
                if (blockedMs >= 5000L
                        && now - lastReportAt >= 60_000L) {
                    lastReportAt = now;
                    try {
                        Thread mainThread =
                                Looper.getMainLooper().getThread();
                        StackTraceElement[] stack =
                                mainThread.getStackTrace();
                        Exception anr = new Exception(
                                "ANR: thread principal sem "
                                        + "responder por "
                                        + blockedMs + " ms");
                        anr.setStackTrace(stack);
                        FirebaseCrashlytics crashlytics =
                                FirebaseCrashlytics.getInstance();
                        crashlytics.setCustomKey(
                                "anr_blocked_ms", blockedMs);
                        crashlytics.log("ANR ViaLaxia: main "
                                + "travada por " + blockedMs
                                + " ms");
                        crashlytics.recordException(anr);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "vialaxia-anr-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }
}
