# RC Lap Timer (Android)

Starter project Android nativo em Kotlin para cronometragem de carrinhos RC via CameraX.

## Abrir e executar
1. Instale Android Studio (versão recente).
2. Extraia o ZIP e abra a pasta `RCLapTimer` no Android Studio.
3. Aguarde a sincronização Gradle e conecte o Galaxy S24 com Depuração USB ativada.
4. Execute a configuração `app` no aparelho e conceda acesso à câmera.

## Como testar
- Coloque o celular fixo, enquadrando a linha de chegada no centro da imagem.
- Selecione a cor do carrinho no menu.
- Toque em INICIAR e faça o carrinho cruzar a linha.
- A detecção procura pixels da cor escolhida na faixa central da imagem e registra a volta.

## Limitações do protótipo
- Este código é um protótipo inicial, não uma solução de cronometragem certificada.
- A detecção por cor é heurística e pode gerar falsos positivos dependendo da luz, fundo, reflexos e velocidade.
- O contador de volta começa ao iniciar a sessão; idealmente, a primeira passagem deve ser tratada como linha de largada/armamento.
- O intervalo de 1,8 s evita múltiplos registros de uma mesma passagem; ajuste em `lastTrigger`.
- Para melhor precisão e robustez, próximo passo é adicionar uma tela de calibração da cor por amostragem real, ROI ajustável e detecção com rastreamento do objeto.
