# Via Láxia 0.47.7 — Suporte ao cliente

No lugar onde estava "Libras" no feed, agora fica o **Suporte ao cliente**:
um fone de ouvido 🎧 dentro de uma bolinha, com o texto "suporte ao cliente"
embaixo. Quem toca nele abre a tela de suporte — a mensagem **não** vai
para o Muse; ela cai **direto na central de administração do Marco**.

## Como funciona

1. O usuário toca no fone do suporte no feed. Não precisa de verificação nenhuma: sem login, sem e-mail, sem senha — o aplicativo cria uma identidade anônima do aparelho e a mensagem vai direto para a central.
2. Na tela de suporte ele escreve a mensagem (dúvida ou erro) e toca
   em **Enviar**. A conversa dele aparece ali mesmo, com as respostas
   do Marco.
3. A mensagem é guardada no Firebase, no mesmo projeto `mv-video-d3ed0`:
   - `support_chats/{uid}` — `{ uid, userName, userEmail, lastMessage,
     status: "open", updatedAt }` (uma conversa por usuário).
   - `support_chats/{uid}/messages/{msgId}` — `{ from: "user"|"admin",
     senderName, text, createdAt }`.
4. A Cloud Function `onCentralSupportMessage` (em `functions/central.js`)
   grava o evento em `admin_events` e manda FCM para o tópico
   `central_admin` — o celular do Marco toca com o som escolhido e a
   mensagem aparece na central.
5. O Marco responde pela central; a resposta cai na mesma conversa e o
   usuário recebe a notificação "Resposta do suporte 💬".

## Ajuda com a tela

Na mesma tela tem **"Pedir ajuda com a tela"**: cria
`support_sessions/{uid}` — `{ uid, userName, status: "requested",
consent: "no", streamUrl: "", createdAt }`. O usuário confirma com
"Sim, pode ver a minha tela" (`consent: "yes"`, `status: "sharing"`) e
pode parar quando quiser (`status: "ended"`).

**Limite real nesta versão:** a transmissão de vídeo da tela
(MediaProjection) ainda não está ligada — a central mostra
"aguardando" e o Marco orienta pelo chat. A central **não** digita
direto no celular do usuário. A autorização só é pedida na hora do
pedido de ajuda e só vale dentro do Via Láxia, só naquela sessão.

## Para ligar tudo (só o Marco, no console do Firebase)

1. No Firestore, criar o documento **`supportAdmins/{UID-do-Marco}`**
   (qualquer campo, ex.: `{ "role": "support" }`). Sem ele, ninguém
   consegue listar nem responder as mensagens.
2. Publicar as regras novas (`firestore.rules`) e as Cloud Functions
   (`functions/index.js` + `functions/central.js` — o `index.js` já
   carrega o central com `Object.assign(exports, require("./central"))`).
   Deploy na conta dona: `firebase deploy --only functions,firestore:rules`.
3. A central (pacote `com.vialaxia.central`) já se inscreve no tópico
   `central_admin` e lê `support_chats` e `admin_events`.

## Arquivos desta versão

- `app/src/main/java/com/mvvideo/app/MainActivity.java` — botão do
  suporte no feed (`audioDiscButton`), tela `showSupportScreen`,
  `sendSupportChatMessage`, `requestScreenHelp` e `endScreenHelp`.
  A tela antiga de Libras foi removida.
- `functions/index.js` — carrega `functions/central.js`.
- `functions/central.js` — `onCentralSupportMessage` e eventos da
  central (com `initializeApp` guardado para não derrubar o deploy).
- `firestore.rules` — `support_chats`, `support_sessions`,
  `admin_events`, `admin_devices`, `supportAdmins`.
