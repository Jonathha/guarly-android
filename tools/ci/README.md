# Testes e manutenção

## Testes de fronteira da apresentação

| Teste | Escopo |
| --- | --- |
| [Home](tests/test_home_presentation_boundary.py) | Estrutura dos renderizadores, dados e callbacks |
| [Rotas](tests/test_main_visual_route_boundary.py) | Navegação, recursos e campos de apresentação |
| [Game Space](tests/test_gamespace_presentation_boundary.py) | Vinculação de views e manutenção dos diagnósticos |
| [Perfil](tests/test_profile_presentation_boundary.py) | Separação de visual, modelo e estado da sessão |

~~~bash
python3 -m unittest discover -s tools/ci/tests -p 'test_*boundary.py'
~~~

Também existem testes de unidade nos projetos Android. Execute os testes adequados à alteração e confira a revisão exata. Um teste textual não prova a compilação Android, a renderização ou o comportamento do dispositivo.

Em qualquer mudança de build, preserve os contratos de compatibilidade e valide com materiais de teste. Não publique APKs, módulos ou credenciais ao testar uma alteração de documentação.
