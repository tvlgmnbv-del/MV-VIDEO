# Ligar a central no Firebase — passo a passo (conta dona)

Projeto: **mv-video-d3ed0**. Conta dona: **marcolopesvanescaviera2@gmail.com**
(a conta `tvlgmnbv@gmail.com` não tem acesso ao projeto).

## 1. Adicionar o app da central no Firebase Console

1. Abrir https://console.firebase.google.com/project/mv-video-d3ed0
2. Configurações do projeto → "Seus apps" → Adicionar app → Android.
3. Nome do pacote Android: **`com.vialaxia.central`**
4. Baixar o `google-services.json` gerado. Ele traz a chave e o ID
   (`mobilesdk_app_id`) da central.

## 2. Guardar a chave como segredo do GitHub

No repositório `tvlgmnbv-del/MV-VIDEO` → Settings → Secrets →
Actions, criar:
- `CENTRAL_FIREBASE_API_KEY` = o `current_key` do `google-services.json`
  da central.
- `CENTRAL_FIREBASE_APP_ID` = o `mobilesdk_app_id` da central.

O workflow `central.yml` lê esses segredos na hora de compilar e
coloca no `BuildConfig` da central. **Nunca** colar a chave no código
nem num arquivo commitado. Sem os segredos, o APK compila, mas a
central abre mostrando "Firebase não configurado".

## 3. Regras do Firestore

Publicar o conteúdo de `central/firestore-rules-central.txt` junto
com as regras que já existem (é um acréscimo, não substitui as regras
do Via Láxia):
- só o admin (conta do Marco, ver o arquivo) lê `admin_events`,
  `support_chats`, `support_sessions` e `admin_devices`;
- o usuário do Via Láxia só escreve as próprias mensagens de suporte
  e o próprio pedido de ajuda, e lê as respostas do admin na conversa
  dele.

## 4. Cloud Functions

1. O arquivo `functions/central.js` já está no repositório.
2. No fim de `functions/index.js`, acrescentar:
   `Object.assign(exports, require("./central"));`
3. Deploy (na pasta do projeto, com a conta dona):
   `firebase deploy --only functions`
4. A partir daí, cada usuário novo / saída / mensagem de suporte
   grava um evento em `admin_events` e manda FCM para o tópico
   `central_admin`, que é o celular do Marco.

## 5. Testar

1. Instalar o APK da central no celular do Marco (release
   `central-latest`).
2. Abrir a central: ela se inscreve no tópico `central_admin` e
   grava o token em `admin_devices/marco`.
3. Em Configurações, escolher o toque.
4. Criar um usuário de teste no Via Láxia (ou mandar uma mensagem
   de suporte): tem que aparecer um evento na lista da central e
   tocar o som escolhido.
