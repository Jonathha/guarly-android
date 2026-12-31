# Home — apresentação original

Esta pasta organiza somente o código visual e a leitura/apresentação dos dados da Home original, sem duplicar a tela no APK-base.

| Arquivo | Responsabilidade |
| --- | --- |
| `HomeNativeContent.kt` | Renderização do layout original e ciclo de vida da view. |
| `HomeAnimController.kt` | Estado de vinculação e animações dos elementos visuais. |
| `HomeNativeBindings.kt` | Vinculação das informações da conta e dos jogos às views. |
| `HomeDataReads.kt` | Leituras locais assíncronas da biblioteca e da conta, respeitando o acesso vigente. |
| `HomeLocalRead.kt` | Estado de leitura, falhas temporárias e início de vinculação. |
| `HomeWalletBinding.kt` | Apresentação dos créditos e validade do plano confirmado. |

Os arquivos mantêm o pacote Kotlin `com.example.ui.zayon` para preservar os nomes compilados. A movimentação é somente de fonte: não cria um novo artefato nem uma nova chave.

- O controlador e a navegação da Home permanecem em [ZayonHomeScreen.kt](../../ZayonHomeScreen.kt), com o fluxo de abertura em [HomeOpenEffect.kt](../../HomeOpenEffect.kt).
- Os widgets existentes permanecem em suas pastas originais. O XML original fica em [fragment_home.xml](../../../../../../../cloudResources/res/layout/fragment_home.xml).
- Os componentes de KEY, integridade, sessão e atualização continuam na OB e no contrato existente; motores nativos continuam em `cloud-native/`.
- A interface ainda faz parte do módulo compilado `ui-shell`, conforme `cloud/modules.json`. Não confundir esta separação física do código com autorização independente ou criptografia em dois grupos.

Para alterações de aparência da Home, usar esta pasta e os recursos existentes. Não mover ações executáveis para o renderizador, duplicar telas ou alterar os limites de autorização.
