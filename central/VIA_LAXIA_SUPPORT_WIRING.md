# Ligar o botão "Suporte ao cliente" do Via Láxia com a central

## O que o Marco pediu (ajuste)

- No Via Láxia **NÃO vai pedir autorização daquele jeito** (não é um
  pedido de permissão genérico no início).
- Vai ter um **robozinho pequeno, com carinha, de fone** — um ícone de
  uma mulher linda, bem pequenininho — com o texto embaixo
  **"suporte ao cliente"**.
- Esse botão fica **no lugar onde hoje está "Lei Libras"** no app:
  **remover "Lei Libras" e colocar "Suporte ao cliente" no lugar**.
- Quando o usuário clicar no suporte e mandar uma mensagem, a mensagem
  cai **direto na central do Marco**, e ele começa a atender por lá.
  É para **não ficar mandando mensagem para o Muse 24 horas**.

## O que a central já espera (pronto)

Coleções do Firestore (mesmo projeto mv-video-d3ed0):

- `support_chats/{chatId}` — um documento por conversa:
  `{ uid, userName, userEmail, lastMessage, status: "open"|"closed", updatedAt }`
  O `chatId` pode ser o próprio `uid` do usuário (uma conversa por
  usuário, mais simples).
- `support_chats/{chatId}/messages/{msgId}`:
  `{ from: "user"|"admin", senderName, text, createdAt }`
  A central lê e responde aqui; o Via Láxia lê as respostas do admin
  na mesma coleção.
- `support_sessions/{chatId}` — pedido de ajuda remota:
  `{ uid, userName, status: "requested"|"sharing"|"ended",
     consent: "yes"|"no", streamUrl: "", createdAt }`

## O que falta fazer no app Via Láxia (próxima versão)

1. **Achar o botão "Lei Libras"** no `MainActivity` (área de
   perfil/configurações) e trocar:
   - texto: "Lei Libras" → **"suporte ao cliente"**
   - ícone: robozinho pequeno de fone (carinha de mulher) — usar um
     desenho/emoji 🤖🎧 no botão, sem copiar imagem de outro app.
   - ação: abrir a tela de suporte do Via Láxia (nova tela simples:
     campo de mensagem + botão Enviar + lista das respostas do Marco).
2. **Enviar a mensagem**: ao enviar, gravar em
   `support_chats/{uid}` + `support_chats/{uid}/messages` (campos
   acima, com nome e e-mail do usuário logado). A Cloud Function
   `onCentralSupportMessage` avisa a central na hora (som + notificação).
3. **Pedir ajuda com a tela** (opcional, na mesma tela de suporte):
   botão "Pedir ajuda com a tela" → cria `support_sessions/{uid}`
   com `status: "requested"` → o usuário confirma
   "Sim, pode ver a minha tela" → `consent: "yes"`,
   `status: "sharing"` e o Via Láxia inicia o compartilhamento
   (MediaProjection). O endereço do fluxo vai em `streamUrl`.
   O usuário pode parar a qualquer hora (botão "Parar" → `status: "ended"`).
4. **Não pedir autorização genérica no início**: a autorização só é
   pedida na hora do pedido de ajuda, e só vale dentro do Via Láxia,
   só durante aquela sessão.

## Limite real da ajuda remota (para o Marco saber)

- A central **vê a tela** quando o usuário confirma, e o Marco
  **digita as instruções e confirmações no chat** — o usuário lê e
  confirma no celular dele. É assim que o cliente se sente mais à
  vontade.
- A central **não digita diretamente no celular do usuário** nem
  controla o aparelho: isso exigiria uma implementação de controle
  remoto à parte, com outra permissão explícita, e não está nesta
  versão.
- Sem o passo 3 (MediaProjection no Via Láxia), a tela de ajuda
  remota da central mostra "aguardando o usuário confirmar" — o chat
  de suporte já funciona sem ele.
