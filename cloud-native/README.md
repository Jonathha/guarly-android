# Integrações nativas

Este diretório contém dependências de plataforma mantidas separadamente da apresentação do aplicativo. O [registro de módulos](../cloud/modules.json) e a configuração de [build](build.gradle.kts) são a referência do conteúdo atual.

A separação de arquivos não confirma suporte em todos os dispositivos. Preserve as interfaces existentes, a autorização e as permissões do Android. Não adicione operações nativas somente para contornar uma limitação de UI, nem declare comportamento de uma biblioteca sem evidência verificável.

Para alterações exclusivamente visuais, use [cloud-ui](../cloud-ui/README.md).
