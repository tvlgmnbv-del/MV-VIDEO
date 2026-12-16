# Apoio 2.0.0 — central do Via Láxia

Android puro, **sem bibliotecas Firebase** (as versões com bibliotecas
montadas manualmente fechavam ao entrar no aparelho). Fala com o Firebase
`mv-video-d3ed0` por HTTPS direto: Auth REST (login e-mail/senha) e
Firestore REST (`support_chats`, `users`, mensagens, resposta do admin).

Ícone lilás listrado de preto/dourado, quadrado de quinas cortadas com a
cruzinha +; foto do Marco de fundo; pontinho verde em quem tem mensagem
nova; conversa individual por usuário com teclado embaixo; notificação
local com som ao detectar mensagem nova (consulta periódica leve).

Ícones PNG e foto de fundo são binários gerados na compilação manual,
fora do snapshot. Compilar: `build_apk.sh` (lê a configuração pública do
projeto de variáveis de ambiente; sem segredos no código).
