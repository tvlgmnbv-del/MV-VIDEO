# Via Láxia 0.47.6 — Diamantes: como ligar a venda no Play Console

O aplicativo 0.47.6 já sabe vender diamantes pelo Google Play Billing.
Mas **nada é vendido até o Marco criar os produtos no Play Console** —
sem os produtos criados lá, a tela de diamantes mostra os IDs para criar
e nenhum dinheiro é cobrado.

## 1. Criar os pacotes no Play Console (no celular do Marco)

1. Abrir o **Play Console** > aplicativo **Via Láxia**.
2. Menu **Monetizar** > **Produtos no app** > **Criar produto**.
3. Criar **um produto para cada linha abaixo**, do tipo **consumível**
   (o usuário pode comprar o mesmo pacote várias vezes):

| ID do produto (exato) | Diamantes | Preço sugerido |
|---|---|---|
| `diamonds_100` | 100 | R$ 4,99 |
| `diamonds_500` | 500 | R$ 19,99 |
| `diamonds_1000` | 1.000 | R$ 34,99 |
| `diamonds_5000` | 5.000 | R$ 149,99 |
| `diamonds_10000` | 10.000 | R$ 279,99 |

4. Em cada produto: nome (ex.: "100 diamantes"), descrição, preço em
   reais e **Ativar**. O ID tem que ser **idêntico** ao da tabela —
   uma letra diferente e o pacote não aparece no aplicativo.
5. O preço real é o que for colocado aqui; a tabela é só sugestão.

## 2. Ligar a confirmação do Google Play (para o saldo entrar)

A compra só vira diamante depois que o **servidor** confirma o
comprovante na Google Play Developer API. Sem este passo, a compra
fica como "pendente" e o saldo **não** entra (nunca se credita no escuro).

1. Play Console > **Configurações** > **Acesso à API**.
2. Vincular o projeto Google Cloud do Firebase: **mv-video-d3ed0**.
3. Na lista de contas de serviço, dar acesso à **conta de serviço do
   Firebase** (a que roda as Cloud Functions) com permissão para ver
   e gerir encomendas/recursos financeiros da aplicação.
4. Ativar a **Google Play Android Developer API** no projeto
   mv-video-d3ed0 (Google Cloud Console > APIs e serviços).
5. Publicar as Cloud Functions novas (`functions/index.js`) e as regras
   (`firestore.rules`) — sem publicar as funções, o aplicativo não
   consegue confirmar a compra.

## 3. Como o usuário compra (fluxo)

1. No perfil, tocar em **💎 Diamantes** (ou Carteira > Comprar diamantes).
2. A tela mostra o saldo atual e os pacotes com o preço oficial.
3. Tocar em comprar > pagar pelo **Google Play** (cartão, Pix e outros
   meios da Play Store, conforme a conta do usuário).
4. O aplicativo manda o comprovante para o servidor, o servidor
   confirma no Google Play e credita os diamantes na conta — o saldo
   aparece na tela na hora.
5. Se a compra ficar pendente, o botão **"Confirmar compras pendentes"**
   tenta de novo. Comprar duas vezes por engano não duplica o saldo:
   cada comprovante só credita uma vez.

## 4. Dinheiro: quem recebe o quê

- O cliente paga **para o Google** dentro do aplicativo.
- O Google fica com a taxa da loja (15% até o primeiro US$ 1 milhão
  de faturamento por ano no programa para pequenas empresas, 30%
  depois disso) e repassa o restante ao Marco, no perfil de pagamentos
  do Play Console, aproximadamente a cada 30 dias.
- O aplicativo não guarda cartão, senha de banco nem dados de
  pagamento de ninguém.

## 5. Saque / pagamento aos criadores — próxima etapa (não está na 0.47.6)

O que já existe: quem recebe presente acumula "Diamantes recebidos" e
pode guardar a chave Pix no aparelho.

O que falta para o saque funcionar de verdade:

- Um **provedor de pagamento** no Brasil (ex.: Mercado Pago) com a
  conta do Marco ligada, para pagar os saques por Pix.
- Dados de quem saca: nome completo, CPF, **data de nascimento** e
  chave Pix/conta — é por isso que a data de nascimento ficou guardada
  para esta etapa.
- Regras do saque a definir pelo Marco: valor mínimo, taxa e o prazo
  (hoje o aplicativo fala em saque a cada 15 dias).
- Nenhuma transferência, boleto ou saque é feito pelo aplicativo nem
  por este assistente: o dinheiro só sai pelo provedor/banco, com a
  conta do Marco.

## Arquivos desta versão

- `app/src/main/java/com/mvvideo/app/DiamondBilling.java` — Play Billing.
- `app/src/main/java/com/mvvideo/app/DiamondStore.java` — catálogo,
  carteira e chamadas ao servidor.
- `app/src/main/java/com/mvvideo/app/MainActivity.java` — tela
  "Presentes e diamantes", atalho 💎 no perfil e saldo na Carteira.
- `functions/index.js` — `verifyDiamondPurchase`, `sendDiamondGift`,
  `getDiamondWallet`.
- `firestore.rules` — carteira e compras: leitura só do dono, escrita
  só do servidor.
