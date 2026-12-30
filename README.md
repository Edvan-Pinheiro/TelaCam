# TelaCam

<p align="center">
  <img src="docs/assets/banner_hero_1600x900.png" alt="Banner oficial do TelaCam mostrando interface OLED esmeralda para captura HDMI via USB OTG" width="100%" />
</p>

<p align="left">
  <img src="https://img.shields.io/badge/Plataforma-Android%207%2B%20(API%2024%2B)-10B981?style=flat-square" alt="Android 7 ou superior" />
  <img src="https://img.shields.io/badge/Linguagem-Kotlin-0D1117?style=flat-square" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Licenca-MIT-34D399?style=flat-square" alt="Licenca MIT" />
  <a href="https://github.com/Edvan-Pinheiro/TelaCam/releases/latest" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/Release-v1.0.0-10B981?style=flat-square" alt="Baixar APK Release" /></a>
</p>

Aplicativo Android nativo em **Kotlin** para transformar smartphones e tablets com suporte **USB OTG / USB Host** em monitores HDMI portateis usando placas de captura USB UVC, com visualizacao de baixa latencia, captura de fotos JPG e gravacao de video MP4 em ate **1080p 60FPS**.

---

## Capturas Reais do Aplicativo

| Tela Inicial (Retrato) | Modo Paisagem em Uso | Seletor de Resolucao | Dispositivos USB |
| :---: | :---: | :---: | :---: |
| ![Tela inicial retrato](docs/prints/01_tela_inicial.png) | ![Modo paisagem em uso](docs/prints/02_em_uso.png) | ![Dialogo de resolucao](docs/prints/03_controles_ou_config.png) | ![Dialogo dispositivos USB](docs/prints/04_detalhe.png) |

---

## Funcionalidades Reais

- **Captura UVC via USB OTG (`UVCAndroid 1.0.13`):** Deteccao automatica ao conectar placas HDMI USB (classe UVC 14 / IAD 239) com prioridade para stream **MJPEG** sobre YUYV para evitar gargalos de largura de banda USB.
- **Resolucoes e Proporcoes Flexiveis:** Alternancia rapida entre resolucoes suportadas pelo hardware (`1080p 60FPS`, `720p 60FPS`, `2K`, `4K`) e modos de proporcao (`16:9`, `4:3`, `Ajustar`, `Expandir`) com espelhamento horizontal e modo tela cheia sem saltos de margem.
- **Foto Instantanea e Gravacao MP4:** Disparo com efeito visual e tatil salvando JPEG direto em `Pictures/TelaCam`, alem de gravacao MP4 exportada ao `Movies/TelaCam` via MediaStore com timer em fonte tabular (`tnum`).
- **Controle de Audio HDMI Seguro:** Silenciamento e reativacao na interface sem vazar estado mudo para o sistema operacional ao enviar o app para segundo plano (`onStop`).
- **Privacidade e Permissoes Minimas:** Apenas `CAMERA` (exigida pelo Android para acesso USB UVC), `WAKE_LOCK` e `WRITE_EXTERNAL_STORAGE` (restrita ate Android 9 / API 28). Permissoes de microfone (`RECORD_AUDIO`), leitura de galeria (`READ_MEDIA_*` / `READ_EXTERNAL_STORAGE` irrestrito), servico em segundo plano e metadados `dependenciesInfo` sao removidos no build.

---

## Identidade Visual e Downloads

<p align="left">
  <img src="docs/assets/icone_512.png" alt="Icone oficial do TelaCam" width="112" />
</p>

- **Download do APK assinado:** [GitHub Releases v1.0.0](https://github.com/Edvan-Pinheiro/TelaCam/releases/tag/v1.0.0)
- **Pagina do projeto:** [edvan.org/projetos/telacam/](https://edvan.org/projetos/telacam/)
- **Repositorio oficial:** [github.com/Edvan-Pinheiro/TelaCam](https://github.com/Edvan-Pinheiro/TelaCam)

---

## Como Compilar Localmente

```bash
git clone https://github.com/Edvan-Pinheiro/TelaCam.git
cd TelaCam
./gradlew assembleDebug
```

Para assinatura de release, defina as variaveis de ambiente fora do repositorio (`TELACAM_STORE_FILE`, `TELACAM_STORE_PASSWORD`, `TELACAM_KEY_ALIAS` e `TELACAM_KEY_PASSWORD`) e execute `./gradlew assembleRelease`.

---

## Estrutura do Projeto

```text
TelaCam/
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/telaview/capture/
│       │   ├── MainActivity.kt
│       │   ├── adapter/
│       │   ├── model/
│       │   └── utils/FileSaveUtils.kt
│       └── res/
├── docs/
│   ├── assets/
│   └── prints/
├── gradle/wrapper/
├── build.gradle
├── gradle.properties
├── settings.gradle
├── LICENSE
└── README.md
```

---

## Licenca

Distribuido sob a licenca **MIT**. Consulte o arquivo [LICENSE](./LICENSE) para mais detalhes.

---

Desenvolvido por **[Edvan Pinheiro](https://edvan.org)** · [contato@edvan.org](mailto:contato@edvan.org)
