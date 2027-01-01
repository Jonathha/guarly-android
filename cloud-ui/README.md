# Interface e controladores · cloud-ui

Este projeto contém as telas reais do Guarly. A apresentação recebe dados e eventos dos controladores existentes; ela não é uma segunda implementação no APK-base.

## Onde está cada parte

| Componente | Local |
| --- | --- |
| Composição e entrada | [CloudMainApp.kt](src/main/java/com/example/CloudMainApp.kt) |
| Layout de navegação | [main/presentation](src/main/java/com/example/main/presentation/README.md) |
| Barra de navegação | [ui/navigation](src/main/java/com/example/ui/navigation/README.md) |
| Home | [home/presentation](src/main/java/com/example/ui/zayon/home/presentation/README.md) |
| Leitura e adaptação de dados | [home/data](src/main/java/com/example/ui/zayon/home/data/README.md) |
| Perfil e Ajustes | [ui/zayon](src/main/java/com/example/ui/zayon/README.md) |
| Game Space | [gamespace](src/main/java/com/example/ui/zayon/gamespace/README.md) |
| Game Lab | [gamelab](src/main/java/com/example/ui/gamelab/README.md) |
| Recursos visuais | [src/main/cloudResources/res](src/main/cloudResources/res/) |

## Separação de responsabilidades

- A apresentação desenha a UI, atualiza os componentes e entrega eventos ao controlador.
- As leituras locais e conversões de modelos ficam separadas das views.
- O controlador mantém a navegação e as decisões de ação já existentes.
- Os recursos usam o contexto do módulo em execução, respeitando a versão instalada.

O módulo compilado atual continua sendo `ui-shell`, conforme o [registro](../cloud/modules.json). A organização de código não cria um artefato distribuível nem altera as regras de acesso.

## Manutenção

Preserve IDs de recursos, layout visual, callbacks atuais e contratos de host. Valide estado indefinido, atualização de dados, navegação e descarte de views, incluindo troca de sessão. Para os critérios de teste, veja [tools/ci](../tools/ci/README.md).
