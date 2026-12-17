# VOID Turbo v2.0.0

Utilitário nativo Android (**Kotlin + XML**) com visual minimalista **AMOLED (#000000)** em paisagem fixa, barra lateral flutuante corrigida e camada opcional avançada via **Shizuku** (sem Root).

## Novidades da v2.0.0

- **Introdução animada (Splash)** em tela cheia horizontal com feixe de luz central e emblema VOID.
- **Hub "Modo Jogo" em paisagem fixa**: telemetria no topo (Bateria, Temperatura, RAM e FPS), lista lateral de jogos, card central com fundo desfocado gerado dinamicamente e botão **Jogar** à direita.
- **Correção da barra lateral flutuante (Overlay)**:
  - Tratamento completo de exceções com log interno copiável.
  - Recálculo automático das coordenadas em `onConfigurationChanged` com trava de borda para a alça nunca sumir ao girar a tela.
  - `foregroundServiceType="specialUse"` compatível com Android 14+.
- **Nova barra lateral em 3 áreas**:
  - Atalhos rápidos personalizáveis (com tentativa de abrir em janela flutuante quando suportado pelo sistema).
  - Card de Desempenho / Boost (chaves rápidas + botão **Boost** com relatório real de RAM liberada).
  - Grade de ferramentas: Não Perturbe (DND), Mira customizável, Bloqueio de toque, Brilho fixo, Cronômetro de respawn, Print de tela (via Acessibilidade opcional), Configurações e Sair do Modo Jogo.
- **Integração opcional com Shizuku (sem Root)**:
  - Boost real via `am force-stop` nos apps selecionados (preservando jogo ativo, launcher e sistema).
  - FPS real via `dumpsys gfxinfo` / `SurfaceFlinger`.
  - Modo Jogo nativo (`cmd game mode performance/standard`) e taxa de atualização por jogo (restaurada automaticamente ao sair).
  - Compilação sob demanda (`cmd package compile -m speed -f`).
  - Exceção de economia de bateria (`dumpsys deviceidle whitelist`).
- **Perfil por jogo**, **Histórico de sessões** e **Log interno de erros**.

## Como compilar no GitHub Actions

1. Extraia o ZIP mantendo a estrutura raiz (`.github`, `app`, `gradle`, `build.gradle.kts`, `gradle.properties`, `settings.gradle.kts`, `README.md`).
2. Envie para o seu repositório no GitHub.
   - *Importante:* o upload pelo navegador costuma ignorar a pasta oculta `.github`. Se isso acontecer, edite/crie `.github/workflows/build-apk.yml` diretamente pelo site copiando o conteúdo do arquivo local.
3. Na aba **Actions**, aguarde o workflow `Build VOID Turbo Debug APK` ficar verde.
4. Baixe o artefato `VOID-Turbo-v2.0.0-debug`, extraia o `.apk` e instale.
   - Se tiver uma versão anterior com outro nome de pacote, desinstale-a antes para evitar dois apps VOID Turbo.

## Observações para MIUI / HyperOS (POCO X5 5G)

- Em **Configurações > Apps > VOID Turbo > Outras permissões**, ative **Exibir janelas pop-up em segundo plano** e **Início automático**.
- Para usar comandos de taxa de atualização/escrita via Shizuku em HyperOS/MIUI, ative também **Depuração USB (Configurações de segurança)** nas Opções do desenvolvedor.
