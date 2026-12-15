# Via Láxia

Aplicativo Android de vídeos curtos **Via Láxia**, versão **0.29.0** de teste, conectada ao projeto **MV VIDEO** no Firebase, com entrada limpa por e-mail (link de confirmação), sininho com bolinha vermelha, curtidas reais e perfil com distintivos por nível.

## O que já funciona nesta versão

- Feed vertical em tela cheia, passando o dedo para cima ou para baixo.
- Abas no topo: **Local, Live, Shop, Seguindo, Para você** e lupa de busca.
- Bolinha com foto/inicial do dono do vídeo, botão **Seguir/Seguindo**.
- Coração para curtir com número, balão de comentários com número e comentários locais.
- Setinha de lado para encaminhar/compartilhar pelo Android.
- Setinha para baixo para baixar somente vídeo próprio ou quando o dono permitir; ao publicar, o dono escolhe se permite baixar.
- Nome do dono, tempo, legenda e aviso quando o vídeo é marcado como gerado por IA.
- Barra inferior: **Início** com casinha, **Jogo**, cruzinha **+**, **Mensagens** e **Perfil**.
- Jogo simples local **Toque no alvo**, sem aposta e sem prêmio.
- Cada usuário **só edita o próprio perfil**; comentar, compartilhar e encaminhar vídeos de outra pessoa continua liberado, sem alterar dados dela.
- Cruzinha **+** para publicar vídeo ou fazer live. **Com 250 seguidores ou mais já pode fazer live**; abaixo disso, a tela mostra quantos seguidores a pessoa tem e quantos faltam, sem abrir a câmera.
- Nova capa/ícone do Via Láxia com a **foto da câmera verde comprida/deitada** enviada pelo dono, sem o ícone anterior.
- Mensagens/notificações locais para avisos, seguidores e conversas preparadas, sem fingir servidor real.
- Perfil do dono da conta, minha página, editar perfil, foto, bio, Instagram e e-mail/Hotmail.
- Configurações e tela **Permissões do aparelho** com câmera, microfone, agenda do celular, fotos/vídeos da galeria e notificações, mostrando **Liberada/Não liberada**.
- **Cadastro/login real por e-mail/senha** (Firebase Auth), sair da conta e recuperar senha por e-mail. Sem login ou sem internet, o aplicativo continua funcionando neste aparelho.
- **Sincronização de perfil** (público, dados privados e reserva do @) no Firestore, em transação conforme `firestore.rules`. As regras ainda precisam ser publicadas no console; até lá o aplicativo avisa que não sincronizou, sem fingir que salvou.
- Sem anúncio de aposta.
- **Termos e Política rigorosa** visíveis no registro (com aceite obrigatório para criar conta) e em Configurações > Privacidade: vídeo sem camisa voltado para o lado sexual, nudez ou conteúdo sexual é bloqueado na análise e **suspende a conta por 7 dias** (sem publicar vídeo nem fazer live, com aviso de quantos dias faltam); persistir pode banir. Bloqueio/suspensão são da moderação/servidor, sem fingir análise automática de imagem.
- Capa dentro do aplicativo e **ícone do launcher** (na tela do celular, antes de abrir) com a **mulher realista ajoelhada fotografando com câmera verde comprida**, fundo marrom escuro. Os PNGs do ícone ficam em base64 em `app/icon-src/` e são restaurados por `app/launcher-icon.gradle` na compilação.
- **Verificação facial logo depois do login/cadastro** com e-mail e senha, com consentimento claro antes de ligar a câmera, prévia visível e botão Permitir/Não permitir. Ao confirmar o rosto, o aplicativo recorta a foto e tenta enviá-la somente para a área privada do dono no Firebase Storage (`users/{uid}/private/face/verification.jpg`), nunca para o perfil público e sem guardar cópia no aparelho/APK. O status privado fica em `users/{uid}/private/faceVerification`, sem foto nem base64 no Firestore. A comparação de contas duplicadas é só do servidor/serviço facial (`faceReferences/{uid}`, somente servidor) e ainda **não** está ativa; se o Storage/regras ainda não estiverem ligados no Firebase, a tela avisa que a foto ficou pendente de envio, sem fingir que já foi enviada ou comparada. Sem concluir a verificação, não termina o cadastro, não publica nem faz live; ler os Termos continua livre.
- Barras de notificação/topos, seta de voltar e botões de comando nas cores da imagem: **verde da câmera, verde-oliva da roupa e bege/marrom da calça**, combinando com o fundo marrom escuro, sem neon.
- **Busca de pessoas reais** em Adicionar amigos: consulta perfis públicos sincronizados no Firestore por nome, @ exato/começo do @ e link `vialike://perfil/@nome` (tocar no link ou colar em **Colar link do perfil** abre o perfil certo). Exemplos locais ficam separados e rotulados. Só perfil público aparece — nunca e-mail, telefone ou foto facial. Se as regras do Firestore ainda não foram publicadas ou a outra conta não sincronizou o perfil, a tela avisa com clareza em vez de fingir que achou.
- **Sincronização automática do perfil** logo após entrar/criar conta, ao completar/editar o perfil, ao abrir o aplicativo e quando a internet volta, com nova tentativa automática — sem depender do botão manual. Enquanto `firestore.rules` não for publicado no console, o aviso honesto continua: falta publicar as regras para sincronizar de verdade.
- **Vídeos não somem**: publicados e rascunhos ficam separados por conta/dono neste aparelho, com o arquivo copiado para dentro do aplicativo (o endereço temporário da galeria/câmera não faz o vídeo sumir ao voltar depois) e status simples **“neste aparelho”** ou **“sincronizado”** no perfil. Sair/entrar, trocar de conta, fechar/reabrir ou sincronizar/baixar perfil não apaga vídeo local; vídeo de outra conta fica guardado nela e volta ao entrar nela de novo.
- **Vídeos publicados**: ao publicar, os metadados públicos (dono, nome/@, título, legenda, categoria, permissão de baixar, marca de IA e status de análise `pending_review`) são registrados em `videos/{videoId}` no Firestore; feed e perfil de outra conta consultam vídeos públicos aprovados além dos exemplos locais. O arquivo ainda fica neste aparelho até ligar o armazenamento gratuito sem cartão (`storageStatus: pending_storage`, sem `playbackUrl`), e o aplicativo avisa que outra conta só assiste depois de aprovado e com o arquivo no armazenamento.
- Tela inicial **Entrar / Criar conta** com fundo marrom escuro confortável, botão **Entrar** azul claro e demais botões em tons suaves, sem branco forte nem vermelho/verde neon, para não cansar as vistas.

## Firebase: estado real (2026-12-13)

- **Authentication e-mail/senha: ativo.** Login com Google ainda não está pronto (parou em e-mail de suporte/SHA-1).
- **Cloud Firestore: criado** em modo de produção, local `nam5 (United States)`, banco `(default)`.
- **Regras do Firestore: pendentes de publicação.** As regras fechadas estão em `firestore.rules`; enquanto não forem publicadas no console, o Firestore nega leitura/escrita e a sincronização de perfil retorna aviso claro. Nunca usar regras abertas.
- **Firebase Storage: pendente de ativação.** O console pediu plano Blaze (faturamento/cartão); o dono não colocou cartão. Vídeos de usuários ainda ficam neste aparelho e a foto facial privada só será enviada de verdade depois de ativar o Storage e publicar `storage.rules`; até lá o aplicativo avisa que o envio ficou pendente.
- **Vídeos sem Storage pago:** caminho gratuito preparado em `docs/VIDEO_STORAGE.md` e `VideoStorageGateway.java` — armazenamento com plano gratuito sem cartão + URL de upload assinada por servidor que valida o login, sem segredo no APK, com limite claro (não é ilimitado) e vídeo novo em revisão antes de aparecer para outras pessoas.

Estrutura de dados em `FirebaseBackend.java` e conta/sincronização em `AccountSync.java`: `users/{uid}` público mínimo (sem e-mail/telefone), `users/{uid}/private/account` só do dono, `usernames/{username}` reserva do @ único na mesma transação, além de seguindo/seguidores/bloqueios/salvos, vídeos/curtidas/comentários, conversas/mensagens e denúncias. Contadores, distintivo e status de moderação só mudam por servidor.

## Próximos passos

1. Publicar `firestore.rules` no console do Firebase (Firestore > Regras) e testar cadastro + sincronização de perfil.
2. Configurar o armazenamento gratuito de vídeos com URL assinada (`docs/VIDEO_STORAGE.md`).
3. Ligar publicação de vídeos, curtidas, comentários, seguidores, mensagens e notificações reais.
4. Moderação no servidor para aprovar vídeos e revisar denúncias antes de abrir para todo mundo.
5. Login com Google (e-mail de suporte + SHA-1), ícone final, política de privacidade e teste fechado da Play Store.

## Compilar

O projeto usa Gradle/Android. No GitHub Actions, o workflow compila `assembleDebug` e guarda o artefato `mv-video-debug-apk`.


## Tela de perfil

- Foto redonda grande, nome da conta, selo/distintivo simples, compartilhar perfil e três pontinhos para configurações.
- Seguidores, seguindo e curtidas; @, gênero/signo opcionais e bio.
- Central do Criador, MV Shop e MV Crédito como telas preparadas, sem empréstimo, moeda, aposta ou dinheiro real fingido.
- Editar perfil, adicionar amigos e abas de vídeos, privados, curtidos e salvos em grade com visualizações.


## Menu do perfil e configurações

- Três pontinhos do perfil abrem menu claro com Histórico de visualização (Novo), Modo Offline, Ler código QR, Ganhar dinheiro, Central do Criador, Jogos, Impulsionar, MV Shop, MV Crédito, Solicitar novas publicações, Materiais favoritos e Configurações.
- Configurações tem voltar, Número de telefone com botão Link, Gestão de Conta, privacidade, notificações push e outras, Controle de Volume Inteligente, Carteira, Modo Controle Parental, Central de Ajuda, Sobre nós, Apagar cache com tamanho calculado e Alternar Conta com foto do perfil.
- Câmera, microfone, notificações, galeria, conta/e-mail/Hotmail, Instagram, bio e servidor/Firebase continuam acessíveis em conta, privacidade e configurações.
- Ganhar dinheiro, MV Shop, MV Crédito, Carteira e Impulsionar são telas preparadas, sem dinheiro real, empréstimo, moeda ou aposta neste teste local.


## Feed inicial cheio

- Ao criar conta/entrar, o feed já abre com cerca de **240 vídeos de exemplo liberados** (capas animadas geradas no aparelho), sem repetir, misturando **Alegria, Tristeza, Comédia e Aprenda a fazer**.
- Filtro por categoria no topo e busca por título, legenda, dono ou categoria.
- Paginação progressiva de 30 em 30, sem repetir ID, pronta para milhares reais vindos do servidor/Firebase e de vídeos liberados/enviados pelos usuários — vídeos reais não ficam embutidos no APK.
- Cada exemplo tem dono, inicial/foto, título, legenda, curtidas, comentários de exemplo, compartilhamentos e permissão de baixar quando liberado.
- Curtir, comentar, salvar, seguir, encaminhar para pessoas dentro do MV (teste local) ou compartilhar fora, e baixar o arquivo de exemplo quando permitido, funcionam neste aparelho.
- Limite: os exemplos são capas animadas locais, não vídeos protegidos copiados de outro aplicativo; baixar um exemplo salva o arquivo de exemplo gerado pelo MV.


## Permissões pedidas na hora certa

- O aplicativo **não pede todas as permissões ao abrir**. Cada acesso só é pedido quando a pessoa usa a função.
- **Câmera:** gravar vídeo, fazer live e ler código QR.
- **Microfone:** gravar o som do vídeo e da live. Se negar, o restante continua funcionando.
- **Agenda do celular:** só ao tocar em encontrar pessoas/adicionar amigos; contatos ficam neste aparelho neste teste e nada é enviado para fora.
- **Galeria (fotos e vídeos):** publicar vídeo já gravado e trocar a foto do perfil; o seletor do celular também permite escolher um arquivo sem liberar tudo.
- **Notificações:** mensagens, novos seguidores, curtidas e comentários.
- Em **Configurações > Permissões do aparelho** (e em Privacidade) cada item mostra **Liberada/Não liberada**, explicação simples e botão **Liberar pelo Android**, além de abrir as permissões nos Ajustes do celular.


## Perfis das pessoas

- **Perfil público** ao tocar na bolinha ou no nome do dono do vídeo (e na busca de amigos/mensagens): foto/inicial, nome, distintivo (Novo criador/Prata/Ouro), @ único, bio, seguidores, seguindo, curtidas, grade de vídeos públicos, **Seguir/Seguindo**, **Mensagem**, **Compartilhar perfil** e três pontinhos com **Denunciar** e **Bloquear/Desbloquear**.
- Bloquear esconde os vídeos da pessoa do feed, desfaz o seguir e impede mensagem neste aparelho; dá para desbloquear no perfil ou em **Configurações > Privacidade > Pessoas bloqueadas**. Denúncia fica registrada neste aparelho neste teste.
- **Meu perfil**: editar foto, nome, @ (validado: 3–30 caracteres, sem acento, nomes reservados e @ dos perfis de exemplo recusados), bio, gênero, signo, Instagram, e-mail/Hotmail e telefone — e-mail e telefone são **privados** e não aparecem no perfil público. Abas de vídeos públicos, privados/rascunhos, curtidos e salvos, cartão de estatísticas e **Central do Criador** com publicados, privados/rascunhos, visualizações, curtidas, comentários, compartilhamentos, seguidores e seguindo, além de MV Shop, MV Crédito, menu de três pontinhos e configurações.
- Busca em **Adicionar amigos** encontra pessoas pelo nome ou @ e abre o perfil; **Mensagens** lista quem você segue e as conversas locais, com tela de conversa por pessoa.
- Os perfis de exemplo do feed são locais (bio/números estáveis gerados no aparelho); com o servidor ligado, a mesma tela lê a conta real.

### Estrutura Firebase de perfis

- `users/{uid}`: perfil público mínimo (nome, @, bio, foto, Instagram, distintivo/contadores do servidor). Sem e-mail/telefone.
- `users/{uid}/private/account`: e-mail/Hotmail, telefone, gênero e signo — só o dono lê/escreve.
- `usernames/{username}`: reserva do @ único; criar perfil e reservar o @ vão na mesma transação.
- `users/{uid}/following`, `followers`, `blocked` e `savedVideos`: seguindo, seguidores, bloqueios e salvos (listas privadas).
- `videos/{id}` + `likes` + `comments`, `conversations/{id}/messages` e `reports/{id}` (denúncia: usuário cria, não lê).
- Regras fechadas em `firestore.rules` e `storage.rules`: dados privados só do dono, @ protegido, bloqueio impede seguir/curtir/comentar/mensagem e esconde perfil/vídeo, vídeo de outra pessoa só público e aprovado (inclusive o arquivo no Storage), contadores/distintivo/status só pelo servidor.
- Authentication e-mail/senha ativo e Firestore criado; falta publicar `firestore.rules` para a sincronização de perfil valer no servidor. Storage segue pendente por Blaze; vídeos usam o caminho gratuito de `docs/VIDEO_STORAGE.md`.


## 0.17.0 — busca/link entre contas e feed

- Perfil local separado por conta no mesmo celular: trocar de conta não
  reaproveita nome/@/bio/foto nem o estado "sincronizado" da conta anterior
  (causa de a conta nova nunca sincronizar e não ser achada pelo link/@).
- Ao entrar, perfil que já existe no servidor marca a conta como completa.
- Busca de pessoas com reserva: lista perfis públicos e filtra no aparelho
  por nome/@, além das consultas por @ exato, começo do @ e searchName.
- Link vialaxia://perfil/@nome ou @ colado na lupa do feed abre a pessoa,
  sem filtrar o feed até sumirem os vídeos; feed vazio por pesquisa/categoria
  ganha botão "Ver todos os vídeos".
- Vídeos de outra conta continuam dependendo de aprovação na análise e do
  armazenamento gratuito sem cartão (arquivo ainda neste aparelho).

## 0.18.0 — mensagens reais entre contas

- Conversa com conta real usa Firestore `conversations/{uidA_uidB}/messages`
  conforme as regras já publicadas; a conversa é criada antes da primeira
  mensagem e o envio grava mensagem + resumo juntos.
- Tocar em **Enviar mensagem** envia na mesma hora; o campo só limpa depois
  da confirmação. Se falhar, o texto fica no campo (rascunho separado por
  conta) para enviar de novo sem digitar outra vez, com erro claro na tela.
- Conversa e lista **Conversas reais** atualizam em tempo real ao abrir e
  ao trocar de conta; conversas de exemplo ficam separadas e rotuladas.
- **Seguir real**: grava `users/{meuUid}/following/{outroUid}` e
  `users/{outroUid}/followers/{meuUid}` juntos; a conta seguida escuta
  novos seguidores e recebe aviso em Mensagens quase em tempo real com o
  aplicativo aberto, e ao abrir Mensagens. Contadores contam os documentos.
- **Vídeo em análise por no máximo 1 minuto**: sem bloqueio conhecido
  (sem suspensão/banimento em `moderation/{uid}`), o dono libera após
  60 segundos pela regra nova do Firestore e o vídeo aparece publicado no
  perfil/feed. Não é análise automática de imagem: nudez/conteúdo sexual
  continua proibido e é retirado por denúncia/moderação, com suspensão de
  7 dias. O arquivo ainda depende do armazenamento gratuito sem cartão;
  outra conta vê a publicação, mas só assiste quando houver playbackUrl.
  **Requer publicar o `firestore.compact.rules` atualizado.**
- **Sem verificação facial**: depois de e-mail/senha vai direto completar
  perfil/entrar; publicar e live não pedem rosto e conta antiga não trava.
  Dados já enviados antes não são apagados automaticamente.

## 0.19.0 — entrar com Google/e-mail, sem senha nova

- Tela inicial simples: **Entrar com Google** em primeiro lugar e
  **Receber link no e-mail** logo abaixo. Só digitar o e-mail não entra;
  o link confirma que o e-mail é da pessoa. Sem verificação facial.
- Conta antiga por e-mail/senha continua acessível no fim da tela, sem
  travar quem já tinha conta. Nome/e-mail do Google preenchem o perfil.
- Mensagens, seguir e notificações usam listeners do Firestore em tempo
  real com o aplicativo aberto (meta do dono: cruzar em até 25 segundos);
  feed de vídeos aprovados atualiza ao voltar, com espera máxima de 15s
  entre consultas.
- **Passo do dono no Firebase** (uma vez, sem cartão): Authentication >
  Método de login > ativar **Google** (escolher e-mail de suporte) e, em
  E-mail/senha, ativar **Link de e-mail (login sem senha)**. Se o console
  pedir SHA-1 do aplicativo Android, adicionar a impressão digital do
  certificado de teste/publicação em Configurações do projeto > Seus
  aplicativos > `com.mvvideo.app`. Sem isso, o aplicativo avisa com
  clareza e a conta antiga continua entrando.


## 0.20.0 — perfil, seguir, mensagem e vídeo entre contas

- Causa principal: ler documento ainda inexistente (perfil, conversa, vídeo) voltava PERMISSION_DENIED nas regras antigas e o aplicativo desistia antes de criar. Agora cria direto, com reserva, e a regra nova aceita leitura de documento inexistente para conta logada.
- Perfil público sincroniza automaticamente ao entrar; sem @ válido gera @ do nome/e-mail; @ preso em outra conta tenta @ parecido. Completar perfil só entra depois de gravar no servidor.
- Busca de pessoas lista até 200 perfis públicos e abre sozinha em Adicionar amigos; perfil remoto tem Seguir, Mensagem e Vídeos.
- Vídeo publicado registra direto no Firestore; depois de 1 minuto qualquer conta logada libera pending_review -> approved pela regra nova, mesmo se o dono trocou de conta. Publicação aparece no perfil/feed da outra conta; assistir ao arquivo ainda depende do armazenamento gratuito sem cartão (pending_storage).
- Sem verificação facial; entrada Google/link por e-mail (liberar no Firebase Authentication) e conta antiga acessível.
- Publicar firestore.compact.rules nova no lugar da anterior.

Vídeos iniciais do aplicativo com nomes genéricos (Vídeo feliz, Vídeo alegre etc.), dono Via Láxia, para incentivar e mostrar como funciona, sem identificar pessoa.


## 0.21.0 — sininho, curtidas reais, Músicas, entrada limpa e perfil completo

- **Sininho com bolinha vermelha** na barra inferior preta (ícones brancos, **+ azul água-marinha** em bolinha) quando chega mensagem, curtida ou seguidor novo; some ao abrir Mensagens.
- **Seguidores/seguindo visíveis**: no perfil de outra conta, tocar em Seguidores ou Seguindo lista as pessoas, com botão **Seguir** em cada uma e toque no nome para abrir o perfil. Curtidas recebidas somam as curtidas reais dos vídeos públicos.
- **Vídeo sem título** usa o nome do dono como título (publicar, registrar no servidor e mostrar no feed/perfil), e abre normalmente.
- **Curtidas reais** em `videos/{videoId}/likes/{uid}` (regras já publicadas permitem): coração vermelho, contagem real e aviso **“❤️ Fulano curtiu seu vídeo”** no painel do dono (Mensagens), quase na mesma hora com o aplicativo aberto. Atualização periódica de 20s mantém mensagem/seguidor/curtida/vídeo dentro de **25 segundos** com internet.
- **Vídeo em tela cheia** acima da barra inferior, ações na lateral (curtir, comentar, encaminhar, baixar, salvar) e abas do topo/categorias menores (Alegria, Tristeza, Comédia, Para você e lupa discretos).
- **Músicas no lugar de Jogo** na barra inferior: músicas e vídeos com foto publicados; o **+** tem “Publicar música / vídeo com foto”. O jogo continua no perfil (atalho **Game** e menu).
- **Entrada limpa**: capa, Termos de licença/Política rigorosa, barra **“Adicione seu e-mail”** e botão laranja **“Entrar com e-mail”**. Sem barra inferior, sem @ e sem campos de conta antiga nesta tela. Segurança: só digitar o e-mail **não** libera a conta — o link enviado ao e-mail confirma o dono; “Problemas para entrar?” guarda Google/senha antiga para ninguém ficar trancado fora enquanto Google/link não forem ativados no Firebase Authentication.
- **Completar perfil**: foto, nome, apelido, idade, e-mail, @, gênero, signo escolhido (lista dos 12), bio, redes e **senha de confirmação** opcional criada no Firebase Auth (nunca guardada no aparelho/Firestore). Idade/apelido ficam locais nesta versão; `firestore.rules`/`firestore.compact.rules` já permitem sincronizá-los na área privada depois de publicar as regras de novo.
- **Perfil**: nome e **nível/distintivo** no topo (Bronze → Prata → Ouro → Platina → Água-marinha → Alexandrita → Diamante), setinha de compartilhar e três pontinhos; bolinha **+** na foto para adicionar/trocar, seguidores/seguindo/curtidas ao lado, gênero e signo escolhidos; acima de Editar perfil: **Central do Criador, Shopping (bolsinha), Game (manetinha) e Histórico de visualização (reloginho)**; estatísticas com publicações, vídeos privados/rascunhos e curtidas recebidas.
- Mantidos: live só com **250 seguidores**, moderação rigorosa (análise de até 1 minuto, suspensão de 7 dias, banimento por persistência) e **sem verificação facial**.
- Pendências honestas: ativar Google/link de e-mail no Firebase Authentication, armazenamento gratuito de vídeos sem cartão (arquivo de outra conta ainda não toca), publicar regras novas só para idade/apelido sincronizarem, e teste Marco/Marlon no celular antes de declarar resolvido.
- **Menu dos três pontinhos do perfil nesta ordem:** 1 Histórico de visualização, 2 Modo offline, 3 Ler QR Code, 4 Ganhar dinheiro, 5 Central do criador, 6 Jogos, 7 Impulsionar, 8 Shopping, 9 Crédito shopping, 10 Solicitar novas publicações, 11 Materiais favoritos, 12 Configurações.
- **Notificações em até 30 segundos** (aplicativo aberto, com internet): curtida, comentário real e novo seguidor acendem a **bolinha vermelha no sininho** e entram em Mensagens. Comentários reais ficam em `videos/{videoId}/comments/{id}`.
- **Apagar todos os dados da conta** em Configurações, com confirmação clara em duas etapas digitando **APAGAR**: apaga perfil, @, dados privados, seguindo, bloqueios, salvos, vídeos próprios e comentários neles no servidor (só o que as regras deixam o dono apagar), os dados locais desta conta e o login. Mensagens já enviadas e curtidas/seguidores espelhados de outras pessoas podem ficar no servidor pelas regras atuais — o aplicativo avisa, sem fingir.
- **Um e-mail por conta/pessoa** no fluxo: entrada por um e-mail confirmado, perfil usa o mesmo e-mail da conta e não cadastra outro.
- **Configurações só com duas funções:** 📧 **E-mail registrado** (um só, o que a pessoa entrou) e ⚠️ **Apagar conta**. Permissões continuam pedidas na hora de usar câmera/microfone/galeria e a moderação continua valendo no aplicativo inteiro.
- **Tudo sincroniza automaticamente em até 30 segundos** para o Firebase, sem esquecer: perfil (nome, apelido, idade, gênero, signo, bio, redes e o único e-mail), vídeos publicados, curtidas, comentários, seguir, mensagens, salvos, bloqueios e denúncias. Idade/apelido na área privada dependem de publicar as regras novas (`firestore.compact.rules`) uma vez; sem publicar, o Firebase recusa essa parte e o aplicativo avisa.
- **Vídeos iniciais genéricos:** Vídeo feliz, Vídeo alegre, Vídeo de música etc., dono **Via Láxia**, sem nome de pessoa.
- **Agente digital:** bonequinho 🤖 **Agente** no canto perto do Início; responde na hora como funciona o aplicativo (publicar, live 250, sininho, distintivo, apagar conta etc.) com respostas prontas no aparelho + dados da própria conta já sincronizados. Sem IA externa/servidor novo e sem dado privado de outra pessoa.
- **Sininho com número:** bolinha vermelha **+1, +10, +94** conforme mensagens/notificações novas; ao tocar, abas **Notificação** e **Bate-papo** lado a lado (Bate-papo mostra quem mandou mensagem), processado pelo Firebase em menos de 30 segundos com o aplicativo aberto.
- **Lápis ✏️ ao lado do Bate-papo:** quadradinho para pesquisar seguidores/pessoas por nome ou @ semelhante e abrir conversa, mesmo se a pessoa nunca mandou mensagem antes.
- **Player 🎧** perto do Agente/Início: reproduz só músicas do próprio dispositivo, listando os áudios locais e tocando dentro do aplicativo, sem busca/download/procurar música. Permissão de áudio só ao usar o Player.
- **Vídeo novo avisa todos:** quando alguém publica vídeo público e ele é aprovado na análise, todos os usuários recebem no sininho **“🎬 @fulano acabou de publicar um vídeo”** em até 30 segundos (aplicativo aberto, com internet), uma vez por vídeo. Vídeo privado/em análise não avisa; bloqueio nos dois sentidos é respeitado (sem confirmar bloqueio, não avisa).
- **Política saudável para todas as idades:** proibido dança sexual, conteúdo adulto/sexual, nudez e vídeo/live **sem camisa mostrando o tórax**. Conteúdo proibido denunciado/visto pela moderação é **removido e bloqueado imediatamente, sem explicação**; na live a câmera/live fecha naquele momento. Postou sem camisa: vídeo removido, conta **suspensa por 7 dias** e **Termo de Compromisso e Danos Morais** para assinar no aplicativo (nome/data/aceite registrados); não assinar **bane permanentemente na regra do aplicativo**. Sem fingir detecção automática real nem efeito jurídico além do app: remoção/punição por denúncia e moderação; na denúncia, os vídeos da pessoa somem do feed de quem denunciou na hora.
- **Filtro de linguagem ofensiva:** mensagem/comentário com xingamento comum (ex.: “otário”) chega com a palavra removida e a frase limpa, sem bloquear a conversa inteira; vale ao enviar e ao mostrar.
- **Efeitos ao gravar/postar (prévia simples):** luz clara/amarela/verde, zoom/distância, alterar fundo/moldura, sobrancelha e batom na prévia, registrados junto do vídeo (ainda não gravados dentro do arquivo, sem fingir editor profissional). **Música do próprio dispositivo** pode ser escolhida, toca na prévia e fica registrada junto do vídeo; direitos autorais são responsabilidade de quem publica.
- **Selo próprio + LGPD:** vídeo publicado e aprovado na moderação mostra no canto **“✓ Via Láxia verificado”** (vídeo verificado e analisado, licenças autorais respeitadas) — selo do próprio Via Láxia, sem entidade/certificação externa inventada. Termos registram LGPD/privacidade (só dados necessários, presença sem localização, apagar conta/dados) e direitos autorais (só conteúdo próprio ou com licença).
- **Boas-vindas ao instalar/entrar:** antes de pedir e-mail/foto/nome/idade/gênero/signo, mensagem de boas-vindas (plataforma de respeito e crescimento, oportunidade de ganhar dinheiro/fama/publicidade com responsabilidade, **sem promessa de ganho garantido**, denunciar conteúdo abusivo, agradecimento da equipe).
- **Triângulo △ Denúncia** na barra inferior, entre o sininho e o Perfil: abre o WhatsApp do dono para denúncia com texto pré-preenchido pedindo usuário/motivo.
- **Central do Criador completa:** ganhos por views (preparado, sem ganho garantido), **programação de receita de anúncio** (250 seguidores + live; anúncios de empresas grandes só depois de parceria/programa oficial, sem marcas/logos/contrato fingido), tarefa remunerada, tarefa do criador, tarefa de afiliado, distintivo, **comércio do criador com 500 seguidores** para anunciar/vender respeitando diretrizes, **verificação de criador com 500 seguidores**, **Família casinha F com 1500 seguidores** (criar família, selecionar pessoas, interagir, publicar/live dentro da família) e, abaixo, **sugestões de pessoas para seguir** com botão Seguir e bolinha online.
- **Presentes da live/diamantes (tela preparada):** comprar diamantes, presentear buquê/chimarrão/brinco/aliança/Ferrari emoji, quem recebe recompila diamantes e saque a cada 15 dias via Pix informado — tudo **sem dinheiro real fingido**; pagamento/saque real exige Google Play Billing, regras, imposto, antifraude e decisão do dono, com processamento no Firebase quando as regras de presentes forem ligadas. Diamantes de teste sem valor real para experimentar.
- **Live:** só comenta quem segue quem está transmitindo, com aviso claro e botão **Seguir para comentar** para aumentar o engajamento; comentário passa pelo filtro de linguagem.
- **Jogos no topo:** no lugar de “Para você”, perto da lupa, **🎲 Jogos** com passatempos dentro da plataforma, sem aposta/dinheiro: **Siti Marcoteoflo** como atalho/preparado (jogo de cidade separado em construção), **cobrinha**, **dominó**, **baralho** (maior/menor), toque no alvo e jogo aleatório.
- **Curtida permanente:** depois de curtido, clicar de novo **não descurte**; clicar no coração solta **coraçõezinhos rosa, azul, vermelho e violeta** subindo na tela.
- **Alerta no perfil:** abaixo de Editar perfil/Adicionar amigos, frase **laranja forte passando devagar e piscando**: alerta de golpes, não compartilhar dados/senha/código/Pix, saúde financeira vale muito e, na dúvida, falar com o Agente perto da cruzinha + (toque abre o Agente).
- **Botão + câmera:** opções **Álbum (galeria)**, **Longo (vídeo até 6 minutos)**, **Curto (até 60 segundos)**, **Montagem** (efeitos, colagem, fotos, batom, máscara, escrever nome e localização), música/vídeo com foto e live. Duração vai para a câmera do celular.
- **Denúncias:** 3 denúncias confirmadas pela moderação = conta **suspensa por 2 meses**; **6 denúncias de usuários diferentes** confirmadas = **banimento permanente**. Contagem pela moderação/servidor, sem encaminhar automaticamente para a polícia; caso grave, orientar autoridade competente conforme a lei.
- **Bate-papos no estilo referência (genérico, sem copiar marca):** topo **Notificações 🔴99+** e **Bate-papos** lado a lado, **lápis ✏️** pesquisar, fileira de fotos das pessoas, lista de conversas com foto/nome/última mensagem/data/bolinha vermelha com número; barra inferior **Início, Player, +, Bate-papos, Perfil** (triângulo Denúncia continua entre Bate-papos e Perfil). Chat aberto com digitar, **emoji 😊, galeria 🖼️ e joinha 👍**.
- **Conversa aberta:** ao clicar num seguidor/conversa, **foto grande em cima**, nome/@, **seguidores e publicações**, mensagens **pretas destacando** no **fundo violeta claro**, barra de responder **“Diga algo...”** com **emoji, galeria (foto) e joinha**, sem botão Compartilhar nesta tela.
- **Chamada no bate-papo:** imagem de **celular 📱** (não telefone curvado) no topo da conversa; clicar abre **chamada de vídeo** e **chamada de voz** preparadas, sem fingir chamada real enquanto o servidor de chamadas não estiver ligado.
- **Três pontinhos do bate-papo:** informações do chat, denunciar, **bloquear com chavinha** e **apagar tudo**; **setinha › no contato** (foto/nome) abre o perfil para ver seguidores/perfil.
- **Assistente virtual automático:** ao criar a conta e ao publicar o primeiro vídeo, o bonequinho 🤖 Agente perto do Início manda aviso de notificação de boas-vindas/ajuda e o usuário **já segue o assistente automaticamente** para ajudar na publicação e buscar informações; está claro nos Termos e dá para **deixar de seguir** na tela do Agente.
- **Anúncios:** sem anúncios de **bets, casa de aposta ou azar** (nem divulgação por usuários); só anúncios de **mercadorias do dia a dia**, com regras claras. Registrado nos Termos, na Central do Criador, no Shopping e na resposta do Agente.
- **Anti-aposta nas mensagens:** compartilhar código/link de plataforma de aposta (bets, cassino, tigrinho etc.) faz a mensagem ser **suspensa/bloqueada antes de chegar** ao outro usuário, em mensagens, comentários e comentários de live.
- **Requisitos da live:** **250 seguidores + cerca de 7.800 curtidas + nenhuma denúncia** confirmada; cumprindo tudo, **live aprovada**. A tela da live mostra o checklist com o que falta.
- **Pesquisa com microfone:** barra de pesquisa com 🎙 — permissão pedida só ao clicar, a fala vira texto na barra e pesquisa sozinho com lupa/microfone rodando (carregando), atualizando vídeos/perfis do Firebase quase em tempo real (30-40s no máximo).
- **Disco de áudio:** abaixo da setinha baixar, bolinha de disco antigo (borda preta, centro branco) extrai/baixa **só o áudio** do vídeo (.m4a em Downloads), somente quando o dono permite baixar e com direitos respeitados.
- **Online:** bolinha azul bem pequenininha no perfil quando a pessoa está no aplicativo; presença via Firebase com heartbeat de 20s e última vez (online se sinal há menos de 90s), sem localização. Depende de publicar as regras novas (`online`/`lastSeenAt` no perfil público).


## 0.22.0 — link do e-mail abre no aplicativo

- O link que chega no e-mail usa `/__/auth/action`; esse caminho entrou no
  AndroidManifest com `autoVerify`, junto de `/vialaxia-login`, para o toque
  no link azul abrir o Via Láxia em vez do navegador/Firebase.
- Se mesmo assim abrir o navegador, a tela de entrada tem o botão
  **Colar link do e-mail e entrar**: segurar o link azul no e-mail, copiar,
  voltar ao aplicativo e colar. O link nunca deve ser enviado no chat.
- Para o toque abrir direto em todos os aparelhos, o Firebase precisa da
  impressão digital SHA-256 do aplicativo em Configurações do projeto >
  Seus aplicativos > Android `com.mvvideo.app`, e o domínio
  `mv-video-d3ed0.firebaseapp.com` autorizado em Authentication >
  Configurações > Domínios autorizados.

## 0.23.0 — completar perfil simples e sincronização compatível

- Tela inicial de completar perfil só pede foto, nome completo, nome de
  artista (@), bio, data de nascimento, gênero e o e-mail já entrado.
  Signo, redes sociais, apelido e senha de confirmação saíram dessa tela.
- Perfil público/@ sincronizam primeiro. Dados privados opcionais vão
  depois e não travam a entrada se as regras publicadas forem antigas.
- Se as regras recusarem campos novos do perfil público, o aplicativo
  tenta de novo só com os campos essenciais, sem exigir republicar regras
  para entrar e usar. Publicar as regras novas continua recomendado para
  idade/apelido/presença online sincronizarem por completo.

## 0.24.0 — agente removido

- Removidos o bonequinho **Agente** perto do Início, a tela de ajuda do agente, o seguir automático do assistente ao criar conta/publicar o primeiro vídeo e os avisos do agente.
- O alerta de golpes no perfil agora orienta usar o triângulo **△ Denúncia**.
- Restante da 0.23.0 mantido.

## 0.25.0 — sem login no início e vídeo em tela cheia

- Baixou e abriu, já vê os vídeos disponíveis, sem login/e-mail/senha no início.
- Ao tocar em **Perfil**, só nome, foto, apelido/@ e data de nascimento; salvou, já pode usar e publicar como usuário, mantendo diretrizes/moderação.
- Conta/servidor por trás sem travar a entrada: identidade anônima do Firebase é criada em segundo plano para publicar/seguir/mensagem com identidade segura e pode ser vinculada depois. Se o provedor anônimo ainda não estiver liberado em Authentication > Método de login, o uso local continua e a sincronização entre contas espera essa liberação.
- Vídeo do feed em **tela cheia center-crop**, ocupando até encostar na barrinha inferior Início/Player/+/Bate-papos/Denúncia/Perfil, sem faixa preta enorme; abas do topo ficam sobre o vídeo.
- Agente removido (0.24.0) mantido.
- Clicar no coração de novo solta **milhares de corações coloridos por 5 segundos**, em aurora ilustrativa única desenhada numa só camada otimizada, sem travar o celular.

## 0.28.0 — perfil limpo

- Removidos do perfil **Suas estatísticas**, **Conta conectada/e-mail mostrado** e o cadeadinho com a frase de e-mail/Hotmail/telefone privados. E-mail só aparece nas Configurações.

## 0.28.0 — botão + azul água-marinha vibrante

- Botão **+** de publicar em azul vibrante água-marinha chamativo, com degradê bonito e borda branca.

## 0.28.0 — perfil da casa Via Láxia

- Perfil **Via Láxia/@vialaxia** só com foto/capa do aplicativo, sem seguidores/seguindo/curtidas, faixa preta com **Vídeos relevantes e recomendáveis** em dourado negrito com sombra azul água-marinha e grade de vídeos exemplares.
- Dos 10 vídeos novos, só 2 de natureza sem marca visível entraram; ficaram fora vídeos com Kwai/CapCut/outra conta, crianças, arma, polícia/terceiros e conteúdo duvidoso.

## 0.29.0 — vídeos novos conferidos

- Lote enviado em 2026-12-14 23:14-23:15 conferido quadro a quadro: 17 arquivos (16 únicos, 1 repetido), 0 entraram e 17 ficaram fora. Todos tinham logo/marca de outra conta ou de terceiros (WM Player, MT Music, Twoninho CDs, HT Music, Rap Veia, Kwai de outra conta etc.), então nenhum foi colocado no perfil da casa Via Láxia. Vídeo da casa precisa ser dele/sem marca/sem terceiros.

## 0.30.0 — vídeos da casa enviados pelo dono

- O dono esclareceu que os vídeos enviados na noite de 2026-12-14 são
  dele/filmados ou editados por ele e que a marca do Kwai é do editor
  que ele usa (marca d'água do editor, sozinha, não exclui mais).
- Conferidos os 40 vídeos únicos enviados entre 23:06 e 23:26:
  **5 novos entraram** no perfil da casa Via Láxia/@vialaxia
  (Ano novo chegando, Força no trabalho, Resenha do ventilador,
  Bichinhos curiosos e Som ligado no carro), somando 22 vídeos
  exemplares. Dois de natureza desse lote já estavam na 0.28.0.
- Ficaram fora, mesmo com o esclarecimento: arma, criança em funk/
  palco de terceiros, polícia/prisão, cantores famosos e clipes de
  terceiros, canais de música com marca de outro canal (WM Player,
  HT Music, Twoninho CDs, Rap Veia etc.), tutorial mostrando contatos
  privados e vídeos virais de terceiros. Esses não podem ser
  apresentados como vídeos da casa.

## 0.31.0 — foto do perfil da casa é a imagem do aplicativo

- Perfil da casa Via Láxia/@vialaxia: capa e foto redonda do perfil usam
  a imagem/ícone do aplicativo (mulher com câmera, escrito Via Láxia),
  nunca só a letra "V".
- A bolinha do dono nos vídeos da casa e as listas/busca também mostram
  essa imagem para a Via Láxia, sem letra inicial.

## 0.32.0 — bolinha azul + só com ícones

- Tocar na bolinha azul **+** abre só os desenhos/ícones das funções
  lado a lado, sem texto longo: 🖼️ Álbum, 🎥 Longo, ⏱️ Curto,
  🎨 Montagem, 🎵 Música e 🔴 Live, com nome curtinho embaixo.

## 0.33.0 — setinha ⬇ Atualização

- No perfil, botão **⬇ Atualização**. Ao tocar, confere a versão remota
  no Firestore `config/appUpdate` (leitura pública nas regras, escrita só
  pelo dono no console) e, se não houver documento, no arquivo público
  `app/update.json` do GitHub.
- Havendo versão nova: **Atualização disponível** e o toque abre o
  download para baixar e instalar por cima, sem apagar dados. Não há
  instalação automática silenciosa.
- Não havendo: **Nada para você aqui**.
- A cada versão nova, atualizar `app/update.json` (e, se quiser, o
  documento `config/appUpdate` no Firebase) com código, nome e link.

## 0.34.0 — Atualização no lugar do Game

- Removida a manetinha **Game** dos atalhos do perfil do usuário.
- No lugar, seta azul água-marinha **⬇ Atualização**.
- Tocar abre janela de duas linhas: sem atualização, em vermelho
  **Não há atualização**; com atualização recente, em verde, e tocar
  joga para o Chrome baixar a versão nova e instalar por cima.

## 0.35.0 — teste da setinha (nome Via Lacta)

- Só para testar a setinha **⬇ Atualização**: nome do aplicativo muda
  temporariamente para **Via Lacta** e a versão sobe para 0.35.0.
- `app/update.json` anuncia a 0.35.0, então a 0.34.0 instalada mostra a
  janela verde **Atualização recente disponível** e o toque abre o
  download no Chrome para instalar por cima.
- Depois do teste, o nome volta para **Via Láxia** na versão seguinte.

## 0.36.0 — download direto do APK, sem login

- Nome do aplicativo volta para **Via Láxia**.
- A setinha **⬇ Atualização** abre direto o arquivo instalável
  `via-laxia.apk`: sem login no GitHub, sem página de artefato e sem
  código para copiar. `app/update.json` aponta para esse download direto.
- Publicar o APK numa release pública do GitHub ainda depende de
  liberar a alteração do fluxo `.github/workflows/android.yml`
  (a integração recebeu 403 nesse arquivo); o passo pronto está
  guardado localmente para publicar na release `via-laxia-latest`.

## 0.37.0 — limpeza dos vídeos da casa

- Removidos do perfil da casa **Via Láxia**: os 3 primeiros vídeos,
  o vídeo do rapaz de cordão e camisa verde e os 15 vídeos de emoji
  (exemplos sem vídeo real que apareciam no perfil da casa).
- Mantidos os demais 18 vídeos exemplares da casa.
- Hospedagem no Chrome e publicação na Play Store ficam para
  janeiro/fevereiro, quando ele decidir.

## 0.38.0 — silêncio no perfil e vídeo do perfil em tela cheia

- Sair da tela inicial para o perfil corta a voz/som do feed na
  hora, respeitando o silêncio do perfil.
- Tocar num vídeo do perfil de outro usuário abre em tela cheia
  igual à tela inicial, com as mesmas funções, setinhas ↑↓, botão
  **+** da barra inferior e passar o dedo para cima para o próximo
  vídeo daquele perfil. Voltar retorna ao perfil.

## 0.39.0 — áudio só da tela atual, pausa no toque

- Áudio só da tela atual: entrar no perfil para o som do feed na
  hora; no perfil, só toca o áudio do vídeo do perfil que a pessoa
  abrir.
- Clicar no vídeo pausa e mantém pausado até clicar de novo para
  despausar; curtir/comentar não retoma o som sozinho.

## 0.40.0 — assinatura estável, coração leve, data válida

- **Assinatura estável de teste:** cada compilação no GitHub Actions
  gerava uma chave debug nova e o Android recusava instalar por cima
  ("pacote entra em conflito com um pacote já existente"). A versão
  entregue agora é assinada sempre com a mesma chave de teste, guardada
  fora do repositório e passada por variáveis de ambiente
  (`VIA_LAXIA_KEYSTORE` etc. em `app/build.gradle.kts`). Nesta troca de
  chave, é preciso desinstalar a versão antiga **uma única vez**;
  depois, as atualizações instalam por cima sem perder os dados.
- **Aurora de corações leve:** clicar de novo no coração fechava o
  aplicativo. Eram 1.800 caminhos vetoriais por quadro sobre o vídeo;
  agora são 240 corações em imagens pré-desenhadas, sem alocar objetos
  durante a animação, ~30 quadros/segundo e uma explosão só por clique.
- **Data de nascimento real:** 15/58/2008 passava porque o Calendar
  não validava sem ler o tempo. Agora dia/mês/ano são conferidos de
  verdade (mês 01–12, dia existente no mês, sem data futura), com
  aviso claro no campo e salvamento normalizado dd/MM/aaaa.

## 0.41.0 — silêncio ao abrir perfil, pausa visível no toque

- Clicar no perfil de outra pessoa corta a voz do feed na hora,
  sem esperar a procura no servidor; sair do Player também corta a
  música do aparelho. Áudio só da tela atual, em cada componente.
- Vídeo do perfil de outro usuário abre em tela cheia igual à tela
  inicial: comentários, encaminhar, baixar, coração, disco, salvar
  e botão **Seguir** do dono, com setinhas e passar o dedo.
- Clicar na tela do vídeo pausa (sinal ⏸ no meio) e mantém pausado
  até clicar de novo para despausar; o toque vale também direto na
  superfície do vídeo.
- Assinada com a mesma chave estável da 0.40.0: instala por cima,
  sem desinstalar e sem perder os dados.
- Nome do aplicativo nesta versão: **MV**, só para testar instalar
  por cima da 0.40.0 com a mesma assinatura. Depois do teste, o
  nome volta para **Via Láxia** na versão seguinte.
- Marca d'água móvel do criador no vídeo: nome do dono/@ aparece
  numa quina de baixo, some devagar e aparece na outra quina,
  sucessivamente, como logo do criador.
- Publicar vídeo com chavinhas: permitir baixar o vídeo, permitir
  baixar o áudio, permitir baixar só o vídeo, vídeo gerado por IA,
  contém interferência de IA e viola as diretrizes (marcado, não
  publica). Áudio/vídeo baixam só com a permissão do dono.
- Sem **Salvar rascunho** ao publicar: ou publica, ou não publica.
- No perfil, no lugar de Adicionar amigos: chavinha
  **Atualização automática** (ativar/desativar). Ativada e havendo
  atualização nova, ao entrar no aplicativo abre a tela de
  download para instalar por cima. Só se a pessoa quiser.

## Versão 0.43.0

- Aviso de atualização com o Muse falando em português (TTS do celular): sem atualização, Muse acenando/jogando beijo e falando que já está na versão mais nova, até a próxima; com atualização, Muse com caderno escrevendo e falando "Opa! Chegou na hora certa, hein? Vamos atualizar?".
- Topo limpo: selo Via Láxia verificado sem verde-pinho; sem Alegria/Tristeza/Comédia/Aprenda a fazer/Jogos no topo; só Local, Live, Shopping, Seguindo, Seguidores e lupa de pesquisa.
- Player igual à imagem enviada: MV azul/Música branca, disco verde brilhante Vanessa Vieira ao redor e Marco Lopes Desenvolvedor no centro; abaixo do disco só a música/artista tocando, progresso, anterior/pausa/próxima, volume − 🔊 + e equalizador verde abaixo do volume. Funções sem alteração.

## Versão 0.44.0

- Correção do Player (foto do usuário): os botões usavam o botão comum de
  largura total, então o primeiro tomava a barrinha inteira e os outros
  sumiam. Agora são botões redondos de gelatina de tamanho fixo, três lado
  a lado em cada barrinha, igual à imagem enviada: anterior e próximo em
  azul-algas gelatina, pausa maior em azul brilhante gelatina no meio;
  abaixo, volume menos em azul misturado com verde-algas, botão de volume
  médio no meio (um toque deixa o volume na metade) e volume mais em
  verde-algas gelatina. Equalizador verde continua abaixo do volume.
- Layout responsivo e áreas seguras: margens do sistema (relógio/bateria,
  botões de navegação e recorte da câmera) aplicadas na raiz, então o topo
  não sobrepõe relógio/bateria e a barra inferior (Início, Player, +,
  Bate-papos, Denúncia, Perfil) fica inteira acima dos botões do sistema.
  Textos da barra inferior encolhem em tela pequena, conteúdo centraliza
  com largura máxima em tela grande e disco/botões do Player se ajustam
  à largura da tela.
- Perfil limpo: cruzinha + da foto por cima da linha do anel (não a linha
  por cima dela); removidos quadrado verde, cadeado, coração e fitinha
  vermelha das abas do perfil. A informação de nenhum vídeo continua
  enquanto não publicar e some quando publicar.
- Central do Criador com fundo verde-pinho gelatina na mesma tonalidade
  verde brilhante da imagem do Player. Curtidas só dentro da Central do
  Criador (fora do perfil) e aviso de golpes removido do perfil.
