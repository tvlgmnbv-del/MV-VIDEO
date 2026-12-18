# Avisos de terceiros — motores de vídeo (0.47.80)

## Media3 / ExoPlayer (principal)
Apache License 2.0. https://github.com/androidx/media

## libVLC (reserva 1, empacotado)
GNU Lesser General Public License v2.1 (LGPL-2.1).
Biblioteca: `org.videolan.android:libvlc-all:3.6.5`
Fonte: https://code.videolan.org/videolan/libvlcjni e
https://www.videolan.org/vlc/download-sources.html
Antes de publicar na Play Store: mostrar esta licença dentro
do aplicativo e manter a oferta do código-fonte da biblioteca
acessível ao usuário, conforme a LGPL-2.1.

## libmpv (reserva 2, NÃO empacotado nesta versão)
O AAR disponível (`io.github.midasvo:libmpv` /
`dev.jdtech.mpv:libmpv`) é GPL-3.0-or-later por ligar FFmpeg e
componentes GPL, exige Android 8.0+ (minSdk 26; o app é 24) e
traz wrapper Kotlin/coroutines. Só deve entrar com decisão
expressa: aceitar a GPL-3 (mostrar licenças e oferecer o
código-fonte), subir o minSdk para 26 ou criar flavor/split
próprio, e testar compilação e aparelho. O adaptador já existe
em `MultiEnginePlayerRouter` e liga sozinho se a dependência
for adicionada nessas condições.
