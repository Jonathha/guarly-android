<div align="center">

# Guarly

**Android · Biblioteca de jogos · Game Space · Game Lab**

Uma interface organizada para gerenciar jogos, acompanhar informações do aparelho e utilizar os recursos do aplicativo com uma KEY válida.

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat&logo=kotlin&logoColor=white)
![Java](https://img.shields.io/badge/Java-ED8B00?style=flat)
![Gradle](https://img.shields.io/badge/Gradle-9.3.1-02303A?style=flat&logo=gradle&logoColor=white)

[Visão geral](#visão-geral) · [Arquitetura](#arquitetura) · [Mapa do código](#mapa-do-código) · [Desenvolvimento](#desenvolvimento)

</div>

---

## Visão geral

| Área | O que o usuário encontra |
| :--- | :--- |
| <img src="docs/assets/icons/home.svg" width="24" height="24" alt="" align="middle"> &nbsp; **Home** | Biblioteca de jogos, atalhos e informações da conta |
| <img src="docs/assets/icons/game.svg" width="24" height="24" alt="" align="middle"> &nbsp; **Game Space** | Interface dedicada à sessão de jogo e seus controles |
| <img src="docs/assets/icons/lab.svg" width="24" height="24" alt="" align="middle"> &nbsp; **Game Lab** | Informações do dispositivo e diagnósticos locais |
| <img src="docs/assets/icons/profile.svg" width="24" height="24" alt="" align="middle"> &nbsp; **Perfil** | Conta, plano, créditos e identidade visual |
| <img src="docs/assets/icons/settings.svg" width="24" height="24" alt="" align="middle"> &nbsp; **Ajustes** | Preferências, informações e diagnóstico do aplicativo |

O Guarly utiliza componentes instalados no Android e módulos atualizáveis. O painel administrativo é mantido em um projeto separado, com acesso restrito.

## Arquitetura

~~~text
Guarly Android
├── app/              Base instalada (OB)
├── cloud-ui/         Interface, navegação e controladores
├── cloud-native/     Dependências e integração nativa
├── cloud-security/   Integridade de artefatos próprios
├── cloud/            Registro e compatibilidade dos módulos
├── tools/ci/         Validações e ferramentas de build
└── docs/             Guia de manutenção
~~~

| Componente | Responsabilidade | Guia |
| :--- | :--- | :--- |
| **OB** | Inicialização, KEY, sessão, integração Android e atualização | [app/README](app/README.md) |
| **Interface** | Telas reais, recursos visuais, navegação e dados | [cloud-ui/README](cloud-ui/README.md) |
| **Integrações nativas** | Dependências específicas de plataforma | [cloud-native/README](cloud-native/README.md) |
| **Integridade** | Verificação de componentes próprios | [cloud-security/README](cloud-security/README.md) |
| **Nuvem** | Revisões, compatibilidade e atualizações | [cloud/README](cloud/README.md) |
| **Validação** | Testes, critérios e revisão de alterações | [tools/ci/README](tools/ci/README.md) |

### Estado atual da organização modular

O registro oficial em [cloud/modules.json](cloud/modules.json) contém três módulos: `ui-shell`, `native-features` e `security-engine`. A apresentação vem sendo separada de seus controladores no código-fonte, sem duplicar telas.

> [!IMPORTANT]
> A divisão física das pastas **não significa** que a interface já seja um segundo pacote criptografado independente. Na revisão de interface `159451c`, a integração completa dessa arquitetura ainda não estava concluída. Preserve a autorização existente; não deduza comportamento em execução apenas pela organização dos arquivos.

## Mapa do código

| Quero trabalhar em... | Comece por |
| :--- | :--- |
| Composição das telas e abas | [main/presentation](cloud-ui/src/main/java/com/example/main/presentation/README.md) |
| Home, layout e animações | [home/presentation](cloud-ui/src/main/java/com/example/ui/zayon/home/presentation/README.md) |
| Dados apresentados na Home | [home/data](cloud-ui/src/main/java/com/example/ui/zayon/home/data/README.md) |
| Perfil, ajustes e identidade visual | [ui/zayon](cloud-ui/src/main/java/com/example/ui/zayon/README.md) |
| Game Space (interface) | [gamespace](cloud-ui/src/main/java/com/example/ui/zayon/gamespace/README.md) |
| Game Lab | [gamelab](cloud-ui/src/main/java/com/example/ui/gamelab/README.md) |
| Navegação | [ui/navigation](cloud-ui/src/main/java/com/example/ui/navigation/README.md) |
| Início da sessão e atualização | [app/README](app/README.md) |

## Desenvolvimento

### Ambiente

- Android Studio ou terminal com JDK 21, SDK Android 36.1 e ferramentas compatíveis.
- O projeto declara `minSdk 24`, `targetSdk 36` e utiliza o Gradle Wrapper 9.3.1.
- Leia o [guia de manutenção](docs/README.md) e as [orientações do projeto](AGENTS.md) antes de alterar arquivos.

### Testes de código-fonte

~~~bash
python3 -m unittest discover -s tools/ci/tests -p 'test_*boundary.py'
~~~

### Testes de unidade Android

~~~bash
./gradlew :app:testDebugUnitTest :cloud-ui:testReleaseUnitTest
~~~

Um teste aprovado não comprova, por si só, a renderização num aparelho real nem a integração de uma atualização. As etapas de compilação, validação e distribuição devem ser registradas separadamente.

<details>
<summary><strong>Como escolher a camada correta?</strong></summary>

Aparência e navegação pertencem à interface. Infraestrutura instalada e contratos Android pertencem à OB. A decisão de acesso permanece no fluxo de autorização existente. O registro de módulos é a referência do que realmente integra uma revisão, e não apenas os nomes das pastas.

</details>

---

<div align="center">

**Guarly** · Código organizado, compatibilidade preservada e alterações verificáveis.

[Guia de manutenção](docs/README.md) · [Registro de módulos](cloud/modules.json)

</div>
