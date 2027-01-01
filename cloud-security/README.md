# Integridade de artefatos próprios

Este projeto contém componentes de verificação de integridade vinculados à arquitetura do Guarly. Seu registro é mantido em [cloud/modules.json](../cloud/modules.json) e a configuração de build em [build.gradle.kts](build.gradle.kts).

A verificação pertence ao sistema de confiança do aplicativo, não à camada visual. A presença de um cache ou arquivo não substitui autorização. Falhas técnicas, arquivos reparáveis e rejeição confirmada devem ser distinguidos.

Para manutenção, conserve as fronteiras existentes, valide alterações com dados de teste e evite publicar segredos, provas assinadas, identificadores reais ou detalhes de ambientes de produção.
