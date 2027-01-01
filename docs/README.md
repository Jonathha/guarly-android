# Guia de manutenção · Guarly

> Ponto de partida para uma pessoa ou um agente que vai trabalhar no projeto.

## 1. Localize o consumidor real

| Tipo de mudança | Guia de referência |
| --- | --- |
| Home, navegação, Perfil ou Game Lab | [Interface](../cloud-ui/README.md) |
| Estado de entrada, licença e recuperação | [APK-base](../app/README.md) |
| Compatibilidade e atualização | [Nuvem](../cloud/README.md) |
| Dependências de plataforma | [Integrações nativas](../cloud-native/README.md) |
| Validação de arquivos próprios | [Integridade](../cloud-security/README.md) |
| Verificação de alterações | [Testes e CI](../tools/ci/README.md) |

## 2. Antes de editar

1. Confira a revisão atual e [AGENTS.md](../AGENTS.md).
2. Leia o README da pasta e o fluxo que realmente consome o componente.
3. Identifique se o arquivo pertence à OB ou ao módulo atualizável; não presuma isso pelo nome.
4. Preserve a interface existente, os contratos de autorização e a compatibilidade.
5. Faça alterações pequenas e verificáveis, sem arquivos duplicados ou funções sem chamada.

## 3. Estado real da arquitetura

A revisão `159451c` organiza o código da Home, navegação, perfil e outros componentes visuais. O registro de distribuição continua usando `ui-shell`, `native-features` e `security-engine`. A separação de diretórios da apresentação e dos dados não é um novo protocolo de autorização. Os dois pacotes criptografados independentes não estão integrados nessa revisão.

## 4. Como comprovar uma correção

- Teste de fonte: prova uma regra estrutural, não uma interação no Android.
- Teste JVM: prova o comportamento isolado testado.
- Compilação: prova que aquela revisão produz o artefato correspondente.
- Emulador ou aparelho: verifica navegação, renderização e ciclo de vida.
- Integração autorizada: verifica comunicação real, compatibilidade e estados de sessão.

Registre o comando, revisão, resultado e o que não foi verificado. Nunca exponha chaves, credenciais, dados de usuários ou logs integrais de produção no GitHub.

## 5. Repositório do painel

As responsabilidades comerciais e administrativas são mantidas em outro repositório. Mudanças entre projetos exigem revisão dos dois contratos, sem presumir que um commit Android alterou o servidor.
