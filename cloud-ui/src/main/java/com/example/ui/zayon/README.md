# Telas Zayon · Home, Perfil e Ajustes

Este diretório concentra controladores e componentes das telas originais.

| Área | Arquivos |
| --- | --- |
| Home | [ZayonHomeScreen.kt](ZayonHomeScreen.kt), [home/presentation](home/presentation/README.md), [home/data](home/data/README.md) |
| Perfil | [ZayonProfileScreen.kt](ZayonProfileScreen.kt), [GuarlyProfileView.kt](GuarlyProfileView.kt), [GuarlyProfileDataFactory.kt](GuarlyProfileDataFactory.kt) |
| Ajustes | [ZayonSettingsScreen.kt](ZayonSettingsScreen.kt) |
| Game Space | [gamespace](gamespace/README.md) |

### Perfil

O controlador reúne os dados da sessão e a factory prepara o modelo visual. A view apresenta informações, diálogos e eventos; um diálogo com dados desatualizados deve ser descartado quando a informação ou sessão muda. Respostas antigas não devem alterar o estado visual de uma nova sessão.

### Ajustes

As preferências e ações existentes permanecem no controlador. A cópia de logs deve respeitar a sanitização do aplicativo e a privacidade do usuário.

### Como revisar

Confira as transições de estado, falhas de leitura, troca de conta, retorno da navegação e descarte de diálogos. Não confunda um teste de fonte com a execução Android.
