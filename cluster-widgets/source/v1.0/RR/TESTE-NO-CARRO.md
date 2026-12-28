# R&R 1.0.0: teste no carro

Faça com o carro parado. Os itens marcados "rodando" são para um passageiro observar.

## Instalar

O tema não está publicado: vai direto do computador para a central. Precisa da versão de teste (debug) do Impulse instalada
e do computador na mesma rede do carro. O script copia só a pasta do tema e reinicia o Impulse (o cluster volta em uns 15 s).

1. Conectar: `& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" connect <IP DO CARRO>:5555`
2. Instalar, na raiz desta cópia do projeto: `.\scripts\Deploy-Theme-To-Car.ps1 -Theme RR`
3. No Impulse, escolher o tema **R&R** e conferir a versão 1.0.0.

Voltar atrás: escolher outro tema no Impulse. Depois disso o R&R pode ser apagado na mesma tela.

## Conferir

| Onde | O que olhar |
|---|---|
| Abertura | Tempo até aparecer; se há uma pausa logo no início |
| Tela normal | Luzes do carro sem texto embaixo; volante sem esconder nada; carro e faixas da central visíveis no meio |
| Card 0 | Quanto a asa direita cobre do card do carro |
| Card 1 | Cima/baixo troca a linha, OK muda. **ESP: um único OK desliga**; religar em seguida |
| Card 3 | OK abre, cima/baixo altera, voltar retorna |
| Opções no app | "Luz", "Velocímetro" (Redondo), "Notch na base" (Desligado) e "Velocidade com navegação" (Ocultar) aparecem e funcionam |
| Mapa sem rota | Velocidade no centro; mapa de borda a borda; se o mapa real traz botões nas laterais |
| Mapa com rota | Seta, distância, rua, chegada e faixas certas no Android Auto; no CarPlay, só rua e distância, sem seta |
| Alerta de radar | Velocidade continua visível à esquerda |
| Aviso do carro | Nada do tema por cima do aviso à direita |
| Luz nova (0.10.0) | Fluidez da névoa e dos ponteiros ao acelerar e soltar; troca azul/verde sem engasgo; brilho do vidro da velocidade à noite |
| De dia | Números finos, menu e luzes verdes (READY, ESP) sobre o mapa claro |
| Rodando | Fluidez das estrelas; se os riscos distraem em velocidade alta |
| Bateria e força | Asa direita: uso claro, recuperação verde; 100 % só em aceleração forte |

Anotar: tela, card, mapa claro ou escuro, e uma foto do que estiver errado.
