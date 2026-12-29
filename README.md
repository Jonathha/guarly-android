# Guarly — Android (FF Game Optimizer)

Aplicativo Android com ativação por KEY, biblioteca de jogos, Game Space, Game Lab, ajustes, perfil e painel flutuante. O projeto utiliza uma arquitetura modular: a **OB** é a base Android instalada e assinada; as interfaces e a implementação executável das funcionalidades compatíveis são distribuídas por uma **Nuvem protegida**, por meio do Worker e do Cloudflare R2 privado.

O painel, as APIs e o serviço de distribuição pertencem ao projeto [let-keys-panel](https://github.com/Jonathha/let-keys-panel). Este repositório contém o aplicativo, seus módulos baixáveis, o contrato de compatibilidade e as ferramentas de compilação e validação.

## 1. Organização do projeto

| Caminho | Responsabilidade |
| --- | --- |
| [app/](app/README.md) | APK-base: inicialização, ativação, integridade, autorização, atualização, recuperação, entradas Android, serviços, permissões, persistência e contratos com os módulos. |
| [cloud-ui/](cloud-ui/README.md) | Código real das telas, navegação, modais, recursos, parâmetros, decisões e implementação executável das funcionalidades compatíveis. |
| [cloud-native/](cloud-native/) | Compilação dos motores nativos de funcionalidades pós-KEY, empacotados por ABI. |
| [cloud-security/](cloud-security/) | Verificador Rust de integridade de artefatos próprios, distribuído separadamente após a KEY. |
| [cloud/modules.json](cloud/modules.json) | Registro dos módulos protegidos: projetos, fontes, artefatos, dependências, ABI e tarefas Gradle. |
| [cloud/local-patches.json](cloud/local-patches.json) | Registro dos componentes instalados que aceitam correção assinada compatível, inclusive antes da KEY. |
| [cloud/live-presentation.json](cloud/live-presentation.json) | Rótulos de apresentação compatíveis com o contrato visual em execução. |
| [cloud/README.md](cloud/README.md) | Contrato da Nuvem, fronteira por componente, publicação e exemplos de validação. |
| [tools/ci/](tools/ci/) | Compilação/publicação por revisão, catálogo de artefatos, compatibilidade e auditoria do APK/módulos. |
| [AGENTS.md](AGENTS.md) | Regras de desenvolvimento para preservar a separação OB/Nuvem e evitar implementações duplicadas. |

`settings.gradle.kts` inclui o projeto `app` e os projetos Nuvem declarados no registro. Um diretório novo, isoladamente, não é um módulo distribuível.

## 2. Arquitetura: a fronteira entre a OB e a Nuvem

### APK-base

A base fornece a infraestrutura confiável e os contratos que precisam existir antes de qualquer código baixado:

- Inicialização Android, tela de KEY, política de atualização obrigatória e acesso comercial.
- Verificação da instalação, validação da autorização assinada e carregamento autenticado.
- Manifesto, Activities, Services, permissões, contratos JVM/JNI, transportes Shizuku/ADB/root, persistência e operações Android.
- Sessão, autorização e cobrança do Game Space, cancelamento seguro e recuperação de alterações já aplicadas.
- Runtime compartilhado usado pelos módulos, incluindo as bibliotecas AndroidX/Kotlin necessárias.

Uma classe instalada pode ser apenas uma ponte de autorização, transporte ou restauração, e não uma implementação completa da funcionalidade. O tamanho do APK não demonstra por si só se a separação foi cumprida; a inspeção das classes, recursos e bibliotecas efetivamente compilados é indispensável.

### Módulos protegidos

| Módulo | Formato e conteúdo | Artefato gerado |
| --- | --- | --- |
| `ui-shell` | JAR com DEX, interface, lógica executável compatível, parâmetros e recursos Android compilados. Depende dos dois módulos nativos abaixo. | `cloud-ui/build/outputs/cloud/ui-shell.jar` |
| `native-features` | ZIP com motores de funcionalidades. O motor de toque é compilado nas quatro ABIs previstas; `libzycore.so` e `libspake2.so` são distribuições ARM64. Depende de `security-engine`. | `cloud-native/build/outputs/cloud/native-features.zip` |
| `security-engine` | ZIP independente com `libguarly_security.so`, verificador Rust dos artefatos próprios do aplicativo, nas quatro ABIs previstas. | `cloud-security/build/outputs/cloud/security-engine.zip` |

A API mínima declarada no registro é 24. A existência de uma ABI no pacote não garante suporte de uma função em todos os dispositivos; a execução depende das bibliotecas e capacidades reais.

O conjunto essencial vem do manifesto assinado da revisão. As telas e seus recursos não são enviados como Java/XML bruto, nem possuem uma segunda implementação funcional na OB. O JAR contém recursos AAPT2 no namespace próprio da Nuvem; bibliotecas nativas são carregadas de uma geração autenticada, sem fallback para motores protegidos embutidos no APK.

## 3. Fluxo de entrada e autorização

### Antes da KEY

1. [MainActivity.kt](app/src/main/java/com/example/MainActivity.kt) inicia o bootstrap Android.
2. [IntegrityGuard.kt](app/src/main/java/com/example/security/IntegrityGuard.kt) e os componentes de confiança instalados avaliam a integridade da instalação.
3. [AppUpdateClient.kt](app/src/main/java/com/example/license/AppUpdateClient.kt) avalia o acesso local (presença da KEY salva e integridade); a política de versão online utiliza [RequiredUpdate.kt](app/src/main/java/com/example/license/RequiredUpdate.kt) no fluxo da LicenseGate.
4. [LicenseGate.kt](app/src/main/java/com/example/license/LicenseGate.kt) apresenta a ativação, controla o estado da autorização e trata indisponibilidade, expiração, atualização obrigatória e acesso comercial.
5. [RustKeyUi.kt](app/src/main/java/com/example/license/RustKeyUi.kt) é a integração Android com a apresentação Rust da KEY (`app/src/main/rust/key_ui/`). O canal de correções locais só pode atualizar os slots previstos na OB.

A presença de arquivos em cache não concede autorização. Uma autorização de outra instalação, sessão vencida ou revisão incompatível não libera os módulos protegidos.

### Depois da KEY

1. [LicenseClient.kt](app/src/main/java/com/example/license/LicenseClient.kt) comunica com o Worker para obter e verificar a autorização da KEY e da identidade do dispositivo. [LicenseStorage.kt](app/src/main/java/com/example/license/LicenseStorage.kt) mantém o estado local vinculado à sessão; o acesso comercial assinado também precisa estar vigente.
2. [CloudUpdateCoordinator.kt](app/src/main/java/com/example/cloud/CloudUpdateCoordinator.kt) recebe a oferta da Nuvem, valida o manifesto e determina o que pode ser reutilizado ou precisa de download.
3. A etapa **Validação final** utiliza [PostKeySecurity.kt](app/src/main/java/com/example/cloud/security/PostKeySecurity.kt), o catálogo autenticado do APK oficial e o verificador Rust `security-engine`. A validação local e a confirmação do servidor precedem a preparação de módulos de produto. Na primeira instalação, os arquivos necessários e a geração completa precisam ser verificados; numa abertura com cache completo, a apresentação de entrada é neutra enquanto os controles obrigatórios continuam em execução.
4. [CloudStore.kt](app/src/main/java/com/example/cloud/CloudStore.kt) guarda objetos verificados, transferências parciais e revisões completas. Conteúdo incompleto ou incompatível não substitui a geração válida.
5. [CloudUiHost.kt](app/src/main/java/com/example/cloud/ui/CloudUiHost.kt) conecta a geração verificada ao runtime e às interfaces Android. A implementação inicial das telas é [RealCloudUiEntry.kt](cloud-ui/src/main/java/com/example/cloud/features/RealCloudUiEntry.kt).
6. Durante uma sessão vigente, as renovações e reavaliações são realizadas em segundo plano. Uma recusa definitiva, expiração ou integridade não confirmada continua impedindo o acesso protegido; uma falha técnica de uma nova atualização não equivale, por si, a revogação da licença ou fraude.

A validação dos artefatos próprios não é prova remota absoluta de execução confiável e não substitui as decisões do servidor. Nenhum módulo baixado pode conceder a licença por conta própria.

## 4. Onde alterar cada tela e funcionalidade

No `cloud-ui`, o código vive em `src/main/java`, os layouts, fontes e recursos Android em `src/main/cloudResources/res`, e os dados declarativos em `src/main/cloudAssets/guarly-cloud`. Utilize o contexto de recursos da geração, conforme o contrato do [cloud-ui](cloud-ui/README.md), não IDs novos no `R` da OB.

### Navegação e apresentação

| Tela/fluxo | Arquivos de referência no módulo pós-KEY |
| --- | --- |
| Entrada da interface / composição | [RealCloudUiEntry.kt](cloud-ui/src/main/java/com/example/cloud/features/RealCloudUiEntry.kt), [CloudMainApp.kt](cloud-ui/src/main/java/com/example/CloudMainApp.kt) |
| Estados e destinos de navegação | [NavigationState.kt](cloud-ui/src/main/java/com/example/ui/navigation/NavigationState.kt), [GuarlyNavigation.kt](cloud-ui/src/main/java/com/example/ui/navigation/GuarlyNavigation.kt), [MainNavBase.kt](cloud-ui/src/main/java/com/example/ui/viewmodel/MainNavBase.kt) |
| Home e biblioteca de jogos | [ZayonHomeScreen.kt](cloud-ui/src/main/java/com/example/ui/zayon/ZayonHomeScreen.kt) |
| Game Lab e teste de toque | [GameLabScreen.kt](cloud-ui/src/main/java/com/example/ui/gamelab/GameLabScreen.kt), [TouchTestController.java](cloud-ui/src/main/java/com/zayon/optimize/ui/gamelab/TouchTestController.java) |
| Perfil e ajustes | [ZayonProfileScreen.kt](cloud-ui/src/main/java/com/example/ui/zayon/ZayonProfileScreen.kt), [ZayonSettingsScreen.kt](cloud-ui/src/main/java/com/example/ui/zayon/ZayonSettingsScreen.kt) |
| Game Space | [RealCloudGameSpaceEntry.java](cloud-ui/src/main/java/com/example/cloud/features/RealCloudGameSpaceEntry.java), [CloudGameSpaceScreen.java](cloud-ui/src/main/java/com/example/ui/zayon/gamespace/CloudGameSpaceScreen.java) |
| Painel flutuante | [RealCloudOverlayEntry.java](cloud-ui/src/main/java/com/example/cloud/features/RealCloudOverlayEntry.java), [OverlayPanelController.java](cloud-ui/src/main/java/com/example/ui/zayon/OverlayPanelController.java) |
| Sensibilidade | [TouchSensitivityPanelView.java](cloud-ui/src/main/java/com/example/ui/zayon/TouchSensitivityPanelView.java), [RealCloudGameEffects.java](cloud-ui/src/main/java/com/example/cloud/features/RealCloudGameEffects.java) |
| Carteira | [RealCloudWalletEntry.kt](cloud-ui/src/main/java/com/example/cloud/features/RealCloudWalletEntry.kt) |
| Estados de logs e diagnósticos | [LogsViewModel.kt](cloud-ui/src/main/java/com/example/ui/viewmodel/LogsViewModel.kt) e telas relacionadas |

`AppScreen` representa destinos do módulo, não rotas HTTP; a barra principal apresenta Home, Perfil e Game Lab. Nomes de classes e pacotes históricos podem fazer parte do contrato Android/JNI ou da compilação e não devem ser renomeados apenas para reorganizar arquivos.

### Game Space, efeitos e sensibilidade

O Game Space utiliza os contratos instalados em `app/src/main/java/com/example/cloud/ui/` e a implementação em `cloud-ui/src/main/java/com/example/cloud/features/`. A classe [RealCloudGameEffects.java](cloud-ui/src/main/java/com/example/cloud/features/RealCloudGameEffects.java) é uma referência central para orquestração de efeitos, gráficos, sensibilidade, resolução e ajustes compatíveis. O contrato instalado [CloudGameEffects.java](app/src/main/java/com/example/ui/zayon/CloudGameEffects.java) conecta a geração autorizada às primitivas Android. As políticas de produto recentemente separadas incluem [CloudGraphicsPolicy.java](cloud-ui/src/main/java/com/example/cloud/features/CloudGraphicsPolicy.java), para decisões e capacidades gráficas/controle de textura, e [CloudNetworkPolicy.java](cloud-ui/src/main/java/com/example/cloud/features/CloudNetworkPolicy.java), para seleção de ajustes de rede e confirmação do estado correspondente. As capacidades e a autorização continuam baseadas em fatos verificados, não em uma indicação visual.

| Na Nuvem | Na OB |
| --- | --- |
| Modais, decisões de início/reinício, configuração visual, presets e seus algoritmos, seleção do perfil e execução compatível. | [GameSpaceActivity.java](app/src/main/java/com/example/ui/zayon/gamespace/GameSpaceActivity.java), [GameSpaceSession.kt](app/src/main/java/com/example/license/GameSpaceSession.kt), [GameSpaceBilling.kt](app/src/main/java/com/example/license/GameSpaceBilling.kt): entrada Android, sessão, cobrança/autorização e contratos. |
| Cálculos de FPS e métricas, classificação/exibição de jogos, orquestração de ajustes de gráficos, rede, RAM, bateria, notificações e toque. | Primitivas Android, amostragem factual, persistência, capacidade real do dispositivo, cancelamento e restauração; [PlaytimeCollector.kt](app/src/main/java/com/example/data/games/PlaytimeCollector.kt) é a coleta factual de tempo de uso. |
| Painel flutuante, interface e parâmetros de sensibilidade, motor nativo pós-KEY. | [OverlayService.java](app/src/main/java/com/zayon/optimize/overlay/OverlayService.java), [ManualTouchGate.java](app/src/main/java/com/example/ui/zayon/touch/ManualTouchGate.java) e contratos do serviço privilegiado: permissões, ciclo de vida e encerramento seguro. |

A sensibilidade possui o motor em `cloud-native/src/main/cpp/guarly_touch/`; os controles são da interface protegida. A infraestrutura instalada verifica se a atuação é realmente suportada e autorizada e interrompe o recurso de forma segura quando as condições deixam de ser válidas. Shizuku/ADB/root são meios de acesso a operações do Android, não garantias de suporte do hardware. Não se deve simular um resultado de sucesso quando o dispositivo não permite a função.

Os padrões compatíveis do Game Space estão em [game-space-defaults.json](cloud-ui/src/main/cloudAssets/guarly-cloud/game-space-defaults.json). Eles não sobrescrevem automaticamente preferências existentes nem ativam efeitos sem escolha do usuário. As primitivas e a [recuperação de efeitos](app/src/main/java/com/example/ui/zayon/EffectRecovery.java) ficam disponíveis independentemente dos módulos, para restaurar estados previamente aplicados. A recuperação de comandos gráficos legados opacos após perda da KEY ou fim do processo ainda exige comprovação; consulte os limites em [cloud/README.md](cloud/README.md#fronteira-do-game-space).

## 5. Atualizações: três caminhos diferentes

### Correção local da infraestrutura existente

O registro [local-patches.json](cloud/local-patches.json) contém slots expressamente previstos na base:

- `key-ui`: apresentação Rust da KEY, por ABI, preservando o contrato instalado.
- `update-heading-font` e `update-body-font`: fontes locais da atualização obrigatória.
- `startup-presentation`: parâmetros visuais tipados de inicialização, atualização, sessão, conexão e acesso comercial.
- `integrity-signals`: catálogo complementar autorizado de observações, que não substitui nem reduz a raiz de confiança instalada ou cria nova política.

O [BasePatchCoordinator.kt](app/src/main/java/com/example/basepatch/BasePatchCoordinator.kt) trata as correções locais após a verificação de integridade. A base continua contendo a versão original; correções são verificadas e selecionadas para o próximo processo. Esse canal pré-KEY não distribui Home, Game Space nem motores protegidos, não modifica o APK e não altera a autorização.

### Nuvem pós-KEY: módulos e apresentação

O [CloudManifest.kt](app/src/main/java/com/example/cloud/CloudManifest.kt) representa a revisão assinada; [CloudTransport.kt](app/src/main/java/com/example/cloud/CloudTransport.kt) transporta ofertas e objetos autorizados. O carregador e o [CloudNativeBundle.kt](app/src/main/java/com/example/cloud/CloudNativeBundle.kt) verificam os artefatos e a compatibilidade nativa. O catálogo do APK é um objeto separado vinculado à OB, produzido por [apk_catalog.py](tools/ci/apk_catalog.py), e não um módulo Gradle adicional.

- Objetos imutáveis são identificados por SHA-256; revisões compatíveis reutilizam o que já foi verificado. Transmissões interrompidas podem ser retomadas.
- As novas revisões completas de DEX/JNI são preparadas sem substituir código em uso. A seleção de uma nova geração executável ocorre em um próximo processo autorizado.
- O descritor `uiPresentation` autentica dados declarativos de rótulos, originados em [cloud/live-presentation.json](cloud/live-presentation.json). [CloudLivePresentation.kt](app/src/main/java/com/example/cloud/CloudLivePresentation.kt) fornece esses dados verificados aos consumidores existentes. Mudanças compatíveis podem aparecer na interface já aberta quando a implementação de UI continua a mesma; mudanças incompatíveis aguardam a próxima geração. Esse arquivo não é um script, um plano de licença, uma permissão nem um mecanismo para criar telas inteiras.
- [CloudLiveSocket.kt](app/src/main/java/com/example/cloud/CloudLiveSocket.kt) recebe notificações de atualização enquanto o aplicativo está em primeiro plano; a notificação apenas solicita a consulta autenticada da revisão. A consulta de recuperação e as verificações locais continuam existindo caso a conexão deixe de estar disponível. Não há garantia de propagação instantânea para um dispositivo desconectado.

### Nova OB

Uma nova base é necessária quando a alteração envolve o bootstrap, a raiz de confiança, APIs/contratos instalados incompatíveis, manifesto, permissões, serviços privilegiados, dependências do runtime host, JNI incompatível ou esquema de persistência incompatível. Alterações compatíveis de tela, lógica e bibliotecas já previstas no grafo pertencem aos módulos protegidos. Correções locais só podem modificar consumidores e slots efetivamente compatíveis com a OB existente.

O contrato do host, o commit fonte, a identidade do APK e os hashes dos artefatos são usados na decisão de compatibilidade. Uma OB nova não deve transformar silenciosamente a arquitetura de uma OB anterior.

## 6. Comunicação com o servidor

O app usa a URL configurada em `BuildConfig.LICENSE_API_BASE_URL`. O Worker concentra o acesso às APIs; D1 registra dados e metadados, enquanto o R2 privado guarda os artefatos compilados.

As rotas abaixo documentam responsabilidades observadas nos clientes Android, não credenciais, parâmetros internos ou procedimento para reproduzir autenticação.

| Grupo HTTP | Responsabilidade |
| --- | --- |
| `POST /api/keys/exists` | Consulta de existência da KEY; não concede acesso. |
| `POST /api/keys/challenge`, `POST /api/keys/verify` | Validação online e autorização da licença. |
| `POST /api/ff-updates` | Consulta de política de versões/atualização obrigatória do aplicativo, utilizada por [RequiredUpdate.kt](app/src/main/java/com/example/license/RequiredUpdate.kt). |
| `POST /api/credits/balance`, `POST /api/credits/profile` | Saldo e operações de perfil autenticadas, utilizadas por [CreditsClient.kt](app/src/main/java/com/example/license/CreditsClient.kt). |
| `POST /api/credits/game-space/start`, `POST /api/credits/consume` | Operações protegidas de acesso e débito de créditos, coordenadas com GameSpaceBilling. |
| `GET /api/ff-local-patches/manifest`, `GET /api/ff-local-patches/object/…` | Correções locais assinadas para a base compatível. |
| `POST /api/cloud-update/manifest` | Oferta e renovação da autorização de download da Nuvem. |
| `GET /api/cloud-update/signal` | Consulta autenticada da revisão atual. |
| `POST /api/cloud-update/confirm` | Confirmação da etapa de validação de artefatos próprios para o contrato de download correspondente. |
| `GET /api/cloud-update/object/…` | Transferência autorizada de objetos imutáveis. |
| `GET /api/cloud-update/live` (WebSocket) | Notificação de mudança; a autorização e os objetos continuam sendo obtidos pelos fluxos próprios. |

A autorização de download está ligada à identidade atestada nos contratos atuais; não depende de uma KEY exibida localmente ou de uma flag visual. A verificação, as permissões e a cobrança de operações protegidas continuam sendo exigidas. Não expor segredos de assinatura, credenciais de R2, KEYs, tokens ou relatórios privados no código, documentação, logs públicos ou backups.

### Acesso comercial, renovação e atualização obrigatória

A licença e o direito comercial são avaliados em conjunto. A suspensão comercial confirmada exibe a tela local adequada, sem disponibilizar Home ou download protegido. O fim do teste/plano não significa excluir automaticamente a conta, saldo e perfil. A renovação é confirmada pelo servidor para a mesma KEY e revalidada pelo app; abrir um link de compra não equivale à confirmação de pagamento.

O painel/Worker deve estar compatível com a OB a ser compilada/liberada, incluindo as migrações de banco requeridas pelo contrato. Para o contrato comercial já documentado, a migração 0016 precisa estar aplicada antes de liberar uma OB que o exija. A política de versão obrigatória continua independente de uma atualização Nuvem.

## 7. Compilar, validar e publicar

Use os pré-requisitos da configuração de build/CI atual:

- JDK 21 e Gradle 9.3.1.
- Android SDK 36.1 (compile SDK 36 com nível menor 1; target SDK 36, mínimo 24).
- NDK 27.2.12479018 e CMake 3.22.1.
- Rust stable, com os componentes/targets exigidos pela compilação de key-ui e security-engine.
- Python 3 para as ferramentas de auditoria e os testes do pipeline.

Execute na raiz do repositório. Os exemplos abaixo são comandos locais (shell compatível com Bash) e **não publicam** nada. Configure primeiro o contrato do host para a revisão que será compilada:

```bash
export FF_CLOUD_HOST_CONTRACT="$(python3 tools/ci/cloud_release.py contract --revision HEAD)"
```

O valor é necessário para a compilação/auditoria release dos módulos; não o substitua por uma identidade de outra OB.

### APK debug e testes JVM

```bash
gradle :app:assembleDebug :app:testDebugUnitTest :cloud-ui:testReleaseUnitTest
```

### Módulos Nuvem

```bash
gradle :cloud-ui:assembleCloudUiRelease :cloud-native:assembleCloudNativeRelease :cloud-security:assembleCloudSecurityRelease
```

### Contrato do host e auditoria de artefatos

```bash
python3 -B -m unittest discover -s tools/ci/tests -p 'test_cloud*.py' -v
gradle :app:minifyReleaseWithR8
python3 tools/ci/verify_cloud_layout.py --module cloud-ui/build/outputs/cloud/ui-shell.jar --host app/build/outputs/apk/debug/app-debug.apk
python3 tools/ci/verify_cloud_layout.py --module cloud-ui/build/outputs/cloud/ui-shell.jar --host app/build/intermediates/dex/release
python3 tools/ci/verify_cloud_members.py --module cloud-ui/build/outputs/cloud/ui-shell.jar --host app/build/intermediates/dex/release
unzip -l cloud-native/build/outputs/cloud/native-features.zip
unzip -l cloud-security/build/outputs/cloud/security-engine.zip
```

O APK debug e o DEX release/R8 são entradas de auditoria distintas. A listagem dos ZIPs nativos é uma conferência preliminar de inventário; não substitui as verificações de formato, ABI, conteúdo, assinatura e compatibilidade do pipeline descritas em [cloud/README.md](cloud/README.md). O cálculo do contrato considera a revisão Git selecionada; mudanças locais não commitadas não passam a integrar automaticamente aquela identidade. Para comparar com uma OB específica, use os artefatos reais daquela base e a documentação em [cloud/README.md](cloud/README.md#testes-locais).

### Release (OB)

```bash
gradle :app:assembleRelease
```

A assinatura Release deve usar a identidade de assinatura original e as credenciais já configuradas para o aplicativo, em armazenamento seguro. Não crie outro keystore para contornar um erro de compilação ou assinatura. A publicação é uma operação administrativa distinta: compilar, cadastrar os artefatos e liberar uma OB não são a mesma ação. O pipeline deve receber o commit correto, autenticar seus objetos e verificar a revisão completa antes da publicação pelo fluxo do painel.

### Critérios para considerar uma mudança validada

- Conferir o APK e os módulos compilados: classes, recursos e bibliotecas protegidas não devem estar duplicados na base.
- Confirmar dependências, ABI real, assinaturas, hashes, compatibilidade e resolução de recursos/classes.
- Testar primeira instalação, cache completo, transferência interrompida, revisão incompatível, recuperação, atualização local e Nuvem.
- Testar navegação real, modais, painel flutuante e Game Space; conferir autorização, crédito, expiração, indisponibilidade e comportamento de reversão.
- Diferenciar teste JVM, simulação, teste em emulador e teste em aparelho físico. Nenhuma dessas evidências isoladas demonstra que todas as capacidades de um dispositivo funcionam, nem substitui validação da interação real com o servidor.
- Não declarar como concluída uma função ou restauração sem evidência. Alterações devem preservar as proteções, permissões, comportamento existente e a identidade da OB.

## 8. Referências de desenvolvimento

- [Contrato da Nuvem e limites por componente](cloud/README.md)
- [Responsabilidades da OB](app/README.md)
- [Implementação e recursos na Nuvem](cloud-ui/README.md)
- [Registro protegido](cloud/modules.json) e [slots locais](cloud/local-patches.json)
- [Orientações de alteração e revisão](AGENTS.md)

Para uma alteração nova, localize primeiro o consumidor real, preserve as interfaces e o fluxo de autorização, faça a correção na camada correspondente e valide o artefato produzido. Não adicione uma segunda versão da mesma tela/motor na OB, não crie caminhos de autorização paralelos e não substitua bibliotecas executáveis enquanto ainda estão em uso.
