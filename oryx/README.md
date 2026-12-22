# oryX 0.2.7 beta

No DeX, o painel acompanha a janela selecionada, inclusive se o oryX for aberto em outra tela. Para o Brawl Stars iniciado, use Abrir jogo → Usar janela aberta. Para o Chrome, use Meus jogos → Google Chrome · usar aba aberta → Vincular e aguardar. Clique dentro da janela desejada. Se o painel não aparecer, maximize a janela, feche o teclado virtual, use Procurar painel no oryX e volte ao jogo. O painel começa pausado. Use F8 para liberar o cursor e Esc para sair antes de trocar de aba.

Ao trocar de janela, o controle pausa e libera as entradas. Volte ao jogo e aperte F8 para retomar. Esc encerra. Se o jogo for fechado, use Encerrar sessão no oryX. O bloqueio da tela encerra a sessão.

Mapeador local de teclado e mouse para Android 14 ou posterior. Inclui um teste sem permissões, um laboratório de toques, perfis independentes para a tela do celular e o Samsung DeX e um editor sobre a janela do jogo. A compatibilidade com um jogo, browser ou modelo de aparelho específico precisa ser conferida no próprio dispositivo.

## Instalação e primeira partida

1. Instale o APK **oryX 0.2.7**. Se você usa o APK assinado da 0.2.5, toque em Atualizar e mantenha os perfis. Não desinstale a versão anterior. Se tiver a 0.2.0 em outro pacote, desative o serviço dela antes de ativar o novo.
2. Conecte teclado e mouse. Abra o oryX no monitor que vai usar e escolha **Celular** ou **Samsung DeX**. No DeX, maximize a janela. O mapeamento usa a tela e os limites da janela detectada. Se a janela mudar de tamanho, confira se as posições ainda coincidem.
3. Em **Testar → Teste local**, confira teclas e posições. Segure W, clique e mova o mouse. Solte o botão sem soltar W. O movimento deve continuar aceso. O teste local usa o cursor comum.
4. Para enviar toques, instale o [Shizuku](https://shizuku.rikka.app/download/) e siga o [guia de depuração sem fio](https://shizuku.rikka.app/guide/setup/) em uma rede confiável. O serviço precisa ser iniciado de novo após reiniciar o Android. Em **Configurar acesso**, autorize o oryX no Shizuku e leia o aviso de **Acessibilidade → Aplicativos instalados → oryX 0.2.7 • Controles**. Essas permissões são sensíveis. Conceda somente se confiar no aplicativo. Consulte a [orientação oficial do Android](https://support.google.com/android/answer/12623953?hl=pt-BR) se houver uma restrição.
5. Em **Testar → Teste completo**, aguarde o painel e use F8. Experimente movimento, ataque e acessório. Esc encerra. Veja **Latência** na página inicial. Se não houver painel ou resposta, pare e confira as permissões.
6. Escolha **Meus jogos**, selecione um jogo e toque em **Abrir jogo**. O painel começa pausado. Pressione F9, alinhe os botões por arraste e salve. Use F8 somente quando estiver na partida. Pause antes de abrir o chat, menus ou outras abas.

Verifique as regras de cada jogo. O uso de software de terceiros pode gerar punições, inclusive banimento. Consulte a [política da Supercell](https://supercell.com/en/safe-and-fair-play/pt/). Não há afiliação com os jogos. Não há combos automatizados, repetição de disparos, leitura de memória do jogo, assistência automática de mira ou análise da imagem.

## Atalhos

| Tecla inicial | Ação |
| --- | --- |
| W, A, S, D | Andar e combinar diagonais |
| M1 e M2 | Mirar o ataque ou o Super e soltar para disparar |
| Q | Arrastar o acessório a partir do ponto onde foi pressionado. Soltar para usar |
| E | Hipercarga |
| Espaço | Toque rápido no centro do ataque, ligado à posição de M1 |
| F6 | Recolher ou expandir o painel |
| F7 | Pausar e alternar entre perfis de personagem do mesmo jogo e tela |
| F8 | Ativar ou pausar e liberar o mouse |
| F9 | Abrir o editor ou descartar as edições ainda sem salvar |
| Esc | Encerrar a sessão |

**Teclas e mouse** permite escolher uma tecla comum, Shift ou Ctrl junto com outra tecla, M1 a M5 ou uma direção da roda. Pressione o modificador primeiro. Usar uma combinação ocupada troca os atalhos de lugar. Para Shift ou Ctrl sozinho, use os botões na tela. A roda gera uma pressão e liberação por evento de rolagem, portanto funciona melhor com Toque. Alguns botões podem ficar reservados ao Android.

## Editor e mira

- **Editar posições** ou **F9** abre o editor. Arraste para mover e toque em um círculo para mudar o atalho, o tipo, o tamanho e a opacidade ou para duplicar ou excluir. Ajuste o ganho individual nos controles de mira. Use **↕** para mover a barra se ela cobrir algum botão.
- **+ Botão** cria até 17 botões adicionais ou restaura controles desativados. O limite é de dez contatos simultâneos. A quantidade aceita pelo jogo pode ser menor. Desfazer e refazer funcionam durante a edição. Clique em **Salvar** para confirmar.
- **Segurar** mantém um dedo enquanto a tecla estiver pressionada. **Toque** pressiona e solta uma vez. **Alternância** mantém o dedo até pressionar de novo. **Mira direcional** usa o centro virtual. **Arrastar** usa o deslocamento desde a pressão. **Câmera ao segurar** desloca o dedo na área de câmera enquanto a tecla estiver pressionada.
- No menu **Mouse**, regule a sensibilidade geral e os dois eixos, inversão, suavização, aceleração adicional, zona morta da mira e raios. Para reduzir o atraso percebido, experimente suavização zero. Ajuste a mira central opcional, sua cor e tamanho. A mira é uma referência fixa.
- **Captura ao ativar F8** pede ao Android controle relativo e oculta o ponteiro enquanto a captura durar. O sistema exige foco numa janela do oryX. Alguns jogos podem pausar e o DeX pode recusar a captura. Se o jogo perder foco ou o mouse parar, use Esc, desligue a captura em **Mouse** e teste com o cursor visível. Nesse modo as bordas físicas limitam o movimento.
- **Configurações** contém o modo invisível, indicador de tecla e medidor de envio, além dos modelos FPS e MOBA. No modo invisível o painel desaparece depois de ativar, portanto mantenha o teclado conectado para pausar com F8. Os indicadores não aparecem nesse modo.

## Jogos, xCloud e perfis

**Meus jogos → Adicionar jogo** lista apps iniciáveis do perfil Android atual. Apps de sistema, serviços privilegiados e identidades compartilhadas podem ficar de fora. Escolha somente jogos em que tenha autorização para usar mapeamento. Toque no nome do perfil ao lado do jogo para criar uma cópia por personagem. Cada perfil é salvo separadamente por jogo e tela. **Configurações → Exportar perfil JSON** grava um layout. A importação cria uma cópia no jogo e na tela atuais. O arquivo não seleciona apps nem concede permissões.

**Meus jogos → Xbox Cloud Gaming** abre [xbox.com/play](https://www.xbox.com/play) no navegador escolhido e usa o modelo FPS ao criar um perfil novo. Termine o login com o painel pausado. Maximize o jogo e verifique se há controles de toque. Posicione a câmera numa região livre do lado direito. A câmera faz arrastes relativos e reposiciona o dedo ao atingir a borda. O perfil está associado ao aplicativo do navegador, não a uma aba. Encerre a sessão antes de trocar de aba. O oryX não emula um gamepad, não habilita controles de toque ausentes e não afeta a latência do streaming.

## Desempenho

A entrada é processada em uma fila própria com prioridade de exibição. O modo de desempenho máximo reaproveita buffers, envia o toque inicial e o primeiro deslocamento na mesma transação quando possível e solicita uma taxa de atualização alta ao sistema. O Android pode ignorar a solicitação. A redução de chamadas não garante uma latência específica. O modo pode aumentar o consumo.

Em **Latência**, cada etapa usa até 256 amostras recentes, com resolução de 1 ms. P95 indica o tempo que 95% das amostras não ultrapassaram.

- **Entrada até o oryX** mede do evento no Android à chegada no mapeador.
- **Processamento do oryX** inclui fila interna e retorno da chamada ao Shizuku.
- **Total até o envio** mede do evento no Android ao retorno dessa chamada. O primeiro toque confirma o roteamento. Eventos seguintes entram em ordem sem aguardar confirmação individual. Um toque recusado de modo assíncrono pode não gerar alerta.
- **Recebimento no teste** mede a chegada à janela do próprio oryX. Não inclui o tempo interno do periférico, a renderização da tela, o processamento do jogo nem a rede. Medianas de etapas diferentes não devem ser somadas.

Para comparar, faça o mesmo teste completo por 30 segundos com as mesmas teclas e mouse, salve a referência, mude apenas um ajuste e repita. Compare a mediana e o P95. Para medir até a imagem exibida, é preciso filmar o comando físico e a tela juntos.

## Privacidade e desenvolvimento

Sem permissão de internet no APK. O site do xCloud abre no navegador externo. Acessibilidade permite identificar janelas e filtrar eventos. O filtro de comandos é solicitado durante a sessão. Se a janela não estiver disponível na lista de acessibilidade, o serviço do Shizuku pode consultar a tarefa em primeiro plano e devolver apenas a tela, o identificador e os limites quando o app corresponde ao selecionado. O envio de toque via Shizuku verifica o UID do oryX e é direcionado ao UID do app selecionado ou do laboratório. Uma pausa libera contatos, inclusive as alternâncias. O Android pode reservar o mouse em mais de uma tela. Para desativar, use Esc, desligue o serviço de acessibilidade e revogue a autorização no Shizuku. Nenhum histórico de teclas, senha, texto digitado ou captura de tela é gravado. Os layouts ficam localmente, salvo exportação manual.

Use JDK 17, Android SDK 35, Build Tools 35.0.0 e Gradle 8.11.1. Abra esta pasta no Android Studio ou execute:

```sh
gradle :app:testBetaUnitTest :app:assembleBeta
```

O GitHub Actions compila, verifica a assinatura e executa um teste de entrada em um Android 15 virtual descartável, com Shizuku, periféricos virtuais e o laboratório do próprio app. Nenhum jogo é instalado nessa etapa. As betas usam uma chave de teste temporária da compilação. Exporte os perfis antes de atualizar porque uma assinatura diferente pode exigir a reinstalação.

A verificação opcional com `[comparar]` na mensagem do commit baixa o APK assinado da 0.1 de uma execução anterior, confere o SHA-256 e testa a sequência 0.1 → 0.2 → 0.2 → 0.1 no mesmo emulador. Cada rodada usa 60 ciclos manuais simulados. A comparação depende da retenção do artefato de referência no GitHub e não é necessária para compilar a 0.2.

## Atualizações a partir da 0.2.1

Use sempre o pacote dev.oryx.map.v21 e aumente versionCode a cada entrega. Os APKs do GitHub Actions usam um certificado descartável para testes e não devem ser instalados pelo usuário. Para distribuir, confira o hash do artefato de CI e execute localmente `bash ci/assinar.sh entrada.apk /pasta/privada saida.apk` com o Android SDK. O script confere o certificado fixo antes e depois da assinatura. Preserve o backup privado fora do Git. Nunca publique o arquivo de chave nem a senha. Abra o APK assinado no Android e selecione Atualizar sem remover a instalação anterior. O sistema pode exigir a reativação de serviços.
