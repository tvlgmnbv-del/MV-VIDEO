# Apoio 3.0.0 — central do Via Láxia

Android puro, **sem bibliotecas Firebase** (as versões com bibliotecas
montadas manualmente fechavam ao entrar no aparelho). Fala com o Firebase
`mv-video-d3ed0` por HTTPS direto: Auth REST e Firestore REST
(`support_chats`, `users`, mensagens, resposta do admin).

**Acesso sem e-mail:** a tela mostra Apoio / FIREBASE e pede para o Marco
criar uma **senha de acesso** (criar + confirmar na primeira vez; digitar
nas seguintes). A senha fica guardada só como resumo seguro (PBKDF2 com
sal) no aparelho, nunca pura. Senha errada avisa sem fechar, com espera
crescente após tentativas seguidas. Troca da senha dentro do app pedindo a
atual. Esqueceu: desinstalar e instalar de novo apaga a senha local e ele
cria outra — o aparelho ganha código novo no Firebase e precisa de nova
liberação.

**Por trás:** identidade anônima do aparelho via Auth REST
(`accounts:signUp` anônimo, token renovável, guardada no aparelho). O UID
aparece na tela ("Seu código") para liberar `supportAdmins/{UID}`; sem a
liberação, a tela avisa e a lista de usuários é recusada pelas regras.

**Rapidez:** consulta de mensagens novas a cada 6s com o app na tela
(15s fora dela), lista de usuários a cada 5s, conversa a cada 3s,
atualização imediata ao abrir/voltar para a tela e ao tocar no +,
nova tentativa automática em falha de rede, sem empilhar consultas.

**Setinha de atualização:** lê `config/apoioUpdate` no Firestore
(`latestVersionCode`, `latestVersionName`, `downloadUrl`). Versão maior:
setinha verde e tocar baixa/instala o APK novo. Sem novidade: pisca
vermelho duas vezes e volta azul.

Ícone lilás listrado de preto/dourado, quadrado de quinas cortadas com a
cruzinha +; foto do Marco de fundo; pontinho verde em quem tem mensagem
nova; conversa individual por usuário com teclado embaixo; notificação
local com som ao detectar mensagem nova.

Ícones PNG e foto de fundo são binários gerados na compilação manual,
fora do snapshot. Compilar: `build_apk.sh` (lê a configuração pública do
projeto de variáveis de ambiente; sem segredos no código).
