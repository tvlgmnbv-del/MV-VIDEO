# Via Láxia — Cloud Functions (potência integral)

Funções que acordam sozinhas no Firebase `mv-video-d3ed0` (região São Paulo,
1 GiB, 2 CPU, até 80 pedidos ao mesmo tempo por máquina, instância quente nas
funções principais para não esperar):

- `onVideoPublished` — vídeo publicado é organizado na hora em `videoIndex`
  (busca/feed), sem mexer nos campos que o aplicativo usa.
- `onVideoUpdated` — aprovação/edição acompanha na hora.
- `onLike/Comment/Follow Created/Deleted` — contadores vivos.
- `onAccountSaved` + `onAuthUserCreated` — e-mail e dados da conta guardados
  em `accountIndex` privado (só o servidor lê).
- `getDownloadPath` — caminho do download com permissão do dono conferida.
- `refreshFeedCache` — feed dos mais fortes a cada 15 minutos.
- `onReportCreated` — denúncia organizada em `moderationQueue`.
- `health` — confere se está tudo ligado.

Nada apaga vídeos, usuários ou dados. Coleções novas (`videoIndex`,
`accountIndex`, `feedCache`, `stats`, `downloadEvents`, `moderationQueue`)
são só de apoio e as regras atuais já negam leitura delas pelo aplicativo.

## Publicar (deploy)

Cloud Functions exige o plano Blaze do Firebase (paga só o que usar; com
pouco uso fica perto de zero, mas precisa cartão cadastrado).

```bash
cd functions && npm install && cd ..
firebase deploy --only functions --project mv-video-d3ed0
```
- `evaluateLive` — com 140 seguidores, 1000 curtidas e nenhuma denúncia,
  libera a live automaticamente (`liveAccess/{uid}`), manda aviso em
  `notifications/{uid}/items`; denúncia nova deixa a live em revisão.
- `registerDeviceToken` + `onVideoNotify` — aviso FCM para todos os celulares
  com Via Láxia (tópico `via-laxia-videos`) falando quem publicou o vídeo.
  O aplicativo precisa registrar o token FCM ao abrir/logar para receber.
