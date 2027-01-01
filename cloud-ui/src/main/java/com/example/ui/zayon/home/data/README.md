# Home — leitura de dados da apresentação

- `HomeDataReads.kt`: lê a biblioteca e a conta no fluxo já existente, conservando as decisões de acesso previamente validadas.
- `HomeWalletAdapter.kt`: converte a resposta da carteira num modelo que contém apenas os campos que a interface original exibe.

Não são um caminho de autorização, não efetuam cobrança e não carregam módulos por conta própria. A interface recebe o modelo visual; a verificação e o acesso à carteira continuam no fluxo existente.
