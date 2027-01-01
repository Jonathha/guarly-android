# Home · Apresentação

Código visual da Home original, sem duplicação de tela no APK-base.

| Arquivo | Função |
| --- | --- |
| [HomeNativeContent.kt](HomeNativeContent.kt) | Layout, ciclo de vida da view e callbacks atuais |
| [HomeAnimController.kt](HomeAnimController.kt) | Estado das vinculações, animações e limpeza de dados antigos |
| [HomeNativeBindings.kt](HomeNativeBindings.kt) | Liga os dados da conta e jogos às views |
| [HomePresentationModels.kt](HomePresentationModels.kt) | Modelos visuais da conta e biblioteca |
| [HomeWalletView.kt](HomeWalletView.kt) | Dados visualizáveis da carteira |
| [HomeWalletBinding.kt](HomeWalletBinding.kt) | Formatação e validade exibida do plano |

Quando a biblioteca passa a um estado desconhecido, não mantenha cartões ou listeners antigos como se a leitura ainda fosse válida. Os eventos das views retidas devem usar o callback atual.

A leitura de dados fica em [home/data](../data/README.md). O controlador continua em [ZayonHomeScreen.kt](../../ZayonHomeScreen.kt) e o fluxo de abertura em [HomeOpenEffect.kt](../../HomeOpenEffect.kt).

A pasta preserva o pacote Kotlin existente e ainda pertence ao módulo `ui-shell`. Não é uma divisão criptográfica independente. Alterações de aparência devem preservar os recursos e a autorização existentes.
