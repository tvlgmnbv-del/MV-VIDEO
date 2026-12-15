# Vídeos de usuários sem Firebase Storage pago

## Bloqueio exato

O projeto **MV VIDEO** (`mv-video-d3ed0`) tentou ativar o Firebase Storage e o
console pediu o plano **Blaze** (faturamento/cartão). O dono não colocou cartão
e não deve colocar agora. Sem Blaze, não há bucket do Firebase Storage para
guardar vídeos/fotos de usuários.

Estado confirmado em 2026-12-13:

- Authentication e-mail/senha: **ativo** (login com Google ainda não pronto).
- Cloud Firestore: **criado** em modo de produção, local `nam5`, banco `(default)`.
- Regras fechadas em `firestore.rules`: **ainda não publicadas** no console.
  Até publicar, o Firestore nega leitura/escrita e o perfil não sincroniza
  (o aplicativo avisa, sem fingir que salvou).
- Firebase Storage: **pendente** por exigir Blaze.

## Caminho gratuito escolhido (sem cartão, sem segredo no APK)

Armazenamento de objetos com plano gratuito sem cartão + **URL de upload
assinada por servidor**:

1. Criar conta gratuita sem cartão num armazenamento de objetos, por exemplo:
   - **Supabase Storage** (plano gratuito pequeno: cerca de 1 GB de arquivos,
     arquivo de até 50 MB e egress limitado; projeto gratuito pode pausar por
     inatividade) — bom para teste inicial; ou
   - **Backblaze B2** (cerca de 10 GB gratuitos sem cartão; download direto
     tem limite diário gratuito e egress maior pede CDN parceira).
   Limites mudam: conferir na página oficial antes de decidir. **Não é
   gratuito ilimitado** em nenhum dos dois.
2. Criar uma função de servidor gratuita (ex.: Supabase Edge Function ou
   Cloudflare Worker no plano gratuito) que:
   - recebe o token de login do Firebase Auth e valida no servidor;
   - confere tamanho (máximo inicial 50 MB), tipo `video/*` e cota do usuário;
   - gera URL de upload assinada, de uso único e curta duração, somente para
     `videos/{uid}/{videoId}/arquivo.mp4`;
   - guarda a chave secreta do armazenamento **só no servidor**, nunca no APK.
3. O aplicativo pede a URL assinada (`VideoStorageGateway.SIGNED_UPLOAD_ENDPOINT`),
   sobe o arquivo direto para o armazenamento e grava o documento em
   `videos/{videoId}` no Firestore com `status: pending_review`.
4. Moderação aprova (`status: approved`) antes de o vídeo aparecer para outras
   pessoas. Leitura pública só de vídeo aprovado; vídeo privado usa URL de
   leitura assinada e curta.
5. Reprodução: MP4 progressivo com suporte a `Range` (o player já toca assim).
   Sem transcodificação no plano gratuito: limitar duração/resolução na
   gravação e recusar arquivo grande demais com aviso claro.

## O que NÃO fazer

- Não embutir chave de serviço/token mestre no APK (qualquer pessoa extrai).
- Não usar preset de upload público sem assinatura que permita upload
  irrestrito de qualquer pessoa.
- Não prometer armazenamento gratuito ilimitado.
- Não ativar Blaze/cartão sem decisão explícita do dono.

## Para ligar

1. Dono cria a conta gratuita do armazenamento escolhido (sem cartão) e o bucket privado.
2. Publicar a função de URL assinada com os segredos no servidor.
3. Preencher `SIGNED_UPLOAD_ENDPOINT` em `VideoStorageGateway.java` com o
   endereço HTTPS da função e compilar nova versão.
4. Publicar `firestore.rules` no console do Firebase.
5. Testar: criar conta, publicar vídeo curto, aprovar na moderação e assistir
   em outro aparelho.
