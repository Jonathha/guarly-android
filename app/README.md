# APK-base · OB

A OB é a parte instalada e assinada do Guarly. Mantém o ciclo de vida Android, os componentes de infraestrutura e os contratos que precisam existir independentemente das telas atualizáveis.

## Pontos de manutenção

| Área | Arquivo |
| --- | --- |
| Inicialização | [MainActivity.kt](src/main/java/com/example/MainActivity.kt) |
| Fluxo da licença | [LicenseGate.kt](src/main/java/com/example/license/LicenseGate.kt), [LicenseClient.kt](src/main/java/com/example/license/LicenseClient.kt) |
| Preparação e atualização | [CloudUpdateCoordinator.kt](src/main/java/com/example/cloud/CloudUpdateCoordinator.kt) |
| Armazenamento local de versões | [CloudStore.kt](src/main/java/com/example/cloud/CloudStore.kt) |
| Host da interface | [CloudUiHost.kt](src/main/java/com/example/cloud/ui/CloudUiHost.kt) |
| Validação pós-KEY | [PostKeySecurity.kt](src/main/java/com/example/cloud/security/PostKeySecurity.kt) |
| Diagnósticos | [AppLogStore.kt](src/main/java/com/example/data/logs/AppLogStore.kt) |

As telas ficam em [cloud-ui](../cloud-ui/README.md). A base não deve ganhar uma cópia funcional da interface somente para contornar problemas de compatibilidade.

## Revisão

Mantenha as fronteiras da autorização, o estado da instalação, permissões, contratos e tratamento de falhas. Cache existente não é prova de acesso concedido. Alterações nos componentes instalados podem exigir outra OB; alterações visuais compatíveis devem ser avaliadas no módulo correspondente.

O registro de [correções locais](../cloud/local-patches.json) e o [registro de módulos](../cloud/modules.json) são as referências da distribuição. Não trate a presença de uma pasta como prova de compatibilidade de artefato.
