# VOID Turbo V3.0.0

Game Turbo leve, organizado e seguro para Android (otimizado para POCO X5 5G / HyperOS, sem root).

## Novidades da V3
- **Arquitetura organizada** em pacotes (`model`, `data`, `core`, `shizuku`, `service`, `ui`).
- **120 Hz seguro** como padrão dos jogos (somente modos nativos 60/120 Hz, backup automático antes de aplicar, restauração ao sair e botão de emergência).
- **10 efeitos sonoros futuristas** via `SoundPool` (`res/raw/*.wav`), sem pausar ou abaixar o áudio do jogo.
- **Animação de lançamento** (`VOID TURBO ENGAGED`) + transições GPU suaves + modo "Reduzir animações".
- **Barra lateral à prova de crashes** (construída com Views nativas + `ContextThemeWrapper`, submenu interno para ajustar **Mira** e **Configurações rápidas** sem sair do jogo).
- **Trava de Borda** (anti-toque acidental de palma).
- **Histórico com Gráfico Canvas** (FPS + temperatura + 1% Low + resumo copiável).
- **4 temas de cor** (Ciano VOID, Mono Branco, Carmesim, Âmbar) + ícones monocromáticos opcionais.
- **Backup JSON** completo e **Log de Crash** copiável em 1 toque.

## Como compilar no GitHub Actions
1. Extraia o conteúdo deste ZIP dentro da pasta do seu repositório no GitHub Desktop.
2. Faça **Commit** e **Push** para a branch `main`.
3. No GitHub, abra a aba **Actions**, clique na execução mais recente e baixe o artifact **`VOID-Turbo-v3.0.0-debug`**.
4. Instale o APK (o pacote é `com.voidturbo.v3`, pode conviver com a V2 durante os testes).
