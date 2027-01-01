# Guarly — atualização Nuvem

> **Estado atual:** o registro mantém `ui-shell`, `native-features` e `security-engine`. A organização de apresentação e dados no código-fonte não constitui uma divisão em dois pacotes criptografados. Veja o [guia de interface](../cloud-ui/README.md) e o [guia de manutenção](../docs/README.md). A configuração e os segredos de distribuição não pertencem à documentação pública.

A OB continua sendo o APK Android nativo assinado, com o bootstrap de KEY,
integridade, atualização e recuperação, manifesto, entradas e primitivas Android, permissões,
serviços, armazenamento e autorização/cobrança. Os
contratos de seus componentes instalados chamam a geração verificada da Nuvem;
não contêm outra implementação das telas. O runtime compartilhado continua
instalado uma vez.

O código de apresentação e a implementação executável das funcionalidades, a navegação, Home/Perfil/
Configurações/Game Lab, Game Space e painel flutuante, carteira, teste de toque,
e seus recursos vivem em cloud-ui. Os layouts do projeto não são distribuídos
como cópias no APK-base. O pacote de recursos AAPT2 tem namespace independente:
novos IDs de tela podem ser incluídos no próprio módulo.

## Fronteira do Game Space

A implementação das políticas abaixo pertence ao JAR protegido pela KEY.
Os contratos tipados em `app/src/main/java/com/example/cloud/ui` são parte da
OB; seus implementadores ficam em `cloud-ui/src/main/java/com/example/cloud/features`.
As políticas são instanciadas na mesma geração verificada que contém as telas.

| Pode ser corrigido pela Nuvem | Permanece executado pela OB |
| --- | --- |
| Telas, modais, animações, seleção e feedback | Activity, OverlayService, permissões, ciclo de vida |
| Orquestração de início/reinício e execução do fluxo, a partir de fatos verificados | Autorização, cobrança, detecção factual do processo, cancelamento e primitivas Android |
| Transformação e aplicação do preset gráfico explicitamente selecionado | Persistência, capacidades, primitivas Android e restauração independente |
| Cálculo de FPS a partir de quadros apresentados | Consulta ao Android, identificação do jogo e validação de amostras |
| Cálculos de CPU/RAM/bateria, leituras não privilegiadas de diagnóstico e formatação | Amostragem dos contadores privilegiados, sensores, permissões e execução do serviço |
| Classificação, ordenação, duração exibida e ícones do catálogo | Consulta PackageManager/UsageStats, acesso e autorização/cobrança |

### Contratos e primitivas instaladas

O nome de uma classe no DEX da OB não indica, por si só, que o motor ou a
interface estão instalados. A responsabilidade é verificada pelo fluxo real:

- `WalletSheet`, `CloudGameEffects` e as declarações JNI de `ZyCore` são
  entradas/contratos para a geração autorizada; as implementações de carteira
  e efeitos (`RealCloudWalletEntry`, `RealCloudGameEffects`) ficam no
  `ui-shell`, e `libzycore.so` no `native-features`.
- `DisplayResolutionApplier`, `GfxProfileApplier`, `NetworkOptimizer`,
  `BatterySaver`, `NotificationBlocker` e `ShowTouchesHelper` mantêm
  primitivas Android, evidência de capacidades, journals e recuperação.
  A decisão de aplicar um recurso, as escolhas de perfil e os motores
  pertencem à geração pós-KEY; não implementar um fallback local de ativação.
- `PrivilegeManager`, `ShellBackend`, `AdbConnectionKeeper`, `ManualTouchDiscovery`,
  `ManualTouchGate` e `ManualTouchUserService` mantêm a fronteira privilegiada,
  provas de acesso/dispositivo, transporte e encerramento seguro. O motor
  nativo do toque é baixado; não mover essas verificações para uma interface
  substituível nem contornar os controles quando o módulo estiver ausente.
- `EffectRecovery` é restauração do estado original, não ativação de um recurso;
  deve continuar disponível mesmo sem KEY ou artefatos da nuvem.

Uma nova política pode corrigir decisões e cálculos sem modificar as operações
do host. Não remove autorização, não concede capacidades ao dispositivo nem
troca a geração durante uma função. A falta de um contrato obrigatório invalida
a geração; a apresentação não tem cópia local para fingir que foi carregada.

A atualização da interface da KEY e suas fontes usa o canal de correções locais descrito abaixo. O catálogo protegido `native-features` entrega um ZIP32 STORED assinado pelo manifesto da Nuvem, com caminhos estritos `lib/<abi>/lib<nome>.so`, conforme as bibliotecas e ABIs declaradas no registro atual. O carregador valida o arquivo, seu formato ELF e ABI, seleciona a geração autorizada e carrega os bytes verificados; o processo Shizuku recebe o material por uma fronteira autenticada e não deve confiar em um caminho informado pelo app. Não incorporar esses motores ao APK como fallback. `integrity_guard`, `key-ui` e componentes indispensáveis ao bootstrap permanecem na infraestrutura pré-KEY. Reconexão ADB existente e restauração de estados Android comprovados ficam no host; um novo pareamento requer a funcionalidade protegida. Atenção: os ajustes gráficos legados cujos comandos de restauração são opacos na biblioteca ARM64 ainda não têm prova de recuperação independente após encerramento do processo ou perda da KEY. Os journals/backup devem permanecer pendentes até uma sessão autorizada que possa restaurá-los; não considerar essa recuperação completa, nem liberar esta migração como pronta sem comprovação no fluxo real. Alterar a raiz de confiança ou contratos incompatíveis exige uma mudança da base.

O módulo obrigatório `security-engine` é um segundo ZIP32 STORED, independente dos motores de funcionalidades. Seu projeto Rust fica em `cloud-security/`, com `Cargo.lock` versionado; a tarefa
`:cloud-security:assembleCloudSecurityRelease` produz exclusivamente
`cloud-security/build/outputs/cloud/security-engine.zip`. O arquivo contém
`lib/<abi>/libguarly_security.so` para as quatro ABIs declaradas, compiladas com NDK API 24. O motor não é uma dependência Android do APK,
não fica dentro de `native-features`, nem existe como cópia local de fallback.
A interface e os motores de funcionalidades dependem dessa revisão de
validação pós-KEY. O catálogo de entradas do APK é um descritor separado
assinado no manifesto Nuvem, não um terceiro módulo Gradle. A verificação
local não é autoridade isolada de licenciamento, e falha técnica não prova
alteração da instalação.

Mudanças reais de contrato instalado, SDK/Gradle do host, manifesto, JNI,
persistência incompatível ou serviços requerem uma nova OB. OBs anteriores
continuam no atualizador de APK existente, sem migração silenciosa.

## Módulos elegíveis

`modules.json` define o conjunto essencial e suas dependências. O projeto cloud-ui compila a implementação real no JAR DEX
cloud-ui/build/outputs/cloud/ui-shell.jar. O mesmo JAR contém dados declarativos
JSON em guarly-cloud/ e um arquivo AAPT2 de recursos
guarly-cloud/resources/ui-resources.apk, sem DEX ou bibliotecas nativas dentro
desse arquivo de recursos. Ele não é instalado e a assinatura da revisão Nuvem
autentica seus bytes. A interface usa a mesma geração verificada e contexto de
recursos isolado, sem substituir globalmente os recursos do AndroidX.

Uma tela nova deve entrar neste projeto: fonte, rota, estado e recursos
compatíveis são compilados automaticamente pelo registro. Se uma atualização
alterar apenas esse módulo, o aplicativo baixa o novo artefato, não o APK-base.
A unidade de comparação e download é o artefato compilado, não cada arquivo
Java ou XML cru.

Para adicionar uma dependência compatível:

- Registre seu ID no grafo e um projeto/tarefa Gradle que produza o JAR DEX em
  `cloud-*/build/outputs/cloud/`. Declare seus caminhos reais de fonte,
  dependências transitivas e nome de exibição. A configuração Gradle inclui os
  projetos do registro; não é necessário alterar a configuração nativa.
- Declare a dependência no módulo consumidor. Uma dependência apenas no
  classpath de compilação não está automaticamente disponível no Android:
  as classes novas precisam integrar um artefato do grafo. Dependências
  presentes no host devem usar o runtime compartilhado, sem outra cópia.
- A árvore deve conter a UI essencial e sua dependência transitiva completa,
  para API mínima 24; DEX usa `dex-jar` sem ABIs, bibliotecas protegidas usam `native-zip` com inventário explícito de ABIs. O compilador e a
  verificação de classes/runtime precisam confirmar compatibilidade com o
  APK-base real. Classe, método, recursos ou API host novos podem exigir OB.

## Publicação

O botão Nuvem do painel reserva a OB oficial mais recente elegível e a revisão
atual; a Action recebe um commit fonte exato. A CI compara a árvore nativa
(host contract), o registro e o grafo das fontes com o APK-base e a revisão
Nuvem anterior. Reutiliza artefatos já confirmados, executa testes e tarefas
Gradle somente para a compilação necessária e confirma SHA-256 dos JARs.
Bibliotecas/arquivos deixados de usar saem do novo manifesto. O artefato é
normalizado deterministicamente; alterações só de configuração visual
continuam com o bytecode intacto, quando possível.

Os objetos são imutáveis e identificados pelo SHA-256 em
`cloud/v1/objects/` do R2 privado. A CI envia somente hashes ausentes e confere
o conteúdo lido. O Worker verifica o conjunto completo e publica por operação
atômica condicionada à OB e à geração reservadas. Nenhuma alteração parcial
substitui a revisão atual. Uma OB nova com suporte Nuvem registra o APK e o
conjunto inicial no mesmo callback assinado; a liberação normal da OB no
painel continua sendo a única etapa administrativa de liberação.

O bucket e o segredo do pipeline FF existentes podem ser reutilizados. A
configuração separada da Nuvem é opcional; não há nova etapa de autorização
manual para cada atualização.

## Testes locais

Com o JDK e Android SDK do projeto configurados:

```sh
python3 -B -m unittest discover -s tools/ci/tests -p 'test_cloud*.py' -v
export FF_CLOUD_HOST_CONTRACT="$(python3 tools/ci/cloud_release.py contract --revision HEAD)"
gradle :app:assembleDebug :app:testDebugUnitTest :cloud-ui:testReleaseUnitTest :app:minifyReleaseWithR8 :cloud-ui:assembleCloudUiRelease
python3 tools/ci/verify_cloud_layout.py --module cloud-ui/build/outputs/cloud/ui-shell.jar --host app/build/outputs/apk/debug/app-debug.apk
```

O cálculo do contrato lê o commit Git indicado; mudanças ainda não commitadas
não entram nessa identidade. Esses comandos não publicam nada. O teste
`check_real_cloud_artifacts.py` recebe dois JARs reais preservados de builds
locais (base e mudança visual) e, opcionalmente, o APK/DEX host, para validar
a comparação e deduplicação com armazenamento isolado.

A inspeção DEX confirma definições e referências de tipos reais; a tabela AAPT2
do APK confirma a ausência dos layouts de funcionalidades baixáveis. Ela detecta
classes ausentes e duplicadas; não substitui testes de execução, resolução
de membros, recursos nem a matriz de versões Android. Não declarar
compatibilidade de um módulo sem verificar a implementação no Android.


## Correções de componentes locais (OB)

O registro `local-patches.json` é separado de `modules.json`. A CI extrai
dos bytes do APK assinado a versão original de cada slot elegível. O mesmo
fluxo administrativo da Nuvem pode comparar outra compilação compatível,
enviar ao R2 somente artefatos alterados que ainda não existem e publicar a
revisão de forma conjunta. Native-so é identificado por slot e ABI; dados
independentes de ABI usam `any`. O contrato do host inclui o registro, a
infraestrutura e as interfaces, excluindo apenas implementações de slots
explicitamente elegíveis. Fontes compartilhadas com ui-shell também entram no
fingerprint da Nuvem protegida.

O manifesto local assinado usa o propósito `guarly-local-patches-v1`, vincula
a revisão à identidade SHA-256 da OB/host e lista os hashes originais e
corrigidos. A consulta de metadados usa D1, sem ler R2 quando a revisão local
está confirmada. Somente componentes locais previstos no registro podem ser
baixados antes da KEY, após verificação local da instalação; nunca o
ui-shell protegido. Os artefatos são privados no R2 e entregues pelo Worker.
O carregador reverifica a geração completa, mantém os arquivos internos e
somente seleciona correções em um novo processo. A OB continua com o
componente original, inclusive quando a rede está indisponível.

Slots: `key-ui` (Rust de apresentação, quatro ABIs),
`update-heading-font`/`update-body-font` (fontes da tela de atualização
obrigatória) e `startup-presentation` (JSON, ABI `any`). O último contém os
valores de layout/animação consumidos pela apresentação de atualização,
abertura da Nuvem, avisos de sessão/conexão e fallback Compose da KEY.
O original está em `app/src/main/assets/guarly-local/startup-presentation.json`.
O parser instalado aceita somente as propriedades e os tipos/ranges previstos;
não interpreta código, texto de segurança, estados ou ações. O diagnóstico de
integridade antes da confirmação não depende desse slot. O inventário com seis
variantes continua válido para o contrato antigo; o novo contrato tem sete,
sem enviar o novo slot a uma OB incompatível. `integrity_guard`, bibliotecas criptográficas, binários opacos
e bibliotecas de processos privilegiados não são automaticamente substituíveis.
O registro e o consumidor são parte do contrato da base, não uma autorização
para adicionar qualquer arquivo executável a uma revisão.

O inventário local atual inclui `integrity-signals` (`app/src/main/assets/guarly-local/integrity-signals.json`), um catálogo assinado de caminhos de sinais complementares de root. Os 11 marcadores originais são imutáveis e o conteúdo instalado padrão é idêntico. Somente após a primeira verificação confiável o processo seleciona o catálogo oficial ou o patch assinado; novos sinais reportados seguem a política `allowRoot` existente no Worker. O slot não substitui o verificador raiz, não reduz a verificação instalada e não cria requisito adicional na configuração padrão. OBs com seis ou sete slots permanecem no contrato original.

### Criptografia dos módulos protegidos (versão 1)

O fluxo de CI de uma OB cujo host declara `CLOUD_ENCRYPTION_VERSION = 1`
publica os artefatos `dex-jar` e `native-zip` em AES-256-GCM por blocos de
1 MiB; o descritor assinado contém `encrypted: 1`, mas `sha256` e `sizeBytes`
continuam autenticando o conteúdo original. O R2 guarda somente os novos
objetos protegidos nesse fluxo em `cloud/v1/objects/<sha256>.enc1`; objetos de
OB legadas mantêm suas referências antigas. Cada bloco acrescenta 16 bytes de
tag. O CI lê o objeto privado de volta e descifra para verificar o hash,
tamanho e a estrutura antes de permitir o callback. O catálogo do APK,
os patches pré-KEY e a apresentação de textos conservam seu formato assinado.

Provisionamento único, antes de ativar o novo fluxo: configurar exatamente o
mesmo Secret `FF_CLOUD_ENCRYPTION_KEY` no repositório GitHub Actions/ambiente
`ff-release` e no Worker. O valor deve ser 32 bytes aleatórios codificados em
Base64 padrão canônico (44 caracteres com padding); não deve aparecer em Git,
logs, APKs, artefatos ou backups comuns. Não remover nem trocar essa chave
in-place: a cifra e o endereço dos artefatos são imutáveis. Uma rotação exige
migração versionada e autorização explícita, com recuperação segura testada.
O CI falha se o Secret estiver ausente ou inválido; não recorre a plaintext.

Formato interoperável: chave por artefato = HMAC-SHA256 da chave mestra com
`guarly-module-key-v1:<sha256>` (UTF-8). Cada bloco usa nonce big-endian
`uint32(1)||uint64(índice)`, iniciando em zero, com AAD UTF-8
`guarly-module-v1:<sha256>:<sizeBytes>:<índice>`; o último bloco pode ser
menor. O SHA autenticado antes da cifragem vincula cada chave derivada a um
único conteúdo determinístico. O APK novo instala o consumidor compatível;
uma OB legada não adquire essa capacidade por atualização somente de módulo.
