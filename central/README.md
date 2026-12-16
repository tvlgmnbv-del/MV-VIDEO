# Central nova (2.0.0) — do zero

App separado do Via Láxia, ligado só ao Firebase `mv-video-d3ed0`.
Ícone azul com "Central" e embaixo "FIREBASE" (azul brilhante meio dourado),
nome do app "Central", package `com.vialaxia.central`, versionCode 4.

- Login de admin (e-mail do Marco preenchido, senha só no aparelho), UID na tela.
- Suporte em tempo real (`support_chats`): notificação local + som com o app
  aberto, abrir conversa e responder como admin — aparece no Via Láxia.
- Entradas (`admin_events`) e usuários (`users`) quando as regras permitirem;
  sem `supportAdmins/{UID}` a tela mostra exatamente o que falta.
- Setinha de atualização lendo `config/centralUpdate`.
- Manifest completo com registradores do Firebase (sem eles abre e fecha).
- Ícones PNG gerados na compilação manual (mipmap-*/ic_launcher.png);
  configuração pública do Firebase entra via variáveis de ambiente no
  BuildConfig — nenhum segredo neste código.
- Notificação com app fechado (FCM) exige Cloud Functions/Blaze, adiado.
