package com.vialaxia.central;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Serviço em primeiro plano da central: mantém o processo vivo em segundo
 * plano ouvindo support_chats e admin_events em tempo real e avisando com
 * notificação local + som. É a base sem Blaze; com Functions/FCM no futuro,
 * o aviso chega mesmo com o app fechado.
 * Nenhum erro aqui fecha a central: tudo é registrado e mostrado na tela.
 */
public class CentralService extends Service {
    private ListenerRegistration chatsReg, eventsReg;
    private final Map<String, String> seenLast = new HashMap<>();
    private final Set<String> seenEvents = new HashSet<>();
    private boolean firstChats = true, firstEvents = true;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            createChannels();
            Notification n = new NotificationCompat.Builder(this, "central_ligada")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("Central FIREBASE ligada")
                .setContentText("Ouvindo suporte e entradas do Via Láxia em tempo real.")
                .setContentIntent(openIntent())
                .setOngoing(true)
                .build();
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(1001, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else
                startForeground(1001, n);
        } catch (Throwable t) {
            CentralApp.saveError(this, t);
            try { stopSelf(); } catch (Throwable ignored) {}
            return START_NOT_STICKY;
        }
        try { startListeners(); } catch (Throwable t) { CentralApp.saveError(this, t); }
        return START_STICKY;
    }

    private PendingIntent openIntent() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ligada = new NotificationChannel(
            "central_ligada", "Central ligada", NotificationManager.IMPORTANCE_LOW);
        ligada.setDescription("Mostra que a central está ouvindo o Firebase.");
        nm.createNotificationChannel(ligada);
        NotificationChannel suporte = new NotificationChannel(
            "suporte", "Suporte Via Láxia", NotificationManager.IMPORTANCE_HIGH);
        suporte.setDescription("Mensagens de suporte e entradas dos usuários.");
        suporte.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null);
        suporte.enableVibration(true);
        nm.createNotificationChannel(suporte);
    }

    private static String s(DocumentSnapshot d, String... keys) {
        for (String k : keys) {
            try {
                Object v = d.get(k);
                if (v != null && !String.valueOf(v).isEmpty()) return String.valueOf(v);
            } catch (Throwable ignored) {}
        }
        return "";
    }

    private void startListeners() {
        if (!CentralApp.firebaseReady) return;
        FirebaseUser u = null;
        try { u = FirebaseAuth.getInstance().getCurrentUser(); } catch (Throwable t) {
            CentralApp.saveError(this, t);
        }
        if (u == null) { try { stopSelf(); } catch (Throwable ignored) {} return; }
        stopListeners();
        firstChats = true; firstEvents = true;
        seenLast.clear(); seenEvents.clear();
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        try {
            chatsReg = db.collection("support_chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING).limit(50)
                .addSnapshotListener((snap, err) -> {
                    try {
                        if (err != null || snap == null) {
                            if (err != null) CentralApp.saveError(this, err);
                            return;
                        }
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            String last = s(d, "lastMessage");
                            String prev = seenLast.put(d.getId(), last);
                            if (!firstChats && !last.isEmpty()
                                    && (prev == null || !prev.equals(last))) {
                                String name = s(d, "userName", "name", "senderName");
                                notifyNew("Suporte Via Láxia — "
                                    + (name.isEmpty() ? "Usuário" : name), last);
                            }
                        }
                        firstChats = false;
                    } catch (Throwable t) { CentralApp.saveError(this, t); }
                });
        } catch (Throwable t) { CentralApp.saveError(this, t); }
        try {
            eventsReg = db.collection("admin_events")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(50)
                .addSnapshotListener((snap, err) -> {
                    try {
                        if (err != null || snap == null) return;
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            boolean novo = seenEvents.add(d.getId());
                            if (!firstEvents && novo) {
                                String title = s(d, "title", "type", "event");
                                String msg = s(d, "message", "userName", "name", "email");
                                notifyNew(title.isEmpty() ? "Via Láxia" : title,
                                    msg.isEmpty() ? "Nova informação do Firebase." : msg);
                            }
                        }
                        firstEvents = false;
                    } catch (Throwable t) { CentralApp.saveError(this, t); }
                });
        } catch (Throwable t) { CentralApp.saveError(this, t); }
    }

    private void notifyNew(String title, String text) {
        try {
            createChannels();
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            nm.notify((int) (System.currentTimeMillis() % 100000) + 2000,
                new NotificationCompat.Builder(this, "suporte")
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle(title).setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                    .setVibrate(new long[]{0, 250, 150, 250})
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setAutoCancel(true).setContentIntent(openIntent()).build());
        } catch (Throwable t) { CentralApp.saveError(this, t); }
    }

    private void stopListeners() {
        try { if (chatsReg != null) chatsReg.remove(); } catch (Throwable ignored) {}
        try { if (eventsReg != null) eventsReg.remove(); } catch (Throwable ignored) {}
        chatsReg = null; eventsReg = null;
    }

    @Override public void onDestroy() {
        stopListeners();
        try { super.onDestroy(); } catch (Throwable ignored) {}
    }
}
