# Central do Via Láxia (app de administração — só para o Marco)

App Android **separado** do Via Láxia principal. Só fica no celular do Marco.

- **Ícone azul, SEM nome nenhum** embaixo do ícone (launcher sem label), para
  segurança: ninguém olhando o celular sabe o que é esse aplicativo.
- Ligado ao Firebase do projeto **mv-video-d3ed0** (o mesmo do Via Láxia).
- Recebe **só informações de usuários, nada de vídeos**: nome, e-mail, quem
  entrou, quem saiu, quem vinculou a conta.
- **Notificação com som** toda vez que entrar um usuário novo. O toque é
  escolhido dentro da central, em Configurações.
- **Caixa de suporte**: as mensagens que os usuários mandam no botão
  "Suporte ao cliente" do Via Láxia caem direto aqui; o Marco responde por
  aqui, sem mandar mensagem para o Muse 24 horas.
- **Ajuda remota com consentimento**: com a autorização do usuário (pedida
  no Via Láxia, válida só dentro do Via Láxia, e confirmada na hora do
  pedido de ajuda), o Marco vê a tela do usuário pela central e digita as
  instruções/confirmações no chat para ajudar (ex.: erro de login). Ver
  `central/VIA_LAXIA_SUPPORT_WIRING.md` e os limites em
  `central/src/main/java/com/vialaxia/central/RemoteHelpActivity.java`.

## Onde está o código

O repositório novo `VIA-LAXIA-CENTRAL` **não pôde ser criado** pela
integração do GitHub (403 — "Resource not accessible by integration").
Por isso a central vive, por enquanto, como um app separado dentro do
repositório que o Marco já tem (`tvlgmnbv-del/MV-VIDEO`), na pasta
`central/`, com pacote próprio (`com.vialaxia.central`), ícone próprio e
workflow próprio (`.github/workflows/central.yml`). Nada do app principal
foi tocado. Quando o Marco quiser, é só criar o repositório
`VIA-LAXIA-CENTRAL` manualmente no GitHub e mover a pasta `central/`
para lá — o código não depende do resto do repositório.

## Como compilar / baixar o APK

- O workflow `central.yml` compila `:central:assembleDebug` a cada push
  que toca em `central/**` e publica o APK na release
  `central-latest` do mesmo repositório:
  `https://github.com/tvlgmnbv-del/MV-VIDEO/releases/download/central-latest/central.apk`
- O APK é **debug** (sem a chave de assinatura do Via Láxia — a central
  é outro aplicativo, com outro pacote, e não precisa instalar por cima
  do Via Láxia).

## O que falta para ficar 100% (ver `central/FIREBASE_SETUP.md`)

1. No Firebase Console (conta dona `marcolopesvanescaviera2@gmail.com`),
   adicionar o app Android `com.vialaxia.central` ao projeto
   `mv-video-d3ed0` e colocar a chave/API gerada nas variáveis de
   compilação `CENTRAL_FIREBASE_API_KEY` / `CENTRAL_FIREBASE_APP_ID`
   (ou o `google-services.json` da central). Sem isso a central abre
   mostrando a tela de configuração e não lê o Firebase.
2. Publicar as regras do Firestore em `central/firestore-rules-central.txt`
   (só o admin lê `admin_events`, `support_chats` e `admin_devices`).
3. Fazer deploy das Cloud Functions em `functions/central.js`
   (ligar com uma linha no `functions/index.js`, ver o arquivo).
4. No app Via Láxia (próxima versão): trocar o botão "Lei Libras" pelo
   botão "Suporte ao cliente" (robozinho de fone) e ligar o envio de
   mensagens e o pedido de ajuda — ver
   `central/VIA_LAXIA_SUPPORT_WIRING.md`.

Sem os passos 1–3 a central abre, mostra a tela de configuração e a
lista fica vazia — nenhum dado é inventado.
