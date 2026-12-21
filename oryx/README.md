# oryX para Android

Mapeador de teclado e mouse para o Brawl Stars. Esta versão experimental funciona localmente no Android 14 ou posterior, sem root. O editor e o teste local funcionam sem permissões especiais. O teste completo e o mapeamento usam a Acessibilidade do Android e o [Shizuku](https://shizuku.rikka.app/download/) em modo ADB.

O uso de terceiros pode colocar sua conta em risco. Confira as [regras da Supercell](https://support.supercell.com/brawl-stars/pt/articles/fair-play-dont-be-a-cheat.html). O projeto não tem vínculo com a Supercell. Não há automação de jogo, leitura de memória do jogo, macros, mira automática ou análise da imagem.

## Primeira utilização

1. Instale o APK e abra **oryX** na tela que vai usar. Conecte um teclado e um mouse reconhecidos pelo Android, por USB ou Bluetooth.
2. Toque em **Celular** ou **Samsung DeX**. Em **Testar → Teste local**, segure W e mova o mouse com o botão esquerdo pressionado. Solte o botão sem soltar W. O indicador de movimento deve continuar aceso.
3. Se quiser testar o envio real, use o [guia oficial do Shizuku](https://shizuku.rikka.app/guide/setup/) para iniciá-lo por depuração sem fio. O Shizuku precisa ser iniciado de novo após cada reinicialização. Use uma rede confiável. No oryX, vá a **Configurar acesso** e autorize o app no Shizuku.
4. No mesmo painel, abra **Acessibilidade → Aplicativos instalados → oryX • Controles**. Leia o aviso do sistema e só prossiga se confiar no app. Alguns sistemas restringem a ativação para APKs obtidos fora da loja. Consulte a [orientação do Android](https://support.google.com/android/answer/12623953?hl=pt-BR).
5. Em **Testar → Teste completo**, aguarde o painel e toque em **Ativar** ou pressione F8. Faça o mesmo teste de movimento e veja a medição na parte inferior. Use **Sair** para terminar. Se o painel não aparecer ou o toque falhar, mantenha o mapeamento desligado.
6. Para ajustar o layout, abra a janela de destino pelo oryX. Ela começa pausada. Toque em **Ajustar**, arraste cada círculo até o centro do botão correspondente e salve. Use **Ativar** apenas depois de conferir a posição. Pause antes de navegar nos menus.

### Atalhos iniciais

| Entrada | Função |
| --- | --- |
| W, A, S, D | Movimentação, inclusive diagonais |
| Botão esquerdo (M1) | Segurar para mirar o ataque e soltar para disparar |
| Botão direito (M2) | Mirar e soltar o Super |
| Q, E | Acessório, hipercarga |
| F8 | Ativar ou pausar e devolver o mouse ao sistema |
| F9 | Abrir o editor ou descartar a edição |
| Esc | Encerrar o mapeamento |

Em **Teclas e mouse**, selecione a ação e pressione uma tecla ou escolha M1 a M5. Reutilizar uma tecla troca as duas funções. Algumas teclas e o clique direito podem ser reservados pelo sistema. Se necessário, remapeie o Super para uma tecla comum.

Em **Mira e movimento**, a direção do cursor usa o centro da janela como origem. No modo **Arrastar**, a direção depende do deslocamento desde o clique. O cursor continua sujeito às bordas físicas da tela. A sensibilidade controla quanto movimento leva o controle virtual ao raio máximo. Use o joystick de movimento fixo no jogo e alinhe o círculo correspondente.

### Celular e DeX

Os perfis salvam posições relativas à janela, teclas, sensibilidade e raios de forma independente. No DeX, abra o oryX no próprio monitor e maximize a janela de destino. O app usa o identificador da tela e os limites da janela em foco. O painel pausa ao mudar essas dimensões. Se a janela sair de foco, voltar ao app e iniciar uma nova sessão pode ser necessário. A compatibilidade com telas externas, o encaminhamento do mouse e as permissões variam conforme a One UI.

### Medição

- **Entrada até o oryX** mede do horário do evento informado pelo Android à chegada na fila do mapeador.
- **Processamento do oryX** mede da chegada à fila ao retorno da chamada ao Shizuku, incluindo o tempo na fila interna.
- **Total até o envio** mede do evento no Android ao retorno da chamada ao Shizuku. O primeiro toque confirma a janela de destino. Os demais são enviados em ordem, sem esperar confirmação de cada um, e continuam restritos ao mesmo aplicativo. Um toque recusado de forma assíncrona pode não gerar alerta. As medianas de etapas diferentes não devem ser somadas.
- **Recebimento no teste** mede até a chegada do toque à janela de teste. Não inclui o tempo que o periférico leva para informar o comando ao Android, a renderização da tela ou a rede do jogo. A resolução é de 1 ms.
- Os dois medidores mostram a mediana e o percentil 95 das últimas 256 amostras desde o início de uma sessão. A latência abaixo de 10 ms é uma meta e precisa ser verificada no aparelho.
- Para comparar periféricos, faça os mesmos movimentos por 30 segundos com cada conexão e compare os dois P95. Para medir o atraso até a imagem, filme junto o comando físico e a tela com uma câmera de alta velocidade.

## Privacidade e limites

O serviço pede acesso a janelas para identificar o pacote e os limites da janela em foco. Os filtros de entrada só são solicitados durante a sessão. O Android pode reservar o mouse globalmente, inclusive em outra tela, até a pausa. O envio de toque é restrito ao UID do Brawl Stars ou ao do próprio oryX no teste. Não há fallback para toque em janela desconhecida. A implementação usa APIs de sistema no processo autorizado pelo Shizuku. Alterações da Samsung ou do Android podem bloquear esse recurso.

Não há permissão de internet no APK. Os perfis ficam no aparelho, sem backup automático. Não são gravados textos digitados, histórico de teclas, imagens de tela ou conteúdo do jogo. O painel usa uma janela de acessibilidade. Para desativar tudo, encerre a sessão, desligue o serviço nas configurações de acessibilidade e revogue o acesso ao oryX no Shizuku.

## Desenvolvimento

Abra esta pasta no Android Studio ou use JDK 17, Gradle 8.11.1 e Android SDK 35 com Build Tools 35.0.0. O motor em Java não exige Android para os testes de lógica. A interface e a integração são nativas em Kotlin.

```sh
gradle :app:testBetaUnitTest :app:assembleBeta
```

O fluxo do GitHub Actions executa os testes do motor e verifica a assinatura do APK. Em uma janela de teste própria, valida visualmente a sequência de contatos e registra amostras de envio e recebimento. A etapa de emulador é exclusiva de uma máquina virtual descartável. Ela exercita o próprio app e não instala o Brawl Stars. Os artefatos de teste usam uma chave temporária da compilação. Na próxima atualização, uma mudança de chave pode exigir desinstalar a versão anterior, o que apaga os ajustes. Para manter atualizações, configure sua própria assinatura estável em ambiente privado.

