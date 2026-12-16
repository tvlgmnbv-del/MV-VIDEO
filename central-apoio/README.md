# Apoio (central de apoio do Via Láxia)

Aplicativo do Marco, package `com.vialaxia.apoio`, ligado só ao Firebase
`mv-video-d3ed0`, sem interferir no Via Láxia.

- **1.1.0 / versionCode 2**: login admin, botão "+" grande que abre todos
  os usuários do Via Láxia vídeos (conversas `support_chats` + lista
  `users` se as regras permitirem), pontinho verde em quem tem mensagem
  nova, conversa individual por usuário (sem vazamento entre usuários)
  com campo de resposta embaixo, notificação local com som e botão
  Testar notificação.
- Ícone lilás listrado de preto, borda dourada, quadrado de quinas
  cortadas com a cruzinha "+" dourada; foto do Marco escurecida como
  fundo da tela inicial. Ícones PNG e a foto de fundo são gerados na
  compilação manual e não vão no snapshot do repositório.
- A configuração pública do Firebase entra por variáveis de ambiente na
  compilação (`build_apk.sh`), sem segredos no código. Hoje usa a
  configuração do app da central; registrar `com.vialaxia.apoio` no
  Firebase Console é o passo ideal seguinte.
- Para ler/responder o suporte, as regras exigem o documento
  `supportAdmins/{UID do Marco}` no Firestore.
