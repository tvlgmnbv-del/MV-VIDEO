# Apoio 3.4.1 — central do Via Láxia

Android puro, **sem bibliotecas Firebase**. Fala com o Firebase
`mv-video-d3ed0` por HTTPS direto: Auth REST e Firestore REST
(`support_chats`, `users`, mensagens, resposta do admin).

**Acesso pelo código do FIREBASE:** a tela mostra Apoio / FIREBASE e o
campo **"Coloque o código do FIREBASE"**. Sem e-mail, sem senha do
Google, sem criar senha. O código foi gerado e entregue ao Marco no
chat; no Firestore fica só o resumo seguro (PBKDF2 com sal) em
`config/apoioAccess`, e o mesmo resumo vai embutido na compilação
(variáveis `APOIO_ACCESS_HASH`/`APOIO_ACCESS_SALT` de
`~/.secrets/apoio-access.env`). O código puro não fica no código, no
APK nem no Firestore. Código certo fica guardado no aparelho (não pede
toda vez); **Bloquear** pede de novo. Errado avisa sem fechar, com
espera crescente.

**Por trás:** identidade anônima do aparelho via Auth REST. O UID
aparece na tela ("Seu código") para liberar `supportAdmins/{UID}`.

Botão **+** com usuários, pontinho verde, conversa individual com
teclado, notificações com som, setinha de atualização
(`config/apoioUpdate`), foto do Marco de fundo, ícone lilás +.
Ícones e foto são binários gerados na compilação manual, fora do
snapshot. Compilar: `build_apk.sh` (precisa do JDK em
`~/workspace/central-build/jdk/bin` no PATH).

**Lixeira (3.3.0):** botão 🗑 na conversa e na lista de usuários, com confirmação; apaga mensagens e conversa no Firestore (regras permitem delete só para supportAdmin) e oculta no aparelho como reserva.

**3.4.0:** ícone novo (só risco laranja em arco + "Apoio" em laranja,
fundo transparente, adaptive icon); bolinha vermelha no ícone quando
há mensagem nova (notificação com badge/número, canal
`apoio_suporte_v2` com `setShowBadge(true)`, limpa ao abrir/ler);
escolha do som da mensagem na tela inicial (1 sino pim pim pim
padrão, 2 marimba alegre, 3 apito chamando — tocar ouve e guarda no
aparelho), voz "mensagem de usuário" continua depois do som.

**3.4.1:** comportamento da setinha definido pelo Marco — tocar na
setinha confere `config/apoioUpdate`; se tiver atualização, a seta
fica verde, pisca umas três vezes e já baixa a atualização (instala
por cima, mesmo procedimento do Via Láxia); se não tiver, pisca
vermelho umas três vezes e para, sem baixar e sem outro sinal.
