# Interface remota do FF Game Optimizer

O APK é responsável pela tela de KEY, pela identidade criptográfica do dispositivo, pela validação local da assinatura e pelo renderizador declarativo. As telas principais não são liberadas por código Kotlin local: o APK só abre a interface depois de validar a licença no Worker e instalar um bundle completo, assinado e baixado do bucket privado R2.

## Fluxo obrigatório

1. O APK abre na tela de KEY.
2. A tela confere a assinatura instalada com o fingerprint de release esperado.
3. O APK pede um desafio de uso único e responde com uma prova ECDSA P-256 da chave do Android Keystore.
4. O Worker confere pacote Android, fingerprint do certificado, formato do SHA-256 do APK, validade da licença e vínculo do dispositivo.
5. O APK exige um manifesto Ed25519 válido do Worker.
6. O Worker autoriza o download do ZIP no R2 somente após nova prova de dispositivo e licença ativa.
7. O APK confere tamanho e SHA-256, valida o ZIP e exige as oito telas obrigatórias antes de ativar o pacote.
8. Só então a Home e as demais telas são exibidas pelo renderizador nativo com layouts vindos do R2.

**Não existe fallback de Home local.** Bundle ausente, incompleto, inválido, incompatível ou não autorizado mantém o aplicativo bloqueado na área de ativação/erro. As classes de negócio continuam no APK para executar ações permitidas, mas a interface principal exibida ao usuário vem do bundle remoto.

## Estrutura do ZIP

O arquivo precisa ter `bundle.json` na raiz:

```text
remote-ui.zip
├── bundle.json
├── assets/
│   └── imagens e fontes opcionais
└── ui/
    └── dados visuais opcionais
```

São aceitos apenas `bundle.json` e arquivos em `assets/` ou `ui/`. Extensões aceitas: JSON, PNG, WebP, JPG/JPEG, TTF e OTF. HTML, JavaScript, WebAssembly, DEX, JAR, APK, SO e qualquer código executável são rejeitados. O APK não interpreta código baixado.

## Contrato de bundle.json

Campos obrigatórios no objeto raiz:

- `schema: 1`
- `appId: "com.jonathha.ffgameoptimizer"`
- `bundleVersion`: inteiro positivo e crescente
- `minAppVersionCode`: versão mínima do APK
- `screens`: objeto com exatamente as oito chaves abaixo

Telas obrigatórias:

A fonte atual do bundle está no repositório privado [Jonathha/app-optimizer-home](https://github.com/Jonathha/app-optimizer-home), em `remote-ui/bundle.json`. O arquivo transferido contém `bundleVersion: 5`, `versionName: 4.0.0` e `minAppVersionCode: 701`. O APK Release mantém o certificado de assinatura já configurado.


`home`, `free_fire`, `tweaks`, `history`, `logs_apps`, `logs_ping`, `settings`, `help`.

Cada tela possui `layout`. Um pacote com uma ou mais telas ausentes é rejeitado. O bundle-fonte não fica mais neste repositório Android; ele é mantido em `Jonathha/app-optimizer-home`.

## Componentes declarativos suportados

- Estrutura: `column`, `row`, `card`
- Conteúdo: `text`, `image`, `spacer`, `progress`
- Dados nativos renderizados em coleções: `active_apps`, `history_list`, `free_fire_versions`, `tweaks_list`
- Interação: `button`, `switch`

Texto: estilos `headline`, `title`, `label`, `body`. `column` pode usar `scroll: true`. `padding` e `spacing` são inteiros em dp. Profundidade máxima: 12; limite de 500 nós por tela e 100 filhos por contêiner.

## Valores expostos pelo app

`ram`, `thermal`, `storage`, `battery`, `optimizationStatus`, `lastOptimization`, `selectedPackage`, `shizukuStatus`, `optimizeProgress`, `optimizeStep`, `optimizeTotal`, `lastOptimizationOk`, `appliedTweaksCount`, `availableTweaksCount`, `historyCount`, `activeAppsJson`, `historyJson`, `tweaksJson`, `freeFireJson`, `deviceBrand`, `deviceModel`, `androidVersion`, `apiLevel`, `hardware`, `appsCount`, `appsSource`, `pingAverage`, `pingMin`, `pingMax`, `pingJitter`, `pingFailures`, `pingTotal`, `pingLast`, `pingRange`.

Os booleanos incluem `overlayEnabled`, `isOptimizing`, `lastOptimizationOk` e os IDs dos tweaks aplicados. `tweaks_list` recebe a lista real do catálogo Android, com suporte por versão/instalação, motivo de indisponibilidade, estado ativado e operação em andamento. `free_fire_versions` recebe somente as versões realmente instaladas e permite selecionar a versão ativa.

## Ações permitidas

Ações sem argumento: `optimize`, `settings`, `help`, `request_shizuku`, `launch_game`, `clear_history`, `logs_apps`, `logs_ping`, `restore_all_tweaks`, `back_home`, `navigate_free_fire`, `navigate_tweaks`, `navigate_history`.

Ações parametrizadas: `apply_tweak`, `restore_tweak`, `select_package`, `kill_app`, `set_ping_range`.

Ações de switch: `toggle_overlay` e `toggle_tweak`.

IDs de tweak aceitos: `tweak_art_compile`, `tweak_game_mode`, `tweak_refresh_rate`, `tweak_animation_scales`, `tweak_trim_cache_ram`, `tweak_logcat_buffer`, `tweak_disable_power_save`.

O renderizador chama apenas operações nativas previamente mapeadas no APK. IDs, argumentos, caminhos e tipos são validados; o bundle não pode executar métodos arbitrários.

## Publicação no R2

O painel web tem a aba **Interface do app**, que explica o fluxo e permite consultar o manifesto ativo e publicar ZIPs. O endpoint existente é `POST /api/app-update/publish`, com campos multipart `file`, `versionCode`, `versionName`, `minAppVersionCode`, `mandatory` e `changelog`. A sessão administrativa continua obrigatória para uploads feitos pelo painel. Antes de gravar no R2, o Worker abre o diretório central do ZIP, extrai e valida `bundle.json`, exige correspondência exata entre metadados e o pacote, confere as oito telas, componentes/ações permitidos, caminhos dos recursos e integridade CRC do manifesto. ZIP inválido é recusado antes do upload.

O repositório Android não contém atualmente um workflow `.github/workflows/worker-deploy.yml`. A publicação do bundle deve continuar pelo painel administrativo/endpoint autorizado do Worker até que uma automação de publicação a partir de `Jonathha/app-optimizer-home` seja configurada e testada. Não presumir que a simples transferência dos arquivos alterou a origem de publicação do R2.

O Worker calcula o SHA-256, grava o objeto com chave imutável em R2 privado e registra os metadados no D1. Versões são monotônicas: um `versionCode` já usado não pode receber conteúdo diferente; o mesmo pacote idêntico pode ser reenviado com segurança sem regravar a versão. O manifesto Ed25519 contém hash, tamanho, versão e política de atualização. Não torne o bucket público e não inclua credenciais no APK, ZIP ou frontend.
