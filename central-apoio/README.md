# Apoio 2.1.0 — central do Via Láxia

Android puro, **sem bibliotecas Firebase** (as versões com bibliotecas
montadas manualmente fechavam ao entrar no aparelho). Fala com o Firebase
`mv-video-d3ed0` por HTTPS direto: Auth REST (login e-mail/senha) e
Firestore REST (`support_chats`, `users`, mensagens, resposta do admin).

**Código de segurança:** após entrar com e-mail e senha, o Marco cria um
código de 4 a 6 números (guardado só como resumo seguro PBKDF2 com sal,
nunca o código puro). Toda abertura do aplicativo pede o código antes de
mostrar usuários/conversas; código errado avisa sem fechar, com espera
crescente após tentativas seguidas. Troca do código na tela inicial
(pedindo o atual). Esqueceu: sair e entrar de novo com e-mail/senha
permite criar um código novo.

**Rapidez:** consulta de mensagens novas a cada 6s com o app na tela
(15s fora dela), lista de usuários a cada 5s, conversa a cada 3s,
atualização imediata ao abrir/voltar para a tela e ao tocar no +,
nova tentativa automática em falha de rede, sem empilhar consultas.

**Setinha de atualização:** lê `config/apoioUpdate` no Firestore
(`latestVersionCode`, `latestVersionName`, `downloadUrl`). Versão maior:
setinha verde e tocar baixa/instala o APK novo. Sem novidade: pisca
vermelho duas vezes e volta azul. As regras precisam permitir leitura
desse documento (pública ou autenticada).

Ícone lilás listrado de preto/dourado, quadrado de quinas cortadas com a
cruzinha +; foto do Marco de fundo; pontinho verde em quem tem mensagem
nova; conversa individual por usuário com teclado embaixo; notificação
local com som ao detectar mensagem nova.

Ícones PNG e foto de fundo são binários gerados na compilação manual,
fora do snapshot. Compilar: `build_apk.sh` (lê a configuração pública do
projeto de variáveis de ambiente; sem segredos no código).
