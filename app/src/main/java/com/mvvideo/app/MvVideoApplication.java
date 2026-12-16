package com.mvvideo.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import com.google.firebase.FirebaseApp;

/**
 * Inicializa o Firebase com a configuração do projeto MV VIDEO.
 *
 * Login por e-mail/senha já está ativo e a sincronização de perfil usa o
 * Firestore conforme as regras fechadas (publicação das regras pendente).
 * Vídeos de usuários ainda não sobem: Storage pede plano Blaze.
 */
public class MvVideoApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        FirebaseApp.initializeApp(this);
        // 0.47.20: agenda a tarefa em segundo plano que deixa o
        // feed e as miniaturas prontos mesmo fora do aplicativo.
        FeedPreloadJobService.schedule(this);
        // Pisca-pisca fininho de Natal ao redor da tela inteira, em
        // todas as telas (feed, perfis e demais), sem interceptar
        // nenhum toque. Só no período natalino.
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle state) {
                ChristmasBorderLightsView.install(activity);
            }
            @Override public void onActivityResumed(Activity activity) {
                ChristmasBorderLightsView.install(activity);
            }
            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
            @Override public void onActivityDestroyed(Activity activity) { }
        });
    }
}
