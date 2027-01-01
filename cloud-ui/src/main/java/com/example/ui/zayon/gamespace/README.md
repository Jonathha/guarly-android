# Game Space · Interface

| Componente visual | Arquivo |
| --- | --- |
| Tela e controlador existente | [CloudGameSpaceScreen.java](CloudGameSpaceScreen.java) |
| Vinculação das views | [GameSpaceViewBindings.java](GameSpaceViewBindings.java) |
| Apresentação | [GameSpaceScreenPresentation.java](GameSpaceScreenPresentation.java) |
| Animações | [GameSpaceScreenMotion.java](GameSpaceScreenMotion.java) |

Os helpers de apresentação recebem views e dados visuais, sem decidir autorização, cobrança ou executar funções por conta própria. Alterações de layout devem manter os IDs, animações, espaçamentos e estados existentes.

Uma falha ao inflar o layout continua registrada pelo diagnóstico central. Valide a tela real, o ciclo de vida e os estados de espera num Android antes de considerar uma alteração concluída.
