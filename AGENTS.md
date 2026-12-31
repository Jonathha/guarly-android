# Guarly: código instalado e conteúdo baixável

Este projeto usa duas áreas com responsabilidades diferentes.

- `app/`: o APK-base (OB). Contém somente o bootstrap e os componentes que realmente precisam ficar instalados: ativação e validação da KEY, integridade, atualizador e recuperação, componentes declarados no manifesto, serviços do Android, permissões, transportes Shizuku/ADB/root e interfaces JNI, persistência e autorizações/debitos assinados. Interfaces estáveis com módulos também ficam aqui.
- `cloud-*/`: os módulos compilados protegidos que o aplicativo recebe somente após a KEY e autorização do servidor. Por padrão, coloque aqui a implementação executável das funcionalidades (não apenas políticas ou UI), telas, botões, navegação, estado de interface, animações, modais, configurações, recursos visuais, algoritmos e bibliotecas de motores próprios, inclusive código nativo por ABI. Não adicionar uma segunda implementação funcional no APK-base.
- `cloud-ui/src/main/java/com/example/ui/`: interfaces pós-KEY, incluindo Home, Perfil, Game Lab, Ajustes, Game Space, painel flutuante e sensibilidade. O catálogo executável fica nesta área e em outros módulos protegidos registrados; recursos em `cloud-ui/src/main/cloudResources/res/`. `cloud-ui/src/main/cloudAssets/` guarda configurações e dados da geração.
- `cloud-native/`: módulos de bibliotecas de funcionalidades pós-KEY. Arquivos nativos distribuíveis devem integrar o artefato verificado e conter apenas as ABIs que a compilação realmente suporta. Não empacotar uma cópia de motor protegido no APK-base.
- Antes da KEY, use os slots de atualização local registrados em `cloud/local-patches.json` para apresentações e componentes compatíveis que o bootstrap tenha um consumidor explícito. Esses slots não concedem acesso a motores protegidos nem substituem a raiz de confiança que verifica os próprios artefatos. O slot `integrity-signals` é um catálogo de observações complementares assinado: mantém os 11 marcadores originais imutáveis e pode acrescentar sinais à política `allowRoot` que já existe no servidor, sem criar outra regra. A primeira verificação sempre usa a raiz e os marcadores instalados; o complemento é selecionado só após a confirmação de integridade.
- `cloud/modules.json`: registro de módulos protegidos pela KEY, dependências, fontes e tarefas de compilação. O painel/Worker usa esse contrato para comparar e publicar versões. O fluxo de OB continua sendo o meio de atualizar a infraestrutura instalada.
- `cloud/local-patches.json`: slots locais com implementação original na OB e correção compatível baixável (native-so por ABI ou dados usados por consumidor explícito). Não inclua código de autorização, integridade, carregador, serviços privilegiados ou módulos protegidos neste canal. Não sobrescreva APK nem código carregado no processo.
- Bibliotecas de runtime compartilhadas (por exemplo AndroidX e Kotlin) podem ficar instaladas quando a base ou o contrato necessitam delas; os módulos as reutilizam, sem empacotar outra cópia. Tamanho do APK sozinho não comprova a separação: examine as definições reais de classes e recursos do projeto.

## Localizar a Home original

- Apresentação, animações e leitura dos dados: [cloud-ui/src/main/java/com/example/ui/zayon/home/presentation/](cloud-ui/src/main/java/com/example/ui/zayon/home/presentation/README.md).
- Navegação e orquestração de ações: `cloud-ui/src/main/java/com/example/ui/zayon/ZayonHomeScreen.kt` e `HomeOpenEffect.kt`. Não misturar essas decisões com o renderizador.
- A pasta de apresentação é uma organização de código-fonte dentro de `ui-shell`, não um artefato adicional. A autoridade do empacotamento, da autorização e da integridade continua sendo o contrato existente em `cloud/modules.json`.

## Como alterar ou adicionar uma tela

Trabalhe no módulo baixável correspondente. A navegação de uma nova tela também pertence ao módulo (não ao bootstrap). Use contratos e primitivas instaladas para operações do Android que precisam de permissões, serviços, armazenamento ou autorização. A orquestração de recursos e a implementação de suas decisões/ações de produto pertencem ao módulo protegido; a infraestrutura instalada não deve executar a funcionalidade inteira sem o módulo. Não faça a tela solicitar/baixar sua própria atualização: o coordenador central baixa, valida e ativa a geração inteira.

No módulo principal, coloque código em cloud-ui/src/main/java, layouts e recursos
Android em cloud-ui/src/main/cloudResources/res, e dados declarativos em
cloud-ui/src/main/cloudAssets. Use com.example.guarly.cloud.resources.R para os
recursos do módulo. Ao criar Views/Dialogs, utilize CloudResources.wrap para
obter o contexto da geração; mantenha a Activity original para operações do
Android. Compose mantém o contexto do runtime instalado e usa cloudContext,
cloudColorResource e cloudStringResource para recursos próprios da Nuvem.
Não adicione os IDs de uma nova tela ao R da OB. Fontes próprias de um módulo
também devem ser carregadas a partir do contexto de recursos baixado.

Valores padrão e parâmetros de funcionalidades compatíveis pertencem a
`cloud-ui/src/main/cloudAssets/guarly-cloud/`. O arquivo
`game-space-defaults.json` fornece o preset gráfico e a sensibilidade inicial
do Game Space: resolução/FPS iniciais e saturação/cor no reset explícito do
perfil. Os padrões são lidos da mesma geração verificada das telas, não
sobrescrevem preferências do usuário e não ativam recursos por conta própria.
Os sentinelas de estado desativado, a validação das capacidades e os limites
do motor permanecem na OB.
A transformação das políticas de início/reinício, preset gráfico, FPS e métricas do
Game Space usa interfaces tipadas da OB com implementação na Nuvem protegida.
Corrija a funcionalidade e a decisão compatíveis no módulo; não duplique autorização, capacidade real, coleta do Android, entrada de serviços, persistência ou recuperação. A base fornece a primitiva necessária ao SO, não uma implementação de produto paralela. Preserve restauração de efeitos já aplicados mesmo quando a KEY expira, o módulo se perde ou o aplicativo é encerrado. Consulte a fronteira em `cloud/README.md`.
O catálogo de jogos e sua classificação/ordenação/ícones também ficam em
cloud-ui; a coleta factual permanece em PlaytimeCollector. Não trate dados
ausentes de telemetria ou tempo como zero e não use RAM/frequência como
substitutos de GPU/carga CPU.

O slot local `startup-presentation` contém somente parâmetros visuais tipados.
Edite o asset JSON para ajustes compatíveis das apresentações locais já
consumidoras; alterar o parser/schema, o consumidor ou o diagnóstico de
integridade requer revisão do host. Não use este canal para baixar motores protegidos antes da KEY. Qualquer novo componente pré-KEY precisa de consumidor explícito, autenticação da revisão, compatibilidade e recuperação; a chave pública/verificação raiz não depende do artefato a ser autenticado.

A formatação e as traduções do tempo de jogo ficam em cloud-ui; a consulta
ao UsageStats e o cálculo do tempo real permanecem no APK-base.

Para correções nativas locais consulte o registro de slots; preserve JNI/exportações, ABI, dependências, consumidor, assinatura e identidade da OB. Para bibliotecas de funcionalidades pós-KEY, use o catálogo de módulos protegidos; selecione o ABI real, valide o artefato assinado e a biblioteca, e carregue a mesma geração no processo autorizado. Não invente suporte de hardware, não faça fallback para um motor protegido embutido nem troque bibliotecas já carregadas no processo. Se a mudança realmente precisar de uma API nativa nova, declaração no AndroidManifest, biblioteca JNI não registrada ou incompatível, esquema persistente incompatível ou outro componente instalado, explique a dependência concreta e faça somente a mudança necessária na base. Uma nova OB é necessária nesse caso, não para mudanças compatíveis dos módulos.

## Revisão

Confirme o fluxo com os arquivos reais e preserve as funções e a experiência existente. Inspecione o APK e os artefatos dos módulos compilados: a implementação de uma tela ou função baixável não pode aparecer duplicada no APK. Reutilize a mesma geração verificada do início ao fim, sem trocar código enquanto uma função estiver em execução. Teste a navegação e as funções efetivas, incluindo a instalação inicial e a atualização de um módulo com o mesmo APK-base. Diferencie testes locais, simulados e em dispositivo real.

## Oitava etapa: integridade de artefatos próprios

- `cloud-security/` contém o verificador Rust separado, compilado e empacotado como `security-engine` (native-zip nas quatro ABIs). Sua implementação não é incluída no APK-base; somente o contrato JNI e a raiz de confiança permanecem instalados.
- Para a OB atual, o CI gera o catálogo de entradas do APK oficial assinado com tamanho e SHA-256 por arquivo. O catálogo JSON canônico é um objeto privado imutável no R2; o descritor `apkCatalog` é autenticado no manifesto assinado. Atualizações legítimas das telas e módulos recebem seus próprios hashes, sem alterar esse catálogo da OB.
- Após a KEY, o coordenador autentica e baixa o catálogo e o motor antes da instalação inicial dos módulos de produto; a interface mostra “Validação final”. Antes de ativar a geração completa, verifica novamente os artefatos assinados. O código pode ser atualizado na nuvem com uma geração compatível; uma biblioteca JNI já carregada só é substituída no próximo processo.
- A biblioteca verifica somente o APK e os objetos do próprio aplicativo fornecidos pelo host. Corrupção confirmada ou falha técnica impedem a ativação do candidato; não constituem, por si, prova de fraude, banimento ou autorização para excluir dados do usuário. Nenhum mecanismo de inspeção de outros aplicativos é parte desse módulo.
- Preserve o fluxo pré-KEY, as permissões, a recuperação de revisões, e a validação de licenças e créditos existentes. A validação de integridade não substitui a autorização do servidor, e não é prova remota de que um cliente arbitrário executou código confiável.

## Chave de criptografia da distribuição protegida

- A chave mestra permanente da versão 1 (`FF_CLOUD_ENCRYPTION_KEY`) deve conter 32 bytes aleatórios codificados em Base64 canônico, provisionados exclusivamente como Secret do repositório GitHub Actions/ambiente `ff-release` e do Worker responsável. Nunca colocar seu valor em arquivo Git, variável de build do APK, logs, artefatos nem Biblioteca do ChatGPT.
- Não remover, regenerar nem rotacionar essa chave no mesmo identificador: objetos imutáveis `.enc1` e caches autorizados dependem dela. Uma migração futura exige novo versionamento da criptografia, cópia segura separada do segredo, recuperação testada, compatibilidade de OB e autorização explícita. A chave não é recriada em cada compilação e não deve ser passada ao Gradle nem ao processo AWS CLI.
- O CI confere e autentica os módulos pós-KEY antes de enviá-los ao R2, preserva SHA e tamanho do conteúdo original no manifesto assinado e verifica o conteúdo lido de volta. Não reusar mídia plana como substituta de um descritor `encrypted: 1` nem publicar objetos não autenticados. O catálogo de integridade do APK e os dados de apresentação continuam no fluxo assinado existente, sem misturar a raiz de confiança e a chave mestra com os módulos protegidos.
