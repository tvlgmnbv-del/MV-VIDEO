# Via Láxia — 26.000 vídeos de 1 minuto (plano registrado na 0.47.8)

Pedido do Marco, super urgente: adicionar **26.000 vídeos de até 1 minuto,
tudo aleatório** — homem, mulher, criança, vídeos engraçados, de drama,
alegria e tristeza (e as outras emoções/temas já combinados: comédia,
raiva, felicidade, amor, saudade, superação, motivação, música, dança,
futebol, receita, animais, ensino etc.), em lotes de 1.000 por
emoção/tema, de donos diferentes, sem repetir autor em sequência no feed.

## Onde os vídeos ficam

- Os vídeos são **semeados no Firebase, na coleção `videos`** — eles
  **não vão dentro do APK**. O aplicativo só lê a coleção e mostra o feed
  aleatório sem repetir, misturado por autor.
- Documento de cada vídeo semeado: `videos/yt_<videoId>`, com título,
  categoria/emoção, dono real (canal), `playbackUrl`/`embedUrl`,
  miniatura, `durationSeconds` (≤ 60, confirmado), `isShort: true`,
  `generatedByAi: false`, `visibility: public`, `status: approved`,
  `seedBatch` (lote1…lote26) e `randomOrder` para o feed aleatório.
  As regras do Firestore (0.47.8) já aceitam esses campos; a escrita dos
  vídeos semeados é do servidor (Admin SDK / função agendada), nunca do
  aplicativo de um usuário comum.
- Só vídeo real, nada criado por IA. Conteúdo com criança: só vídeo
  seguro e apropriado para a idade, nada sexualizado — na dúvida, o
  vídeo não entra.

## O que ainda falta (não inventar vídeo)

**A chave da API do YouTube Data API v3 continua faltando.** Sem ela não
dá para buscar os vídeos de verdade, e nenhum vídeo foi semeado ainda
(0 salvos). O plano e o roteiro estão prontos
(`topics_26000.json`: 26 lotes de 1.000, 520 consultas); a cota gratuita
do YouTube leva de 6 a 10 dias para os 26.000.

Para começar, na conta dona do Firebase
(marcolopesvanescaviera2@gmail.com): Google Cloud Console → ativar
**YouTube Data API v3** → criar chave de API → restringir a chave só a
essa API → guardar como segredo (nunca no APK, no repo ou em chat).
Com a chave, roda-se o lote 1 (1.000 de alegria), confere-se a contagem
no Firestore e segue-se lote a lote até os 26.000.
