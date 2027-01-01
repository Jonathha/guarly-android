# Apresentação principal

[MainVisualRoutes.kt](MainVisualRoutes.kt) organiza o layout das rotas existentes. Recebe a aba atual, o estado do seletor, o contexto de recursos e os callbacks de navegação.

| Responsabilidade | Arquivo |
| --- | --- |
| Layout, visibilidade das abas e transições | [MainVisualRoutes.kt](MainVisualRoutes.kt) |
| Orquestração das telas e ações | [CloudMainApp.kt](../../CloudMainApp.kt) |
| Barra de navegação | [GuarlyNavigation.kt](../../ui/navigation/GuarlyNavigation.kt) |

A Home é mantida durante troca de abas para preservar seu estado de apresentação. Uma mudança nesta pasta não deve introduzir outro controlador de licença, conteúdo protegido antecipado ou uma tela alternativa. Teste retorno de Perfil, navegação, visibilidade do seletor e rolagem em execução.
