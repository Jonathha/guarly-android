# Home · Dados

| Arquivo | Função |
| --- | --- |
| [HomeDataReads.kt](HomeDataReads.kt) | Leitura da biblioteca e conta, com tratamento das falhas de leitura |
| [HomeWalletAdapter.kt](HomeWalletAdapter.kt) | Conversão da carteira em modelo de apresentação |

Os dados passam para [home/presentation](../presentation/README.md) sem transformar a view em cliente de rede, cobrança ou autorização. Mantenha estados neutros quando faltarem informações e não mostre dados antigos como se pertencessem à sessão atual.

A responsabilidade de abertura permanece em [ZayonHomeScreen.kt](../../ZayonHomeScreen.kt). Não registre dados pessoais ou chaves em mensagens de diagnóstico.
