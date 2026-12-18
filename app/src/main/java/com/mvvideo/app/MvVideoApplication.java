package com.mvvideo.app;

import android.app.Application;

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
        // 0.47.78 (Marco): trenó/carrinho de Papai Noel removido;
        // as demais decorações do aplicativo continuam.
    }
}
