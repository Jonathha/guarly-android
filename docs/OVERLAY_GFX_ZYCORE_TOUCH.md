# Overlay / GFX / ZyCore / Touch — investigação, decisões e bloqueios

Frente final APP-Guarly → FF Optimizer. Repositório: `repo-publico`, branch `main`.
Origem somente leitura: `APP-Guarly`, HEAD `a31ea690`. Data: 2026-11-20.

> **Resultado em uma frase:** nada desta frente foi copiado para código.
> Todas as funções do overlay/GFX do Zayon dependem de comandos gerados
> dentro de `libzycore.so` (caixa-preta, sem texto recuperável) ou da economia
> de tokens do Zayon, e o Touch é bloqueado por uma validação de caminho que
> não pode ser removida nem contornada sem trocar o `applicationId` do FF.
> O FF já tem overlay próprio (73 arquivos) e GFX próprio com chamadores
> vivos. Este documento é a entrega: a investigação com evidências, para que
> ninguém reabra estas frentes sem fato novo.

## 1. Estado inicial / final

- Inicial (confirmado antes de agir): `repo-publico` em `c3777d4`, working
  tree limpo, `git status` sem alterações. `APP-Guarly` em `a31ea690`.
- Final: nenhum arquivo Java/Kotlin copiado, nenhum arquivo editado, nenhum
  `.so` embarcado, nenhum push. Único arquivo adicionado: este documento
  (`docs/OVERLAY_GFX_ZYCORE_TOUCH.md`), 1 commit.
- Preservados (nada tocado): KEY/ativação, créditos, License Gate,
  Worker/Cloudflare, assinatura/integridade, segurança, atualização remota,
  `applicationId`.

## 2. Correções de premissa (verificadas no código)

1. **OverlayPanelController EXISTE na origem reconstruída** — é o renome
   de `dl0.java`: `app/src/main/java/defpackage/OverlayPanelController.java`
   (2056 linhas) ≡ `CODIGO_DESCOMPILADO/java/defpackage/dl0.java`
   (2145 linhas). Idem `OverlayPanelView.java` (1252) ≡ `nk.java` (1303).
   A premissa "não existe" vale só para o nome na árvore descompilada bruta.
2. **GfxProfileApplier = v20**: `defpackage/GfxProfileApplier.java`
   (653 linhas) ≡ `CODIGO_DESCOMPILADO/java/defpackage/v20.java` (639).
3. **`ZyCore.java` declara 35 métodos `native`**, e `libzycore.so` exporta
   **40** símbolos JNI (`35` correspondentes + `5` de ads:
   `adClaim/adInfo/adSsvData/adStart/adUnit`, sem declaração Java).
   Nenhum dos dois `.so` tem `JNI_OnLoad` (`nm -D | grep -i jni_onload`
   vazio nos dois).
4. **O painel em si não chama ZyCore**: `OverlayPanelController.java` e
   `OverlayPanelView.java` têm **0** referências a `ZyCore`. O ZyCore vive
   no gate (`OverlayService`), nos helpers e no `GfxProfileApplier`.

## 3. ZyCore — inventário medido

`APP-Guarly/app/src/main/java/com/zayon/optimize/core/ZyCore.java`
(151 linhas): `System.loadLibrary("zycore")` no inicializador estático;
`start(Context[, Runnable])` (threads `zayon-int` / `zayon-id` / `zayon-id2`)
chama o nativo `init(context, filesDir, versionName)`.

Referências `ZyCore.*` na origem: **151 ocorrências em 45 arquivos**
(medido por `grep -r`). As maiores: `ovCmd` **57** ocorrências (25 opcodes
distintos), `balance` 10, `vxCmd` 8, `playerId` 8, `featureInfo` 8,
`featureActive` 7, `economy` 6, `vxState` 5, `premiumVerified` 4,
`balanceState` 4, `vxReason` 3, `sync` 3, `refreshBalance` 3.

Grupos de métodos nativos:

| Grupo | Métodos |
|---|---|
| Economia (não conectar ao KEY/créditos do FF) | `balance`, `balanceState`, `economy`, `tokenRow`, `refreshBalance`, `checkin`, `plan`, `vipInfo`, `premium`, `premiumVerify`, `premiumVerified`, `billingAccountId`, `restriction`, `levelInfo`, `playerId`/`cachedPlayerId`, `sync`, `fetchConfig`, `ping`, `overlayStats` |
| Features / gate | `featureActive`, `featureContinue`, `featureInfo`, `featureOpen`, `featurePaid`, `featurePermit` |
| Geradores de comando (texto dentro do `.so`) | `ovCmd`, `vxCmd`, `vxCheck`, `vxState`, `vxReason`, `vxHint`, `gfxPremiumCmd`, `fixTouchCmd`, `fixTouchUndo` |

Chamadores do gate (índices de feature usados: `0` overlay, `1`, `2`):
`OverlayService.java:194,202,241,325`, `GameSpaceActivity.java:548,834`,
`GameLaunchSheet.java:314`, `GameSpaceActionRunnable.java:49,64,67,69`,
`GameSpaceEntryRunnable.java:42`, `TextureSheet.java:225,228,239,1119`,
`c5.java:95,151,169`, `p00.java:195`.

### Por que o texto dos comandos não é recuperável

- `strings -n 6 libzycore.so` (573 strings): só nomes de símbolos JNI,
  imports da libc e as strings `Android` e `13676358`. **Nenhum template
  de comando** (`settings`/`wm`/`dumpsys`/`setprop`), nenhuma URL, nenhum
  texto legível. O payload é ofuscado/criptografado dentro do `.so`.
- Não há `qemu-aarch64` nesta VM (`which` vazio): o `.so` ARM64 não pode
  ser executado aqui para observar saídas.
- Consequência: `ovCmd`, `vxCmd`, `gfxPremiumCmd`, `fixTouchCmd`,
  `fixTouchUndo` são funções que só existem dentro do binário. Copiar o
  `.java` sem o `.so` quebra na carga (`UnsatisfiedLinkError` no
  `loadLibrary`); copiar o `.java` + o `.so` ligaria os nativos (registro
  estático por nome, sem `JNI_OnLoad`), mas entregaria o overlay do FF ao
  gate `featureActive(0)` e à economia de tokens do Zayon — proibido
  ("não conecte economia do APP-Guarly ao KEY/créditos do FF") — e o
  `init()` nativo faz comunicação desconhecida. **Decisão: não copiar
  `ZyCore.java`, não embarcar `libzycore.so`.**

### Tabela `ovCmd` — opcode → papel conhecido (pelo contexto da chamada)

O texto exato de cada opcode vive no `.so`; a tabela registra só o que o
lado Java prova. `?` = papel não determinável pelo contexto.

| Opcode | Onde | Papel provado |
|---|---|---|
| 1 | `v20.l()` | ? (contexto GFX) |
| 2 | `v20.c()` | junto à leitura de `updatable_driver_production_opt_in_apps` |
| 3 | `v20.f()` | FPS (`b[t20.e]`, tabela `{30,60,90,120,0}`) |
| 4 | `v20.c()` | ? |
| 5 | `v20.f()` | ? |
| 6 | `v20.c()` | ? |
| 7 / 27 | `DisplayResolutionApplier.l()` | aplicar resolução (w, h, dpi) |
| 8 | `NetworkOptimizer.applyPrivateDns()` | aplicar DNS privado |
| 9 | `NetworkOptimizer.restorePrivateDns()` | restaurar `prev_spec` (via `ovCmd(20, 9, …)`) |
| 10 / 11 / 26 | `BatterySaver` | ligar / extra / desligar economia de bateria |
| 12 | `ShowTouchesHelper` | aplicar ver-toques; restore via `ovCmd(20, 12, …)` |
| 13 / 14 | `NotificationBlocker` | comando de concessão / filtro de interrupção |
| 16 | `ShellOutputParser` / `ik` / `MonitorShellStarterRunnable` | monitor de FPS (timestamps de frames) |
| 17 | `PerfHeavyAppClickListener` | app pesado |
| 20 | 13 ocorrências | restore genérico (`ovCmd(20, <id>, …, <valor salvo>)`) |
| 21 / 22 / 25 | `v20.u()` | ? |
| 23 / 24 | `v20.i()` | ? |
| 28 | `DisplayResolutionApplier` | watchdog/reversão de resolução |
| 29 | `e4` caso 13 | ? |

`vxCmd(0..5)` = caminho ANGLE/Vulkan (`v20.java`: `f` decodifica
`android.app.action.ANGLE_FOR_ANDROID`; `g`/`h` = `libEGL_angle.so` /
`libGLESv2_angle.so`; `vxCmd(0)` executa, `vxCmd(1)` por pacote,
`vxCmd(3)` configura, `vxCmd(4)` lê, `vxCmd(5)` + `vxCheck` verificam).
`fixTouchCmd`/`fixTouchUndo` **não têm nenhum chamador Java** na origem —
só a declaração em `ZyCore.java:78,80`.

## 4. Overlay original — fluxo completo (medido)

`OverlayService.java` (426 linhas, `app/src`):

1. `onStartCommand`: foreground `4201`, canal `zayon_overlay` →
   `Settings.canDrawOverlays` → **`ZyCore.featureActive(0)`**
   (linha 325; sem permissão → `no_permit`, `stopSelf()`) → renovação
   `g()` por `ZyCore.featureInfo(0)[3]` segundos (linhas 194/202/241;
   se `> 60` e ativo, reagenda; senão thread `zayon-renew`) →
   `new OverlayPanelController(this, pacote, z21)` → monta `fr[]` com
   `gp3.b(i)` (`OverlayControlConfig`) → aplica tweaks salvos.
2. `onDestroy`: `dl0.r(false)` + restore via `e4` (thread `zayon-restore`
   imediata, ou `postDelayed` de 15 s) + log `w61.g`.
3. Restauração (`d()`/`e()` estáticos): `NotificationBlocker`,
   `BatterySaver.disableBatterySaver()`, `ShowTouchesHelper`,
   `NetworkOptimizer.sync()`, `GfxProfileApplier.s()` — todos via `ovCmd`
   (ou via `GfxProfileApplier`, idem).

`OverlayPanelController`/`OverlayPanelView`: 0 referências a ZyCore, mas
dependem de **36 classes `defpackage` verificadas, das quais só `d60`
existe no FF** (`fr`, `gp3`, `t00`, `v10`, `ok`, `mk`, `kc0`, `d40`,
`g51`, `ec`, `dk0`, `e4`, `ll0`, `u40`, `w61`, `z21`, `al0`, `pi0`,
`ee2`, `uv0`, `y4`, `b60`, `qt0`, `rt0`, `tt0`, `vc`, `ai0`, `ci0`,
`xq0`, `pf`, `zs0`, `im0`, `fw0`, `xk0`, `rk0`, `bz0` ausentes). Destas,
**17 só existem na árvore descompilada bruta** (`qt0`, `rt0`, `tt0`,
`vc`, `ai0`, `ci0`, `xq0`, `pf`, `zs0`, `im0`, `fw0`, `xk0`, `rk0`,
`bz0`, `t20`, `u20`, `v1`) — nunca foram reconstruídas em `app/src`.
Ou seja: o painel original nem na origem está completo, e o FF já tem
overlay próprio. **Decisão: não copiar `OverlayService`, `dl0` /
`OverlayPanelController`, `nk` / `OverlayPanelView`.**

### As 24 funcionalidades (`ft_f0..ft_f23`, nomes pt de `values-pt`)

| # | Nome | Estado no FF |
|---|---|---|
| f0 | Macro | `OverlayMacroConfig` já portado; **sem chamador vivo** no overlay/viewmodel |
| f1 | Ajustes | telas próprias do FF; n/a |
| f2 | Sensi | sem equivalente; `TouchSensitivityPanelView` (1029 linhas) é só view — o apply é `ZyCore.fixTouchCmd`, sem chamador Java |
| f3 | Resolução | **FF tem**: `GfxExecutor.setResolution` (`MainViewModel.kt:118`) — global, não por jogo |
| f4 | Crosshair | sem equivalente; `OverlayControlConfig` (`fire_`) existe só como dado |
| f5 | Monitor | **FF tem**: `OverlayGameMonitor` / `OverlayMetrics` |
| f6 | Ir ao App | **FF tem**: `OverlayGameLaunch` / launcher próprio |
| f7 | Desligar | **FF tem**: ação STOP (`OverlayStartCommand.kt`) |
| f8 | Turbo | **FF tem**: Boost (`BoostController` / `OverlayBoostView`) |
| f9 | Taxa de Hz | **FF tem**: `GfxExecutor.setFpsLimit` (`MainViewModel.kt:122`) |
| f10 | Gravar | captura por MediaProjection existe (`ScreenCaptureActivity`, `OverlayAiWindow`); gravação de vídeo dedicada não verificada |
| f11 | Captura | idem f10 |
| f12 | Drag | `OverlayControlConfig` (`drag_`) só como dado; sem chamador vivo |
| f13 | Economia | **bloqueado**: `ovCmd(10/11/26)` |
| f14 | Rede | **bloqueado**: `ovCmd(8)` (hosts públicos conhecidos: `{null, "one.one.one.one", "dns.google"}`; o comando não) |
| f15 | Limpar RAM | **FF tem**: Boost |
| f16 | Bloq. Notif | **bloqueado**: `ovCmd(13/14)`; o `restoreNotifications()` é API pura, mas sem `block` não há o que restaurar |
| f17 | Som do Jogo | **FF tem**: `OverlayVolumeControl` |
| f18 | Voz | sem equivalente verificado |
| f19 | Ver Toques | **bloqueado**: `ovCmd(12)` |
| f20 | Pausa | sem equivalente verificado |
| f21 | Timer | sem equivalente verificado |
| f22 | Stable Aim | `OverlayControlConfig` (`stab_`) só como dado; sem chamador vivo |
| f23 | Alerta Calor | `HeatMonitorConfig` já portado; **sem chamador vivo** |

O overlay do FF (73 arquivos em `app/src/main/java/com/example/overlay/`):
`GameOverlayService : OverlayCore()`, foreground + `canDrawOverlays` +
STOP (`OverlayStartCommand.kt`), aba arrastável com snap, Boost, brilho,
volume, FPS, IA/YOLO, lançamento, captura. Manifest: `SYSTEM_ALERT_WINDOW`,
`FOREGROUND_SERVICE` (`specialUse|mediaProjection`). **Não substituir.**

### GFX — nada a acrescentar

`GfxProfileApplier` (`v20`, 639/653 linhas): **todos** os comandos passam
por `ovCmd`/`vxCmd`/`gfxPremiumCmd`; o único shell legível é a leitura da
lista de driver (`v20.java:176`, `settings get global
updatable_driver_production_opt_in_apps`), que o FF já faz. Os guardas
`/data/local/tmp/zayon_gx_guard.sh` / `.pid` e `zayon_res_guard.sh` /
`.pid` (decodificados de `d60.f`) são nomes de arquivos, não comandos.
O FF já cobre resolução / FPS / MSAA / driver com comandos verificados
(`wm size`, `settings put system min/peak_refresh_rate`,
`setprop debug.egl.force_msaa`, `updatable_driver_production_opt_in_apps`)
e **chamadores vivos**: `MainViewModel.kt:118,122,126,130,137`
(`setResolution`/`setFpsLimit`/`setMsaa`/`setDriver`/`restoreGraphics`),
`readState` em `MainViewModel.kt:76` e `MainDeviceBase.kt:28`.
Limites honestos já documentados no próprio `GfxExecutor.kt`: resolução
global (não por jogo), FPS como teto de refresh rate, sem Vulkan
verificado, sem saturação/modo de cor.

## 5. Touch — frente encerrada com evidências

`TouchBridge.java` (`app/src`, `com.zayon.optimize.touch`):

```java
// linhas 12-19
public static void load(String str) {
    if (!str.contains("..") && str.contains(d60.f("7520102ea9400f23fd159914cf06cfffa3c98a9e"))
            && (str.startsWith("/data/app/") || str.startsWith("/mnt/expand/"))) {
        System.load(str.concat("/libtouch_engine.so"));
    } else {
        throw new IllegalArgumentException();
    }
}
```

- `d60.f("7520102ea9400f23fd159914cf06cfffa3c98a9e")` decodifica (XOR,
  chave `{90,60,113,46,107,23,68,41}`, reproduzível por `d60.java:65-72`)
  para **`"/com.zayon.optimize-"`**.
- `applicationId` do FF: **`com.jonathha.ffgameoptimizer`**
  (`app/build.gradle.kts:101`). O caminho do APK
  (`/data/app/~~…==/com.jonathha.ffgameoptimizer-…`) nunca contém a
  substring → `load()` **sempre** lança `IllegalArgumentException`.
- Símbolos nativos package-bound (`nm -D` em `libtouch_engine.so`,
  91.456 bytes, só em `ORIGINAIS/`):
  `Java_com_zayon_optimize_touch_TouchBridge_nativeAttach/Release/ReleaseAll/Retune/Run`
  — sem `JNI_OnLoad`. Mesmo com a classe no pacote original e o `.so`
  embarcado, o `load()` recusaria o caminho do FF.
- `TouchRunner.java`: segundo argumento decodifica para
  `"/data/local/tmp/zayon_touch.cfg"`; **nenhum chamador Java** na origem
  (só uma menção em comentário de `d60.java:23`).
- `strings` de `libtouch_engine.so`: `/dev/input`, `/dev/uinput`,
  `/proc/sys/kernel/random/boot_id` — injeta input via uinput.
- **Não alterar `applicationId`, não remover a validação** (regras da
  tarefa). Não há forma legítima de integrar: a frente está encerrada.
  **Decisão: não copiar `TouchBridge.java` / `TouchRunner.java`, não
  embarcar `libtouch_engine.so`.**

## 6. Arquivos já recuperados no FF (não repetir)

`d60.java`, `OverlayControlConfig.java` (idêntico à origem exceto pacote),
`OverlayMacroConfig.java`, `HeatMonitorConfig.java`,
`DnsFailureCallback.java`, e o sistema GFX próprio (`GfxExecutor.kt` +
`gs_page_gfx.xml`). `OverlayMacroConfig` / `HeatMonitorConfig` /
`OverlayControlConfig` (`drag_`/`stab_`/`fire_`) hoje são dados sem
chamador vivo — a ativação de Macro / Stable Aim / Crosshair / Heat Alert
no painel do FF é trabalho futuro de outra frente, não desta.

## 7. Arquivos pendentes (esta frente)

| Grupo | Qtd | Arquivos |
|---|---|---|
| Java **incompatíveis** (nativo / economia / package-bound) | 11 | `ZyCore.java`, `TouchBridge.java`, `TouchRunner.java`, `OverlayService.java`, `GfxProfileApplier.java` (= `v20`), `BatterySaver.java`, `ShowTouchesHelper.java`, `NotificationBlocker.java`, `NetworkOptimizer.java`, `DisplayResolutionApplier.java`, `e4.java` |
| Java **sem chamador vivo / fecho incompleto** | 6 | `OverlayPanelController.java` (= `dl0`), `OverlayPanelView.java` (= `nk`), `TouchSensitivityPanelView.java`, `TouchSensitivityState.java`, `gp3.java`, `OverlayFeatureCatalog.java` |
| Fecho do painel (classes `defpackage` ausentes no FF) | ~35 | verificadas 36, só `d60` existe; **17 só na árvore bruta** (ver §4) |
| Recursos **incompatíveis** | 2 | `libzycore.so` (169.776 bytes), `libtouch_engine.so` (91.456 bytes), ambos só em `ORIGINAIS/`; FF não tem `jniLibs/` |
| Recursos **opcionais** | 24 + ícones | `R.string.ft_f0..ft_f23` + chaves de ícone do `OverlayFeatureCatalog` (`touch_app`, `settings`, …) |
| Java **opcionais** (ZyCore-free, dados puros, sem consumidor) | 3 | `OverlayFeatureCatalog.java`, `TouchSensitivityState.java`, `gp3.java` (subconjunto dos 6 acima; não copiados para não criar código morto) |

Total pendente: **17 arquivos Java** + fecho de ~35 classes + 2 `.so` +
24 strings. Nenhum deles é desbloqueável com o que existe hoje: o
desbloqueio exigiria (a) o texto dos comandos `ovCmd`/`vxCmd`, que só
existe dentro do `.so` ofuscado, ou (b) trocar o `applicationId` do FF,
que é proibido.

## 8. Testes executados e resultados

- `git status` / `git log`: HEAD `c3777d4`, tree limpo antes de agir;
  `APP-Guarly` em `a31ea690`. OK.
- Decodificação `d60.f`: `/com.zayon.optimize-`,
  `/data/local/tmp/zayon_touch.cfg`, `zayon_gx_guard.sh` / `.pid`,
  `zayon_res_guard.sh` / `.pid`, `android.app.action.ANGLE_FOR_ANDROID`,
  `libEGL_angle.so`, `libGLESv2_angle.so` (script Python com o algoritmo
  de `d60.java:65-72`). OK.
- `nm -D` nos dois `.so`: 40 símbolos JNI `ZyCore_*`, 5 `TouchBridge_*`,
  sem `JNI_OnLoad`. OK.
- `strings -n 6 libzycore.so`: 573 strings, nenhum template de comando.
  OK (resultado negativo documentado).
- Contagens por `grep -r`: 151 refs `ZyCore.*` / 45 arquivos; `ovCmd`
  57 ocorrências / 25 opcodes; `ZyCore` 0 em `OPC`/`OPV`. OK.
- `javac` (OpenJDK 21.0.13.1): `TouchSensitivityState.java` (sem imports
  Android) **compila** — toolchain provada. `ZyCore.java` com
  `android-34/android.jar` **não compila standalone**: o fecho puxa
  `PrivilegeManager` → `rikka.shizuku` e `io.github.muntashirakon.adb`
  (ausentes) + `R` gerado. O bloqueio é de dependências, não de sintaxe;
  a falha de carga (`loadLibrary("zycore")`) seria em runtime.
- Ambiente: `/usr/bin/java` e `javac` existem (21); SDK em
  `~/Android/sdk` com `android-34`/`android-35` (`android.jar` presentes);
  `ANDROID_HOME` vazio; sem `qemu-aarch64`.
- **Não executado**: build Gradle completo (frentes em paralelo no mesmo
  `main`; o build final é do coordenador) e qualquer teste em aparelho.
  **Nada foi declarado funcional sem comprovação.**

## 9. Problemas de compilação / funcionalidades não comprovadas

- Compilação: nenhuma — nenhum arquivo de código foi tocado (só este `.md`).
- Não comprovado (e portanto não afirmado): qualquer saída de `ovCmd` /
  `vxCmd` / `gfxPremiumCmd` / `fixTouchCmd`; valores de `featureInfo(0)[3]`,
  `tokenRow`, `balance`; o filtro de `ovCmd(14)`; o comportamento em
  aparelho de qualquer função desta frente.
- Bloqueios definitivos: §3 (comandos no `.so` ofuscado + economia do
  Zayon), §5 (validação de caminho do Touch), §4 (fecho do painel
  incompleto até na origem).

## 10. Commits desta frente

- `2d96814` — `docs/OVERLAY_GFX_ZYCORE_TOUCH.md` (este documento; único
  arquivo da frente)

## 11. Etapa 2 — 2026-11-20 (esta etapa): fecho ZyCore-free parcial recuperado

Base da etapa: destino em `8288dc5` no início da tarefa; origem
`APP-Guarly` em `a31ea690` (só leitura, inalterada). Durante a etapa,
frentes paralelas avançaram no mesmo `main` (ex.: `iu`, `g51`, `b`,
`b60`, `l60`, `qv3`, `t00`, `wf0`, `a91`, `i1`, `s1`, `ee2`, `nt0`,
`r40`, `d1`, `ip`, `u40`, `z21`, `BatterySaver`, `GfxProfileApplier`,
`GameSpacePerfMonitor`, `PrivilegeManager`, `ShellOutputParser`, `ll3`,
`e4`, `ik`, `y4`, `c5`, `zy0`, `s80`, `Merged*`, `fc1`, `m1`/`m3`,
`r1`/`n1`/`q1`/`p1`/`o1`, `rf0`/`id0`, `DisplayResolutionApplier`,
`l60`, `b4`, `b1`, `dh0`, `k1`, `v2`, `z00`, `sb0`, desenhos
`ic_wifi*`/`ic_verified_user`); ao fim da etapa `f1`/`g1`/`h1`/`j1`/
`ku0`/`l1` estavam como arquivos novos não commitados no working
tree — ou seja, o fecho do painel estava andando em paralelo e a
lista de pendências abaixo é um retrato do fim desta etapa, não do
início. Nada desta etapa recopiou arquivo já existente.

Método: para cada candidato, leitura integral do arquivo + verificação
de dependências reais no código (não só `grep -w`: nomes de variáveis
locais e menções em comentários geram falsos positivos — ver §11.3).
Cópia literal com só o remap `package defpackage;` →
`package com.example.ui.zayon;` (e `R` → `com.example.R` no catálogo),
mesma convenção das frentes paralelas (ex.: `ll3.java` copiado
mantendo `import com.zayon.optimize.core.ZyCore;`). Nenhum arquivo
foi compilado ou testado (proibido pela tarefa); nada é declarado
funcional. Os arquivos copiados ainda não têm chamador vivo no FF —
o uso deles depende de `OverlayPanelController`/`OverlayPanelView`
(§11.4).

### 11.1 Copiados nesta etapa (16 arquivos + strings)

| Commit | Arquivo (destino) | Origem | Linhas | Papel / deps fechadas |
|---|---|---|---|---|
| `465e53b` | `dy2.java` | `defpackage/dy2.java` | 24 | puro; holder p/ `gp3.F()` |
| `a4add8a` | `TouchSensitivityState.java` | `defpackage/TouchSensitivityState.java` | 27 | puro; estado de sensibilidade |
| `1073bae` | `OverlayIconBitmapCache.java` | `defpackage/OverlayIconBitmapCache.java` | 15 | puro; cache p/ `OverlayTheme` |
| `92975fd` | `pk.java` | `defpackage/pk.java` | 20 | puro; cache de bitmap p/ `qk` |
| `dee826b` | `FontFamilyResourceEntry.java` | `defpackage/FontFamilyResourceEntry.java` | 4 | interface vazia p/ `FontResourcesCompat`/`i51`/`xp3` |
| `647c63e` | `gs.java` | `defpackage/gs.java` | 13 | stub vazio (PARCIAL na origem) p/ `gc0` |
| `691c4cb` | `tt1.java` | `defpackage/tt1.java` | 31 | puro; holder R8 p/ `OverlayResolutionView`/`xp3` |
| `ad291ba` | `dz0.java` | `defpackage/dz0.java` | 23 | puro (PARCIAL na origem); slot p/ `bp3` |
| `8902507` | `t9.java` | `defpackage/t9.java` | 30 | puro (PARCIAL na origem); `arraycopy` p/ `SimpleArrayMap` |
| `f4dd991` | `bp3.java` | `defpackage/bp3.java` | 101 | PARCIAL na origem; store `zayon_sound` p/ `i51`/`OverlaySoundController`; dep `dz0` ✓ |
| `17b46f1` | `wu0.java` | `defpackage/wu0.java` | 30 | PARCIAL na origem; statics que lançam exceção p/ `SimpleArrayMap` |
| `30f99f9` | `w61.java` | `defpackage/w61.java` | 88 | PARCIAL na origem; busca binária + log p/ `SimpleArrayMap`; referência a `OverlayService` mantida como na origem; `PrivilegeManager.e(Context)` já no destino ✓ |
| `f700eb0` | `SimpleArrayMap.java` | `defpackage/SimpleArrayMap.java` | 428 | mapa AndroidX p/ `i51`; deps `t9`/`w61`/`wu0`/`b60`/`l60`/`i2` ✓ |
| `36b2619` | `gc0.java` | `defpackage/gc0.java` | 313 | cache LRU de `Typeface` p/ `FontResourcesCompat`/`i51`; deps `gs`/`b`/`ng`/`i2` ✓ |
| `87cb523` | `HueShiftContextWrapper.java` | `defpackage/HueShiftContextWrapper.java` | 69 | `ContextWrapper` de hue-shift p/ `OverlayTheme`; é o `el0` renomeado (§11.3); referência a `OverlayService` mantida como na origem |
| `bf375c6` | `res/values/zayon_strings.xml` | `res/values/strings.xml` | +24 | strings `ft_f0..ft_f23` (inglês, como o resto do arquivo) |
| `4c67550` | `OverlayFeatureCatalog.java` | `defpackage/OverlayFeatureCatalog.java` | 34 | catálogo das 24 features (`iu` ✓ já no destino + `ft_f*` ✓) |

Hashes SHA-256 (16 primeiros hex) origem → destino, medidos na cópia:
`dy2` 9cee1d68→35da9c20, `TouchSensitivityState` d549a4ea→36239fd4,
`OverlayIconBitmapCache` 3382790a→610157f6, `pk` f2a864d7→54c239bf,
`FontFamilyResourceEntry` 44d2361d→3c69d492, `gs` acba5d75→8341a26a,
`tt1` f58a0e8d→c61da91c, `dz0` 8010ae44→f4bb27ee, `t9` 691345dd→92796923,
`bp3` 7c48a632→5d394784, `wu0` 748330a6→d5923eab, `w61` 42929749→5bad67ba,
`SimpleArrayMap` 37feacb1→e482b006, `gc0` b7030910→3acac26a,
`HueShiftContextWrapper` 8a5f20a6→449d1f03,
`OverlayFeatureCatalog` 81184df5→65823195. (A diferença é só a
linha `package`, e a linha `import R` no catálogo.)

### 11.2 O que esta etapa desbloqueou (cadeia da fonte)

- `FontResourcesCompat` (ainda bloqueado, §11.4) tinha 4 deps
  faltando; agora tem 2: `FontFamilyResourceEntry` ✓ e `gc0` ✓
  copiados; restam `i51` (bloqueado por `l8`) e `l8`/`xp3`.
- `i51` tinha 5 deps faltando; agora tem 3: `FontFamilyResourceEntry`
  ✓, `SimpleArrayMap` ✓, `bp3` ✓, `gc0` ✓; resta só `l8`.
- `xp3` (1079 linhas) tinha como deps reais só
  `FontFamilyResourceEntry` ✓ e `tt1` ✓ além de `b60`/`ee2`/`qv3`/
  `b`/`kg1` já no destino — mas segue bloqueado por `mx2`/`ko1`/
  `zj1` (§11.4).
- `OverlayTheme` tinha 3 deps faltando; agora tem 2:
  `OverlayIconBitmapCache` ✓ e `HueShiftContextWrapper` ✓; resta só
  `FontResourcesCompat` (cores `zy_*` e fontes já estavam no destino).
- `OverlayFeatureCatalog` fechado por completo (único arquivo do
  painel 100% utilizável após esta etapa, junto com os puros).

### 11.3 Correções à investigação anterior (verificadas no código)

1. **`bz0` EXISTE em `app/src`** (`defpackage/bz0.java`, 913 linhas,
   0 ZyCore) — o §4 estava errado ao listá-lo como "só na árvore
   bruta". Ele segue bloqueado por ~20 deps (`OPC`/`OPV`/
   `OverlaySoundController`/`OverlayTheme`/`gp3`/`dz0` + `az0`/`cz0`/
   `f1`/`g1`/`h1`/`iz0`/`j1`/`jz0`/`kz0`/`l1`/`wy0`/`xy0`/`yy0` e
   `sg_*` ausentes em `res`), não por inexistência.
2. **Falsos positivos de `grep -w`**: `b` é campo em quase todos os
   arquivos (a classe `b` só é usada de verdade em `gc0` — `b.o(...)`
   — e em `b60`/`qv3`); `f9` é variável local em `qk`/`ec`/`g51`
   (a classe `f9` só é usada de verdade onde há `f9.<método>` com
   chamada estática); `e4` em `l8.java:345,421` é `catch
   (IndexOutOfBoundsException e4)`; `j5` em `xp3.java` e em
   `l8.java:453-455` é `long j5` local. As dependências desta etapa
   foram confirmadas por leitura, não por contagem de `grep`.
3. **`el0` = `HueShiftContextWrapper`**: os dois arquivos existem em
   `app/src` com a mesma lógica e constantes; `HueShiftContextWrapper`
   é a versão renomeada e limpa (cabeçalho: "Reconstructed from ...
   `el0.java`"). Só o renomeado foi copiado; `el0.java` NÃO foi
   copiado para não duplicar a classe. `er`/`jc0`/`u10`/`s00`/`e40`
   referenciam `el0.a(...)` na origem e precisarão do rename
   `el0` → `HueShiftContextWrapper` (identidade comprovada) quando
   forem copiados.
4. **`hl0` = `OverlayMacroConfig`**: `diff` entre `hl0.java` (origem)
   e `OverlayMacroConfig.java` (destino) mostra só formatação,
   comentários e nome de variável local — mesmos campos e lógica.
   `kc0` usa o tipo `hl0` e precisará desse rename quando for copiado.
5. **Recursos**: todas as 73 cores `zy_*` usadas por `OverlayTheme`/
   `s00`/`wf0`/`er` já estavam em `zayon_colors.xml`; fontes
   `chakra_petch`/`oxanium`/`geist` já estavam em `res/font/`.
   `tp_tut_*` (p/ `g51`, já copiado por frente paralela) e `ft_f*`
   NÃO estavam em `res` — só `ft_f*` foi adicionado (o catálogo
   copiado aqui precisa dele); `tp_tut_*` fica para quem ligar `g51`.
6. **`v1` (PrivilegeManager) só existe na árvore bruta**
   (`CODIGO_DESCOMPILADO/.../v1.java`, 252 linhas, 0 ZyCore) — nunca
   reconstruído em `app/src`. O FF já tem `PrivilegeManager.java`
   próprio (copiado por frente paralela) e `PrivilegeRouter`; `v1`
   bruto não foi copiado.

### 11.4 Ainda falta / bloqueado (esta frente, fim da etapa)

- **`OverlayTheme`** — falta só `FontResourcesCompat`.
- **`FontResourcesCompat`** — faltam `i51`, `l8`, `xp3`.
- **`i51`** — falta só `l8`.
- **`l8`** — falta só `j5`. **`j5` é o bloqueio definitivo da fonte**:
  `j5.java:38`, caso 3, chama `ZyCore.sync()` (e caso 5/6/default
  usam `SoundRunner`, ausente no destino). Arquivo ZyCore-bound;
  remover o caso seria reconstrução, não cópia. `l8` usa `j5` de
  verdade (`l8.java:125`, `new j5(this)`).
- **`xp3`** — faltam `mx2`/`ko1`/`zj1`, que só existem na árvore
  bruta (`mx2` 97 linhas, `ko1` 106, `zj1` 13): `mx2` importa
  `io.github.muntashirakon.adb.AdbProtocol` e implementa `dl4`;
  `ko1` usa cadeia ExoPlayer (`uy3`/`ux3`/`fx3`/`zw0`/`da3`);
  `zj1` é interface com `wj1[]`. Não são cópia direta; recuperar
  essa cadeia é trabalho futuro de outra etapa, não desta.
- **Ajudantes do painel, bloqueados por `OverlayTheme`**: `fr`,
  `er` (PARCIAL na origem: ramo `io0` não recuperado), `mk`, `qk`,
  `ok` (só `qk`), `lk`, `ec`, `jc0`, `kc0` (rename `hl0` provado),
  `u10`, `v10` (também `g7` → `OPC`/`OPV`), `s00` (também `er`/
  `jc0`/`lk`/`u10`), `OverlayControlsView`, `OverlayFeatureCatalogView`,
  `OverlayFeatureSlotsView`, `OverlayFpsGaugeView`,
  `OverlayHudFrameView`, `OverlayLogoEffectView`, `OverlaySlidersView`,
  `OverlayToastView` (também `OverlayToastHideRunnable` → `OPC`).
- **`gp3`** — faltam `FragmentManager` (2236 linhas, uso real
  `FragmentManager.F(2)` em `b60`), `OverlayPanelController`, `bz0`;
  `dy2`/`TouchSensitivityState` ✓ nesta etapa, `b60`/`pj` já no destino.
- **`d40`** — faltam `OverlayResolutionBridge`, `e40`, `g7`,
  `p00` (2 refs ZyCore); `PrivilegeManager` ✓ e `qv3` ✓ já no destino.
  `e40` (650 linhas) falta por `OPC`/`OverlayTheme`/`d40`/`el0`/`nk0`
  + cores `zy_heat_*`/`zy_mc_*` e strings `fx_heat_*` (ausentes em `res`).
- **`OverlayPanelController` / `OverlayPanelView`** — ~30 deps cada
  ainda faltando, incluindo os ZyCore-bound `NetworkOptimizer`,
  `NotificationBlocker`, `ShowTouchesHelper`, `p00` e os
  não-recuperados `ForegroundAppUpdateRunnable`,
  `ForegroundAppWatcher`, `NetworkPingMonitor`, `RamCleanEffectView`,
  `ThermalToastView`, `cl0`, `dk0`, `f1`, `fa3`, `g1`, `h1`, `j1`,
  `ku0`, `l1`, `lk0`, `nk0`, `xm`, `gt0`, `w61` ✓ nesta etapa,
  `z21` ✓; strings `hd_*`/`tp_pl_*`/`tp_sensi_*`/`ft_empty`
  ausentes em `res`. `OPC` importa `com.zayon.optimize.MainActivity`
  e `com.zayon.optimize.overlay.OverlayService`.
- **`OverlaySoundController`** — faltam `OPC`, `OverlayPanelTicker`,
  `bz0`, `cz0`; `bp3` ✓ e `gs` ✓ nesta etapa.
- **`OverlayPanelTicker`**, **`OverlayResolutionBridge`**,
  **`OverlayResolutionView`** (1914 linhas; também cores `zy_res_*` e
  strings `hd_res_*`/`mo_res_*` ausentes em `res`), **`OverlayStatsSampler`/
  `OverlayStatsUpdater`**, **`OverlayDnsFailureCallback`** (só `OPC` +
  `hd_dns_reverted` ausente), **`OverlayPanelAnimator`** (`OPV` +
  `TouchSensitivityPanelView`), **`OverlayPanelStateRunnable`**,
  **`OverlayPanelDismissedSupplier`**, **`OverlayServiceStateSupplier`**
  (usa `OverlayService.q`/`c()` estáticos), **`OverlayServiceRunnable`**
  (2 refs ZyCore), **`PermissionPromptOverlay`** (faltam `ViewCompat`/
  `ViewCompatApi21Impl`), **`SplashOverlayView`** (só
  `FontResourcesCompat`; recursos `zy_bg_*`/`zy_splash_bg_center`/
  `hm_tagline` já no destino).
- **`GfxProfileApplier` (= `v20`, 28 refs ZyCore)** — já no destino
  por frente paralela, mas ZyCore-bound como antes; nada muda.
- **`ZyCore.java`** — não copiado (decisão §3 mantida); `libzycore.so`
  não embarcado. Re-verificado: `GfxProfileApplier` 28 refs,
  `ll3` copiado por frente paralela mantendo o `import ZyCore`.
- **Touch — frente encerrada, com evidência nova**: `TouchBridge`
  TEM chamadores Java na origem (não era "sem chamador" — a
  afirmação do §5 valia para `TouchRunner`): `SoundRunner.java`
  (`com.zayon.optimize.sound`, linhas 85/125/156/164:
  `nativeReleaseAll`/`nativeRetune`/`nativeRelease`) e
  `SoundRunnerSyncRunnable.java:41` (`nativeReleaseAll`). Isso NÃO
  reabre a frente: os nativos só existem se `libtouch_engine.so`
  for carregado por `TouchBridge.load()`, e o `load()` continua
  recusando o caminho do FF (`/com.zayon.optimize-` vs
  `com.jonathha.ffgameoptimizer`, §5). Nenhum `TouchBridge`/
  `TouchRunner`/`SoundRunner` foi copiado; o FF não tem `SoundRunner`
  (só uma menção em comentário de `TouchTestActivity.kt` e `d60`).
- **`.so`**: `libzycore.so` (169.776 bytes) e `libtouch_engine.so`
  (91.456 bytes) seguem fora do destino; FF não tem `jniLibs/`.
- **Recursos opcionais não copiados**: `tp_tut_*` (`g51`),
  `hd_*`/`tp_*`/`sg_*`/`fx_heat_*`/`mo_res_*`, `zy_res_*`,
  `R.drawable.sensi_preview`.

### 11.5 Commits desta etapa

- `465e53b`, `a4add8a`, `1073bae`, `92975fd`, `dee826b`, `647c63e`,
  `691c4cb`, `ad291ba`, `8902507`, `f4dd991`, `17b46f1`, `30f99f9`,
  `f700eb0`, `36b2619`, `87cb523`, `bf375c6`, `4c67550` (17 commits,
  16 arquivos + strings; ver §11.1). Nenhum push: sem autenticação
  GitHub válida nesta sessão; commits locais, a publicar pelo
  coordenador.

## 12. Etapa 3 — 2026-11-20 (esta etapa): cópia total do restante

Base da etapa: destino em `5e5a8be` no início da tarefa; origem
`APP-Guarly` em `a31ea690` (só leitura, **inalterada** — verificado no
fim: `git status` limpo, HEAD `a31ea690`). Durante a etapa, frentes
paralelas avançaram no mesmo `main` (ao fim, `main` [ahead 445] sobre
`origin/main`, HEAD `32d4d9d` antes deste documento); 27 arquivos do
escopo desta frente foram copiados por elas no meio do trabalho e
**não** foram duplicados aqui (ver §12.4). Nenhum push: sem
autenticação GitHub válida nesta sessão; commits locais, a publicar
pelo coordenador. Nenhuma compilação, teste, instalação, download ou
verificação adicional (proibido pela tarefa); nada é declarado
funcional.

### 12.1 O que mudou vs. as decisões anteriores (§3, §5, §7, §11.4)

A tarefa desta etapa **determinou copiar** os `.java` mesmo com o
runtime bloqueado — incluindo `ZyCore.java`, `Integrity.java`,
`TouchBridge.java`, `TouchRunner.java`, `OverlayService.java`,
`NetworkOptimizer.java`, `NotificationBlocker.java`,
`ShowTouchesHelper.java`, `j5.java` e os `Token*`. Isso **revoga, só
para esta frente e só quanto à cópia do fonte**, as decisões "não
copiar" dos §3/§5/§7. Cópia do arquivo-fonte **não** é funcionamento:
os bloqueios de runtime continuam valendo e estão registrados
separadamente em §12.7 — não foram usados como motivo para não
copiar. Nada foi conectado: economia do Zayon segue sem ligação com
KEY/créditos do FF; `OverlayService` do Zayon foi copiado com o nome
original e **não** substitui nem renomeia o `GameOverlayService` do
FF; não há integração.

### 12.2 Convenção de pacotes e remap adotados

- `defpackage/*` → `package com.example.ui.zayon;` (regra da tarefa).
- `com.zayon.optimize.*` **mantém o pacote original** no destino
  (`app/src/main/java/com/zayon/optimize/{core,touch,overlay,sound,ui}/`).
  Motivos: (1) os símbolos JNI são package-bound
  (`Java_com_zayon_optimize_core_ZyCore_*`,
  `Java_com_zayon_optimize_touch_TouchBridge_*`) — mover o pacote
  quebraria até a identidade da classe nativa; (2) arquivos já
  copiados por outras frentes importam
  `com.zayon.optimize.core.ZyCore` — manter o pacote faz esses
  imports resolverem em vez de ficarem pendurados. A tarefa só
  determinava o remap de `defpackage` e de `R`.
- `import com.zayon.optimize.R;` → `import com.example.R;` em **todos**
  os arquivos copiados (o `R` do FF é `com.example.R`).
- `import defpackage.X;` → `import com.example.ui.zayon.X;`.
- `import com.zayon.optimize.MainActivity;` →
  `import com.example.MainActivity;` (o `MainActivity` do FF é
  `package com.example`).
- `import com.zayon.optimize.ui.ZyTextView;` /
  `import com.zayon.optimize.ui.ZyBox;` →
  `import com.example.ui.zayon.ZyTextView;` /
  `import com.example.ui.zayon.ZyBox;` (já estavam no destino com
  esse pacote).
- Renames comprovados, aplicados **só em linhas de código** (linhas de
  comentário/proveniência preservadas): `el0` →
  `HueShiftContextWrapper` (`er`, `jc0`, `u10`, `s00`, `e40` usam
  `el0.a(...)`); `hl0` → `OverlayMacroConfig` (`kc0`, 5 usos);
  `nk` → `OverlayPanelView` (`OverlayPanelController`, 4 usos:
  campo `m0`, `new nk(...)`, `nk nkVar`); `dl0`/`v20` sem uso real
  como tipo nos arquivos copiados (só comentários/proveniência e a
  variável local `dl0Var` em `nk0.java`, mantida).
- `TouchTestActivity.java`: ganhou
  `import com.example.ui.zayon.gamelab.ScoreRingView;`
  (na origem é o mesmo pacote `com.zayon.optimize.ui.gamelab`, sem
  import; no destino `ScoreRingView` vive em
  `com.example.ui.zayon.gamelab`).
- Quebra de linha preservada byte a byte: 14 arquivos da origem são
  CRLF (`OverlayService`, `ViewCompat`, `ViewCompatApi21Impl`,
  `ViewCompatApi23Impl`, `WindowInsetsCompat`,
  `TokenSheetBackgroundDrawable`, `TokenGaugeView`, `NetworkMonitor`,
  `NetworkMonitorProbeCallback`, `NoConnectionDialog`,
  `GameLabFragment`, `mx2`, `ko1`, `zj1`); a primeira cópia os
  converteu para LF (diff de 2× linhas) e foi refeita com
  preservação de CRLF — o diff final de cada arquivo mostra só as
  linhas de remap (ex.: `OverlayService` 68 linhas de diff = 34
  imports; `OverlayPanelController` 12 linhas).

### 12.3 Copiados nesta etapa (82 .java + 2 recursos = 84 commits)

Um arquivo por commit, sempre com `git status` antes e
`git add <arquivo>` (nunca `git add -A`). Ordem: dependências antes
dos consumidores.

| Commit | Arquivo (destino) | Origem |
|---|---|---|
| `2f1fdff` | `com/zayon/optimize/core/ZyCore.java` | `com/zayon/optimize/core/ZyCore.java` (154 linhas) |
| `ce51c9a` | `com/zayon/optimize/core/Integrity.java` | `com/zayon/optimize/core/Integrity.java` (106) |
| `1bb1ba7` | `com/zayon/optimize/core/a.java` | `com/zayon/optimize/core/a.java` (16) |
| `2f26afe` | `com/zayon/optimize/touch/TouchBridge.java` | `com/zayon/optimize/touch/TouchBridge.java` (28) |
| `e23bbb5` | `com/zayon/optimize/touch/TouchRunner.java` | `com/zayon/optimize/touch/TouchRunner.java` (34) |
| `09b9fbe` | `com/zayon/optimize/overlay/OverlayService.java` | `com/zayon/optimize/overlay/OverlayService.java` (411) |
| `f90f3c3` | `com/zayon/optimize/overlay/ResolutionManager$BootReceiver.java` | idem (51) |
| `d537a2c` | `com/zayon/optimize/overlay/ResolutionManager$RevertReceiver.java` | idem (23) |
| `f4dea69` | `com/zayon/optimize/sound/SoundRunner.java` | `com/zayon/optimize/sound/SoundRunner.java` (238) |
| `bbd43d2` | `com/zayon/optimize/ui/gamelab/TouchTestActivity.java` | `com/zayon/optimize/ui/gamelab/TouchTestActivity.java` (414) |
| `a4e0507` | `com/zayon/optimize/ui/gamelab/TouchTestView.java` | `com/zayon/optimize/ui/gamelab/TouchTestView.java` (551) |
| `ee2c266` | `t70.java` | `defpackage/t70.java` (33; dep de `ZyCore`) |
| `cfe2347` | `f01.java` | `defpackage/f01.java` (49; dep de `Integrity`) |
| `ae83068` | `ReceiverPendingResultRunnable.java` | `defpackage/ReceiverPendingResultRunnable.java` (42) |
| `0fb10ca` | `SoundPlaybackCallback.java` | `defpackage/SoundPlaybackCallback.java` (12) |
| `28f7d92` | `SoundConfigFileObserver.java` | `defpackage/SoundConfigFileObserver.java` (16) |
| `50f8ddc` | `AttributionSpoofContextWrapper.java` | `defpackage/AttributionSpoofContextWrapper.java` (16) |
| `eb01a6c` | `PackageSpoofContextWrapper.java` | `defpackage/PackageSpoofContextWrapper.java` (28) |
| `bb8ef89` | `WindowInsetsControllerImpl.java` | `defpackage/WindowInsetsControllerImpl.java` (157) |
| `c3f697d` | `WindowInsetsControllerImpl31.java` | `defpackage/WindowInsetsControllerImpl31.java` (20) |
| `d86e4bc` | `InsetsCompat.java` | `defpackage/InsetsCompat.java` (49) |
| `72a693a` | `WindowInsetsApplyListener.java` | `defpackage/WindowInsetsApplyListener.java` (12) |
| `4273300` | `gd1.java` | `CODIGO_DESCOMPILADO/java/defpackage/gd1.java` (24; dep de `Integrity`, só na bruta) |
| `a5ac82c` | `vc1.java` | `CODIGO_DESCOMPILADO/java/defpackage/vc1.java` (23; dep de `Integrity`, só na bruta) |
| `d79a64f` | `ll0.java` | `defpackage/ll0.java` (33; dep de `OverlayService`) |
| `da826e5` | `ViewCompatApi21Impl.java` | `defpackage/ViewCompatApi21Impl.java` (39) |
| `74f1ccf` | `ViewCompatApi23Impl.java` | `defpackage/ViewCompatApi23Impl.java` (21) |
| `53da993` | `WindowInsetsCompat.java` | `defpackage/WindowInsetsCompat.java` (105) |
| `4fc1f0b` | `ViewCompat.java` | `defpackage/ViewCompat.java` (318) |
| `1831793` | `TokenSheetBackgroundDrawable.java` | `defpackage/TokenSheetBackgroundDrawable.java` (87) |
| `818307d` | `TokenGaugeView.java` | `defpackage/TokenGaugeView.java` (81) |
| `c09e66e` | `TokenBalanceSheet.java` | `defpackage/TokenBalanceSheet.java` (325) |
| `9b72e49` | `OverlayPanelStateRunnable.java` | `defpackage/OverlayPanelStateRunnable.java` (31) |
| `e122d19` | `OverlayPanelDismissedSupplier.java` | `defpackage/OverlayPanelDismissedSupplier.java` (25) |
| `2e73a75` | `OverlayServiceStateSupplier.java` | `defpackage/OverlayServiceStateSupplier.java` (23) |
| `d55ed41` | `OverlayDnsFailureCallback.java` | `defpackage/OverlayDnsFailureCallback.java` (26) |
| `536ebb2` | `OverlayStatsUpdater.java` | `defpackage/OverlayStatsUpdater.java` (68) |
| `675b083` | `OverlayToastHideRunnable.java` | `defpackage/OverlayToastHideRunnable.java` (32) |
| `53dc761` | `OverlayToggleToastRunnable.java` | `defpackage/OverlayToggleToastRunnable.java` (54) |
| `564b9d4` | `OverlayPanelAnimatorListener.java` | `defpackage/OverlayPanelAnimatorListener.java` (23) |
| `89cc384` | `NetworkOptimizerSyncRunnable.java` | `defpackage/NetworkOptimizerSyncRunnable.java` (24) |
| `7d4f3b9` | `ForegroundWatcherRetryRunnable.java` | `defpackage/ForegroundWatcherRetryRunnable.java` (34) |
| `f144f37` | `FontResourcesCompat.java` | `defpackage/FontResourcesCompat.java` (109) |
| `a832620` | `SoundRunnerSyncRunnable.java` | `defpackage/SoundRunnerSyncRunnable.java` (52) |
| `d97c5bb` | `OverlayStatsSampler.java` | `defpackage/OverlayStatsSampler.java` (61) |
| `45faa4e` | `OverlayPanelAnimator.java` | `defpackage/OverlayPanelAnimator.java` (57) |
| `ab0a631` | `OverlayResolutionBridge.java` | `defpackage/OverlayResolutionBridge.java` (61) |
| `df6e113` | `OverlayToastView.java` | `defpackage/OverlayToastView.java` (111) |
| `e08a269` | `OverlayPanelTicker.java` | `defpackage/OverlayPanelTicker.java` (142) |
| `c1a9762` | `OverlaySlidersView.java` | `defpackage/OverlaySlidersView.java` (178) |
| `bfcd191` | `OverlayHudFrameView.java` | `defpackage/OverlayHudFrameView.java` (205) |
| `698c38e` | `OverlayFpsGaugeView.java` | `defpackage/OverlayFpsGaugeView.java` (259) |
| `f33546b` | `OverlayFeatureSlotsView.java` | `defpackage/OverlayFeatureSlotsView.java` (243) |
| `8a8be05` | `OverlayFeatureCatalogView.java` | `defpackage/OverlayFeatureCatalogView.java` (231) |
| `a586844` | `OverlayControlsView.java` | `defpackage/OverlayControlsView.java` (151) |
| `e4ca903` | `OverlayLogoEffectView.java` | `defpackage/OverlayLogoEffectView.java` (164) |
| `74cb915` | `fr.java` | `defpackage/fr.java` (147) |
| `230639b` | `er.java` | `defpackage/er.java` (64; `el0` → `HueShiftContextWrapper`) |
| `ffa1cc9` | `jc0.java` | `defpackage/jc0.java` (76; `el0` → `HueShiftContextWrapper`) |
| `cab20ec` | `kc0.java` | `defpackage/kc0.java` (128; `hl0` → `OverlayMacroConfig`) |
| `56636c2` | `OverlaySoundController.java` | `defpackage/OverlaySoundController.java` (332) |
| `e46a8ba` | `OverlayResolutionView.java` | `defpackage/OverlayResolutionView.java` (1914) |
| `41123e8` | `NetworkOptimizer.java` | `defpackage/NetworkOptimizer.java` (155) |
| `52b0534` | `NotificationBlocker.java` | `defpackage/NotificationBlocker.java` (92) |
| `83549b8` | `ShowTouchesHelper.java` | `defpackage/ShowTouchesHelper.java` (70) |
| `929e3ab` | `NetworkPingMonitor.java` | `defpackage/NetworkPingMonitor.java` (163) |
| `3143f85` | `NetworkMonitor.java` | `defpackage/NetworkMonitor.java` (438) |
| `8c34a80` | `NetworkMonitorProbeCallback.java` | `defpackage/NetworkMonitorProbeCallback.java` (75) |
| `5c62d8a` | `NoConnectionDialog.java` | `defpackage/NoConnectionDialog.java` (575) |
| `bb4066d` | `ForegroundAppWatcher.java` | `defpackage/ForegroundAppWatcher.java` (49) |
| `7ddb20f` | `ForegroundAppUpdateRunnable.java` | `defpackage/ForegroundAppUpdateRunnable.java` (42) |
| `657b69b` | `ThermalToastView.java` | `defpackage/ThermalToastView.java` (214) |
| `6cdd526` | `SplashOverlayView.java` | `defpackage/SplashOverlayView.java` (278) |
| `77818ce` | `TouchSensitivityPanelView.java` | `defpackage/TouchSensitivityPanelView.java` (1029) |
| `38ee1bf` | `GameLabFragment.java` | `defpackage/GameLabFragment.java` (359) |
| `0f81160` | `OverlayTheme.java` | `defpackage/OverlayTheme.java` (517) |
| `546356e` | `OverlayPanelController.java` | `defpackage/OverlayPanelController.java` (2056; `nk` → `OverlayPanelView`) |
| `5a393ee` | `OverlayPanelView.java` | `defpackage/OverlayPanelView.java` (1252) |
| `1ce6770` | `OverlayServiceRunnable.java` | `defpackage/OverlayServiceRunnable.java` (32) |
| `6957e0c` | `mx2.java` | `CODIGO_DESCOMPILADO/java/defpackage/mx2.java` (97; dep de `xp3`, só na bruta) |
| `cb723b6` | `ko1.java` | `CODIGO_DESCOMPILADO/java/defpackage/ko1.java` (106; dep de `xp3`, só na bruta) |
| `a621c01` | `zj1.java` | `CODIGO_DESCOMPILADO/java/defpackage/zj1.java` (13; dep de `xp3`, só na bruta) |
| `66aea8d` | `res/drawable-nodpi/sensi_preview.webp` | `app/src/main/res/drawable-nodpi/sensi_preview.webp` (131.190 bytes, byte-idêntico) |
| `62fef45` | `res/layout/activity_touch_test.xml` | `app/src/main/res/layout/activity_touch_test.xml` (idêntico) |

### 12.4 Já presentes verificados (outras frentes — sem duplicar)

Verificados por `git log` (commit que adicionou) + existência no
destino; nenhum foi recommitado aqui:

| Arquivo | Commit que adicionou |
|---|---|
| `j5.java` | `7fa3ba0` |
| `RamUtils.java` | `6a4aaf5` |
| `al0.java` | `778ef06` |
| `nk0.java` | `1295b02` |
| `lk0.java` | `47e2c64` |
| `l8.java` | `542afa4` |
| `i51.java` | `b55a6c2` |
| `mk.java` | `2ade94f` |
| `qk.java` | `457319a` |
| `ok.java` | `9df7b89` |
| `lk.java` | `03b5ffe` |
| `ec.java` | `0b38869` |
| `u10.java` | `3c404b8` |
| `v10.java` | `ebc9f7c` |
| `s00.java` | `bae4c97` |
| `gp3.java` | `15141d6` |
| `d40.java` | `21c7fe7` |
| `e40.java` | `bba5129` |
| `kz0.java` | `c0a267a` |
| `xy0.java` | `f8a40ef` |
| `yy0.java` | `fe0a783` |
| `bz0.java` | `531654f` |
| `dk0.java` | `2e64c4e` |
| `xm.java` | `42ce0ef` |
| `RamCleanEffectView.java` | `4538fa2` |
| `xp3.java` | `7d8458a` |
| `TokenCoinView.java` | `170b9dd` |
| `PermissionPromptOverlay.java` | `452c69d` (já presente no início da etapa) |

Recursos já presentes (verificado por `grep` + comparação de valor
com a origem, sem nenhuma adição nesta etapa): **todas** as strings
referenciadas pelos arquivos copiados — `hd_*`, `tp_*` (incl.
`tp_tut_*`), `sg_*`, `fx_heat_*`, `fx_toast_*`, `mo_res_*`,
`mo_fgs_*`, `mo_space_*`, `mo_announce_*`, `sh_*`, `gl_*`,
`hm_tagline`, `ft_empty`, `hd_dns_reverted` — e **todas** as cores
`zy_*` referenciadas (`zy_res_*`, `zy_sg_*`, `zy_heat_*`, `zy_mc_*`,
`zy_cr_*`, `zy_lt_*`, `zy_gl_*`, `zy_coin_*`, `zy_ov_*`). Uma frente
paralela já tinha completado a base: `d2eeda0` ("1064/1064" strings).
Valores conferidos por amostragem (`hd_batt_saver_on`,
`zy_res_bar` idênticos à origem). Drawables `ic_check_circle`,
`ic_error`, `ic_radar`, `ic_token_zayon`, `ic_zayon_mark`,
`ic_workspace_premium` já estavam no destino. As únicas referências
de recurso sem chave real são prefixos usados com `getIdentifier`
(`R.string.hd_res_`, `R.color.zy_`) — não são chaves ausentes.

### 12.5 Irrecuperáveis (motivo concreto + verificação de existência)

**Sem fonte na origem:**
- `ResolutionManager.java` — não existe em lugar nenhum da origem
  (busca em `app/src` + `CODIGO_DESCOMPILADO`): só os dois receivers
  internos foram reconstruídos; a classe externa não tem `.java`.
  Os receivers foram copiados mesmo assim (§12.3).

**Binários nativos (regra da tarefa: não copiar `.so` nem `.cpp`):**
- `libzycore.so` (169.776 bytes, só em `ORIGINAIS/`) — binário ARM64
  sem fonte; comandos `ovCmd`/`vxCmd` ofuscados dentro dele (§3).
- `libtouch_engine.so` (91.456 bytes, só em `ORIGINAIS/`) — binário
  ARM64 sem fonte; símbolos `Java_com_zayon_optimize_touch_*`.

**Classes de biblioteca decompiladas (não são código do app):**
- `AppCompatActivity.java` (783 linhas, `defpackage`) — AppCompat do
  androidx decompilado; o FF **não tem** a dependência `appcompat`
  (confirmado em `gradle/libs.versions.toml` e no cabeçalho de
  `GameSpaceActivity.java`). `TouchTestActivity` referencia a base
  `com.example.ui.zayon.AppCompatActivity`, que não existe.
- `Fragment.java` (497 linhas, `defpackage`) — Fragment do androidx
  decompilado; nenhuma importação `androidx.fragment` existe no
  destino, então o remap para a classe real não foi verificado.
  `GameLabFragment` estende `Fragment` e `NetworkMonitor` usa
  `Fragment` — referências pendentes.
- `ba3.java` (1397 linhas, `defpackage`) — `AppCompatDelegate`
  decompilado, implementa 13 interfaces (`he0`, `ye0`, `q71`, `u41`,
  `lc`, `gg1`, `tw4`, `ry1`, `sj2`, `vd0`, `o14`, `ew2`, `z72`); o
  próprio `TouchTestActivity.java:47,155` diz que `ba3` "is not part
  of the Game Lab reconstruction".
- `Constants` / `ServiceStarter` / `Metadata`
  (`com.google.firebase.messaging.*`) — classes do SDK Firebase,
  só na árvore bruta; `OverlayPanelController`, `OverlayService` e
  `xp3` as importam. Não copiadas.
- `Status` (`com.google.android.gms.common.api.Status`, 21 linhas) —
  classe do Play Services; `f01.java` usa `new Status(...)`. Não
  copiada.
- `AdbProtocol` (`io.github.muntashirakon.adb`) — biblioteca ADB;
  `mx2` a importa. Não copiada.
- Cadeia de ads/ExoPlayer de `mx2`/`ko1`: `dl4`, `wj1`, `uy3`,
  `ux3`, `fx3`, `zw0`, `da3` (+ `o32`, `sa3`, `f13`, `u13`, `a23`,
  `lj2`, `mj2`, `hl4` e os demais nomes de `mx2`) — só na árvore
  bruta, sem fecho (cada um puxa outros). `mx2`/`ko1`/`zj1` foram
  copiados como determinado pela tarefa; a cadeia abaixo deles, não.
- Cadeia de impl do `WindowInsetsCompat` (androidx-core): 8 arquivos
  `WindowInsetsImpl`, `Impl20` (381 linhas), `Impl21`, `Impl28`,
  `Impl29`, `Impl30`, `Impl31`, `Impl34`, `Impl35` — cada Impl puxa
  7 `WindowInsetsBuilderImpl*` + `DisplayCutoutCompat` +
  `DisplayShapePath` + `WindowInsetsTypeImpl30/34`; cadeia sem fecho.
  `ViewCompat`/`WindowInsetsCompat`/`WindowInsetsControllerImpl`
  foram copiados (§12.3), mas a cadeia de impl não fecha com cópia.

**Domínio de outra frente:**
- `HomeFragment.java` (1146 linhas, `defpackage`) — frente Home;
  `NetworkMonitor.java:271-272` faz `instanceof`/cast para ele.
- `HomeActionRunnable.java` (`o40`, 107 linhas) — frente Home
  (animação do hero); `TokenBalanceSheet` o recebe como parâmetro
  de construtor; depende de `HomeFragment`.

**Só na árvore bruta, nunca reconstruídos em `app/src`:**
- `v1` (PrivilegeManager bruto) — o FF já tem `PrivilegeManager`
  próprio; `xp3` o referencia.
- Micro-classes (~90 nomes, verificados por `find` em `app/src` vs
  `CODIGO_DESCOMPILADO/java`): `a81`, `ac0`, `ad1`, `ai0`, `am0`,
  `bm0`, `bw2`, `ci0`, `ck0`, `cm0`, `d23`, `d81`, `dd0`, `dd1`,
  `dj0`, `dm0`, `eg2`, `ek0`, `f11`, `f12`, `f14`, `f31`, `f33`,
  `f40`, `fc0`, `fd0`, `fk0`, `fm0`, `fw0`, `g40`, `g90`, `h23`,
  `hd1`, `hi3`, `hk0`, `hm0`, `hs0`, `hu3`, `hy1`, `i11`, `i12`,
  `i43`, `ia3`, `ic0`, `il0`, `io0`, `jc1`, `k52`, `ki0`, `kk0`,
  `kl0`, `kv4`, `lh0`, `ml0`, `n00`, `n81`, `nj0`, `nw4`, `o60`,
  `oh0`, `ok0`, `pc3`, `pk0`, `pz0`, `q21`, `q33`, `q41`, `qk0`,
  `qt0`, `r41`, `r71`, `rk0`, `rt0`, `ry0`, `s52`, `s71`, `sd1`,
  `sh0`, `sy0`, `t71`, `ta3`, `th0`, `tk0`, `tt0`, `tv3`, `ub3`,
  `uk0`, `v71`, `vk0`, `w52`, `x63`, `xk0`, `yf0`, `zc1`. Incluem
  dependências de `OverlayPanelController`/`OverlayPanelView`
  (`qt0`, `rt0`, `tt0`, `ai0`, `ci0`, `hs0`, `hu3`, `ic0`, `ml0`,
  `ok0`, `pk0`, `qk0`, `r41`, `uk0`, `vk0`, `xk0`, `yf0`),
  de `OverlayTheme` (`ck0`), de `er` (`io0`), de
  `TouchSensitivityPanelView` (`f11`, `f12`, `f14`, `fm0`), de
  `gd1`/`vc1` (`ad1`, `dd1`, `hd1`, `jc1`, `q21`, `sd1`, `zc1`) e
  de `mx2` (cadeia de ads). Exceção feita só para `mx2`/`ko1`/`zj1`
  e `gd1`/`vc1`, nomeados como dependências diretas nesta tarefa.

### 12.6 Referências pendentes nos arquivos copiados (não fecham)

Além dos irrecuperáveis acima, estes imports/referências continuam
pendentes nos arquivos copiados — cópia feita, fecho não:
`com.example.ui.zayon.AppCompatActivity` (`TouchTestActivity`),
`Fragment` (`GameLabFragment`, `NetworkMonitor`), `ba3`
(`TouchTestActivity`), `HomeFragment` (`NetworkMonitor`,
`HomeActionRunnable`), `HomeActionRunnable` (`TokenBalanceSheet`),
`com.google.android.gms.common.api.Status` (`f01`),
`com.google.firebase.messaging.Constants` (`OverlayPanelController`,
`OverlayService`, `xp3` — este último já estava no destino),
`WindowInsetsImpl*` (`WindowInsetsCompat`,
`ViewCompatApi23Impl`), `dj0` (`WindowInsetsApplyListener`),
`v1` (`xp3`), `dl4`/`wj1`/cadeia ExoPlayer (`mx2`/`ko1`/`zj1`) e
as ~90 micro-classes da §12.5. Nada disso foi inventado nem
substituído; as referências foram mantidas como na origem.

### 12.7 Bloqueios de runtime (registrados, não impediram a cópia)

- `ZyCore`: `System.loadLibrary("zycore")` no inicializador estático;
  sem `libzycore.so` no destino, a classe quebra na carga
  (`UnsatisfiedLinkError`); `ovCmd`/`vxCmd`/`gfxPremiumCmd`/
  `fixTouchCmd` só existem dentro do `.so` ofuscado (§3). Economia
  do Zayon (`balance`, `tokenRow`, `premium*`, `sync`, `feature*`)
  sem ligação com KEY/créditos do FF.
- `TouchBridge.load()`: recusa qualquer caminho que não contenha
  `/com.zayon.optimize-` (§5); o APK do FF
  (`com.jonathha.ffgameoptimizer`) nunca satisfaz — `load()` sempre
  lança `IllegalArgumentException`. `TouchRunner` não tem chamador
  Java na origem. `SoundRunner`/`SoundRunnerSyncRunnable` chamam
  `TouchBridge.native*`, que só existiriam com o `.so` carregado.
- `j5.java:38` (caso 3) chama `ZyCore.sync()`; `l8` usa `j5`
  (`new j5(this)`); a cadeia de fontes `FontResourcesCompat` →
  `i51` → `l8` → `j5` → `ZyCore` está copiada, mas o runtime dela
  depende do `ZyCore`.
- `NetworkOptimizer` (`ovCmd` 8/9), `NotificationBlocker` (`ovCmd`
  13/14), `ShowTouchesHelper` (`ovCmd` 12), `GfxProfileApplier`
  (`ovCmd`/`vxCmd`), `TouchSensitivityPanelView`
  (`ZyCore.fixTouchCmd`, sem chamador Java) e o restore de
  `OverlayService`/`dk0` dependem de comandos que só existem no
  `.so`. `OverlayService` ainda exige `ZyCore.featureActive(0)` no
  gate (linha 325 da origem).
- Nada foi compilado nem testado (proibido pela tarefa); nenhum
  comportamento em aparelho é afirmado.

### 12.8 Contagem da frente (sem dupla contagem)

Escopo nomeado da tarefa (enumerado, não o "43" aproximado do
enunciado): Overlay/GFX 51 + ZyCore 7 (`ZyCore`, `Integrity`, `a` +
4 `Token*`) + Touch 6 + `OverlayService` 1 = **65 arquivos**.
**Todos os 65 estão presentes no destino** ao fim desta etapa:
50 copiados aqui (§12.3) + 15 já presentes (§12.4).
Dependências originais recuperadas junto: **45** (32 copiadas aqui
+ 13 já presentes). Recursos: 2 copiados aqui
(`sensi_preview.webp`, `activity_touch_test.xml`); strings
(1064/1064) e cores `zy_*` já presentes e verificados.
**Copiados nesta etapa: 84 arquivos (82 .java + 2 recursos), 84
commits. Ainda faltam: 0 arquivos nomeados.** Irrecuperáveis: §12.5
(~120 itens: 1 sem fonte + 2 `.so` + 15 classes de biblioteca/outra
frente/cadeias sem fecho + ~90 micro-classes só na árvore bruta).
O que resta é trabalho de outras frentes/decisões (fecho das
referências da §12.6, runtime da §12.7, integração — fora do
escopo copy-only desta frente).
