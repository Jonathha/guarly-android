# APK-base (OB)

Este projeto contém a parte instalada: inicialização/ativação, segurança da licença, atualização e recuperação, entradas do Android (manifesto, Activities/Service/receivers), sessão e cobrança, persistência e transportes nativos. Os contratos de apresentação estão em `src/main/java/com/example/cloud/ui`; são pontes para a geração compilada baixada, não cópias das telas.

Novas telas, navegação, modais, animações, recursos visuais e lógica de funcionalidades que utilizem APIs já disponíveis devem ser implementados nos projetos `cloud-*`, não neste diretório. Classes nativas com nomes de pacote históricos são mantidas quando o Android/JNI ou o contrato de compatibilidade depende deles; não as renomeie apenas por organização.


A versão original dos slots cadastrados em [cloud/local-patches.json](../cloud/local-patches.json)
também pertence à OB. Correções compatíveis são recebidas pelo coordenador
local após a confirmação da integridade, verificadas e selecionadas no início
de um novo processo. O consumidor usa a biblioteca ou recurso original como
fallback; não sobrescreve o APK. O mecanismo de licença e o trust anchor
continuam instalados. O canal local pré-KEY não entrega o módulo protegido
`ui-shell`.
