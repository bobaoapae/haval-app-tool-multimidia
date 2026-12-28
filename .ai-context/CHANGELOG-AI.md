## 28/12/2026: VectorGT 1.0.1 (Potência transparente e mais alta com rota) e ar do carro sem deslocamento

- VectorGT: a tela Potência abre com o fundo transparente por padrão; quem já escolheu "Visível" continua com ele. Com o cartão de rota, faixas ou radar, as leituras sobem para logo abaixo do cartão e ficam mais próximas, entre os ícones do carro. A tela Velocidade já tinha como padrão a velocidade no centro/topo com fundo transparente.
- Barra inferior: a janela do app de ar do carro (`com.beantechs.hvac`) não é mais redimensionada, como já era com Configurações, Veículo e Energia. O redimensionamento move a folha 64 px para a direita e 30 px para baixo.
- Impulse Home 257ae02: o popup do ar volta a abrir assim que se sai do app de ar do carro (confirmado pelo dono).
- Mapa do Android Auto ausente em 28/12: na partida das 10:19 o serviço modificado foi montado tarde (`aa_early_mount beforeBoot=false result=2`) e ficou o serviço original. Volta ao desligar e ligar o carro. Ocorreu em 2 de 12 partidas registradas; causa da demora a confirmar.
- Testes: 1377, com as mesmas 11 falhas deste PC; 46 cenários dos temas; telas conferidas no simulador com rota, faixas e radar.

## 2026-12-28 — Botão OEM do ar: a janela fecha ao sair do app de ar do carro

- A janela de 60 s do botão OEM termina assim que outro app aparece, e o botão de ar da barra volta a abrir o nosso popup. Os 60 s ficam como reserva.
- A checagem roda fora da thread principal, porque o bloqueio fica preso durante os comandos `pm`.
- A confirmar no carro: tocar em OEM, sair do app de ar e tocar no botão de ar da barra.

## 2026-12-28 — VectorGT: dica do fundo na tela de potência

- A dica passa de "segure: fundo" para "segurar alterna o fundo".

## 2026-12-28 — ApexGT: recirculação corrigida; Telas mostra "Legado"

- ApexGT 1.0.24: `car.hvac.cycle_mode` 0 aparece como RECIRC. (aceso) e 1 como EXTERNO. Estava invertido. O comando não mudou.
- Telas: o selo dos temas antigos passa de "Descontinuado" para "Legado".
- VectorGT: dica da Navegação mais curta, para não encostar no mostrador com o mapa.

## 2026-12-28 — Segurar OK abre CarPlay/AA, consumo elétrico nas trips, toque arrastado na barra

- VectorGT, Navegação: segurar OK abre na central o CarPlay ou o Android Auto conectado (`OPEN_PROJECTION`, mesma escolha do ícone da barra; sem celular, abre a tela de conexão).
- VectorGT, Trip A e B: linha "Elétrico" (kWh/100), das chaves `avg_energy_consume_info_since_startup` e `..._since_reset`. A confirmar rodando: unidade e valor da Trip B.
- Barra inferior v2: arrastar pouco um ícone para cima, sem chegar a fechar, abre o app. Puxar além do limite e voltar não faz nada.
- Testes novos: `DockReleaseTest`.

## 2026-12-28 — v11 dentro da v10; temas novos em 1.0.0; botão OEM do ar-condicionado

- A v10 volta a ser a única branch de trabalho: recebe tudo o que estava na v11.
- VectorGT, G20 e R&R recomeçam em 1.0.0 (pedido do dono). Um carro com número maior precisa da cópia direta: a atualização pelo app compara versões.
- Ar-condicionado: o botão OEM do popup abre a janela de 60 s para o app nativo (`MSG_OPEN_OEM_CLIMATE`); precisa também do viewer com `ClimateHandoff.handBackToOem()`. A confirmar no carro.

## 2026-12-28 — Recirculação certa no R&R e no G20 (1.0.1); VectorGT 1.0.5

- `car.hvac.cycle_mode`: 0 recircula, 1 toma ar externo. O R&R mostrava e enviava o contrário no card 3; corrigido (▲ liga, ▼ desliga). O pacote do G20 foi refeito com a correção do menu compartilhado.
- O Default já estava certo (1 desenha o ar entrando no carro). O ApexGT ainda está invertido (`apex-menus.js`): não alterado, a confirmar.
- `G20/src/g20.js` (compartilhado): a potência animada do VectorGT era ativada em qualquer tema sem `G20Geometry` e quebraria o R&R no próximo build; agora depende de `G20Gauges.percent`.
- VectorGT: barras de velocidade e potência com 5% de transparência; letras das configurações em 23 px (eram 20, foram 26), 21 px ao lado do mapa.
- Validação: builds, 46 cenários, verificações do R&R e do G20 e navegador.

## 2026-12-28 — VectorGT 1.0.4: barras dos mostradores sólidas, brilho mais suave

- Os triângulos da barra vazia passaram para baixo do preenchimento (só um traço de 30% fica por cima) e o tom escuro do topo ficou mais claro; vale também para as barras do Lateral.
- Brilho um pouco menor nos mostradores e nos medidores de combustível e bateria.
- Validação: build, 46 cenários e navegador (Normal, Sport, Eco, mapa, Lateral).

## 2026-12-28 — VectorGT 1.0.3: mostradores mais vivos, opções do mapa entre colchetes

- Velocidade e potência: o vidro escuro passou para baixo do preenchimento, que fica sólido até o pé; brilho mais forte em volta. Sem filtro nem animação nova.
- Configuração da navegação: os valores que o OK muda aparecem entre colchetes na cor de destaque; ao lado do mapa a lista ficou um pouco mais larga.
- Validação: build, 46 cenários e navegador (Normal, Sport, Eco, mapa).

## 2026-12-28 — VectorGT 1.0.2: marcha com a velocidade à esquerda, unidades no gráfico, letras maiores

- Velocidade à esquerda: o lado direito mostra o mesmo da Potência (marcha; % em Sport; consumo em Eco), só no layout Normal.
- Gráfico de potência: "kW" pequeno ao lado de MAX, MIN e AVG. No de consumo, "kWh/100 km" não cabe em cada linha e aparece uma vez, sob "Trip".
- Cartão de navegação: distância, tempo e chegada de 22 para 27 px; rotas longas reduzem só o necessário (mínimo 20) para não cortar a chegada.
- Configurações: 20 para 26 px, coluna mais larga, nomes à esquerda e valores à direita; ao lado do mapa, 22 px.
- Validação: build, 46 cenários e navegador (Normal, Lateral, mapa, rotas longas, linhas sem sobreposição). O menu compartilhado (`G20/src/g20-menu.js`) mudou; o pacote do G20 não foi refeito.

## 2026-12-28 — VectorGT 1.0.1: ajustes do teste no carro

- Potência com o fundo oculto: rpm, %, kW e facetas sobem para cima dos ícones do carro; o gráfico também sobe. Com rota ativa, ficam abaixo do cartão de navegação, como antes.
- Combustível e bateria voltam ao azul e verde de sempre em Sport e Eco, e o brilho da barra fica mais forte e suave em todos os modos.
- Recirculação: o ícone estava invertido. No carro, `car.hvac.cycle_mode` 0 é recirculando e 1 é ar externo (como em BottomBarUI.kt e no Minimalist). A correção está em `G20/src/g20-menu.js`; o pacote do G20 não foi refeito, e RR e Default ainda leem o valor direto (a confirmar com o dono).
- A numeração segue a 1.0.0 da publicação: esta versão reúne o que foi testado como 1.0.162 a 1.0.165.
- Validação: build, 46 cenários e navegador. No carro (parado): 1.0.165 e o APK novo rodaram sem falhas; a janela de Telas com "Ocultar barras internas" abre certa.

## 2026-12-28 - VectorGT, G20 e RR em 1.0.0

- Numeração reiniciada para a primeira publicação (pedido do dono). Só versões mudaram; VectorGT recompilado.

## VectorGT 1.0.160 - facetas da potência somem e voltam em lugares sorteados

- Quatro das oito folhas de facetas somem uma por vez e voltam com facetas em outros lugares, sorteados entre os vazios. A folha só é redesenhada enquanto está invisível (animationiteration de facet-drift). As outras quatro ficam no lugar e levam a luz para fora.
- Conferido no navegador e pelo dono na prévia local. Falta medir quadros no carro.

## VectorGT 1.0.159 - lembra o layout e o menu depois de reiniciar

- Guarda o que o motorista escolhe pelas teclas: layout (vectorGTLayout), página do cartão 1 (vectorGTPage), viagem A/B (vectorGTTrip), modo da velocidade (vectorGTSpeedMode e vectorGTMapSpeed) e A/C, mídia ou telefone no cartão 3 (vectorGTService). VectorMemory em src/picker.js; grava uma vez, 0,8 s depois da última tecla.
- Páginas que o tema abre sozinho (chamada, rota nova) não são guardadas. O cartão (0, 1 ou 3) é do carro e continua fora.
- g20-menu.js é comum ao G20, que não tem VectorMemory e não muda.
- Animação da potência: só as facetas acesas são desenhadas (potência baixa ou zero deixa o fundo limpo) e os vazios são sorteados e mudam com o tempo. A luz não usa mais formas escuras por cima, que apareciam como sujeira. Seis folhas animadas só por opacidade, no lugar de cinco. Falta medir quadros no carro.
- Conferido no navegador, com reinícios simulados.

## VectorGT 1.0.158 - cartão 3 no Lateral igual com e sem o mapa

- No Lateral, o mapa trazia de volta a posição antiga do cartão 3 (65 px à esquerda, 50 px acima). A/C, mídia, telefone e lista ficam agora no mesmo lugar com e sem o mapa. Visto no carro na 1.0.157; correção conferida no navegador.

## VectorGT 1.0.157 e app - ocultar barras internas, cinza e cor personalizada das barras

- "Barras internas" (3 opções, 1.0.155) deu lugar a "Ocultar barras internas", liga/desliga, padrão desligado (vectorGTHideInnerBars, texto true/false). Vale em todas as cores e modos. No menu do painel: Internas, Visíveis ou Ocultas. A preferência antiga vectorGTInnerBars não é mais lida.
- "Cor das barras" ganhou Cinza escuro e Personalizada. Como as outras, valem com Adaptativo no modo Normal.
- "Cor da opção Personalizada" (vectorGTCustomSheet, #RRGGBB): escolhida em Telas; profiles.js cria os cinco tons e limita cores muito claras, porque há texto branco sobre as barras.
- App, TelasScreen.kt: com mais de 6 opções com imagem, os cartões ficam menores e cabem em uma linha. Vale para qualquer tema.
- Conferido no navegador; o app compila. Tela Telas não vista no carro.

## VectorGT 1.0.156 - ícone de voltar no aviso da chamada

- "Segurar voltar desliga" no cartão 3 do layout Normal usa agora o mesmo ícone do menu: uma regra trocava a fonte e perdia o ícone (VectorBack). No Lateral já estava certo. Conferido no navegador.

## VectorGT 1.0.155 - opções das barras internas; cartão de navegação entre as luzes

- Nova opção "Barras internas" (Coloridas, Cinza escuro, Sem barras), em todas as cores e modos, no Normal, no Lateral e sobre o mapa. "Sem barras" tira também o painel escuro que termina na borda delas.
- Nova opção "Barras internas na tela Velocidade" (2 barras, 1 barra). Padrão: 2, como era.
- As duas estão em Telas (com imagem) e no menu Configurações do tema ("Internas" e "Velocidade"). Preferências: vectorGTInnerBars e vectorGTSpeedBars. O menu é o g20-menu.js, comum ao G20, que não muda porque não tem essas opções.
- Cartão de navegação completo: 640 passa a 580 px, para ficar entre as luzes do carro (livre de x 665 a 1270). Forma e altura iguais; rua em 26 px.
- bake-options.py: imagens das opções novas; o reflexo novo ficava parado e estragava as de Animação.
- Conferido no navegador; não testado no carro.

## VectorGT 1.0.154 - cartão de navegação mais estreito, em hexágono

- Cartão completo: 760x128 passa a 640x148; compacto sobre o mapa: 548x100 passa a 480x118. A forma de baixo é a mesma; em cima entrou uma faixa de 20 px (18 no compacto) com os cantos inclinados. A borda de baixo não mudou, então faixas, velocidade e mapa ficam onde estavam.
- Nome da rua um pouco menor (32 para 28 px; 25 para 23 no compacto) para caber no cartão estreito; nomes muito longos continuam cortados com "...".
- Conferido no navegador: curva, faixas, rotatória, só texto, radar e nome longo, com e sem mapa. Não testado no carro.

## VectorGT 1.0.153 - cartão 3 do Lateral alinhado com o cartão 1

- Sem mapa, a lista (A/C, Mídia, Telefone) fica 65 px mais à direita, na mesma posição da do cartão 1; o conteúdo do A/C foi 65 px à direita e 50 px abaixo, mídia e telefone 40 px à direita e 45 px abaixo.
- Com mapa nada muda. Conferido no navegador com título longo, chamada ativa e MAX AUTO; não testado no carro.

## VectorGT 1.0.152 - sombra das barras desde o início; animações medidas no carro

- Sombra entre as barras: aparecia 1 s depois, com a barra de dentro já parada. Agora é da barra de fora: entra com ela e fica sempre lá, mesmo sem a de dentro, que já sai sombreada. O reflexo só chega à barra de dentro quando ela está no lugar.
- MAX AUTO por cima dos ícones: visto no carro com 1.0.145; já resolvido em 1.0.151 (linha própria acima), conferido no navegador.
- Medido no carro (1.0.145, parado, cartão 3, uma barra por lado, quadros reais do D3 por gfxinfo): Reflexos 57,1, Listras 56,2, Brilho 56,7, Pirâmides 56,8 fps; CPU 20-21% em todas. Falta medir com duas barras (Velocidade) e em movimento.
- Opções com imagem conferidas em Telas no carro.
- Partida de 2026-12-23 13:31: fundo visível 0,2 s após a tela ligar; o primeiro cartão do carro só aos 2,2 s. Por isso os 3 s de `CarStartHold` (entrada abaixo).
- Testes unitários: 1367, 11 falhas iguais no código sem esta mudança (CarPlayBootstrapRootTest, CarPlaySafetyPublicationGateTest, SteeringWheelNativeConfigSourceContractTest, neste PC Windows).

## Partida do carro - tema e fundo esperam 3 s pela animação do carro

- Pedido do dono (2026-12-23): o tema aparecia uns 2 s antes de a animação de partida do carro terminar.
- Causa: tema (D3) e fundo (D1) apareciam assim que `car.basic.engine_state` indicava tela ligada; só as máscaras esperavam (`ScreenOnMaskHold`).
- `CarStartHold` (novo): espera única de 3 s para D1 e D3, contada da mudança desligado -> ligado. Todos os caminhos que mostram tema ou fundo passam por ela (`BaseProjector.isHeldByCarStart`), e o próprio projector é chamado no fim. O fundo carrega escondido nesse tempo.
- Estados repetidos (11/12/13) não estendem a espera. Impulse iniciando com a tela já ligada: até 2 min após o boot da central conta da primeira leitura; depois disso (app reiniciado em viagem) não espera.
- Eventos duráveis: `car_start_hold` e `car_start_hold_end`.
- Máscaras: continuam com a regra própria (até o cartão sair de 0, no máximo 4 s).
- Pendente no carro: conferir com a partida real se 3 s bastam (`CarStartHoldState.HOLD_MS`); a duração da animação é estimativa do dono, não medida.

## VectorGT 1.0.150 - troca de card mais leve sem mapa

- `VectorGT/src/{rails.js,vector.css}`, versão e pacote.
- Troca de card no Chrome do PC, CPU 4x mais lenta, versões intercaladas, mediana de 5 trocas, ms da thread principal: 1 para 0, 340 para 238; 0 para 1, 369 para 283; 0 para 3, 387 para 290; 3 para 0, 268 para 173. Rasterização de 48-62 ms para 15-24 ms. Entre 1 e 3 não mudou. Não é FPS.
- Card 3: `vector.css`, dica do A/C em `G20/src/g20-menu.js` (só VectorGT) e `check.py` atualizado para o novo desenho.
- `check.py` acusa agora também a linha 46: o "40" do mostrador já encostava, parado, na área reservada da placa; antes o teste media durante a escala de 92% da entrada e não via. A posição não mudou.
- Facetas da potência contra o ruído antigo, mesmo teste no PC (CPU 4x mais lenta, dirigindo simulado): 345 contra 369 ms/s na thread principal na versão final, 31 contra 29 camadas. Custo equivalente; sem trabalho entre leituras. Buscar as animações a cada mudança de ritmo custava 15 a 20% a mais; agora a lista fica guardada.
- Opção de ligar/desligar conferida em Normal, Sport, Eco, Lateral, mapa e motor desligado, com troca ao vivo. Na 1.0.151 a opção ganhou imagens; vista e tocada em Telas no emulador (grava Ligada/Desligada). Não testado no carro.
- Movimento comparado em seis instantes por troca e 24 telas paradas comparadas pixel a pixel com a 1.0.149: formas iguais, só a suavização de alguns textos muda. Resultado dos checks abaixo.

## VectorGT 1.0.149 - menos trabalho nas animações, sobretudo com mapa

- `VectorGT/src/{rails,picker,content}.js`, `vector.css`, `G20/src/{g20,g20-menu}.js`, versão e pacote do VectorGT. Pacote do G20 não regerado.
- Trabalho da thread principal (Chrome, CPU 4x mais lenta, dirigindo simulado, sem as regras `:has()` e sem o mapa da demo), ms por segundo, antes e depois: com mapa, Potência 139 para 52, gráfico 201 para 99, A/C 99 para 45, Lateral 118 para 49; sem mapa, Potência 218 para 145, gráfico 208 para 122; abrir/fechar o mapa 500 para 265; troca de cards 346 para 309 sem mapa e 328 para 197 com mapa. Uma rodada por estado; não é FPS.
- 24 telas comparadas pixel a pixel com a 1.0.148 (Normal e Sport): só mudou a altura do ruído, suavização de texto do simulador e o instante em que os ícones de comando somem.
- check-ac-focus-themes, check-catalog, check-cluster-visibility e check-host-tbt-card passaram; `check.py` igual à 1.0.145. Não testado no carro.

## VectorGT 1.0.148 - ventilador mais baixo na faixa

- `VectorGT/src/vector.css`, versão e pacote. Mesmas capturas e verificações da 1.0.147. Não testado no carro.

## VectorGT 1.0.147 - A/C alinhado à faixa diagonal

- `VectorGT/src/vector.css`, versão e pacote. Capturas no Chrome: Normal, A/C desligado, mapa, Lateral, Lateral com mapa e MAX AUTO. check-ac-focus-themes, check-catalog, check-cluster-visibility e check-host-tbt-card passaram; `check.py` igual à 1.0.145. Não testado no carro.

## VectorGT 1.0.146 - prévia completa ao percorrer o menu

- `source/v1.0/VectorGT/src/vector.css`, versão em `theme.xml`, `package.json` e `check-ac-focus-themes.mjs`, pacote em `Themes/v1.0/VectorGT`.
- Gráfico de potência e consumo: sem barrinhas de página, legenda some em 5 s, mín/máx do minuto (`G20/src/g20-menu.js`, só VectorGT, e `vector.css`). Capturas em Normal, Sport, Lateral, mapa e faixas; pico simulado de 87 kW entre amostras registrado.
- Estatísticas de 60 s e desde a partida na faixa direita, com ícones; reinício por viagem e exclusão de P testados no navegador com dados simulados.
- Menus dos cards 1 e 3 invertidos (`footer.js`, `services.js`, `g20-menu.js` só VectorGT), traço de ruído na Potência, estatísticas alinhadas à direita da faixa e ícone de trajeto. Teclas e listas conferidas no navegador em Normal, Lateral e mapa.
- A/C em bloco com a hélice da barra v2, ícones de comando que somem em 5 s e sombra sem corte (`footer.js`, `services.js`, `vector.css`). Capturas em 6 layouts do A/C e 16 estados dos cards; giro e parada da hélice medidos no Chrome.
- Validação: build; prévia comparada com o confirmado no Chrome nos 5 menus, em Normal, Sport e Eco, layouts Normal e Lateral, com mapa (Normal e Sport) e com rota e faixas; card 3 conferido. check-ac-focus-themes, check-catalog, check-cluster-visibility e check-host-tbt-card passaram. `VectorGT/check.py` já falhava na 1.0.145 e está desatualizado: mesmas 3 asserções (linhas 41, 95, 232) e mesma parada na linha 276 antes e depois; nada após essa linha foi exercitado. Não testado no carro.

## VectorGT 1.0.145 - cores que obedecem à opção, opções com imagem, barras limpas e planas

- Cor: antes só mudava alguns detalhes; fundo, barras, luz, mostradores e níveis seguiam sempre o modo de condução. Agora `data-look` (profiles.js) manda em todas as cores: Adaptativo segue Normal/Sport/Eco; Azul Polar, Vermelho Sport e Violeta ficam iguais em qualquer modo, inclusive no display 1 (novos `violeta-*.webp`). `data-drive` ficou só para o que o modo muda nas leituras.
- "Cor das barras" vale com Adaptativo em Normal; com cor fixa a linha mostra "Segue a cor".
- Configurações com exemplos: cada opção mostra uma imagem tirada do próprio tema (`bake-options.py` gera `option-chips.webp` para o menu do cluster e `opcao-*.webp` para Telas, via `<optionImages>`).
- Animações: Reflexos virou um reflexo largo e limpo (saíram os retângulos que pareciam sujeira); Listras são linhas de 1 px e a luz sobe sem degraus; Brilho perdeu o feixe que cruzava as barras; Pirâmides com malha quase invisível que acende de leve com a luz. Só opacity/transform, sem repintar.
- Barras planas: saiu o sombreado que arredondava a de fora; a sombra agora cai na barra de dentro, ao longo da emenda.
- As animações deixaram de andar em passos (steps), que poupavam composição na central. Falta medir o custo no carro.
- Validação: build, check-ac-focus-themes e Chrome (4 cores x 3 modos, prévia/cancelar/confirmar, mapa, Lateral, card 3, movimento em todos os quadros). Pendente: carro e tela Telas.

## VectorGT 1.0.144 - terceiro modo de Velocidade com o número no centro

- Modos de Velocidade (OK alterna): 1 número no centro, centro transparente; 2 número à esquerda, centro transparente; 3 número no centro, com fundo do tema.
- No layout Normal o modo 3 deixava o número à esquerda: uma chave `}` sobrando em `vector.css` fazia o navegador descartar a regra que o centraliza. No Lateral já estava certo.
- Validação: build, check-ac-focus-themes e navegador (três modos no Normal e no Lateral; modo 3 com rota e faixas). Pendente: carro.

## VectorGT 1.0.143 - Velocidade mostra o carro no centro; papel de parede troca de uma vez

- Velocidade com o número à esquerda: o tema não pinta mais o fundo no centro. O fundo vem só do display 1, e o carro, as faixas e os ícones aparecem. O modo com o número no lugar do carro continua com fundo próprio.
- Papel de parede escolhido em Telas: o display 1 trocava na hora e as laterais do tema até 2 s depois. O tema agora assina `app.preferences.enableCustomBackgroundD1`, `customBackgroundTypeD1` e `customBackgroundValueD1`, que o app já anuncia. Não precisa de app novo; a consulta a cada 2 s continua como reserva.
- Resta o tempo de abrir a imagem no WebView. Não há espera comum entre os dois displays.
- Validação: build, check-ac-focus-themes e navegador (Velocidade no Normal e no Lateral; imagem, cor e desligado). Pendente: carro.

## VectorGT 1.0.142 - posições do cartão de chamada aprovadas pelo dono

- Cartão de 302x74. Com mapa, e no Normal sem mapa no card 1: esquerda 370, topo 544. Sem mapa no card 0 e no Lateral do card 1: esquerda 212, topo 562.
- Validação: build, check-ac-focus-themes e navegador (aviso, radar, faixas, nome longo, duração e a passagem da barra quando o mapa entra e sai). Pendente: carro.

## VectorGT 1.0.141 - chamada junto com o aviso, card 0 completo durante avisos, seta de voltar

- Teste real no carro (1.0.139): a chamada ficou escondida atrás do aviso do cinto. Agora o cartão de chamada aparece junto com o aviso nos cards 0 e 1.
- Cartão de chamada no canto inferior esquerdo: x 360-670, y 552-620; no Lateral e no card 0 sem mapa, 170 px à esquerda, porque a barra ocupa o lugar. Fica visível também com a escolha de layout aberta.
- Card 0 sem mapa: o aviso não esconde mais potência, linhas douradas da direita, medidor da bateria, rodapé e fundo da esquerda. Os 178 elementos visíveis são os mesmos com e sem aviso.
- Seta de voltar como no botão do volante: fonte `vector-back.woff2` só com U+21A9, gerada por `back-icon.py`. Vale para a dica da chamada e as dicas do menu do VectorGT. G20 e o símbolo de retorno da navegação não mudaram.
- Sem mudança: card 3 (com aviso, a chamada continua escondida ali), Lateral no card 1 e mapa com aviso (medidor e linhas da direita ainda somem).
- Validação: build, check-ac-focus-themes e navegador (cards 0 e 1, Normal e Lateral, com e sem mapa, aviso, nome longo, sem nome, sem número, duração). Pendente: carro.

## VectorGT 1.0.140 - Lateral com mapa: duas barras cruzadas, com animação de ida e volta

- O "<" agora são duas barras retas: "\" na frente e "/" atrás, com sombra da frente sobre a de trás. O pé e o topo ficam por dentro das linhas douradas.
- Ida: a barra "\" desliza da direita para a borda e a "/" sobe por trás dela. Volta: a ordem inversa. A posição inicial coincide com a barra de cada layout (card 0 no Normal: +78 px e inclinação própria).
- A placa de velocidade projeta sombra na barra só enquanto está ativa (classe `haval-tsr-inactive`, já publicada pelo app). O "50" foi para o vidro, fora da placa.
- WebView do carro é 91: três `mask-image` ganharam `-webkit-mask-image` e dois `:has()` do card 3 viraram a classe `bare` (`services.js`). Antes o carro ignorava essas regras.
- Validação: build, check-ac-focus-themes e navegador (cards 0 e 1, três modos, mapa claro, faixas, aviso, chamada no card 3, ida e volta quadro a quadro, trocas rápidas). Pendente: fluidez, bordas e as regras da WebView 91 no carro.

## VectorGT 1.0.139 - Lateral com mapa: barras na borda esquerda em "<" (rascunho para teste no carro)

- Com mapa, o card 0 (sempre) e o card 1 em Lateral usam as barras encostadas na borda esquerda: "\" sobe do rodapé até a borda e vira "/" até o topo. Antes o card 0 com mapa usava o desenho Normal e o card 1 em Lateral deixava a barra sobre o mapa.
- A escala de 0 a 200 acompanha a dobra. READY, ESP, placa de velocidade e combustível ficam nos lugares do carro.
- Sombra mais leve à esquerda, só neste desenho: o mapa aparece até as barras. Card 0 com mapa usa o rodapé, relógio e temperatura do Lateral.
- Sem mudança: Lateral sem mapa, Normal com e sem mapa.
- `rails.js`: a curva do mostrador virou a função `contour`, usada também pelas barras novas.
- Validação: build, check-ac-focus-themes e navegador (cards 0, 1 e 3, três modos, mapa claro, rota com faixas, aviso, escolha de layout). Pendente: carro, principalmente a sobra na borda física da tela.

## R&R 1.0.0 - segundo velocímetro (hexágono em espiral), opções com imagem, miniaturas novas - 2026-12-22

- Pedido do dono (ideia 5 de seis): opção nova "Velocímetro" (`rrDial`: Redondo, padrão, ou Hexágono). Quatro hexágonos, cada um girado um pouco mais, abrem e fecham devagar (18 s) e um pouco mais com a potência; a luz passa de uma face de baixo para a outra. Figuras pintadas uma vez em `scripts/bake-light.py`, só giradas e apagadas (`turn()` em `src/rr-light.js`). As figuras do redondo não mudaram. Contrato igual (só uma opção de tema).
- "Velocímetro" e "Luz" aparecem com imagens em Telas (`<optionImages>`, que o app e o Minimalist já usavam; contrato igual), feitas por `scripts/make-option-pictures.py`. Miniaturas refeitas.
- As folhas do hexágono são só dele: na primeira versão ele repintava a do redondo, e o carro mostrou por baixo a figura antiga (sem isso nas capturas depois da correção).
- `check.py` (com o hexágono) e `check-ac-focus-themes.mjs` OK. No carro, sem mapa: 60 fps parado; troca de card 44 a 54 fps (redondo: 47 a 55). Falta: dirigindo, com mapa e com rota.

## R&R 0.10.8 - barras quase horizontais no card 0, bordas pretas, estrelas vivas sobre o mapa - 2026-12-22

- Pedido do dono: no card 0 (e em qualquer aviso) as duas barras ficam mais altas nas pontas e quase horizontais. Um número `low` 0..1 move linhas, números, luz e agulha (`middle/rail/foot/end` em `rr-gauges.js`). O último número vai um pouco para dentro (x ~1766): acima dele estão as luzes EV e assistência do carro.
- Bordas da tela escurecem até o preto no card 0 (à direita só fora do card do carro). Aviso com rota: o céu acima da linha direita fica inteiro, sem transparência; nada é pintado abaixo dela a partir de x 1402. Vale para todo aviso, com ou sem rota: a escala curta da potência saiu.
- As estrelas dentro das barras estavam paradas de propósito quando havia mapa; agora voam enquanto o carro anda. No carro, a 120 km/h simulados, voando ou paradas deu a mesma taxa (cerca de 39 e 36 fps, com o app H6 Viewer aberto e usando mais de um núcleo; sem ele a 80 km/h eram 58).
- Instruções de rota sobre o mapa: sem a camada escura própria (ela escondia as estrelas e fazia uma faixa preta no mapa); as estrelas passam atrás, mais fracas perto do centro, e o céu some no mapa em 160 px em vez de 84, só entre as barras.
- Papel de parede escolhido em Telas preenche tudo abaixo das barras (`src/rr-wall.js`, usa `getClusterBackdropSource`, que o VectorGT já usa; contrato igual). A imagem do próprio tema não muda nada. A troca chega pelo aviso do app (`app.preferences.customBackground…`), para o centro e as laterais mudarem juntos; antes o tema perguntava a cada 3 s. A confirmar no carro: se o fundo azul do painel do meio do carro aparece sobre a imagem.
- Animação da troca de card: números e linhas são pintados uma vez e só movidos; pintados a cada quadro, o carro caiu de 59 para 30 fps.
- `check.py` (872 leituras, agora com papel de parede) e `check-ac-focus-themes.mjs` OK. No carro (tema com a imagem própria, sem mapa): 60 fps parado, ~50 fps na troca de card. O dono viu a troca de papel de parede: quase junta, aprovada (2026-12-22).

## 2026-12-26 — VectorGT 1.0.165: papel de parede Dark Diamonds e pé vermelho/verde

- Sport e Eco: tom bem leve de vermelho ou verde no pé do fundo quase preto, nos quatro papéis de parede.
- Novo papel de parede "Dark Diamonds" (Telas e menu do cluster): o fundo quase preto com triângulos, em qualquer cor e modo. Em Sport e Eco é a mesma imagem de Gradiente, com o tom do modo.
- Validação: build, 46 cenários e navegador. 11 testes unitários de CarPlay e volante falham nesta máquina também sem as mudanças (conferido na 230c1a82). Nada testado no carro.

## 2026-12-26 — VectorGT 1.0.164: Sport e Eco com barras fortes em fundo escuro; opções das barras dependem de "Ocultar"

- Escolha do dono entre quatro propostas: vermelho e verde fortes só nas barras internas e no preenchimento dos mostradores; níveis de combustível e bateria prateados; vidro grafite. Vale também para a cor Vermelho Sport.
- Papel de parede de Sport e Eco: quase preto com triângulos quase imperceptíveis, a mesma imagem no D1 e no D3 (`tone-walls.py --dark`); Prisma, Fluxo e Matriz no mesmo tom.
- Eco: as barras ficam verdes em qualquer consumo; só o número muda (âmbar a partir de 20, coral a partir de 40 kWh/100 km).
- "Ocultar barras internas" é a primeira opção de Aparência (Telas) e de Visual (menu do cluster). Ativada, desabilita Cor das barras, Cor Personalizada, Barras na tela Velocidade e Animação das barras; as escolhas ficam guardadas.
- Contrato v1.0: novo elemento opcional `<disabledWhen>id=valor</disabledWhen>` no theme.xml (ver THEME_GUIDE.md). Apps antigos ignoram; temas antigos não mudam. Precisa de um APK novo para a janela de Telas desabilitar; o menu do cluster já funciona só com o tema.
- Miniaturas e figuras das opções refeitas. A linha "Cores" da página local saiu.
- Validação: build do tema, 46 cenários, navegador, testes unitários e APK debug. Não verificado: a janela de Telas na tela e nada no carro.

## 2026-12-26 — VectorGT 1.0.163: brilho só nas barras

- Pedido do dono: o brilho fica só no preenchimento das barras (velocidade e potência). Os números da escala, a velocidade grande e a potência voltam a ficar sem luz colorida.
- Página local: linha "Cores" com quatro propostas de Sport/Eco (`vector-demo.js`, `dev/vectorgt-cores/`), só para escolha; nada disso vai no pacote do tema. Falta o dono escolher.
- Validação: build, 46 cenários e navegador. Não testado no carro.

## 2026-12-26 — VectorGT 1.0.162: marcha, facetas, fundo da Potência, cores Sport/Eco e brilho

- Velocidade no centro: a marcha fica no fim do mostrador direito, como nas outras páginas (Normal e Lateral).
- Potência: facetas em dez folhas (só opacidade); seis anéis acendem em sequência, 1,2 s por volta em repouso, e quatro trocam de lugar a cada 1,5 a 2,8 s, mesmo com a % parada. O centro continua vivo em 0 %.
- Potência: segurar OK oculta/mostra o fundo do centro no D3 (o D1 mantém o papel de parede); vale também no gráfico e fica salvo em `vectorGTPowerBackground` (Visível/Oculto). Sem efeito sobre o mapa.
- Sport: papel de parede vinho escuro (`tone-walls.py --sport`), vidro do mostrador grafite, vermelho só como destaque. Vale também para a cor Vermelho Sport.
- Eco: barras sempre verdes e mostrador verde; consumo alto aparece na luz da base e no número (âmbar a partir de 20, coral a partir de 40 kWh/100 km).
- Brilho parado no preenchimento, nos números e no dígito de velocidade/potência. Sem filtro novo nem animação.
- Corrige a 1.0.161: a % mostrava "--" até chegar `energy_output_percentage`; agora usa V x I até lá.
- Validação: build, 46 cenários, navegador (Normal, Sport, Eco, Lateral, mapa, avisos). Não testado no carro: fluidez com as dez folhas e o brilho, e o desenho original do carro atrás da Potência.
- Pendente: as miniaturas do tema (thumb-*.webp, thumbnail.png) ainda mostram o visual antigo.

## 2026-12-23 — VectorGT 1.0.161: potência mais viva, espaço para o aviso, Trip maior

- Causa da potência a 1 Hz: o carro envia `cur_charge_current` uma vez por segundo (medido: 1,05 s, carro parado) e o tema calculava tudo por V x I. O Impulse não segura nada. Agora %, ponteiro e facetas seguem `energy_output_percentage` (escala do próprio carro, já usada no HUD); o kW parte de cada valor medido e acompanha essa % até o próximo, em passos de 100 ms, sem nada rodando em repouso. Médias, extremos e histórico usam só valores medidos.
- A taxa real de `energy_output_percentage` andando ainda não foi medida: só há duas leituras antigas a 0,22 s uma da outra. A escala 140/50 kW entre leituras é aproximação, corrigida a cada leitura.
- Facetas: cinco folhas mudam de lugar (eram quatro), ciclos de 2,3 a 4,2 s (eram 4,3 a 7,3 s).
- Aviso do carro no layout Normal (com ou sem mapa, cartões 0, 1 e 3): escala, números, ponteiro e detalhe dourado do medidor direito somem suavemente; ficam a linha branca externa e um brilho que se apaga para dentro.
- Trip: fontes maiores. Ao lado do gráfico: só dados desde a partida, MAX/MIN/AVG, fontes maiores alinhadas às bordas do painel, novo ícone, "Partida" virou "Trip".
- Validação: build, 46 cenários, navegador (Normal, Lateral, mapa, avisos), facetas sem sobreposição. Não testado no carro.

## 2026-12-22 — Impulse Home A/C popup fan icons (change in the impulse-home repo)

- `ClimateOverlay.java`: the small and large fan icons now lower/raise the fan level (ffb0f13). APK builds; 238/243 tests pass.

## Impulse - tempo no cluster sempre ativo, sem opção em Configurações

- Decisão do dono (2026-12-22): sem opção para desligar. A consulta ao Open-Meteo roda sempre que o tema ativo assina `app.weather.current`; tema que não usa a chave não gera consulta nem envio de posição.
- Removidos a opção "Mostrar tempo (sol, nuvens, chuva) no cluster" e a preferência `clusterWeather`. O valor salvo em quem já testou é ignorado.
- Visto no carro antes desta mudança (17:40, com a opção ligada): o VectorGT 1.0.138 trocou as montanhas pela nuvem em segundos.
- Atenção: a posição aproximada (0,1°, cerca de 11 km) agora sai sem escolha do usuário; avisar nas notas da versão. O limite gratuito do Open-Meteo é de 10.000 consultas por dia, uso não comercial.
- Validação: APK debug monta; `WeatherFeedTest` passa; suíte completa com as mesmas 11 falhas de CarPlay e volante já registradas; check-ac-focus-themes passa.
- Instalado no carro em 2026-12-22 18:31 (v11 012ac659, só o app). Impulse e cluster voltaram sem falhas, com o R&R ativo. Pendente: ver o ícone no VectorGT nesta versão e testar chamada, ícone do A/C e mapa do Android Auto depois da instalação.

## 2026-12-22 — Left bar A/C icon opens our popup; factory A/C comes back at power-off

- Icon: `AccessibilityService`, new `LeftBarAcTapPolicy`, `accessibility_service_config.xml` (window tracking), `BottomBarService.kt`, `BasicSettingsScreen.kt` (text).
- Power cycle: `HvacPanelSuppressor.kt`, `HvacSuppressionPolicy.kt`, `ForegroundService.java`.
- Validated on v11 d4f1d004 + 3a8b9870: assembleDebug, related unit tests (LeftBarAc, Hvac, BottomBar, ThemeManagerCatalog, AndroidAutoMediaInfo, CarCallTracker); full suite not run. Installed; the icon seen working on the car. The power cycle is not tested on the car.


## R&R 0.10.7 - as duas barras mais baixas no card 0, com animação - 2026-12-22

- Pedido do dono: no card 0 a barra esquerda fica com a mesma altura menor da direita, e a mudança é animada. Vale também para aviso com rota.
- A linha de baixo, a luz e a agulha escalam juntas a partir de y 240 (`LOW`, `GLIDE` e `wanted()` em `rr-gauges.js`), com mola suave de cerca de 0,7 s. Números e linha de cima não mudam de lugar.
- A borda do mapa troca entre duas imagens (`.c-horizon.is-low` e `.is-high`): uma entra antes de a outra sair, para o mapa não piscar através do céu. Em repouso só uma aparece.
- `check.py` (854 leituras) e `check-ac-focus-themes.mjs` OK; vídeo gravado no PC. Copiada para o carro; o dono aprovou ("looks good"). Fluidez no carro não medida (duas máscaras por cerca de meio segundo).

## R&R 0.10.6 - card 0 sem círculo e potência durante avisos - 2026-12-22

- Pedido do dono (por foto e pela sessão de testes de temas): no card 0 com mapa, sem o círculo preto; o mapa segue por trás do cartão do carro, com a mesma borda suave das barras (`bake-sky.py`). Sem mapa, a abertura redonda continua.
- Com aviso e rota, a barra de potência continua visível, na posição alta do card 0, para o dono comparar. Atrás dela, sobre o mapa, só uma sombra de até 70 %, que some abaixo da barra. `check.py` agora permite esses números acima de y 310 nesse caso.
- `check.py` OK (854 leituras) e capturas no PC com cartão simulado. Copiada para o carro sem recarregar; ainda não vista no carro. A confirmar: se números e aviso real se sobrepõem, e se o anel azul do carro aparece em volta do cartão.

## R&R 0.10.5 - luz das asas perto de zero e mancha do ESP - 2026-12-22

- A luz de cada asa agora surge junto com a agulha nos primeiros 96 px; antes terminava num corte vertical perto de 0 (`rr-gauges.js`).
- A mancha escura atrás da luz ESP sobre o mapa caiu de 28 % para 10 % (`bake-sky.py`). Num mapa claro, o ESP verde fica um pouco menos destacado.
- `check.py` OK e capturas no PC. Copiada para o carro sem reiniciar o Impulse; só carrega ao escolher o R&R de novo. Ainda não vista no carro.

## R&R 0.10.4 - mapa fora das barras, e o mapa que ficava desligado - 2026-12-22

- Pedido do dono: o mapa não pode entrar nas barras de velocidade e potência. A linha de baixo das asas agora é o horizonte: acima dela é tudo escuro, o mapa começa nela e clareia em 84 px (`scripts/bake-sky.py`, mesma fórmula de `foot()` em `rr-gauges.js`). A mancha atrás do READY saiu, porque a luz agora fica no escuro.
- Correção no Impulse, para todos os temas: ao iniciar, a cópia dos últimos valores podia reenviar um "stopped" antigo de `app.androidauto.session` depois do "active", e o tema desligava o mapa de vez. `InstrumentProjector2` agora entrega sempre o valor do momento (`currentSessionValue()`) e não descarta repetidos dessa chave. Chave, valores e contrato iguais. O CarPlay não foi alterado.
- Testes no PC: 1350 testes, só as 11 falhas já conhecidas; `check.py` OK; capturas com mapa escuro e claro.
- Instalado às 16:50 (APK md5 b04ccb24, com a 0.10.4 já copiada); o Impulse iniciou sem travar. O teste foi com o VectorGT ativo, que está em "Só no menu" (`vectorGTNavAlways=false`) e por isso não mostra o mapa. Com o R&R ativo (16:59, em P, sem chamada), o Impulse foi reiniciado uma vez: vieram "stopped" e depois "active", e o único pedido do tema foi `setAaClusterMapEnabled(true)`, que ficou ligado. Não havia rota ativa, e o Impulse só mostra o mapa durante a navegação (`wantsOutput()`), então a imagem só foi vista depois, com uma rota ativa: às 17:03 o mapa estava ao vivo e as barras totalmente pretas por dentro (medido em 12 pontos), com o mapa começando abaixo da linha de baixo. Visto parado, com mapa escuro e card 1; falta ver dirigindo, com mapa claro, no card 0 e com aviso. A mancha escura atrás da luz ESP (380,490) aparece sobre o mar com a luz apagada (não corrigida). Visto também: com potência perto de 0 %, a luz da asa direita termina num corte vertical junto ao "0" (não corrigido). Não há teste automático da ordem das mensagens.

## Lados do mapa suaves, só no R&R - 2026-12-22

- Pedido do dono: os lados pretos do mapa bem sutis, só no R&R. Item opcional novo no `theme.xml`: `<mapSides>soft</mapSides>` (contrato v1.0, aditivo). Sem ele nada muda; apps antigos ignoram.
- Só o mapa do Android Auto no cluster. CarPlay, VectorGT, os outros temas, o mapa do display 1 e o caminho de reserva (TextureView) ficam com os lados pretos.
- As pontas não têm mapa de verdade (o vídeo começa em x 175 e o cartão do Google em x 1745): `ClusterMapRenderer.setSoftSides` mostra ali o mapa vizinho espelhado e desfocado, com sombra de 30% na borda que some em 420 px. O logotipo do Google (até x 324, a partir de y 685) também fica coberto. Usa a miniatura que o vidro do VectorGT já usa.
- No PC: shader desenhado no Chrome com mapa real, escuro e claro, com faixa vazia, cartão e logotipo falsos: faixa e cartão não aparecem.
- Testes: 1350 testes no app combinado, só as 11 falhas já conhecidas neste PC (shell do CarPlay e volante); `check.py` do R&R OK.
- No carro desde 2026-12-22 09:40: APK debug com v11 e3102230 + este trabalho + 3a8b9870 (chamadas e mídia, commit local de outra sessão, sem push), e R&R 0.10.3 (md5 conferido). Mapa do Android Auto de borda a borda, sem cartão nem logotipo do Google (captura 09:41, estacionado). Percurso simulado com mapa e rota: 53,1 e 52,5 fps, 59,3 parado (antes 56 e 59). Medir só depois do `self_compile`: durante ele deu 26 a 30 fps.
- Defeito encontrado, anterior a esta mudança: depois de o Impulse reiniciar, o mapa pode não voltar no R&R. O tema recebeu `app.androidauto.session` = active e logo depois um "stopped" atrasado do início do app, desligou o mapa (`setAaClusterMapEnabled false`, 09:40:20) e nada o corrige, embora `getCarData` diga active. Às 09:30 a ordem foi a certa. Contorno: escolher o tema de novo; às 09:41 o valor certo foi reenviado à página. Corrigido na entrada acima.
- Pendente: condução real, abertura do card 0 e aviso reais, mapa claro (a luz ESP fica fraca sobre ele). A mancha escura atrás da luz ESP aparece sobre o mar quando a luz está apagada. Trabalho em C:/w/rr, sem commit; o código das chamadas também está aplicado ali e não deve ir no commit do R&R.

## R&R 0.10.3 - rodapé quase sem escuro sobre o mapa - 2026-12-22

- Pedido do dono: o degradê preto de baixo bem sutil. No rodapé, sobre o mapa, o escuro foi de 100% para cerca de 34%; as leituras têm sombra própria.
- `scripts/live.mjs` (novo): mostra no painel, em cerca de 1 s, os estilos do último build, sem instalar nem recarregar. Só em builds debug, só CSS, dura até o tema ser recarregado. `--off` desfaz.
- Segundo ajuste (dono, 09:18): rodapé um pouco mais escuro (cerca de 55% no fim) e lados do mapa bem leves no tema (55% para 15%; manchas atrás do READY/ESP e do menu também mais fracas).
- O preto forte dos lados NÃO é do tema: o Impulse pinta o mapa de preto até 260 px de cada borda, sumindo em 520 px (`ClusterMapRenderer.kt`, `LEFT_FADE_WIDTH`/`RIGHT_FADE_LEFT`), para todos os temas. Conferido no carro com o tema escondido. O dono pediu para suavizar só no R&R: ver a entrada "Lados do mapa suaves".
- Correção: sobre o mapa, uma parada deixava as estrelas congeladas como riscos; agora assentam antes de parar.
- No carro, 09:17, estacionado, percurso simulado, mapa e rota reais, card 3: 56,3 e 55,5 fps em movimento, 59,3 parado. O CSS está ao vivo; a correção das estrelas precisa dos arquivos copiados.
- Validação: build, `check.py` (818 leituras em 24 layouts) e captura no carro às 09:15, estacionado, com mapa e rota reais, card 2. No carro os arquivos ainda são da 0.10.2; a 0.10.3 está só ao vivo. Pendente: mapa claro (contraste do rodapé).

## R&R 0.10.2 - card 0 sem anel e curva a curva sem caixa - 2026-12-22

- Pedido do dono depois de ver no carro: o círculo do card 0 briga com o mapa; deixar só o degradê. Cartão de curva a curva pesado, principalmente embaixo.
- Card 0: sem anel e sem faixa. O cartão do carro aparece por um degradê simples (172 a 216 px do centro), fechado antes do anel azul do próprio carro. O mapa termina antes dele.
- Curva a curva: o vidro fosco (0.9.5) e o escuro antigo do mapa valiam ao mesmo tempo, daí a caixa preta com borda. Agora é uma sombra só, que some para baixo; distância, seta, rua e faixas menores, sem divisórias. Substitui o vidro (opção A de 2026-12-21).
- Validação no PC: build, `check.py` (818 leituras em 24 layouts) e capturas com um anel azul simulado. Pendente: carro (tamanho real do anel azul e do conteúdo do card 0). Arquivos da 0.10.2 copiados para o carro em 2026-12-22 09:10 (md5 conferido), com o VectorGT ativo; ainda não vista no cluster. Trabalho em C:/w/rr, sem commit.

## R&R 0.10.1 - asas mais altas nas bordas, sem vermelho no fim da escala - 2026-12-22

- Pedido, com foto do carro: "100" ficava atrás da luz EV; asas maiores nas bordas; menu mais para dentro; sem o vermelho que brigava com as luzes do carro.
- Números e linha de cima descem mais na borda (290 em vez de 246); piso vai a y 446 (era 338) e passa abaixo do READY. Menu 120 px para a esquerda. No card 0 a asa direita usa um piso mais raso (360). Borda do mapa acompanha a nova inclinação.
- Fim da escala: luz sempre na cor do tema, "200"/"100" brancos e um pouco mais fortes, linha grossa branca. Opções cinza e branca foram desenhadas e descartadas por sujarem a ponta.
- `display-system.md`: posição da luz EV corrigida (1813,218). O simulador do G20 desenha a luz no lugar novo. O G20 e o VectorGT não foram conferidos contra ela.
- Validação no PC: build, `check.py` (818 leituras em 24 layouts, com a posição nova da EV) e capturas com as luzes. No carro (2026-12-22 09:00, estacionado, percurso simulado, mapa do Android Auto e rota reais, card 0): 56,0 e 56,6 fps em movimento, 59,3 parado; pior quadro 67 ms. A 0.10.1 está instalada e selecionada. Pendente: asas inteiras sem rota (com rota são mais curtas), menu do card 1 no carro, foto do "100" com a luz EV acesa, condução real e luz do dia. Trabalho em C:/w/rr, sobre a v11, sem commit.

## R&R 0.10.0 - vidro e névoa no lugar das duas linhas e da aurora - 2026-12-22

- Pedido: animações e velocímetro central mais próximos da referência do Dribbble. Velocidade agora num domo de vidro escuro com dois anéis de luz que oscilam em sentidos opostos e crescem com a força; asas com névoa, poeira e feixes que saem do ponto de fuga do piso; ponteiros com mola sem ultrapassar o valor; estrelas em forma de cometa, algumas azuis ou quentes.
- Novos: `scripts/bake-light.py`, `assets/light.js`, `src/rr-light.js`. Saiu `src/rr-aurora.js` (era pintada em canvas a cada quadro). As máscaras CSS das asas e do orbe também saíram; as figuras são pintadas uma vez por cor e layout e depois só se movem.
- Sem mudança em bridge, chaves, menus, mapa, avisos ou posições. Cada paleta ganhou `deep` (cor da névoa).
- `scripts/check.py` falhava antes desta mudança (esperava estrelas paradas com o carro parado, contra o pedido de 2026-12-20); a regra foi corrigida.
- Validação no PC: build, `check.py` (818 leituras em 24 layouts) e capturas de todos os layouts. Custo da CPU igual ao da 0.9.5 no Chrome com CPU 6x mais lenta. No carro (2026-12-22, estacionado, percurso simulado, display 3, asa inteira), só a 0.10.0: 57,4 / 58,9 / 56,6 / 58,6 fps em movimento, 59,0 e 60,0 parado. Logo após abrir, com o aviso do carro ativo: 56,3 e 45,4 fps (a queda não se repetiu). A 0.9.5 NÃO foi medida: a troca de tema não aconteceu porque o YouTube estava na frente.
- Pendente: condução real, mapa ativo, rota, luz do dia.
- Próximo passo: o usuário avaliar dirigindo. A 0.10.0 está instalada e selecionada no carro (antes: VectorGT). Trabalho em C:/w/rr, sobre a v11, sem commit.

## 2026-12-22 — VectorGT 1.0.138: a warning on card 1 keeps the whole power gauge

- Owner request: on card 1 the right scale no longer fades (numbers, track, regen marks) while the car shows a warning, with or without the map. The glass panes still open for the car's card. Card 0 and the lateral layout are unchanged.
- `src/vector.css`, `src/rails.js` (`alert-track` mask removed), `check.py` updated to match. Themes only; no bridge or app change.
- Validation: build, `check-ac-focus-themes` (46 scenarios), before/after renders in Chrome (card 1 with and without map, card 0, no warning). `check.py` did not run: no Playwright on this PC. Copied to the car 2026-12-22 17:24; the owner said it looks good. The car log up to 17:32 has a warning on card 0 with the map live (17:31:48, BACK closed it), but none on card 1, so the changed gauge is still to be seen there.

## VectorGT 1.0.137 - "Chamando..." e cartão de chamada nos cards 0 e 1

- Chamada feita e ainda não atendida (`app.phone.state = active` com `call_duration` vazio) mostra "Chamando..." em vez de "Em chamada". Sem chave nova e sem mudança de contrato.
- Cards 0 e 1 mostram um cartão compacto (foto, nome ou número, estado e tempo) em recebida, chamando e em chamada. Antes só existia no card 1, solto sobre o mapa, e escondia o menu. O menu agora continua visível e utilizável.
- O cartão fica à direita do centro, mais baixo com mapa. Some no aviso do carro e na escolha Normal/Lateral. O card 3 não mudou.
- Limite: se o app usar só a notificação do telefone e ela não trouxer o início, uma chamada atendida também aparece como "Chamando...".
- Validação: build, check-ac-focus-themes e navegador (estados, sem nome, número longo, menu, mapa, faixas, radar, aviso, Lateral, trocas 0-3-0 e 1-3-1). Pendente: carro.


## VectorGT 1.0.136 e Impulse - ícone do tempo ao lado da temperatura externa

- Nova chave opcional `app.weather.current` (aditiva ao v1.0) com uma palavra: `clear`, `clear_night`, `cloud`, `fog`, `rain`, `storm` ou vazio. Qualquer tema pode usar e desenha o próprio ícone; hoje só o VectorGT usa, e volta às montanhas quando vem vazio.
- `WeatherFeed.kt` lê a última posição do GPS (sem pedir novas leituras), arredonda para 0,1° (cerca de 11 km) e consulta o Open-Meteo a cada 30 min. Só trabalha com a opção ligada e se o tema ativo assina a chave. Dado com mais de 2 h some.
- Opção "Mostrar tempo (sol, nuvens, chuva) no cluster" em Configurações > Recursos & integração, desligada por padrão porque envia a posição aproximada do carro. O serviço de tempo da GWM não é usado.
- Validação: APK debug monta; `WeatherFeedTest` passa; suíte completa com 11 falhas de CarPlay e volante, o mesmo número já registrado no v11; check-ac-focus-themes e check-host-tbt-card passam; pacote conferido no navegador (seis ícones, valores desconhecidos, app antigo sem a chave). O `check.py` do VectorGT falha antes desta parte porque ainda espera o mapa em 1440 x 540 (o tema usa 1920 x 720 desde antes).
- Riscos: API gratuita só para uso não comercial e até 10.000 consultas por dia; neve não tem ícone.
- Pendente: instalar e ver no carro; publicar o VectorGT em bobaoapae/preview; Minimalist e Default ainda não usam a chave.

## 2026-12-22 — Telas theme pictures installed on the car (v11 e3102230)

- `TelasScreen.kt`: an installed theme keeps its own `<thumbnails>` when the catalog package has none.
- Debug APK of e3102230 installed 09:30, over the 08:57 build (its app changes are all in v11). `thumb-1..3.webp` copied into VectorGT, G20, RR, ApexGT and minimalist, plus the `<thumbnails>` line where missing (VectorGT already had it); themes themselves not replaced.
- Seen on the car: cards cycle one after another in Impulse > Telas, cluster and Android Auto map came back. `ThemeManager*` tests pass. Not measured: CPU cost and fade smoothness.
- Pending: publish the packages to `bobaoapae/preview`; rebuild G20 (published `app.html` older than its source).

## VectorGT 1.0.135 - o fundo escolhido em Impulse > Telas aparece no cluster inteiro

- Imagem, foto do usuário, URL de imagem e cor sólida agora valem também nas camadas do D3 que cobrem os mostradores do carro (`.g20-fade`, `.vector-wall`, `.vector-outer-right`), com o mesmo recorte do D1 (centro, 1920x720) e a mesma vinheta da cor. Antes só aparecia a faixa central.
- `syncHostWall` em `profiles.js` lê `getClusterBackdropSource()` no batimento de 2 s que já existia (o app não avisa quando uma imagem troca por outra). Fundos do próprio VectorGT seguem como antes, com as cores de Sport e Eco. Fundo escolhido não recebe tom de Sport/Eco.
- No aviso do carro, o fundo escolhido continua no lado esquerdo.
- Limites: página web como fundo não tem imagem para copiar e continua como antes. G20 cobre os lados com preto e não foi mudado; R&R não foi verificado.
- Validação: build, check-ac-focus-themes e navegador com grade de alinhamento 1600x1000 (cards 0, 1 e 3, Normal, Sport, Eco, aviso, mapa, Lateral, cor sólida, arquivo ausente, volta ao fundo do tema). Pendente: carro.

## VectorGT 1.0.134 - capa e foto descem atrás do estado; lista aberta sem textos por trás

- Capa e foto do contato terminam 44 px mais abaixo, escurecem e somem na cor da barra; "Em chamada" e "Reproduzindo" ficam sobre elas.
- Com a lista de menus aberta (até 2 s), os textos do menu, os controles e a dica do A/C somem; a imagem fica. Com mapa a lista mostra só um nome e nada muda; Lateral também não muda.
- Validação: build, check-ac-focus-themes e navegador (capa, foto, chamada com desligar, lista, mapa, Lateral). Pendente: carro.

## VectorGT 1.0.133 - menus do card 3 centrados na barra diagonal

- A/C, Mídia e Telefone: cada linha fica no meio do vidro diagonal (x = 1606 - .553 * (y - 400)), com espaços iguais; capa e foto preenchem a face de cima; o nome da página segue a mesma linha. A lista aberta cobre as últimas linhas por até 2 s, sem sobrepor texto.
- .service-detail precisa ter largura: services.js só oferece desligar a chamada quando offsetWidth > 0. Com largura 0 a função some.
- Lateral não muda (não tem barra diagonal à direita).
- Validação: build, check-ac-focus-themes e navegador (três menus, chamada com desligar, lista aberta, mapa e Lateral). Pendente: carro.


## Chamadas e mídia reais no cluster (2026-12-22)

- Chamadas: `CarPhoneCallMonitor` liga no serviço de viva-voz do próprio carro (`com.ts.car.bluetooth.service`), o mesmo que o app de telefone do carro usa. Traz estado, nome, número, início e desligar. A notificação fica como reserva. Só fica ligado enquanto o VectorGT assina `app.phone.state`; sem polling.
- Discando ou chamando aparece como `active` sem duração; o tempo começa quando a chamada é atendida.
- Android Auto: título, artista, capa, estado e posição vêm do LinkCallback que o monitor de navegação já recebe. Só para exibir: não controla reprodução nem muda a barra inferior.
- Apps com MediaSession: a notificação de mídia não força mais "tocando" com posição zero, e um app pausado não toma o lugar de outro que está tocando. Isto também vale para a barra inferior.
- Contrato v1.0 igual: nenhuma chave nova ou alterada. Nenhum tema alterado.
- Não cobre: chamadas pelo CarPlay (não usam HFP), foto do contato (o carro não envia) e atender pelo volante (a propor).
- Arquivos: `CarPhoneCallMonitor.kt`, `CarCallTracker.kt`, `PhoneCallSnapshot.kt`, `AndroidAutoMediaInfo.kt`, `AndroidAutoNavigationMonitor.kt`, `BottomBarNotificationListenerService.kt`, `InstrumentProjector2.kt`, dois testes, `docs/architecture/car-phone-calls.md`.
- Validação: testes novos (rastreio de chamadas e mídia do Android Auto) passam; na suíte completa 11 falhas de CarPlay e volante, o mesmo número e grupos já registrados no v11; assembleDebug gera o APK.
- No carro (22/12, build conjunto com a sessão R&R): chamada de app mostra estado e tempo e some ao terminar; chamada normal feita e não atendida mostra nome e número e some ao terminar.
- O carro passa para o card 3 quando a chamada fica ativa (caixa postal também conta), não ao discar, e volta ao card anterior no fim. Visto a partir dos cards 0 e 1.
- Chamada recebida no carro: toque com nome e número, card 3 ao atender, BACK longo desliga (fim 0,5 s depois). O aviso do carro escondia a chamada no card 0: correção pedida no VectorGT.
- Pendente no carro: atender e recusar pelos botões do volante, música pelo Android Auto, áudio Bluetooth e YouTube.
## Telas - prévias alternadas nos cards de tema (2026-12-22)

- Cada card de tema em Telas alterna entre até 5 prévias, com fade. A cada 5 s começa uma rodada: um card muda, 300 ms depois o próximo, na ordem da tela. Só roda com a tela visível.
- `<thumbnails>` opcional no theme.xml (aditivo ao v1.0; apps antigos ignoram e seguem com `<thumbnail>`). Prévia que não carrega é pulada.
- Três prévias para VectorGT, G20, R&R, Apex GT, Default e Minimalist: tela inicial, climatização e mapa. No Apex GT a segunda mostra o display Vector; no R&R, a luz Rubi a 140 km/h (a climatização sozinha é quase igual à inicial).
- `cluster-widgets/dev/capture-thumbnails.py` refaz as imagens; os builds as copiam e `check-catalog.mjs` cobra fonte e pacote iguais.
- Versões dos temas não mudaram (nenhum app.html mudou): com catálogo online as prévias vêm dele; a cópia instalada só as recebe na próxima atualização do tema.
- Validação: testes unitários de ThemeManager passam; na suíte completa 11 falhas de CarPlay e volante, as mesmas do v11 sem esta mudança (10 por falta de /bin/sh no Windows); APK debug monta; `ThemeCardSlideshowRenderTest` no emulador mostrou a troca escalonada, a volta à primeira e uma prévia ausente sendo pulada. check-catalog, check-ac-focus-themes e check-host-tbt-card passam.
- Achado, não corrigido: o app.html publicado do G20 está atrás do código compartilhado (check-package.mjs falha também sem esta mudança); precisa de build e versão nova.
- Pendente: ver na central (fluidez do fade) e publicar os pacotes em bobaoapae/preview; até lá só o Default, que vai no APK, alterna as prévias.
## VectorGT 1.0.132 - sem faixa preta acima do hodômetro no aviso sobre o mapa

- Com mapa e aviso, o rodapé é o normal e o mapa desce até ele. Vale no layout padrão e no Lateral. As regras antigas da faixa (::after) saíram de vector.css.
- O 1.0.131 foi conferido no carro com mapa ativo pela sessão do mapa: mostradores e transição certos.
- Validação: build, check-ac-focus-themes e navegador (mapa claro, padrão e Lateral). Pendente: carro.

## VectorGT 1.0.131 - aviso sobre o mapa com o mesmo desenho do aviso sem mapa

- Com mapa e aviso, potência e bateria ficam no lugar, sem degrau preto no rodapé; acima do mostrador o mapa some aos poucos. Regras no fim de vector.css, vindas da sessão do mapa. Só layout padrão; Lateral e card 0 não mudam.
- Validação: build, check-ac-focus-themes e navegador (aviso com e sem mapa, card 0 com mapa). Pendente: carro, junto com o APK do mapa e a correção da janela de ajustes.

## VectorGT 1.0.130 - animações mais calmas, barras no menu do tema, janela de ajustes do app

- Animações das barras mais lentas, mais fracas e com pausas: Reflexos 6,2 -> 11 s; Listras 3,4 -> 9 s; Brilho 6 -> 13 s; Pirâmides 3,8 -> 9 s. No Sport o ritmo passou de 0,73 para 0,85.
- Configurações no cluster: novas linhas Barras (cor) e Animação, com prévia ao navegar, OK grava e voltar cancela. Um traço fino com "Visual" separa condução de aparência. A lista ao lado do mapa mostra 7 linhas e rola.
- g20-menu.js (compartilhado com o G20): a lista de escolhas conta só os nomes da opção aberta.
- Fundo Sport mais escuro (138 -> 90) e triângulos mais discretos.
- App, ThemeSettingsDialog: largura até 920 dp, altura até 80% da tela (a barra inferior cobria o rodapé), Fechar no topo, opções em mais de uma linha quando não cabem. Exige APK novo.
- Validação: assembleDebug, check-ac-focus-themes, ThemeSettingsRenderTest no emulador 1920x720 e menu no navegador. Pendente: carro (tema e APK) e quadros por segundo.

## VectorGT 1.0.129 - fundo Sport igual ao azul, em vermelho forte

- sport-gradiente refeito (tone-walls.py): mesma luz suave e mesma grade fina de triângulos do car-bg (linhas a 76 e 38 px, medidas no original), subida longa do preto ao vermelho e linhas mais saturadas que a luz. Saíram os triângulos cheios claros e escuros.
- Só o Gradiente mudou; Prisma, Fluxo e Matriz do Sport seguem iguais.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal e Sport, estacionado, com valores simulados. Pendente: condução real e mapa ativo.

## VectorGT 1.0.128 - sem a coluna preta sobre o mapa

- Com mapa, `.g20-lens` não pinta mais fundo preto em aviso e card 0 (saiu o `:not(.is-projecting)`). Para sair junto com o APK do mapa em D1+D3 (branch local claude/dual-map-d1-d3-ba5913), que abre o mapa com fade. O usuário aprovou remover a coluna naquela sessão.
- Validação: só build e check-ac-focus-themes. Pendente: ver no carro com mapa ativo, aviso e card 0 (o anel azul original pode aparecer), com e sem o APK novo.

## VectorGT 1.0.127 - malha discreta e facho em duas passagens

- Pirâmides: sem triângulos claros e escuros. Cada barra é um gradiente liso com uma malha fina e fraca por cima (opacidade .16); a luz suave continua subindo.
- Brilho: o facho cruza a barra interna, apaga na emenda e, cerca de meio segundo depois, cruza a externa.
- Validação: build, check-ac-focus-themes e gravação de 53 s do display 3 no carro, com percurso simulado, dos dois estilos em Normal, Sport e Eco. Taxa de quadros sem gravação não foi medida de novo. Pendente: condução real, mapa ativo e troca pelo menu de Telas.

## VectorGT 1.0.126 - facho do Brilho sem corte

- O facho que cruza as barras no estilo Brilho saía cortado por uma borda reta (o canvas acabava antes dele). Agora ele é desenhado onde cabe inteiro e só se desloca.
- Validação: build, check-ac-focus-themes e gravação de 72 s do display 3 no carro, com percurso simulado, nos três estilos em Normal, Sport e Eco (consumo normal e regeneração). Pendente: condução real, mapa ativo e troca pelo menu de Telas.

## VectorGT 1.0.125 - listras finas e Pirâmides como malha de triângulos

- Listras: 4 px a cada 14 px (antes 14 a cada 26).
- Pirâmides: malha triangular fina, como a da escala e do fundo. Uma luz sobe por trás da malha parada e cada triângulo deixa passar uma parte, então eles acendem conforme ela passa. A malha some perto do topo para não apagar a linha dourada.
- Canvas dos reflexos agora em tamanho real (antes metade), para as linhas finas; ocupam cerca de 4x a memória de antes. A troca para regeneração repinta só o canvas do brilho, não os três.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal e Sport; 43 a 50 fps em percurso simulado nos três estilos novos, medido antes do último ajuste do topo da malha. Pendente: Eco, condução real, mapa ativo e troca pelo menu de Telas.

## VectorGT 1.0.124 - padrão desencontrado entre as duas barras

- Listras e Pirâmides: na barra externa o padrão fica meio passo acima e é cortado na emenda, para as duas barras não parecerem um bloco só (pedido do usuário). Só o desenho dos canvas mudou (rails.js); camadas e animações são as mesmas.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal, Sport e Eco nos três estilos novos; 43 a 53 fps em percurso simulado. Eco foi visto só com consumo alto simulado (barras vermelhas, regra extreme-draw já existente). Pendente: Eco em consumo normal, condução real, mapa ativo e troca pelo menu de Telas.

## VectorGT 1.0.123 - fundo Sport, animações das barras e sombra

- Sport tem arte própria (tone-walls.py: rampa do preto ao vermelho saturado e malha de pirâmides). O tema embute os mesmos arquivos usados no D1, sem blend ao vivo no Sport.
- Nova opção "Animação das barras" (vector_gt_bars): Reflexos (padrão), Listras, Brilho e Pirâmides. As três novas seguem a cor das barras e usam 3 camadas por instrumento, pintadas uma vez por cor e estilo. Em Normal, cores de barra diferentes de Dourado também tingem os Reflexos.
- A barra externa projeta sombra sobre a interna, só quando as duas aparecem.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal e Sport para os três estilos novos. Desempenho medido em sequência no carro: 1.0.122 com 25 a 33 fps e 1.0.123 com 23 a 33 fps em percurso simulado (59 a 60 parado). Mais cedo a 1.0.122 marcou 33 a 51 fps, então a carga do carro varia. Pendente: Eco com os estilos novos, condução real, mapa ativo e troca pelo menu de Telas.

## VectorGT 1.0.122 - desempenho e seletor de layout

- Medido no carro (WebView 91, DevTools, percurso simulado com o carro parado): o tema caía para 1 a 6 fps com a velocidade mudando e cerca de 18 fps parado. Causas: 64 camadas de reflexo com máscara (cerca de 90 passes de render por quadro) e as barras diagonais repintadas a cada mudança de velocidade.
- src/rails.js pinta os reflexos uma vez por cor e só move e esmaece 3 camadas por instrumento. Redesenhar canvas durante a condução foi testado e descartado: trava no driver de GPU da central. As barras têm camada própria (will-change) e o brilho do pé ficou fixo.
- O seletor Normal/Lateral foi para o vão inferior direito, entre o centro e o instrumento direito. No layout Normal o menu some enquanto o seletor está aberto.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal, Sport e Eco. O seletor foi conferido na prévia nos dois layouts, com e sem mapa. Pendente: condução real e mapa do Android Auto ou CarPlay ativo. check.py ainda consulta as células .facet antigas e precisa ser atualizado (Playwright não está instalado aqui).

# Cluster map: fading opening for the car's card - 2026-12-21

- Branch claude/dual-map-d1-d3-ba5913, local, from v11 ce90dd71. The map no longer resizes for a warning or card 0: it fades in the shader, and the same frame goes blurred, not darkened, to a small surface on display 1 behind the card. One stream, one decoder.
- Files: ClusterMapRenderer, ClusterMapUnderlay (new), AaClusterVideoHost, CarPlayClusterVideoHost, MapInsetFade, InstrumentProjector, InstrumentProjector2 (masks hook), PerfSwitches. Doc: docs/architecture/cluster-map-card-opening.md.
- Validation: assembleDebug OK, 110 projector unit tests OK. Shaders compiled and drawn in Chrome WebGL for the mock-ups. Installed on the parked car 2026-12-21 23:43 together with the bottom-bar fix 8b01c2a1: Impulse starts, theme draws, self_compile OK. The opening itself is not seen yet: no map was live (needs a car restart).
- 2026-12-21 23:52, car with a live Android Auto map: the opening works, owner confirms. Asked for: gauges must stay, no visible mask steps.
- 2026-12-22: app fixes for that (route card frost, phone turn card, blur) built with bottom-bar fix 8b01c2a1, installed on the parked car 2026-12-22 07:43 together with the settings dialog fix f6ae154e and VectorGT 1.0.131 (has the theme rules); 239 projector, BottomBar and theme tests OK. Checked with a live AA map on the parked car 2026-12-22 08:34 (display 3 and display 1 captures, door warning): map fades to nothing by x 1498 with no step, gauges as in the warning without a map, no phone turn card. The AA map had come back without a car restart. Captures are flattened, so the car card itself over the map needs the user's eyes. Then the owner asked for a sharp map behind the warning (app, c19e87b3: display 1 draws the full frame; projector tests OK, not on the car yet, GPU cost not measured) and no dark band above the odometer (VectorGT rule handed to its session). Day map, card 0 and CarPlay not checked.
- 2026-12-22: dual cluster map merged and pushed to v11 (15ca77bd). BACK that closes a warning no longer reaches the theme too (VectorGT opened its layout choice): the host consumes it, log `cluster_theme_back_consumed`. Projector tests OK; installed 2026-12-22 09:02 (v11 750f746c + bottom bar 8b01c2a1, 05c1fd42, ab3bd55d, 27cbb5a0 + settings dialog), the owner confirmed that BACK now only closes the warning. The AA map came back by itself after the install.
- Risks: GL behaviour of a second window surface on display 1, day-map contrast, car graphics uncovered on card 0.
- Next: VectorGT must drop its black column (rule in the doc, owner approved); then a parked test with a live map.

## VectorGT 1.0.106 - faixas escuras espelhadas

- Validação: `npm run build`, suítes npm e `git diff --check` passaram. No Chrome, ambos os instrumentos usam a mesma geometria e o tom #050b13 da referência. Uma comparação de pixels confirmou o fundo central idêntico com e sem as faixas e a ausência delas sobre o mapa. O APK compilou na iteração de Telefonia. A suíte Android completa daquela iteração registrou falhas de shell e quebra de linha no Windows.

- src/rails.js usa a mesma faixa entre escala e lâmina nos dois instrumentos. O tom preto azulado amostrado na referência é #050b13. A trilha de regeneração continua no plano da escala. src/vector.css, manifests, teste de versão e pacote atualizados.
- A publicação em feature/new-screen-enhancements-v11 reúne a evolução local do VectorGT desde 1.0.65, incluindo Serviços, ajustes de navegação, simulador e suporte de capa, foto e telefone no host. Validação no carro pendente.

## VectorGT 1.0.105 - faixa preta junto da placa

- Validação: build, suítes npm e git diff --check passaram. Chrome confirmou a faixa preta em Sport e Eco e a ausência do preenchimento na projeção. A primeira captura automatizada da tela Velocidade excedeu o tempo ao tentar selecionar o modo. A verificação foi repetida pelo Card 3, que usa a mesma escala.

- src/rails.js compõe um preenchimento preto apenas entre a escala de velocidade e a lâmina esquerda, na altura da placa e do ESP. O SVG acompanha a curvatura da escala e a diagonal da lâmina. A exibição segue o gauge Normal sem mapa. Fundo central, trilha de potência e arquivo de wallpaper preservados. Manifests, teste de versão e pacote atualizados.

## VectorGT - reversão da sombra localizada

- Validação: build de 1.0.104, suítes npm, git diff --check e Chrome passaram. O simulador confirmou a remoção da sombra no modo que a exibia.

- Remove apenas a sombra adicionada perto da faixa central. O trecho entre a escala de velocidade e a lâmina esquerda fica para uma correção futura. Restaura a versão local 1.0.104 e recompila o pacote.

## VectorGT 1.0.105 - sombra localizada em Velocidade

- Validação: build, suítes npm e git diff --check passaram. O Chrome conferiu o acabamento final em Velocidade sem fundo no Normal Sport e a ausência da sombra nas duas outras visualizações de Velocidade.

- Escurece a área indicada à esquerda da faixa no layout Normal, modo Velocidade sem fundo. A sombra fica abaixo dos elementos do tema e termina antes da faixa do simulador. Não interfere com mapa, aviso ou layout Lateral. src/vector.css, manifests, teste de versão e pacote atualizados.

## VectorGT 1.0.104 - dica de A/C

- Validação: build, suítes npm, git diff --check e prévia das duas linhas no Chrome passaram.

- Atualiza o texto de AUTO e recirculação em duas linhas no VectorGT. Altera o rótulo no menu compartilhado com G20, o estilo, check.py, manifests e pacote. Os comandos usam o fluxo existente.

## VectorGT 1.0.103 - acabamento e comandos de Serviços

- Validação: build e suites npm, `:app:assembleDebug` e `git diff --check` passaram. A primeira tentativa do Gradle precisou de ANDROID_HOME. O Chrome confirmou Segurar Voltar na chamada, Segurar OK sem ação e a navegação sem comandos de mídia. `:app:testDebugUnitTest` falhou em testes dependentes de sh ou /bin/sh no Windows e em uma comparação byte a byte de ServiceManager.java que confere após normalizar CRLF para LF.

- Ajusta a composição de Mídia e Telefone, remove os atalhos de reprodução do menu e passa a usar BACK_LONG para desligar no VectorGT atual. O projetor mantém o atalho de pacotes legados.

## VectorGT 1.0.102 - lâmina preenchida e troca imediata de Serviços

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, capa e imagens de reserva ocuparam a mesma área com e sem mapa. O simulador confirmou troca imediata e recolhimento por inatividade.

- Preenche a área reservada da lâmina também quando faltam capa ou foto. A lista de Serviços troca o conteúdo a cada passo e recolhe após 2 segundos.

## VectorGT 1.0.101 - imagens integradas à lâmina

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, a capa e o retrato de teste ocuparam a lâmina com e sem mapa. Ao remover a imagem, o tema voltou à miniatura de 44 px.

- Usa a face superior da lâmina direita para capas e fotos no Normal, com recorte poligonal e esmaecimento na base.

## VectorGT 1.0.100 - Mídia e Telefone na diagonal

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. O Chrome conferiu A/C, Mídia vazia e pausada, e chamada ativa no Normal com e sem mapa. Também verificou a fonte do OK e a largura do número de telefone de teste.

- Retira os separadores de A/C e ajusta a composição de capa, avatar, textos e instruções de Mídia e Telefone à lâmina direita.

## VectorGT 1.0.99 - acabamento e foco do A/C

- Validação: `npm run build`, `npm run check` no VectorGT e em `cluster-widgets`, e `git diff --check` passaram. O Chrome conferiu MAX AUTO em duas linhas, 22,0°, foco do FAN e o fade ao soltar e recuperar o foco nos estados com e sem mapa.

- Ajusta hierarquia dos ícones, escala tipográfica da temperatura e alinhamento do FAN. Acrescenta transição de opacidade ao soltar o foco.

## VectorGT 1.0.98 - A/C em diagonal no Normal

- Validação: `npm run build`, `npm run check` no VectorGT e em `cluster-widgets`, e `git diff --check` passaram. O Chrome conferiu o A/C com e sem mapa e confirmou AUTO/recirculação por botões e pressões de Enter/Esc, inclusive com foco solto.

- Reorganiza controles e indicadores do A/C ao longo da lâmina direita. Reduz os indicadores, troca o ícone de ventilação por FAN e põe setas à esquerda do nível. Corrige Segurar OK e Segurar Voltar com A/C visível e foco solto. O simulador aceita os botões e o tempo real de pressão das teclas.

## VectorGT 1.0.97 - potência do Menu em Serviços

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, os cards 1 e 3 usaram as mesmas coordenadas para a leitura Sport no Normal sem mapa. Conferidos 33%, 1800 rpm e 46 kW, além da ocultação no card 3 com mapa.

- Reutiliza o mostrador percentual/RPM de Menu em Serviços no Sport Normal. Oculta percentual, RPM e kW em Serviços quando o mapa está visível.

## VectorGT 1.0.96 - Serviços sobre o gauge de potência

- Validação: `npm run build`, `npm run check` no VectorGT e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, os três serviços foram conferidos com e sem mapa nos dois layouts, com o percentual visível. O teste automatizado cobre próxima/anterior e o rótulo conforme o estado da mídia.

- src/vector.css, index.html e src/rails.js compõem a leitura de potência acima dos serviços e ajustam o A/C no Lateral. src/services.js troca a direção dos comandos de faixa e atualiza a dica de reprodução. README, check.py, manifests, teste de versão e pacote atualizados.

## VectorGT 1.0.95 - coluna direita de Serviços

- Validação: `npm run build` e `npm run check` no VectorGT, `npm run check` em `cluster-widgets`, `:app:assembleDebug` e `git diff --check` passaram. Playwright conferiu A/C, Mídia e Telefone nos layouts Normal e Lateral, com e sem mapa. O teste automatizado cobre a capa recebida e o ícone alternativo. A entrega da capa por um player real e a legibilidade na central ainda precisam de teste no carro.

- src/vector.css posiciona A/C, Mídia e Telefone à direita com e sem mapa nos layouts Normal/Lateral. src/services.js e index.html acrescentam progresso de mídia a partir da telemetria existente. Oculta o valor grande redundante no card 3. InstrumentProjector2 publica app.media.artwork opcional com bitmap do player redimensionado fora da thread principal. ThemeBridgeImpl anuncia e omite o payload do log. Arte de prévia fica no simulador. Guia e contrato documentam o campo. README, check.py, manifests, teste de versão e pacote atualizados.

## VectorGT 1.0.94 - sombras suaves nos menus

- src/vector.css usa sombras radiais suaves compartilhadas entre cards 1 e 3, na lista e no título recolhido. O mapa mantém os menus sem a sombra de fundo. check.py, README, manifests, pacote e teste de versão atualizados. Chrome comparou as listas abertas em Sport. Build, suítes npm e git diff --check passaram.

## VectorGT 1.0.93 - título de Serviços alinhado ao menu

- index.html, src/services.js e src/vector.css usam número com cor de destaque, título branco e mesmo fundo do card 1 na posição final. Removidos prefixo e traço no título recolhido. A lista aberta mantém barras. README, manifests, teste de versão e pacote atualizados. Playwright comparou os títulos no modo Sport e confirmou as barras ao abrir. Build, suítes npm e git diff --check passaram.

## VectorGT 1.0.92 - rodapé preto e odômetro dourado

- src/rails.js e src/vector.css aplicam o fundo preto abaixo da linha do layout atual e o dourado com texto escuro no odômetro dos três cards. Avisos preservam o recorte nativo. README, check.py, manifests, teste de versão e pacote atualizados. Chrome conferiu Normal/Eco/Sport nos cards 1/3/0, além de Lateral com mapa nos três cards. npm run build, suítes npm e git diff --check passaram.

## VectorGT 1.0.91 - continuidade entre cards

- bake-background.py incorpora a malha no wallpaper Gradiente compartilhado e bake-modes.py usa a arte base para variantes D1 Sport/Eco. src/vector.css permite o mesmo par de lâminas Lateral no card OEM quando o layout está ativo, sem recobrir a área OEM. src/footer.js troca o símbolo MAX AUTO por texto da família Vector. Configurações usa a mesma família declarada. Máscaras laterais usam a mesma arte e cor do fundo nativo com mapa desligado e sem alerta. README, check.py, manifests, teste de versão e pacote atualizados. Geração com bake-background.py e bake-modes.py Gradiente, build, suites npm e git diff --check concluídos. Chrome confirmou geometria idêntica das lâminas e continuidade visual nos cards 1, 3 e 0.

## VectorGT 1.0.90 - navegação em Serviços

- src/services.js e src/vector.css permitem navegar A/C, Mídia e Telefone com as setas após Voltar tirar o foco dos controles. As setas não escrevem clima ou enviam comando de mídia nessa condição. OK seleciona a opção. README, check.py, manifests, pacote e teste de versão atualizados. Chrome confirmou o ciclo A/C → Telefone → Mídia → A/C. Build, suítes npm e git diff --check passaram.

## VectorGT 1.0.89 - alinhamento do A/C e injeção de sinais

- src/vector.css alinha temperatura e ventilação na diagonal, MAX AUTO acima e AUTO/recirculação abaixo. src/vector-demo.js acrescenta MAX AUTO por checkbox e query. Theme Lab acrescenta formulário de telemetria, estado, tecla e card via entradas já existentes. README, manifests, pacote e catálogo de teste atualizados. O adaptador do Lab reconhece preferências do VectorGT e abre o painel compartilhado expandido. Playwright confirmou caixa, URL, painel compartilhado e injeção de MAX AUTO, além de card, tecla e velocidade. Build, suítes npm e git diff --check passaram.

## VectorGT 1.0.88 - Voltar em dois passos no A/C

- src/services.js e src/vector.css separam foco dos controles de A/C da navegação. Voltar desarma e depois abre Layout. OK retoma o mesmo controle. Setas e teclas longas fora do foco não escrevem clima. check.py, README, manifests, teste de versão e pacote atualizados. Playwright confirmou Voltar em dois passos, troca de layout e retorno de foco com mapa. Build, suítes npm e git diff --check passaram.

## VectorGT 1.0.87 - chamada, mídia e A/C lateral

- Seletor com fundo mais leve, abaixo das faixas do TBT e com conteúdo central ocultado durante a prévia. src/picker.js, G20/src/g20-menu.js, src/services.js, src/vector.css e index.html. Voltar abre Layout no card 3 com a lista fechada. Home abre Serviços. A/C em diagonal ascendente da ventoinha para temperatura, AUTO/MAX acima, recirculação abaixo.
- Telefone tem sobreposição no card 1 e foco de serviço no card 3, mantendo layout. MEDIA_CONTROL do ThemeBridgeImpl encaminha payloads VectorGT para o controlador de mídia existente. Host antigo segue sem executar esses comandos. src/vector-demo.js tem faixa simulada e reprodução de arquivos locais; app OTA exclui a simulação. Manifests, pacote, check.py, README e documentação do contrato atualizados.
- Build APK :app:assembleDebug com init script Windows, npm run build e npm run check do VectorGT e de cluster-widgets, git diff --check. Chrome verificou seletor com TBT, 26 capturas com e sem mapa, chegada/retorno de chamada em Lateral, troca e pausa com dois WAV locais. Validar no carro o app de mídia ativo e chamadas reais. Alterações locais.

## VectorGT 1.0.86 - diagonal fora dos indicadores

- src/rails.js e src/vector.css retomam o tratamento original das lâminas, preservam a animação e os marcadores e ajustam o ângulo para passar à direita de READY e ESP. check.py verifica a folga no simulador. README, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome confirmou READY e ESP fora das lâminas. Falta validar a posição dos indicadores OEM no carro.

## VectorGT 1.0.85 - lâminas mais à esquerda

- src/rails.js e src/vector.css acrescentam geometria própria para o Lateral, com a lâmina dourada recuada e nove reflexos escalonados que respondem à potência. A borda esquerda começa dentro do friso dourado superior e passa por trás de READY e ESP sem máscara escura. Card nativo conserva a geometria anterior. README, check.py, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome confirmou contorno, marcadores e sequência de abertura. Validar no carro a legibilidade dos indicadores OEM.

## VectorGT 1.0.84 - marcas nas lâminas originais

- src/rails.js e src/vector.css restauram a geometria das duas lâminas juntas à esquerda. Cinco rótulos de velocidade por fora e três traços sem números na lâmina de potência. Mantém recorte, luz e animação da borda existentes e acrescenta a entrada sequencial das marcas. README, check.py, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Playwright confirmou as contagens, o traço de potência e os atrasos de 65 ms. Validar a animação no carro.

## VectorGT 1.0.83 - duas diagonais no Lateral

- src/rails.js e src/vector.css acrescentam escala azul de velocidade e escala âmbar de potência com cinco marcas cada. Os traços usam a telemetria existente e a seção verde indica regeneração. Papel de parede lateral estendido à direita. Card 0 preserva a barra anterior e a barra direita se oculta no aviso. README, check.py, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome confirmou os marcadores, preenchimento para tração e regeneração e ocultação da escala direita durante aviso. Validar visual no carro.

## VectorGT 1.0.82 - três vistas de velocidade no Lateral

- src/vector.css aplica as duas posições centrais também ao rail lateral. OK alterna centro transparente, esquerda com fundo e centro com fundo. Mapa conserva o seletor de duas posições e aviso usa a posição de segurança. check.py, README, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome conferiu as três vistas num ciclo de OK.

## VectorGT 1.0.81 - opções de layout empilhadas

- src/vector.css centraliza a prévia ativa e coloca a alternativa menor acima. README, manifests, pacote e teste de versão atualizados. Playwright verificou posição, diferença de tamanho e alinhamento nas duas seleções. Build, suítes npm e git diff --check passaram.

## VectorGT 1.0.80 - Matriz, Fluxo e layout Lateral

- bake-studies.py e bake-modes.py geram duas novas texturas e variantes Eco/Sport. Seis WebP atualizados na fonte e no pacote Themes. src/picker.js, G20/src/g20-menu.js, index.html e src/vector.css removem o passo Conteúdo, aplicam prévia imediata e mantêm Lateral com mapa nos cards 1 e 3. O desenho do card 0 permanece sob controle do host. Layout confirmado dura a sessão.
- npm run build e npm run check no VectorGT, npm run check em cluster-widgets e git diff --check. Chrome no simulador conferiu Normal/Lateral, cancelamento com Voltar, Potência, gráfico, Navegação, Trip, Configurações, A/C, Mídia e Telefone com e sem mapa. Wallpaper conferido nas imagens e no simulador. Validar mapa e recortes nativos no carro. Alterações locais.

## VectorGT 1.0.79 - dicas por cinco segundos

- src/picker.js, src/vector.css e G20/src/g20-menu.js limitam dicas de comando a cinco segundos por contexto. src/content.js e navigation.css movem a dica de Navegação para o rodapé. Rótulos das configurações ficam alinhados, com os valores seguindo a diagonal. README, versão, pacote e teste de versão atualizados. Playwright confirmou o temporizador e o retorno das dicas. A asserção de alinhamento aceita arredondamento subpixel.

## VectorGT 1.0.78 - perfil diagonal das configurações

- src/vector.css e G20/src/g20-menu.js mostram sete linhas no modo mapa e distribuem as linhas em perfil de chevron. README, manifests, pacote e teste de versão atualizados. Build e suítes npm passaram. Chrome confirmou as sete linhas com mapa claro e rota.

## VectorGT 1.0.77 - dica de velocidade no mapa

- src/picker.js e src/vector.css movem OK: alternar modo para acima do título Velocidade. README, manifests e pacote atualizados. Build, testes do tema e de cluster-widgets e git diff --check passaram. Playwright verificou a posição nas duas vistas com mapa.

## VectorGT 1.0.76 - alinhamento de configurações no mapa

- src/vector.css alinha configurações de navegação e veículo na diagonal inferior direita, com valores à direita. README, manifests, package.json, teste de versão e pacote Themes atualizados.
- Chrome no simulador com mapa claro e rota ativa, ambos os menus inspecionados. Validar contraste no carro. Alterações locais.

## VectorGT 1.0.75 - gráficos de potência e consumo

- Local. G20/src/g20-menu.js condiciona os gráficos novos ao VectorGT. src/vector.css, README, manifests, package.json, catálogo de testes e pacote Themes atualizados. SVG de 60 s, potência assinada e consumo EV em kWh/100 km acima de 10 km/h. Reusa a amostragem existente.
- Chrome Playwright em Vite confirmou traçado com potência positiva e regeneração e troca para Consumo. Build e regressões via npm. Sem validação física.

## VectorGT 1.0.74 - leitura com mapa

- Local. src/picker.js, src/vector.css, README, package.json, theme.xml, pacote Themes e dev/check-ac-focus-themes.mjs. OK alterna posição com mapa. Potência sem RPM ampliada, com branco para consumo e verde para regeneração. Configurações usa divisórias e valores alinhados à direita. index.html e services.js reorganizam A/C, Telefone e Mídia pela direita no mapa.
- Chrome Playwright em Vite com mapa claro, rota e faixas. npm run build e npm run check no tema e em cluster-widgets. Validar no carro a legibilidade das leituras sobre mapas reais.

## VectorGT 1.0.73 - TBT, reflexos e navegação

- Local v11. VectorGT src/navigation.css, vector-demo.js, content.js, rails.js, vector.css, picker.js, index.html, G20/src/g20-menu.js e ClusterMapRenderer.kt. TBT do tema com VectorDigits, cantos maiores, vidro escuro nas bordas e maior dispersão central. Reflexos alinhados às lâminas. Cinco itens, Velocidade transparente inicial e segundo Home. Resumo de navegação alinhado, dica por 5s. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes atualizados.
- npm run build e npm run check no tema e npm run check em cluster-widgets passaram após ajustar testes de modo inicial e numeração. gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug e git diff --check OK. Chrome Playwright e Vite 127.0.0.1:1234 confirmaram layout, dica e padrões Sim/Sempre. Pendente no carro validar shader AA, reflexos e legibilidade com sol. Sem publicação.

## VectorGT 1.0.72 - TBT em dois tamanhos

- Local. src/navigation.css, navigation.js, vector-demo.js, ClusterMapRenderer.kt, README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes. Completo 760x128 com rua e indicadores SVG, compacto 548x100. Opacidade central de 48%. Simulador acompanha o recorte, AA usa transição suave entre as áreas pois não recebe a página local.
- Chrome Playwright com mapa claro, faixas, radar, rotatória e rota textual. WebGL sampler2D e gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug OK. npm run build e npm run check no VectorGT e npm run check em cluster-widgets passaram. Teste do compacto ajustado para medir offsetWidth independente da animação. Validar no carro a leitura e o limite do blur. Sem publicação.

## VectorGT 1.0.71 - Navegação

- Local na v11. VectorGT src/content.js, navigation.js/css, G20/src/g20-menu.js, g20.js e g20-demo.js com integração opcional. OK configura abertura automática e mapa por sessão via métodos existentes. TBT completo e resumo do destino. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes atualizados.
- npm run build e npm run check no VectorGT, npm run check em cluster-widgets, git diff --check OK após corrigir separador decimal. Chrome verificou rota, alternância para Trip, mapa só no menu e recarga com preferências desligadas.
- Pendente validar no carro a solicitação de mapa de cada sessão e persistência Android. Não força troca de card físico. Sem publicação.

## VectorGT 1.0.70 - vidro no TBT

- Local. navigation.css e vector-demo.js suavizam quinas, fundo 79% opaco e blur. InstrumentProjector2, AaClusterVideoHost e ClusterMapRenderer reutilizam a textura lateral no recorte AA em navegação. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets, gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug OK. Shader WebGL sampler2D linkado. Chrome confirmou recorte com mapa claro após ajustar a camada do simulador. Validar na central início/fim da rota e custo de composição.

## VectorGT 1.0.69 - menus projetados e vidro

- Correção em src/vector.css e check.py restringe o fundo da lista ao modo sem mapa. Chrome confirmou barras visíveis e fundo ausente ao entrar e voltar à projeção.
- Local na v11. VectorGT index.html opta por data-hide-media em G20/src/g20-menu.js, sem mudar padrão de outros temas. src/content.js mantém telemetria de mídia para Serviços. src/footer.js, rails.js e vector.css alinham seis opções, Configurações 06, barras animadas e título inferior em projeção. Conteúdo e dicas de OK elevados. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes atualizados.
- ClusterMapRenderer.kt e src/vector-demo.js reforçam blur lateral AA com as mesmas quatro amostras. Vidro projetado contínuo até o topo e opacidade de 14% independente do blur. Verificar no carro contraste diurno e fluidez, sem publicação.
- npm run build e npm run check do tema e npm run check em cluster-widgets passaram após atualizar o teste da animação de sete para seis barras. Chrome Playwright conferiu mapa claro e escuro, posições de conteúdo e rodapé, seleção e fechamento nos cards 1 e 3. WebGL sampler2D linkou as duas variantes. gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug e git diff --check OK.

## VectorGT 1.0.68 - quina do vidro e foco do Clima

- Local na v11. src/vector.css aplica fade de cerca de 2 px nas superfícies estáticas durante projeção. src/vector-demo.js e ClusterMapRenderer.kt aumentam a mistura lateral de 58% para 65% sem novas amostras. src/services.js e CSS suspendem o realce ao navegar em Serviços. check.py verifica retorno do cursor. Versão no README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes.
- Passaram npm run build, npm run check no VectorGT e em cluster-widgets, gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug. Playwright Chrome com e sem mapa confirmou cor e setas antes, durante e após Voltar. Conferida quina em 1920x720 e link WebGL sampler2D nas duas variantes.
- Validar no carro custo do filtro estático no WebView e contraste do mapa AA real. Sem publicação.

## VectorGT 1.0.67 - Telefone, Serviços e projeção

- Local na v11. VectorGT src/services.js, vector.css, vector-demo.js, index.html, README, check.py, package.json, theme.xml, pacote Themes e dev/check-ac-focus-themes.mjs. Telefone em coluna de 240 px, avatar com silhueta, menu ancorado como card 1, setas cíclicas no simulador e vidro menos difuso.
- Android em BottomBarNotificationListenerService, InstrumentProjector2, ThemeBridgeImpl e ClusterMapRenderer. app.phone.caller_photo e app.phone.can_hangup opcionais documentados em THEME_GUIDE e themes-contract-v1. Sem leitura de contatos. ENTER_LONG exige foco, chamada ativa e ação explícita da mesma notificação. Sem novo comando JS. Mistura lateral AA de 58%, sem mudar CarPlay.
- npm run build e npm run check no VectorGT e npm run check em cluster-widgets passaram. Chrome Playwright local e Vite testados com setas 0/1/3 nos dois sentidos, Shift+Enter ativo e tocando, avatar e mapas. WebGL sampler2D compilou e linkou com/sem laterais. gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug passou. git diff --check OK. Falhas unitárias Windows registradas em 1.0.66.
- Pendente com carro parado conferir foto e ação de desligar disponibilizadas pela MMI, foco OK longo, chamada encerrada, transparência e desempenho em AA real. Não publicado.

## VectorGT 1.0.66 - Serviços, telefone e mapa AA

- Publicada 1.0.65 na v11 (42cb7ed2, git push netseek). Alteracoes posteriores locais. TODOs sobre clima e override no README. VectorGT src/services.js, content.js, footer.js, vector-demo.js, vector.css, index.html, README, theme.xml, package.json, check.py, Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- Android: BottomBarNotificationListenerService guarda apenas chamadas vivas CATEGORY_CALL. InstrumentProjector2 reusa envio de midia e chaves app.phone existentes para VectorGT. ThemeBridgeImpl omite dados telefonicos do log. AaClusterVideoHost e ClusterMapRenderer: laterais AA opcionais na textura TBT 240x90, quatro amostras. CarPlay sem habilitacao.
- npm run build e npm run check no tema e npm run check em cluster-widgets passaram. Chrome Playwright: Clima/Midia/Telefone, retorno e mapa claro/escuro. Shader adaptado para sampler2D compilou e linkou em WebGL nas duas variantes. git diff --check OK.
- gradlew.bat :app:assembleDebug passou com -I %TEMP%/vector66.gradle para resolver npm.cmd e python no Windows. Comando padrao falhou ao iniciar npm. :app:testDebugUnitTest teve 14 falhas iniciais (13 shell e 1 CRLF). Com Git sh no PATH, 1301 testes, 11 falhas (10 CarPlay shell e 1 hash do volante que coincide ao normalizar LF), 1 ignorado. Build isolado repetido OK.
- Pendente no carro: acesso a notificacoes, se MMI publica chamadas, ordem card 3/estado e restauracao, navegacao com Voltar, custo GL e leitura sob sol. Nao inferir chamada pelo card. Nao publicar 1.0.66 sem solicitacao.

## VectorGT 1.0.65 - temperatura externa primeiro

- index.html, src/vector.css, src/vector-demo.js, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT. Montanhas e condutor com cinto. Sol, nuvens e chuva apenas no simulador.
- npm run build, npm run check no tema e em cluster-widgets, git diff --check OK. Chrome Playwright confirmou as quatro variantes.
- Conferir leitura no carro. Nao ha dados de clima no contrato. Avaliar fonte OEM antes de integrar.

## VectorGT 1.0.64 - escalas e alternativas IN/EX

- src/vector.css aplica VectorDigits nas escalas e percentuais. src/vector-demo.js oferece seis pares SVG apenas no simulador. Atualizados check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT.
- npm run build e npm run check no tema e npm run check em cluster-widgets OK. Chrome Playwright: 6 pares e percentuais em 100%. Primeira captura usou chave de combustivel incorreta, repetida com car.basic.remain_fuel_percentage.
- Validar leitura no carro e escolher icones. Pacote continua com IN/EX.

## VectorGT 1.0.63 - IN e EX antes das temperaturas

- index.html, src/vector.css, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT. Entrega cumulativa na v11.
- npm run build, npm run check no tema e em cluster-widgets, git diff --check OK. Chrome Playwright conferiu externa, dupla e lateral.
- Validar no carro leitura dos subscritos e sensor de cabine.

## VectorGT 1.0.62 - hora e temperaturas

- index.html, src/footer.js, src/vector.css, src/vector-demo.js, theme.xml, check.py, README, package.json, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT. Informações: vectorGTClock e vectorGTTemperatures. Reuso do tick e car.basic.inside_temp.
- npm run build, npm run check no tema e em cluster-widgets OK. Teste de assinatura inicialmente falhou pois o mock fornecia apenas velocidade. Adicionada chave interna ao mock. Playwright Chrome: 12/24 h, IN/EX, lateral e normal.
- Verificar persistencia e disponibilidade do sensor na central real. Ausencia indicada por --.

## VectorGT 1.0.61 - Eco e numerais

- src/rails.js, src/vector.css, src/vector-demo.js, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT. Amarelo 20, vermelho 40, retorno abaixo de 38 e 19.5. Numerais em leituras principais, A/C e odometro.
- npm run build e npm run check no tema, npm run check em cluster-widgets e git diff --check OK. Playwright Chrome verificou cores normal/lateral, A/C e potencia.
- Avaliar limiar de 40 e legibilidade das leituras no carro.

## VectorGT 1.0.60 - numerais, Eco e A/C

- bake-digits.py, src/vector-digits.woff2, build.mjs, src/vector.css, src/vector-demo.js, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT. Numerais originais de velocidade. Amarelo disponivel no simulador, laranja no pacote. A/C mais estreito.
- python bake-digits.py, npm run build, npm run check (tema e cluster-widgets), git diff --check OK. Playwright Chrome: A/C nos dois focos, lateral com ACC, dois e tres digitos, tres cores com mesma carga.
- Validar leitura dos numerais no carro e escolher cor Eco definitiva.

## VectorGT 1.0.59 - ACC, Eco e A/C

- src/vector.css, footer.js, rails.js, vector-demo.js, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT. Velocidade lateral x585. Icones Minimalist. Eco laranja a partir de 20, retorno abaixo de 19.5, intensidade em 17 passos. Quatro cores no simulador.
- Primeiro teste de consumo falhou por iniciar em 19.5 depois de consumo alto. Corrigida a sequencia para cobrir histerese. npm run build e npm run check no tema, npm run check em cluster-widgets e git diff --check OK. Playwright Chrome verificou ACC, ambos focos A/C, cores, intensidade e regeneracao.
- Confirmar no carro posicao ACC e estado da recirculacao (mantida convencao G20). Sem mudancas de bridge.

## VectorGT 1.0.58 - A/C compacto

- src/footer.js e src/vector.css: AUTO, carro com seta, foco junto ao valor e fade de 240 ms nas secoes e foco. README, package.json, theme.xml, check.py, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets OK. Chrome Playwright confirmou os dois focos, animacao com faixas e transicoes de Potencia, Navegacao e Trip.
- Conferir no carro alinhamento com indicadores OEM reais e leitura de AUTO. Sem mudancas de comandos.

## VectorGT 1.0.57 - Velocidade sem fundo e barras

- src/vector.css compacta velocidade, unidade e marcha com folga para TBT. Barras deslocadas para a direita e junto ao friso. README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets OK. Playwright Chrome conferiu sem fundo com e sem faixas de navegacao e card 0 lateral.
- Pendente confirmar no carro a leitura entre os icones OEM reais.

## VectorGT 1.0.56 - acabamento e simulador OEM

- src/rails.js prolonga nivel ate y=692 com curva. src/vector-demo.js desenha carro, faixas, 30 e volante apenas no navegador. src/vector.css e bake-modes.py removem sombra duplicada. Atualizados README, package.json, theme.xml, 8 WebP Eco/Sport, Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- python bake-modes.py, npm run build, npm run check no tema e em cluster-widgets OK. Playwright Chrome conferiu Direção e Velocidade sem fundo, inclusive apos ajuste final de comprimento das faixas. Glob rg de bake falhou no Windows, consulta refeita por arquivo.
- Conferir no carro a transicao do wallpaper D1 e o alinhamento com a imagem OEM real. Sem alteracao da bridge.

## VectorGT 1.0.55 - Direção e Velocidade

- VectorGT/index.html, src/picker.js, src/vector.css, README, check.py, package.json, theme.xml, pacote Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs. OK alterna os tres modos na sessao. Dica por 4 s. No lateral a unidade passa para a direita no terceiro modo.
- npm run build e npm run check no tema, npm run check em cluster-widgets e Playwright Chrome (teclado, normal e lateral) OK. Consulta rg com glob de JS falhou no Windows e foi repetida por diretorio.
- Conferir leitura sobre as faixas OEM no carro. Sem fundo retira somente a camada web, mantendo D1.

## VectorGT 1.0.54 - indicadores de card

- src/vector.css posiciona barras brancas de 4 px acima do espaco do relogio esquerdo. Atualizados README, package.json, theme.xml, pacote Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- npm run build e npm run check no tema, npm run check em cluster-widgets e git diff --check OK. Playwright Chrome validou OEM, MENU e A/C em Eco.
- Conferir contraste em sol forte no carro. Sem mudanca de contrato.

## VectorGT 1.0.53 - seletor direito

- Card 1 exibe a escolha atual com fade de 380 ms. UP/DOWN abre a lista da base para a selecao em passos de 95 ms. Projecao continua compacta.
- VectorGT/src/footer.js, src/vector.css, README, package.json, theme.xml, pacote Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- npm run build e npm run check no VectorGT, npm run check em cluster-widgets, git diff --check e Playwright Chrome (0 para 1, Down e recolhimento) passaram.
- Pendente validar fluidez e comandos rapidos na WebView do carro.

## VectorGT 1.0.52 - AC, indicadores e cards

- V11 local. VectorGT index.html, src/footer.js e src/vector.css usam icones HVAC do app, sete pas, zero ao desligar, leituras alinhadas e marcador OEM/MENU/AC com legenda temporaria. Sem mudar comandos. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados.
- Primeiro check mostrou controle projetado 5 px abaixo do limite. Ajustado e validados npm run build, npm run check do tema e de cluster-widgets, Chrome/Playwright nos tres cards, AC desligado, mapa, ECO e Sport, ZIP testzip. Conferir leitura no carro. Sem push.

## VectorGT 1.0.51 - ECO e publicação v11

- Consolida 1.0.41 a 1.0.51 na feature/new-screen-enhancements-v11. src/vector.css e src/profiles.js usam tom verde discreto no ECO. bake-modes.py gera variantes Sport e Eco dos quatro fundos, distribuídas via build.mjs. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados.
- python bake-modes.py, npm run build e npm run check local e em cluster-widgets passaram. Chrome/Playwright em ECO, cards 0, 1 e 3 com e sem alerta. git fetch netseek, git diff --cached --check, commit e push para v11.
- Próximo teste no carro com fundo Tema, troca dos modos, alertas, regeneração e mídia. APK atualizado necessário para a telemetria de mídia. Veja 1.0.41 para resultados Android e falhas da suíte completa. Sem teste físico.

## VectorGT 1.0.50 - faixa de regeneração

- V11 local. src/rails.js desenha hachura SVG verde sob a barra e usa a mesma base y=640 para velocidade e recuperação máxima. Zero de potência em y=516. Atualizados README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA.
- npm run build e npm run check no tema, npm run check em cluster-widgets, git diff --check, ZIP testzip e Chrome/Playwright (46, -27 e -50 kW) passaram. Confirmar contraste no carro. Sem publicação.

## VectorGT 1.0.49 - potência e menu inferior

- V11 local. src/rails.js muda zero da potência para y=516 (antigo 25%), recuperação até y=680, sem mudar 140/50 kW. Menu regular 45 px abaixo e barras de regeneração maiores. src/footer.js e src/vector.css ampliam a área SVG e reduzem a opacidade do fundo. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados.
- npm run build, npm run check do tema e de cluster-widgets, git diff --check e ZIP testzip aprovados. Chrome/Playwright com 46, 0 e -27 kW e os três níveis de regeneração. Conferir contraste no carro. Sem push.

## VectorGT 1.0.48 - continuidade Sport no D1

- V11 local. src/profiles.js sincroniza o fundo confirmado via setThemeBackground quando clusterBackground está ativo. src/vector-demo.js simula o mesmo caminho e src/vector.css remove a faixa preta da lente em avisos sem projeção. bake-sport.py gera quatro sport-*.webp com origem da textura em (240,64). build.mjs, README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados. Sem alteração do contrato ou do Android.
- python bake-sport.py, npm run build, npm run check no tema e cluster-widgets aprovados. Chrome/Playwright nos cards 0/1/3, quatro fundos Sport e saída para Normal. Mock cobre troca D1 e deduplicação. ZIP testzip aprovado.
- Validar troca Sport/Normal e cache em hardware com fonte de fundo Tema. Fontes pessoais seguem preferência do host. Sem publicação.

## VectorGT 1.0.47 - fundo OEM e escala direita

- V11 local. src/vector-demo.js remove anel simulado só no VectorGT. src/rails.js e src/vector.css mantêm a linha e dados do rodapé, topo de 100% e barra ativa com máscara de 22% ao centro durante aviso normal. Fundo nativo atrás do card 0 com lente transparente. bake-background.py e bake-studies.py regeneraram car-bg.png e WebPs. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT atualizados.
- python bake-background.py e bake-studies.py, npm run build e npm run check local e check em cluster-widgets aprovados. O teste de posição inicialmente mediu a entrada do card 1 em curso. Agora aguarda o fim da transição antes de comparar. Chrome/Playwright com card 0, Velocidade, Potência e AC, WebM e ZIP testzip aprovados.
- Validar no carro contraste do wallpaper nativo e sobreposição de avisos largos com a escala e a bateria. Sem alteração do Android ou publicação nesta etapa.

## VectorGT 1.0.46 - contorno original durante avisos

- V11 local. src/rails.js e src/vector.css preservam o aro direito no layout normal, recortam somente o interior e reposicionam os dados do rodapé. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets, git diff --check, Chrome/Playwright, WebM e ZIP testzip aprovados. A sobreposição nas bordas do anel OEM foi solicitada. Conferir a leitura de mensagens largas no carro. Sem publicação.

## VectorGT 1.0.45 - aviso no layout normal

- V11 local. src/rails.js e src/vector.css ajustam chanfro, reflexo de carga e moldura do aviso. Área OEM do simulador livre imediatamente, interior e lâminas em 1 s para recolher e 2 s para voltar. Rodapé dourado no layout normal inclusive AC. Sem nova bridge, timer ou filtro.
- README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- Primeiro check apontou asserção antiga do chanfro em y=638, atualizada para 639. npm run build e npm run check no tema e npm run check em cluster-widgets passaram. Chrome/Playwright com velocidades, potência, AC, movimento reduzido, captura WebM, ZIP testzip e git diff --check.
- Conferir em hardware o contorno externo contra alertas reais, especialmente os mais largos que a área simulada (x=1402..1864, y=188..654), temperatura, autonomia e percentual. Sem push.

## VectorGT 1.0.44 - acabamento do zero

- V11 local. src/rails.js e src/vector.css restringem o branco de 8 px à pista, iniciam o dourado na saída e estendem a lâmina interna e seu reflexo até y=661. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- Primeiro check falhou ao medir o relógio em movimento ao substituir odômetro. Desativado o deslocamento nessa entrada. npm run build, npm run check (tema e cluster-widgets) passaram em duas rodadas seguintes. Chrome/Playwright com 46, 0 e -43 kW, recorte nativo e ZIP testzip conferidos.
- Verificar no painel físico o acabamento em ambos os lados. Sem alterações de contrato ou publicação nesta etapa.

## VectorGT 1.0.43 - zeros e acabamento inferior

- V11 local sobre a 1.0.42. src/rails.js alinha zeros e linhas brancas em y=640, ajusta lâminas, reflexos e escala, e encurta as curvas douradas. Recuperação de até 50 kW usa 40 px abaixo do zero. Sem alteração da bridge ou do layout lateral.
- README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets, Chrome/Playwright com 46, 0 e -43 kW, ZIP testzip aprovados. Verificar no carro a leitura de regeneração no trecho menor e a distância da placa ao 40. Sem push nesta etapa.

## VectorGT 1.0.42 - base, menu e fundo nativo

- Na v11, sobre o trabalho local da 1.0.41. VectorGT index.html, src/vector.css e src/rails.js usam has-insets, preservam D1 em avisos, alinham a base dourada, suavizam reflexos e baixam o menu regular. Sem mudar o contrato, a resolução ou o Android nesta etapa.
- bake-background.py e bake-studies.py regeraram car-bg.png e três WebP para a mesma escala no host e no tema. Atualizados README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT.
- python bake-background.py, python bake-studies.py, npm run build, npm run check no tema e em cluster-widgets, Chrome/Playwright em 1920 x 720 nos quatro fundos, seletor e alerta e ZIP testzip. O primeiro check detectou máscara de aviso sobrescrita por especificidade CSS. Corrigido e suíte aprovada. git diff --check limpo.
- Validar no carro a transição ao fundo D1, cores no Sport, região OEM desde x=1402 e legibilidade das sete opções. Sem publicação nesta etapa.

## VectorGT 1.0.41 - local navigation, media, glass and warning layouts
- Added route and media readouts (04 and 06), removed the inactive dynamics entry. InstrumentProjector2.kt sends existing app.media fields for a subscribed VectorGT only using the current media callback. No new bridge keys or playback commands. New APK needed for live media. See docs/architecture/themes-contract-v1.md.
- Changed G20/src/g20{,-menu}.js, VectorGT/src/{content,footer,picker,rails,vector-demo}.js, vector.css, index.html, README.md, package.json, theme.xml, check.py, dev/check-ac-focus-themes.mjs and generated G20/VectorGT bundles and VectorGT manifest. Widened wallpaper and triangular pattern, shared glass clipping and staggered projection transition, lowered lateral foot and labels. Preserved layout during alerts with immediate x=1402 aperture protection. No push.
- npm run build and npm run check passed for both themes and cluster-widgets npm run check passed. Chrome normal, lateral, TBT, media, warning and projection reviewed, ZIP CRC and git diff --check passed. Updated old geometry tests to check actual panes and translucent READY overlap. Fixed duplicate randomized timing and alert wallpaper masking. Local ZIP and WebM.
- Gradle :app:assembleDebug succeeded with temporary Windows npm-cli Gradle init script and Android SDK path after npm launch failed. :app:testDebugUnitTest full retry with Git sh on PATH had 11 failures out of 1301 and one skipped (CarPlayBootstrapRootTest shell transport, CarPlaySafetyPublicationGateTest /bin/sh, SteeringWheelNativeConfigSourceContractTest digest). Filtered ClusterCard*, ClusterWarning*, ThemeTelemetry*, UsbMedia*, ThemeManager*, ClusterAcFocus* passed all 56. No changes to CarPlay or steering code.
- Next verify media session updates, warnings and lamp readability on the vehicle and confirm broader suite on a POSIX host. Physical hardware untested.

# R&R 0.9.0 - in v11, theme options in the simulator - 2026-12-20

- R&R was merged into `feature/new-screen-enhancements-v11`. The Theme Lab now accepts `rrNotch` and `rrRouteSpeed` (it threw an error); the theme's own page takes `?rrNotch=Ligado&rrRouteSpeed=Mostrar`. The package for the car is unchanged.
- Commands: `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`; both options switched on and off in the Lab. Not tried on the car.
- Known: `npm run check` in G20 fails on v11, also before R&R: its published `app.html` is older than its source.
- Next: owner's test on the car with `TESTE-NO-CARRO.md`.

# R&R 0.9.0 - ready for a car test - 2026-12-20

- Checklist and install steps: `cluster-widgets/source/v1.0/RR/TESTE-NO-CARRO.md` (uses `scripts/Deploy-Theme-To-Car.ps1 -Theme RR`, debug build only).
- Checked here: the package in `Themes/v1.0/RR` is the current build, the manifest parses, adb exists. No car was connected, so nothing was installed.
- Next: connect to the car, run the script, fill in the checklist.

# R&R 0.9.0 - speed in the middle over a map, option for it on a route - 2026-12-20

- A map without turn-by-turn leaves the round speed and the wings in their usual places. With turn-by-turn the speed is hidden; the new theme option `rrRouteSpeed` ("Velocidade com navegação", Ocultar/Mostrar, default Ocultar) keeps it on the left. A speed camera alone still moves it to the left, as its card takes the middle.
- Commands: `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- A confirmar no carro: how much of the map the orb hides; that both options show in the app; the points under 0.8.0.
- Next: owner's opinion; then a debug deploy to the car.

# R&R 0.8.0 - map from side to side - 2026-12-20

- Owner asked for the map across the full width. The theme no longer fades it out at both sides; only the outer 150 px are a little darker. The app already draws it 1920 px wide; on card 0 and during a warning the app itself ends it before x 1498, so there it stops at the car's card.
- A wide, weak shade stays behind the menu, small ones behind the car's READY and ESP; the menu's neighbour lines are brighter over a map.
- Commands: `python scripts/bake-sky.py`, `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- A confirmar no carro: green lamps and the menu over a light map in daylight; that the real cluster map has no buttons at its sides; the points under 0.7.1.
- Next: owner's opinion; then a debug deploy to the car.

# R&R 0.7.1 - map edge at height B, gentler fade - 2026-12-20

- Owner picked height B (40 px up) and asked for a less aggressive fade. The map is half visible at the same height as in B, but the fade is 260 px long with one easing instead of 176 px with two (`sky_above` in `scripts/bake-sky.py`). Replaces the 80 px of 0.7.0.
- Commands: `python scripts/bake-sky.py`, `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- A confirmar no carro: a pause of about 1 s right after opening, seen on the first page of a fresh browser (theme or browser: unknown); the points under 0.7.0.
- Next: owner's opinion; then a debug deploy to the car.

# R&R 0.7.0 - no round speed on a route, map up to the wing numbers - 2026-12-20

- With active directions the round speed is hidden (`is-guided`, set in `rr-route.js`): the driver has it on the HUD. The left wing still shows it. A map without a route, or a speed camera alone, keeps it.
- Four heights of the map edge were compared (0, 40, 80, 120 px up). 80 px, at the numbers, is in use, with a soft dark ellipse behind the turn-by-turn text over a map. Constant: `line + 86` in `scripts/bake-sky.py`.
- Commands: `python scripts/bake-sky.py`, `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- A confirmar no carro: nothing numeric shows the speed on the cluster during a route if the HUD is off; the points under 0.6.0.
- Next: owner's pick of the height; then a debug deploy to the car.

# R&R 0.6.0 - own turn-by-turn, softer map edge, optional notches - 2026-12-20

- New `src/rr-route.js` and `rr-route.css`: turn-by-turn without a box, floating on the stars, with arrows drawn for R&R (every manoeuvre in the contract, real roundabout angle and exit, lanes). It wraps `createTbtCard` in this theme only; the shared card, G20 and the bridge are unchanged.
- The sky now gives way to the map over about 175 px instead of 58. The dark foot is a separate layer.
- New theme option `rrNotch` ("Notch na base", Desligado/Ligado, default Desligado): notches behind fuel, odometer and battery. SPORT/HEV have a shadow, no notch.
- Commands: `python scripts/bake-sky.py`, `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- A confirmar no carro: route data from a real AA/CarPlay trip, legibility of the thin distance digits in daylight, the option showing in the app's theme settings; the points under 0.5.0.
- Next: owner's opinion; then a debug deploy to the car.

# R&R 0.5.0 - map below the wings, soft edges, warp stars - 2026-12-20

- Owner disliked the dark patch behind the menu over a map, wanted the map to stop below the gauges with the stars above it, and stars that accelerate with the speed like a warp.
- One baked mask per state (`.c-horizon` in `assets/mist.css`) replaces three overlapping ones. The map shows from about y 240 to 690; anything the phone draws above that (its own directions at the top) is covered.
- New `src/rr-stars.js`: canvas 1920x340, 230 stars, 30 fps at most, still at 0 km/h, now also over a map. `assets/stars.webp` is gone.
- Commands: `python scripts/bake-sky.py`, `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed. No shared, bridge, contract or Android change.
- A confirmar no carro: cost of the star canvas on the head unit, whether the long lines distract at speed, how much of the map is enough; the points under 0.4.0.
- Next: owner's opinion; then a debug deploy to the car.

# R&R 0.4.0 (was Celeste) - one-line menu, whole wing on card 0 - 2026-12-20

- Owner named the theme R&R. Folder and files are `RR` / `rr-*` (the app builds the download address from the folder name); the name in `theme.xml` is `R&amp;R`. Preference `celesteLight` is now `rrLight`. The worktree and branch keep the name celeste.
- New `src/rr-menu.js` and `rr-menu.css` replace G20's menu here only: card 1 has the settings, card 3 the climate, no power, rpm, graph, trip or tyres. Same keys and commands to the car as before. The percentage readout is gone; the wing's scale stays.
- Card 0 keeps the whole right wing, over the car's card. Only a warning still shortens it.
- `dev/theme-catalog.mjs` reads `&amp;` in a manifest. No bridge, contract or Android change.
- Commands: `npm run build`, `npm run check` in RR; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- A confirmar no carro: how much of the car's real card 0 the wing covers; ESP now turns off with one OK while its line is in front; the points under 0.3.0.
- Next: owner's opinion; then a debug deploy to the car.

# Celeste 0.3.0 - wallpaper, calmer blue, 200 km/h, softer orb - 2026-12-20

- Owner asked for a wallpaper, less saturated blue, speed up to 200 and a finer, lightly animated glow on the circle.
- `scripts/bake-sky.py` now draws a night valley (Milky Way, mountains, still water) as `car-bg.png`; `assets/sky.webp` is the same without stars, which drift in the page. No lane marks: the car draws its own.
- Luar is a greyer blue. Speed scale 0..200 (docked step 40). Orb glow is two masked pictures (`assets/mist.css`): one breathes, one sways 7 degrees. Same rule as the stars: only while driving, never over a map (checked).
- Commands: `python scripts/bake-sky.py`, `npm run build`, `npm run check` in Celeste; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed. No shared, bridge, contract or Android change.
- A confirmar no carro: whether the car's blue ground in the middle still shows over the wallpaper (the simulator draws it), smoothness, daylight contrast.
- Next: owner's opinion; then a debug deploy to the car.

# Celeste 0.2.0 - closer to the original concept - 2026-12-20

- Owner approved the layout and asked for colours, motion and typefaces closer to the original, and the right wing in percent of power (0..100), original colour for use and a green halo for recovery.
- Changed in `cluster-widgets/source/v1.0/Celeste`: `src/celeste-gauges.js`, `celeste.css`, `celeste-menu.css`, `celeste-colors.js` (Aurora is violet now: green is kept for recovery), `index.html`, `scripts/bake-sky.py`, new `scripts/bake-fonts.py`, `assets/`, `scripts/build.mjs`, `scripts/check.py`, README, manifest; package rebuilt; version in `dev/check-ac-focus-themes.mjs`. No shared, bridge, contract or Android change.
- Percent uses G20's limits: 140 kW used, 50 kW recovered. The menu page Potencia still shows kW.
- Motion: stars drift and the clouds turn over only while the car moves; nothing runs at a standstill or over a map (checked). Transforms and opacity only, 30 fps at most.
- Commands: `python scripts/bake-fonts.py`, `python scripts/bake-sky.py`, `npm run build`, `npm run check` in Celeste; `npm run check` in `cluster-widgets`. Browser only: not tried on the car, not published, nothing committed.
- Risks, a confirmar no carro: smoothness with masked light and moving stars, thin digits in daylight, plus the points under 0.1.0.
- Next: owner's opinion; then a debug deploy to the car.

# Celeste 0.1.0 - trial theme (night sky, moon speedometer) - 2026-12-20

- Branch `feature/theme-celeste-trial`, from v11 `bedf0074`, in `.claude/worktrees/celeste`. The uncommitted VectorGT/G20 work in the v11 worktree was not touched and is not in here.
- New `cluster-widgets/source/v1.0/Celeste` and package `Themes/v1.0/Celeste`. Reuses G20's `g20.js` and `g20-menu.js` unchanged. No bridge, contract or Android change.
- Registered in `dev/theme-catalog.mjs`, `check-catalog.mjs`, `check-cluster-visibility.mjs`, `check-ac-focus-themes.mjs`, `apex-gt-simulator.js`.
- Commands: `python scripts/bake-sky.py`, `npm run build` and `npm run check` in Celeste (24 layouts against lamps, steering wheel and warning area; menu, colours, cleanup), `npm run check` in G20 and in `cluster-widgets`. Browser only: not tried on the car, not published, Theme Lab page not opened.
- Risks, a confirmar no carro: car's blue ground behind the pool of light, opening on card 0, daylight contrast, CSS mask cost of the sky panels, lanes and car ahead near the orb.
- Next: owner's opinion on the look; then a debug deploy to the car (`scripts/Deploy-Theme-To-Car.ps1`).

## VectorGT 1.0.40 - lower climate controls
- Pushed 1.0.39 first (0fec0e49) and verified the v11 remote with git ls-remote. Separate 1.0.40 release lowers the climate group 24 px in the centre, with route or lane guidance and in the right dial during projection. No power card or bridge changes.
- Changed VectorGT/src/vector.css, check.py, README.md, package.json, theme.xml, Themes/v1.0/VectorGT bundle and manifest, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build and npm run check in VectorGT, npm run check in cluster-widgets and git diff --check passed. Chrome captures reviewed in central, lane and map modes. Next verify real foreground clearance on the vehicle.

## VectorGT 1.0.39 - climate status and timed hint
- Local only. VectorGT/src/footer.js uses the existing maxauto push for an active-only status. No new key or command. VectorGT/src/vector.css moves AUTO and RECIRCULAR above the controls, highlights focused uppercase labels and fades the shortcut after four seconds. Also updated README.md, check.py, package.json, theme.xml, generated VectorGT package, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build and npm run check in VectorGT and cluster-widgets npm run check passed. Chrome kept visibility visible at near-zero opacity in the first test. Fixed with backwards fill and a hidden resting state. Checked actual timeout and reentry, mocked MAX-AUTO on/off, map and no map, ZIP CRC and git diff --check. Hardware readability and actual host maxauto event pending. v11 remote still 1.0.37.

## VectorGT 1.0.38 - local climate preview after 1.0.37 release
- Pushed 334f79f7 (1.0.37) to netseek/feature/new-screen-enhancements-v11 and verified git ls-remote. Initial path-based staging returned nonzero, checked staged files and git diff --cached --check before committing.
- Local only 1.0.38 uses compact transparent controls above the OEM view, inside the right dial during projection. VectorGT/src/vector.css, check.py, README.md, package.json, theme.xml, generated Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No changes to climate commands or bridge.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, ZIP CRC passed. Chrome preview caught wallpaper specificity issue, fixed and reviewed OEM, lanes and projection. Check actual lane and climate overlap on physical display next. No second push.

## VectorGT 1.0.37 - shared lateral speed position
- Moved the angled rail left by 34 px and aligned speed and km/h at x=700 on native card 0 and lateral card 1. Fixed gold frame unchanged. Removed only Reduzido from theme options, preserving reduced motion and existing bridge keys. Old unsupported profile values fall back to Adaptativo at startup.
- Files include VectorGT/src/{vector.css,profiles.js,footer.js}, theme.xml, README.md, package.json, check.py, generated Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check and ZIP CRC passed. Three-digit check initially failed at x=694, corrected by moving right 6 px. Verified both card captures in Chrome at 103 km/h. Local ZIP and PNGs only. Next check physical OEM clearance on the car.

## VectorGT 1.0.36 - lateral trim and staggered return
- VectorGT/src/rails.js and src/vector.css add gold rails outside the lane opening and shorten lateral exit to 380 ms. Dials return from 240 ms, speed view glass starts at 460/820 ms. Explicitly disable pane animation while hidden so Chrome restarts it. No host, bridge, resolution or telemetry changes.
- Updated check.py (running animations and gold trim), README.md, package.json, theme.xml, generated Themes/v1.0/VectorGT and dev/check-ac-focus-themes.mjs plus AI logs.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, ZIP CRC and Chrome playback passed. Initial visual review found inactive hidden animations and then a CSS delay override. Corrected both and inspected intermediate frames. Local 1.0.36 WebM includes slowed return. Unpublished. Verify native lamp clearance and timing on hardware next.

## VectorGT 1.0.35 - preview and lateral reveal
- G20/src/g20-menu.js and VectorGT/src/profiles.js place Cor and Fundo last for VectorGT. Up/Down preview locally, Back restores, OK saves and returns. Card change or warning cancels. Native background changes only on commit or preference load/update.
- VectorGT/src/rails.js and vector.css use a regular triangular SVG tile and staggered rim, glint and glass clips without scaling. No extra frame loop or contract change. Updated README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs, generated G20 and VectorGT packages and AI logs.
- npm run build and npm run check in both themes, cluster-widgets npm run check, git diff --check, Chrome visual checks and ZIP CRC passed. Corrected cropped tip by using percentage insets. Initial test timeout from Chrome serializing extra zero lengths resolved by checking the top inset. Local VectorGT-1.0.35.webm and ZIP, unpublished.
- Next check on the car for WebView clip frame pacing, D1 background and OEM visibility. Projection retains priority over wallpaper.

## VectorGT 1.0.34 - card motion, OEM Lateral and settings

- Local v11 only. Card 0 releases the energy display immediately, uses a single speed rail with reversible 680 ms movement and keeps the left C during projection. Card 1 restores its layout, Card 3 stages climate fields. No native changes. Reviewed BMW video MSIg-Y_8s2A from 1m42. Cor and Fundo now under 08 Configurações, with theme-scoped preferences in Telas and optional setThemeBackground. Test on hardware for actual lane, OEM and D1 wallpaper behaviour and frame pacing.
- Changed G20/src/g20-menu.js optional settings and G20 bundle, VectorGT src/{footer,profiles,rails,vector-demo}.js, vector.css, bake-studies.py, WebP assets, package, manifest, README, build.mjs, check.py, generated VectorGT package, catalog version test and AI logs.
- python bake-studies.py, npm run build and npm run check for both themes, cluster-widgets npm run check, git diff --check, Chrome previews with and without map, interrupted changes, reduced motion and ZIP CRC passed. Fixed 40 label crossing sign bounds and waited for actual exit transition in layout test after initial assertions failed. Local VectorGT-1.0.34.webm and ZIP. No deployment or physical car test. Local project skills absent, used repository guides.

## VectorGT 1.0.33 - translucent sliding glass and lower gold trim

- Local v11. The speed view reuses 10 main and 6 trailing facets per dial in fixed SVG apertures. Two 640 ms pane transforms start 175 ms apart. Static gradients, no new timer or filter. Reduced motion disables slide. Gold notch 46 px, lower mode and propulsion labels, black OEM notch preserved.
- Updated VectorGT src/rails.js, src/vector.css, check.py, README, package and manifest, generated app.html and theme.xml, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build, npm run check in VectorGT and npm run check in cluster-widgets passed. Playwright Normal, Sport, Eco, OEM, acceleration, regeneration and projection transition previews, ZIP CRC and git diff --check. No deployment or vehicle performance measurement. Verify physical bottom edge clearance, reflections and transitions on the car.

## VectorGT 1.0.32 - layered dials and local layout picker

- Local v11 only. 01 central speed, wider textured rails, dark scale bed, warm paired panes, gold sill and odometer. Home or idle Back opens Content/Layout, UP/DOWN and OK or 3 s select. Home again chooses Entorno within card 1. Native LEFT/RIGHT and real OEM/AC remain vehicle-owned. No HUD, compact layout or camera. Session-only Lateral suspends during projection, warnings and non-custom cards. No bridge edits.
- VectorGT index, src/{rails,footer,picker,vector-demo}.js, vector.css, README, check.py, theme.xml, package.json, G20/src/g20-menu.js optional integration, both generated bundles and VectorGT manifest, dev/check-ac-focus-themes.mjs, AI logs.
- npm run build and npm run check passed for both themes and npm run check passed at cluster-widgets. Updated stale initial Entorno and Power index assertions after failures. Chrome Playwright screenshots and additional projection roundtrip, warning and OEM checks passed. ZIP CRC and git diff --check passed. No OTA or hardware test. Next confirm physical HOME/BACK routing and OEM lamp clearance on vehicle. Local Haval skills absent, used project guides.

## VectorGT 1.0.31 - blue gradient, horizontal rims and black navigation notch

- Local v11 only. Preserved OEM / Custom / AC, bridge, masks and 1920x720 geometry. Replaced perspective rays with an indexed PNG. Sport custom card retains red, host wallpaper remains blue. Confirm contrast with real radar and lamps. BMW OS8 FAQ lists Map View and Route Preview as content. Compact map is a standalone concept only, verify native viewport and marker before implementation.
- Changed VectorGT bake-background.py, car-bg.png, src/rails.js, vector.css, vector-demo.js, navigation.css, index.html, theme.xml, package.json, check.py, README, generated Themes/v1.0/VectorGT bundle, dev/check-ac-focus-themes.mjs and AI logs.
- python bake-background.py, npm run build, npm run check (theme and cluster-widgets), Chrome Playwright captures, five standalone study views and package ZIP CRC passed. Initial multi-page preview retried using browser.new_context. Corrected Sport background specificity after visual inspection. Local Haval skills absent, used repository guides. No Android, vehicle or OTA test.

## VectorGT - Card 1 navigation feasibility

- Read-only runtime review on v11. Only .ai-context/HANDOFF.md and CHANGELOG-AI.md updated. Used git status, rg and Get-Content on ClusterCardNavigationPolicy, ServiceManager, InstrumentProjector2, THEME_GUIDE, ThemeBridgeImpl and g20-menu.js. Local haval-docs-handoff skill absent, consulted docs/operations/handoff-workflow.md. BMW OS8 FAQ verified, YouTube unavailable.
- Vehicle controls card changes (133). Forwarding horizontal presses risks OEM desync. Proposal only: keep Card 3 AC, prototype Card 1 categories via UP/DOWN and OK with optional camera. Confirm real HUD support separately. No build, hardware test or deployment. Next verify physical input order before considering any native interception.

## VectorGT 1.0.30 - menu closing sequence, Sport and TBT

- Local v11. Entorno opens first. Regular menu is lower, CSS transitions stagger the bars and retain the selected number and name in the bottom slot. Projected title stays on top. Trip and Trip B remain separate. TBT shoulders fade near the rims. Neutral host background, Sport reds, layered SVG highlights and a small needle shadow. Check the wallpaper, perceived brightness and transition smoothness in the car.
- VectorGT src/footer.js, rails.js, vector.css, vector-demo.js, index.html, bake-background.py, car-bg.png, check.py, README, package and manifest, G20/src/g20-menu.js, both generated bundles, catalog check and AI logs.
- python bake-background.py, npm run build and npm run check in G20 and VectorGT, cluster-widgets npm run check, Chrome Playwright dist/video130.py, ZIP CRC and git diff --check passed. Extended interrupt test left Trip B selected. Updated later test to verify persistence then toggle back to Trip, reran successfully. Local dist/VectorGT-130.webm and VectorGT-1.0.30.zip. No OTA or hardware test.

## VectorGT 1.0.29 - compact projected selector

- Local v11. Menu bars use the C rail geometry. With maps keep the selected numbered title and bars visible above the active card. Power is 01, UP reaches 09 Entorno, tires hidden only in VectorGT. Removed its car picker and bundled WebP copies. REGEN moved right by 17 px with 3 px bars. Check compact title and regen visibility on hardware.
- Changed VectorGT index.html, src/rails.js, footer.js, vector.css, vector-demo.js, check.py, build.mjs, theme.xml, package.json, README, dev/check-ac-focus-themes.mjs, G20/src/g20-menu.js opt-in and both generated packages, AI logs.
- npm run build and npm run check in G20 and VectorGT, cluster-widgets npm run check, Chrome Playwright dist/video129.py, ZIP CRC and git diff --check passed. First G20 check lacked hasAttribute in simulated DOM. Switched to explicit getAttribute and reran all. Local dist/VectorGT-129.webm and VectorGT-1.0.29.zip. No push or physical test.

## VectorGT 1.0.28 - numbered selector and regeneration setting

- Local v11. List follows right scale, four future rows dimmed and skipped, active number/title moves up. No compact variant. Red Sport palette, smoother gauge caps and thicker TBT rim. REGEN level uses existing telemetry, One-Pedal shown in blue. Verify readability on physical cluster. No device testing or OTA push.
- Changed VectorGT index.html, src/footer.js, rails.js, profiles.js, vector.css, check.py, README, package and theme manifest, G20/src/g20-menu.js optional selector, both generated bundles, catalog check and AI logs. No Android contract change.
- npm run build and npm run check in G20 (27 runtime cases) and VectorGT, cluster-widgets npm run check, git diff --check and zip CRC passed. Chrome Playwright previews Sport, Normal, projected Eco with TBT and warning lamps. Moved auxiliary power and limited overlay to clear gear. Local dist/VectorGT-128.webm and VectorGT-1.0.28.zip.

## VectorGT 1.0.27 - route rim, notch, RPM and wallpaper studies

- Local v11. TBT shoulders follow the sketch. Metal lips stop before mode labels, black notch is lower over native lanes. Power moves right with positive RPM or down on a map. Prior 1.0.26 wallpaper retained. Compare demo-only ?fundo=prisma, fluxo, matriz before choosing. Check on car.
- VectorGT index.html, src/navigation.css, rails.js, vector.css, vector-demo.js, check.py, README, theme.xml, package.json, catalog check, generated app.html and manifest, AI logs. No host changes.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, ZIP CRC. Playwright Chrome vector127.py (Eco, Sport, map, native, clock, RPM transitions) and vectorwalls.py (three themes with power and native lanes). Fixed preview input event leaking to shared slider handler and repeated cleanly. Local dist/VectorGT-127.webm and VectorGT-1.0.27.zip. No OTA or physical testing.

## VectorGT 1.0.26 - compact gear and dedicated wallpaper

- Local v11. Compact gear centred at x=1368 below known lamps and clear of the OEM right aperture. Normal retains its large in-dial gear. New 1920x720 static wallpaper and existing v1 native mask regions. The opaque menu backing reuses the image only within the previous 570x580 window. Entorno, maps, warnings and card 0 keep the window open. No Android, bridge or other theme changes.
- VectorGT bake-background.py, car-bg.png, build.mjs, theme.xml, package.json, check.py, README, index.html, src/vector.css and vector-demo.js, published folder app.html, theme.xml and car-bg.png, dev/check-ac-focus-themes.mjs and AI logs.
- python bake-background.py, npm run build and npm run check in VectorGT, cluster-widgets npm run check, Playwright Chrome previews (lamps, Eco, Sport, Normal, map, native card and Entorno), ZIP CRC and git diff --check passed. Verify on-car lamp placement, host masks and wallpaper behind actual lane graphics. No physical validation or OTA push.

## VectorGT 1.0.25 - Entorno, menu and guidance

- Added optional OEM centre view via G20/src/g20-menu.js and VectorGT index.html, retaining five visible pager slots. Only VectorGT opts in. UP from Power opens Entorno. Keep the active projection and warning priority. Validate OEM detections and margins on the physical panel. The browser shows simulated data.
- VectorGT src/vector.css, navigation.css, footer.js, check.py, README, package and manifest, dev/check-ac-focus-themes.mjs, generated G20 and VectorGT bundles. Centred smaller cards, asynchronous swatch highlights, compact right pager during guidance and separate lane tab. Eco EV leaf switches at 20/19.5 kWh per 100 km. No new telemetry or host contract.
- npm run build and npm run check passed in G20 (27 runtime cases) and VectorGT. cluster-widgets npm run check passed. Chrome Playwright previews with and without map, route and lane arrows, OEM, card switching and wrap. Corrected projected 75% tick clearance and graph footer. ZIP CRC passed, git diff --check clean. Local dist/VectorGT-125.webm and VectorGT-1.0.25.zip. Android validation and outstanding failures recorded below under 1.0.24.

## VectorGT 1.0.24 and Impulse theme ordering

- Chrome Playwright day/night, H6/GT, projection, native, lamps and pager wrap/fade. Initial 24px rise failed OEM margin test, reduced to 20. Corrected standalone image paths. G20 stale bundle check resolved by rebuilding. npm run build and npm run check in VectorGT and G20, cluster-widgets npm run check, zip CRC and git diff --check.
- gradlew.bat :app:assembleDebug :app:testDebugUnitTest --continue on Windows. Gradle unable to launch npm. Full suite 1301 tests, 14 failures (13 CarPlay and 1 steering source contract), 1 skipped. Installed locked dependencies with npm.cmd ci --prefix scripts/carplay-native-analysis/agent --ignore-scripts --no-audit --no-fund --prefer-offline. Retried :app:assembleDebug :app:testDebugUnitTest --tests *ThemeManagerCatalogTest -x installCarPlayAgentDependencies --continue with ANDROID_HOME set. APK built and all 5 catalog tests passed. No installation or device testing.

## VectorGT 1.0.23 - softer map overlays

- VectorGT source src/vector.css, README.md, theme.xml, package.json, catalog check, built package and AI logs. Peak local mask 16% on both sides. Added text contrast for trip labels. Local only, verify on physical day maps.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, Chrome light and dark previews and zip CRC.

## VectorGT 1.0.22 - slower motion, wider map and interactive preview

- V11 local only. 840 ms sweep, 620 ms menu, 540 ms gear. Wider side fades with local contrast. Standalone route, mode and propulsion selectors moved to their own row. No Android edits. Check contrast on real projection.
- Updated VectorGT src/vector.css, rails.js, footer.js, vector-demo.js, README.md, check.py, theme.xml, package.json, dev/check-ac-focus-themes.mjs and Themes/v1.0/VectorGT plus logs.
- npm run build and npm run check in VectorGT, npm run check in cluster-widgets, git diff --check and ZIP CRC. Vite 127.0.0.1:1234 started locally (PID 53336). Chrome Playwright verified Theme Lab loads VectorGT and standalone map, day, route and mode controls at 1366x800. Local dist/VectorGT-122.webm and VectorGT-1.0.22.zip. No hardware or OTA test.

## VectorGT 1.0.21

- npm run build, npm run check in VectorGT and cluster-widgets, git diff --check, ZIP CRC passed. Updated old immediate projection assertion for timed transition, subpixel EV centring tolerance and corrected odometer box after initial failures. Existing Minimalist module warning.
- Chrome desktop via Python Playwright vectorSweep.py, vectorPerf121.py, vectorRoute.py and vectorVideo121.py. Eight simulated projection toggles without external map, 1.0.20 and motion build both 16.7 ms median / 16.9 ms p95 rAF interval, zero long tasks. Not an Android benchmark. Checked transition ordering, reversal, multiple sessions, reduced motion, warnings, cleanup and theme/host/none guidance. Alpha zero x810..1109 y415..665 on packaged card 0 and warning with clock and odometer. No Gradle, vehicle or OTA run.

## VectorGT 1.0.20

- Compared eight cards with and without map and two day views. Verified unit alignment within half a pixel after strict equality failed. Local dist/comparativo.html and 1.0.20 zip checked. Next iteration per user: animate menu changes and moving readings, stagger mirrored facet opacity, test a centre reveal on projection changes and verify host timing for map exit. Preserve warnings and reduced motion.
- VectorGT source and package, dev/check-ac-focus-themes.mjs and AI logs. npm run build, npm run check (theme and cluster-widgets), Chrome preview, git diff --check. Commit and push to netseek/feature/new-screen-enhancements-v11. Check on hardware next.

## VectorGT 1.0.19

- Centre EV cue under Power and keep map and other cards clear using the odometer notch. Includes accumulated VectorGT updates since 1.0.1.
- VectorGT source and package, dev/check-ac-focus-themes.mjs and AI logs. npm run build, npm run check (theme and cluster-widgets), Chrome preview, git diff --check. Commit and push to netseek/feature/new-screen-enhancements-v11. Check on hardware next.

## VectorGT 1.0.18

- npm run build and npm run check in VectorGT, npm run check in cluster-widgets, git diff --check, Python zip CRC. First test exposed a precision issue at 23.0, fixed by matching displayed tenths. Chrome Playwright vector118.py verified EV in three driving modes and matching metric and unit centre positions. No Gradle or physical vehicle test.

## 2026-12-20 - VectorGT 1.0.17

- node --check src/rails.js, npm run build and npm run check in VectorGT, npm run check in cluster-widgets (existing Minimalist module warning), git diff --check, Python zip CRC. Chrome Playwright vector117.py and vectorVideo117.py after fixing a shadowed left host parameter in initial preview. Paired styles and ambient opacity passed across modes. Regen peaks 0 left and 6 right. No Gradle or vehicle test.

## VectorGT 1.0.16 — perceived width review

- Python Playwright and PIL read-only comparison at 1920x720, Sport 101 km/h input, 115 kW, 4200 RPM with ambient pulses fixed. Lower panes both 494.05 by 244 px. Peak light steps 4 and 6. Compared mirrored crops with and without lighting. No build or hardware test.

## 2026-12-20 — VectorGT 1.0.16

- npm run build (255366 bytes), npm run check in VectorGT and cluster-widgets, ZIP CRC passed. Chrome checked modes, RPM suppression, 10 km/h cutoff, consumption and recovery, warning, projection and native card priority. Preview via vector115.py and vectorVideo116.py plus Sport recovery and high consumption crops. No Gradle or vehicle test.

## 2026-12-20 — VectorGT 1.0.15

- node --check src/rails.js, npm run build (251977 bytes), npm run check in VectorGT and cluster-widgets, git diff --check and ZIP CRC passed. Chrome vector115.py preview and paired offline 1.0.14/15 package crops at identical Sport readings with ambient pulse frozen. Verified mode mask selection on both SVG and CSS layers. No Gradle or vehicle test.

## 2026-12-20 — VectorGT 1.0.14

- node --check src/rails.js, npm run build (250638 bytes), npm run check in VectorGT and cluster-widgets, git diff --check and ZIP CRC passed. Tested both tangent slopes and foreground clearance with the user-approved exception for glass behind sign and ESP. Chrome vector112.py (reused), vectorVideo114.py and 1920x720 Sport crop at 140 kW with 5000 RPM confirmed dimming behind ESP. No Gradle or vehicle test.

## 2026-12-20 — VectorGT 1.0.13

- node --check src/rails.js, npm run build (251189 bytes), npm run check in VectorGT and cluster-widgets, git diff --check and ZIP CRC passed. Updated the inner geometry assertion for convergence, retaining main and side slope checks and OEM zone sampling. Chrome preview with vector112.py (reused) and vectorVideo113.py at 1920x720. No Gradle or vehicle test.

## 2026-12-20 — VectorGT 1.0.12

- node --check src/rails.js, npm run build (249510 bytes), npm run check in VectorGT and cluster-widgets, git diff --check and ZIP CRC passed. Verified halo gain/spread, recovery, independent acceleration, cleanup, motion reduction and OEM clearances.
- Python vector112.py compared multiply, color-burn and screen. vectorVideo112.py captured three modes. Chrome CDP steady Eco sample over 3 s showed zero layouts and two style recalculations. No GPU, vehicle or Gradle test.

## VectorGT 1.0.11 — visual review

- Python vectorMaskReview.py in Chrome, 1920x720. Retried with nonempty control CSS. Sport lens computed display none. Disabling the lens produced identical left crops. Removing shade and the CSS overlay exposed the curved wall. Checked the straight preview against READY, sign and ESP perimeters in three modes. Get-FileHash confirmed unchanged OTA app.html. No theme build or hardware test for this review.

## 2026-12-20 — VectorGT 1.0.11

- node --check src/rails.js, npm run build (246652 bytes), npm run check in VectorGT and cluster-widgets, git diff --check and zipfile CRC passed. Chrome offline tests verified period/phase diversity, per-side lighting, zero writes on small current fluctuations, reduced motion and cleanup.
- Python vector111.py and vectorVideo111.py captured 1920x720 simulation. Chrome CDP at steady Eco readings for 3 s reported zero layouts, two style recalculations, 38 active CSS pulses, 19 on card 0 and zero under projection, disabled or cleaned up. No Gradle, physical device or GPU test.

## 2026-12-20 — VectorGT 1.0.10

- npm run build (242087 bytes), npm run check in VectorGT and cluster-widgets, git diff --check and Python zipfile CRC passed. Chrome offline test covers percent saturation, regeneration sign, kW secondary label, arrow CSS and gauge fill. Python vector110.py and vectorVideo110.py for drive modes, graph, projection and card 0. No Gradle or physical test.

## 2026-12-20 — VectorGT 1.0.9

- npm run build (239627 bytes), npm run check in VectorGT and cluster-widgets, node --check src/rails.js and git diff --check passed. Updated obsolete 12 px travel assertion for the new 144 px path. Retried a local edit script after a string match failed before write. Chrome checks cover SVG clearance, paired masks, RPM, power, Eco at 80 km/h and 39/40/41 A at 400 V, reduced motion and cleanup.
- Python vector109.py and vectorVideo109.py rendered 1920x720 modes. Chrome CDP steady Sport sample before final tangent polish measured zero layouts and two style recalculations over 3 s. Two drift animations normally, one on card 0, zero on disable and cleanup. This does not measure GPU cost on the vehicle. No Gradle or physical tests.

## 2026-12-20 — VectorGT 1.0.8

- npm run build and npm run check in VectorGT passed. Python vectorVideo108.py with Chrome showed left only, right only, both and recovery, then zero active transitions. No style mutations at 209–211 A in the offline test. Used ?noback because the shared demo requests a missing local car-bg.png. Demo scripts are excluded from OTA.
- cluster-widgets npm run check stopped on G20 OTA manifest mismatch twice. In-memory AC check excluding G20 passed, then node check-host-tbt-card.mjs and node check-minimalist-camera.mjs passed. git diff --check passed. Initial PowerShell brace syntax corrected. README reconstructed from HEAD and prior working text after a Windows encoding error. No vehicle or Gradle tests.

## VectorGT — inner reflections review

Read-only theme review via rg in VectorGT src/rails.js and src/vector.css and BMW iDrive 8 press documentation. No runtime changes or new tests.

## 2026-12-20 — VectorGT 1.0.7

- npm run build (230106 bytes), npm run check in VectorGT and cluster-widgets passed. One intermediate offset check caught 21 px instead of 18 px after widening the margins. Corrected both range offsets and reran. Shared suite reports an unrelated Minimalist module warning.
- Python vector107.py simulated 1920x720 in Chrome including 100% and 1250 km, warnings, projection, clock and drive modes. vectorCardQA.py found zero ring residual and energy diagram pixel differences on card 0 with and without map. check.py samples estimated lamp boundaries. No Gradle, publication or vehicle test.

## 2026-12-20 — VectorGT 1.0.6

- npm run build (220570 bytes), npm run check in VectorGT and cluster-widgets passed. Chrome offline tests cover the new preference and host toggle, missing distance, zero, six digits, clock alignment and warning clipping. Rendered the 1920x720 modes, card 0, map, warnings and clock fallback. Card 0 simulated ring and central diagram crop comparisons still show no pixel differences with/without map. Recorded simulated drive including clock switch. No Gradle or physical vehicle tests.

## 2026-12-20 — VectorGT 1.0.5

- npm run build (217114 bytes), npm run check in VectorGT and cluster-widgets, git diff --check passed. Offline Chrome tests measure shared slopes and reserved zones, sweep fills and pointers across both bends, cover 0/25/50/100/missing level values and native → warning → native → menu transitions.
- Chrome 1920×720 previews of Normal, Sport, Eco, settings, A/C, projection, reduced and native. VectorGT-105.webm is a simulated drive through the three modes. After adjusting the card 0 aperture, compared renders with/without simulated ring, both with and without map. Zero pixel difference in ring region [1390,175..1870,660] and central energy drawing crop [1544,257..1720,562] vs uncovered diagram. The simulated warning uses the same data illustration. No real car, Android build or physical projection test.

## 2026-12-20 — VectorGT 1.0.4

- New reactive glints and mode-specific inserts. npm run build (213389 bytes), npm run check in VectorGT and cluster-widgets passed. Chrome tests cover pulse decay, regen, missing readings, rest, mode visibility, map, reduced mode, warnings and cleanup. Fixed trailing spaces left by the demo script removal in build.mjs and reran git diff --check successfully. Source Chrome previews and 13.76 s WebM simulation at 1920x720. Playwright initially lacked FFmpeg 1013, installed via python -m playwright install ffmpeg and verified replay.
- Headless desktop Chrome, offline package, 65 paired speed/current samples at 10 Hz over 6.4 s. CDP TaskDuration in two interleaved runs each was 149.8/153.9 ms for 1.0.3 and 212.2/216.9 ms for 1.0.4 after adding hysteresis (initial prototype 256.8/288.4). rAF p95 16.8 vs 16.9 ms. Max 17.1/34.2 vs 100/17.4 ms. This short test cannot isolate outliers or measure embedded GPU cost. No Android changes, Gradle run or car tests.

## 2026-12-20 — VectorGT 1.0.3

- Static SVG reflections and instrument outlines, no centre vehicle. No new timers, filters or animation. Source and OTA files listed in HANDOFF.
- npm run build (206056 bytes), npm run check inside VectorGT and cluster-widgets passed. Headless Chrome previews at 1920x720 for P, Sport, settings, climate, native card, map and reduced. The first bounds test treated separate highlights as a single rectangle. Tests now check the real diagonal fill and individual glints. Adjusted 180/200 label spacing after the new overlap check failed. No Gradle run or hardware validation.

## 2026-12-20 — VectorGT 1.0.2

- Outward scales, aligned speed and gear, centre content, footer, static SVG car and local IBM Plex. Files in HANDOFF. No Android changes.
- npm run build (203913 bytes), npm run check in VectorGT and cluster-widgets passed. Chrome 1920x720 previews of park, sport, map, reduced, vehicle, native card and A/C. A new exclusion check caught the zero label touching the sign zone, corrected and retested.
- Ran npm ci in cluster-widgets for missing Vite. Initial Lab font load blocked outside its root. Converted the app font to WOFF2 inside the theme and verified document.fonts.check, injected speed and Violeta in Chrome with Vite. Lab reported in-memory A/C focus during startup. No Gradle, live phone projection or car tests.

## 2026-12-22 — Factory app list ends at y=705 for both bar sizes

- Owner's -15 adjustment as the default (27cbb5a0). Files: `BottomBarGeometry.kt` + test.
- Validated: 351 related unit tests, assembleDebug, installed and seen on the car with the 60 px bar; the 70 px bar not seen.

## 2026-12-22 — Factory screens and app list keep their full size

- Replaces the smaller windows of 05c1fd42, which left a grey strip above the bar (ab3bd55d).
- Files: `BottomBarGeometry.kt` + test, `DisplayAppLauncher.kt`.
- Validated: 350 related unit tests, assembleDebug; Energy seen untouched on the car. Build not installed yet.

## 2026-12-22 — Factory settings, vehicle, energy and app list screens fit above the bar

- Own window sizes for four factory screens (05c1fd42); the user's adjustment comes on top.
- Files: `BottomBarGeometry.kt` + test, `DisplayAppLauncher.kt`.
- Validated: 242 related unit tests; sizes measured on the car by hand. The new build is not installed yet.

## 2026-12-21 — App windows end at the bottom bar; overscan only for the keyboard

- Replaces per-app overscan, which Android applied 1x to 3x. Per-app height adjustment in real pixels in the bar popup.
- Files: `BottomBarGeometry.kt` + test, `DisplayAppLauncher.kt`, `BottomBarService.kt`, `BottomBarUI.kt`, `BasicSettingsScreen.kt`, `StealthModeManager.kt`, `AndroidManifest.xml` (8b01c2a1).
- Validated on the car with 10 apps and both bar sizes; full unit suite 1320, 11 failed (Windows-only). Not tested: AA/CarPlay on D0, cold boot. See HANDOFF 23:37.

## 2026-12-21 — Window/sunroof/curtain binder fetched again when missing

- `ServiceManager`: `ensureVoiceAdapterBinders()` fetches `IVehicle`/`IDvr`/`IVehicleModel` again when missing or dead (at most every 2 s, `VoiceAdapterBinderPolicy`), before windows, sunroof, curtain, vehicle commands, AVM and car info. Since 691c5f4d (release 89) a boot that started before the voice adapter left them null until the next boot. `closeAllWindow(trigger)`: one failing window no longer skips the others. New durable events: `voice_adapter_binders`, `window_close_request/result/skip`, `lock_trigger_refused`, `power_off_dms_state`. Trigger choice unchanged.
- Validated: `:app:testDebugUnitTest` 1318 tests, 14 failed (13 Windows-only CarPlay ones; `SteeringWheelNativeConfigSourceContractTest`: its hash matches on an LF copy), 1 skipped; `VoiceAdapterBinderPolicyTest` 5/5. `:app:assembleDebug -x installCarPlayAgentDependencies` OK. Not installed or tried on the car.

## 2026-12-21 — CarPlay map on the cluster: no decoder restart when only the level changes

- The phone's cluster stream changes its H.264 level with load; each change restarted the map decoder (map blank ~1 s, 29 times in 14 min with Waze on 12-20). The decoder now starts at level 0x2a or higher and keeps running on a level-only change; the `config` event records what changed.
- Files: `CarPlayClusterStreamProtocol.kt` + test, `CarPlayClusterDecoder.kt`, `CarPlayClusterVideoHost.kt`, `docs/architecture/carplay-early-mount-cluster.md`.
- Validated: `CarPlayClusterStreamProtocolTest` 11 tests pass (5 new); `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`, built from the shared checkout, other sessions' uncommitted edits included). Full unit suite not run. Not tried on the car.

## 2026-12-19 — Key alert in dealer mode; CarPlay map widget

- Modo Concessionária also turns the key alert off. The CarPlay map widget stops decoding with the main screen off and takes the map back when Android Auto unlinks.
- Files: see the HANDOFF entry of the same name.
- Validated: 4 new unit tests pass (policy and off-list only). `:app:testDebugUnitTest` 1300 tests, 11 failed (the same Windows-only ones as the entries below), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). Not tried on the car.

## 2026-12-19 — VectorGT 1.0.0

- Added cluster-widgets/source/v1.0/VectorGT and Themes/v1.0/VectorGT. Diagonal SVG scales, adaptive/reduced/fixed profiles, G20 controls. Existing v1.0 telemetry and projection bounds. No new timers.
- Updated cluster-widgets/dev/{theme-catalog.mjs,apex-gt-simulator.js,check-catalog.mjs,check-cluster-visibility.mjs,check-ac-focus-themes.mjs}. The A/C test normalizes CRLF before comparing JS source.
- npm run build and npm run check in VectorGT passed. Installed Python Playwright for headless Chrome. First test sent keys within G20's 50 ms debounce, fixed test timing. Offline OTA smoke covers missing and live values, regen, menu navigation, profile save, warnings, visibility, A/C card and cleanup.
- Chrome source previews at 1920×720 (Sport, Normal with sample map, reduced). Vite Theme Lab on localhost with ?theme=VectorGT verified injected speed and Violeta profile. A/C mock warned about in-memory focus during startup. npm run check in cluster-widgets and git diff --check passed. No Gradle tasks (theme only), physical car or live projection tests.

## 2026-12-19 — New cluster theme G20 1.0.0

- New contract v1.0 OTA theme that rebuilds the Sport themes' "Analógico V2" cluster with dials traced from a photo of the real cluster, its own menu, a full-panel map and seven colours.
- Files: `cluster-widgets/source/v1.0/G20/`, `cluster-widgets/Themes/v1.0/G20/`; Theme Lab `theme-catalog.mjs`, `apex-gt-simulator.js`, `legacy-telemetry.js`; `check-catalog.mjs`, `check-cluster-visibility.mjs`, `check-ac-focus-themes.mjs`; plan, `tbt-host-card.md`.
- Validated: G20 `npm run build` and `npm run check` (geometry, 24 runtime cases, package). `npm run check` in `cluster-widgets` passes on an LF copy; on this CRLF checkout it stops at `check-ac-focus-themes.mjs`, which fails the same way on the committed version (the two checks after it pass). Later the same day: menu rows cut to the dial's curve, inner shadow on the four gauges, colour preview on Aparência (cancel, save, setting changed meanwhile and card change covered in `check-runtime`), demo test panel, lighter shadow, menu labels lined up, wallpaper and native masks, top readings out of the corners (visible area measured and checked in `check-geometry`), right dial as a frame for the car's card, richer wallpaper, readings moved to the foot, regeneration and traction indicators, five settings, A/C arrows and text colour instead of coloured borders, text-only traction, map inside the dials, after the first photos on the car: colours aligned to the curve, power and its scale in % with the kW in the dial's band (setting), rpm bars, card 0 frame made of the dial's own lines, page names that open from a line under the title, map faded at the top, large gear in the middle that travels, animated, to a small place below the theme's own turn-by-turn card (owner="theme"), clock and mode beside the dials, odometer at the foot, driven wheels beside ESP (thin lines), tyre page with the H6 or H6 GT from above (setting, rendered from Impulse Home's models) and each pressure tied to its tyre, fuel/battery symbols clear of the Auto Hold lamp (all lamps now measured in display-system.md), moved to branch v11; preview and 60 fps with moving needles confirmed in a desktop browser. Every page rendered at 1920x720 in headless Chrome; menu keys and a drive-mode change tried in Theme Lab (before the dial outline was redrawn; the menu code only changed the A/C title). No Gradle build or unit tests (no app code changed). Not tried on the car.

## 2026-12-19 — Plan to merge the two Sport themes into one BMW-style theme

- Docs only: `docs/handoff/PLAN-BMW-THEME-MERGE-2026-12-19.md` and three renders in `docs/handoff/bmw-theme/`.
- Validated: bundle diff and headless Chrome renders at 1920x720. No build or tests run, no code changed; not seen on the car.

## 2026-12-19 — PR #178 review: camera over the map, ApexGT graph, Max A/C, bottom bar start

- Minimalist 1.0.18: the radar alert shows over the camera; a camera with no picture for 10 s gives the map back. ApexGT 1.0.23: the graph shows the dial's speed. Max A/C: the start-up check respects a manual change. Bottom bar: the automatic app start waits for the bar.
- Files: Minimalist `cameraLogic.js`, `cameraScreen.js`, `main.js`, `night.style.css`; ApexGT `apex-gt.js`, `apex-menus.js`; both `theme.xml` and `Themes/v1.0/` builds; `ClusterCameraHost.kt`, `MaxAcPolicy.kt`, `ServiceManager.java`, `ClusterServiceStartLatch.kt`, `BottomBarService.kt`. No bridge or contract change.
- Validated: 5 new unit tests, new cases in `check-minimalist-camera.mjs` and ApexGT `check-speed.mjs` (the graph one gives 94 instead of 100 on the old code). `:app:testDebugUnitTest` 1296 tests, 11 failed (the same Windows-only ones), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). On an LF copy: `npm run check`, the virtual cluster suite (JDK 17) and the pinned `ServiceManager.java` hashes pass. Built Minimalist opened in a browser with a fake bridge: radar, compact line, failed camera, map back, camera back. Not tried on the car.

## 2026-12-19 — PR #178 review: speed, camera view in R, camera recovery, Android Auto map

- Speed: a frozen SDK value no longer overrules a moving gauge. Camera view: R or a closed screen cancels a running request. Camera stream: reopened when frames stop; frame arrays no longer leak; "unavailable" at boot is asked again. Android Auto: D3 takes over a stream already running for the MAPA widget.
- Files: `SpeedSelection.kt`, `CameraViewSelector.kt`, `CameraViewTool.java`, `CameraSource.kt`, `CameraStreamPolicy.kt` (new), `ImpulseStreams.kt`, `ForegroundService.java`, `AaClusterDemandPolicy.kt`, `AndroidAutoClusterController.kt`. No theme, bridge or contract change.
- Validated: 20 new tests; the three frozen-SDK ones fail on the old code. `:app:testDebugUnitTest` 1291 tests, 11 failed (the same Windows-only ones as the entry below), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). Not tried on the car.

## 2026-12-18 — ApexGT navigation card below its header; two stale CI tests

- `TbtHostCardPolicy`: Topo takes the theme's `<TurnByTurn x/y>` (ApexGT 130, the others 80). Tests: `check-cluster-visibility.mjs` loads `getBarInsets`; `MainScreenGate` fake and assertion in `scripts/virtual-cluster-tests`.
- Validated: `:app:testDebugUnitTest` 1271 tests, 11 failed (the 10 Windows-only CarPlay ones and `SteeringWheelNativeConfigSourceContractTest`, a source hash; the local `ServiceManager.java` has CRLF, and the CI unit tests pass), 1 skipped. On an LF copy with JDK 17: `npm run check` and the virtual cluster suite (6 tests, 15 host cases) pass. Temporary emulator with sample guidance: card top 130 on ApexGT, 80 on Default and Minimalist. Not tried on the car.

## 2026-12-18 — Tank size changes reach an open cluster

- `InstrumentProjector2.kt`: the two tank keys added to the preference listener's list. No theme, bridge or contract change.
- Validated: `ClusterPreferenceListenerTest` fails without the fix and passes with it; `:app:testDebugUnitTest` 1270 tests, 10 failed (the same Windows-only CarPlay ones), 1 skipped; 48 -> 44 L live on a temporary emulator with fake data. Not tried on the car.

## 2026-12-18 — Tank size sent to the themes (`fuelTankLiters`)

- New additive `control()` key, default 60 L; Default 1.4.55, Minimalist 1.0.17 and ApexGT 1.0.22 compute litres from it, like the dashboard card. `fuelVolumeLiters` and the message 113 curve of PR #29 removed. Unrecognised models: 60 L.
- Validated: with the speed fallback below, `:app:testDebugUnitTest` 1268 tests, 10 failed (the same Windows-only CarPlay ones), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`); the three theme builds; ApexGT checks; theme checks 10 of 11 (`check-cluster-visibility` fails as on plain v10). Built Default and Minimalist opened in a browser at 60, 55 and an invalid size. Not tried on the car.

## 2026-12-18 — One speed source; "Ajuste de velocidade" removed

- The car's gauge speed (FDBus, PR #30) replaces the 1.07 formula in the cluster, v1.0 themes (through the bridge), HUD arcs, radar and dashboard. The old 1.07 formula stays only as the fallback while FDBus is missing or late. No theme or contract change for speed. Default bundle rebuilt for the fuel litres of PR #29.
- Validated: `:app:testDebugUnitTest` 1264 tests, 10 failed (`CarPlayBootstrapRootTest` and `CarPlaySafetyPublicationGateTest`, which need `/bin/sh`; Windows only), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`); Default `npm run build`. Theme checks: `check-cluster-visibility` (`getBarInsets`) and `check-ac-focus-themes` (pinned theme versions) fail the same on plain v10. Not tried on the car.

## 2026-12-18 — Minimalist 1.0.16: Mostrar has two options; guide lines retried sooner

- Mostrar: Neste menu / Sempre only, greyed out unless centred (curves and blind spot removed, `cameraTriggers.js` deleted). Guide lines: `GuideLinesTool` repeats the write, `CameraGuideLines.retryDelayMs` retries a failure after 1 s three times; `camera_guide_lines` logs `tries` and `sinceWantedMs`.
- Validated: `check-minimalist-camera.mjs`, `CameraGuideLinesTest`, `CameraViewTest`, `CompatTranslationLayerTest`, `:app:assembleDebug` (`-x installCarPlayAgentDependencies`), theme `npm run build`. Installed on the car 2026-12-18 (parked); owner tested; no reverse manoeuvre read yet.

## 2026-12-14 — First fuel-door press after a start now raises the INFO

- The alarm list is read at start, so the side camera hides for the car's fuel-door popup. No theme or bridge change.
- Validated: `RefuelReadyAlertTest` OK (`-x installCarPlayAgentDependencies`). Not checked on the car by this session.

## 2026-12-14 — The warning badge follows the car's own card

- ClusterService callback messages 141 + 74 say when the car has a warning card up. They now drive `isWarningActive`; the CAN key rules stay as the fallback while the car's state is unknown. Rule, evidence, limits: `docs/architecture/cluster-warning-visibility.md`.
- The fuel-door popup reads the white INFO on every press, not only the first of a trip: a climbing unlock % right after the car's card marks it (`watchCarCardForRefuel`, `RefuelReadyAlert.isReleasing`).
- Files: `RefuelReadyAlert.kt` + test, `projectors/CarWarningCard.kt` (new, 8 tests), `ServiceManager.java`, `ServiceManagerEventType.java`, `InstrumentProjector2.kt`. No theme or bridge change.
- Validated: `CarWarningCardTrackerTest`, `ClusterWarningPolicyTest`, `RefuelReadyAlertTest` (42/42) and `:app:assembleDebug`. Installed 18:38 and 18:43 in P; the owner saw the badge match the car's card every time, then fuel INFO and door WARN. The log agrees (7 cards).

## 2026-12-14 — Camera guide lines kept in reverse and on the 360° view

- `CameraGuideLines.wanted` now also shows the lines in R and while the cluster camera is `birdseye`/`full`; `ClusterCameraHost` reports the view. No theme or bridge change.
- Validated: `CameraGuideLinesTest` 3/3 and `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). Installed 17:59 in P; lines seen on the 360° view.

## 2026-12-18 - CarPlay/Waze: nome de rua longo nao encolhe a seta

- Cluster: cartao cresce ate 640 px (era 485) na mesma escala; a altura define o tamanho. HUD: pecas (seta, distancia,
  rua, "em seguida") dimensionadas separadamente; linha longa ajustada ou omitida abaixo de 0.5x.
- Testes: check-host-tbt-card 13/13, CarPlayTurnCardPolicyTest 12, HudPictureTest 7, HudOverlayModelTest 28. Nao instalado.

## 2026-12-15 - CarPlay/Waze: tamanho do cartao no cluster e no HUD

- Dono: cartao do cluster grande demais para o conteudo; HUD pequeno, depois grande. So layout (vaos medidos, nada lido):
  `CarPlayTurnCardPolicy.compact` (cluster) e `stacked` (HUD: seta sobre distancia, "em seguida" embaixo, ate 0.8x).
- Testes: CarPlayTurnCardPolicyTest 11, HudPictureTest 5, HudOverlayModelTest 28 ok; build debug ok. Instalado 00:05,
  visto no carro parado com o Waze. No v10.

## 2026-12-14 - CarPlay: cartao de manobra do Waze ao lado do mapa e no HUD (instalado 18:27, sem teste com iPhone)

- O iPhone aceitou duas telas extras na mesma sessao (carro, 09:55, parado): mapa 1920x720 e cartao de manobra 640x240.
- Helper nativo: `card=1`, um canal por tela (stream, socket, key frame). Recusa do iPhone tira primeiro o cartao.
- HUD: a mesma imagem no lugar da seta/distancia (`HudOverlayController.onPicture`, `picturePlacement`), so sem
  orientacao com dados e sem radar; segue a cor do texto do HUD.
- Decoder: guarda os quadros desde o ultimo key frame (a 1a versao perdia quadro a 40 ms e o cartao ficava vazio).
  Replay da captura real no hardware do carro, processo separado: ok a 5/33/40/200 ms.
- App: `CarPlayTurnCard` + `CarPlayTurnCardPolicy`; so quando o app de navegacao nao manda dados (Waze). Desenho no card
  do host (`setPicture`), abaixo de radar e de orientacao com dados.
- Validacao: build debug ok em copia limpa (HEAD e258bffa + esta mudanca); 1226 testes, 11 falhas ja conhecidas no
  Windows (CarPlayBootstrapRootTest, CarPlaySafetyPublicationGateTest, SteeringWheelNativeConfigSourceContractTest); `check-host-tbt-card.mjs` 12/12.
  Render do card sobre a captura real do D3. App instalado no carro 18:27; falta o teste com o iPhone.

## 2026-12-14 — Modo Concessionária now turns off the HUD and the radar alert

- Bug: the mode kept `hudPreset` (a string) and `radarEnabled` (no `ENABLE_` prefix), so the HUD overlay and radar stayed on.
- Fix (`StealthModeManager`): both are switched off on enter and applied live; restored on exit; re-applied at boot for a car already in the mode (`enforceOffState`, called from `ServiceManager` before HUD/radar start). `HudOverlayController.setConfig` now also stops the map feed when nothing is wanted.
- Validated: `assembleDebug` OK (`-x installCarPlayAgentDependencies`); unit tests 1215 run, 11 failed (CarPlay shell tests needing `/bin/sh`, 1 source-hash test on a `ServiceManager` slice not edited). Not installed on the car.

## 2026-12-13 — CarPlay: Maps guidance verified, Waze still silent on factory CarPlay

- No code change. Car tests: Google Maps guidance works with the route-start request (`cc7ccb21`); Waze sends nothing even with the factory CarPlay files.
- Table and open points: `docs/architecture/carplay-early-mount-cluster.md`, "Waze turn data".

## 2026-12-12 — Camera night: shadows never darker than the camera

- `GlFanout` fxBody: SCI gain floored at 1 for dark pixels (smoothstep 0.25–0.5). Owner found the night picture too dark.
- Validated: camera tests 14/14, assembleDebug OK; car GPU harness on 4 frames from tonight's drive: 25th percentile back to camera level; installed 19:50 in P, no crash.

## 2026-12-12 — CarPlay: guidance requested at route start, like the OEM app

- `CarPlayGuidanceRequest` (new), `CarPlayNavigationMonitor`: register when the phone starts navigating, leave when it stops; 3 s probe on connect. Experiment for Waze turn data.
- Validated: unit tests (CarPlay, NavigationOwnership, AA cluster), `:app:assembleDebug` OK; installed 20:15 in P. Waze still sends no turns, with and without the cluster display.
- Not verified: Google/Apple Maps guidance with this change.

## 2026-12-12 — CarPlay: cluster map for apps that send no route guidance (Waze)

- `CarPlayNavigationAppState` (new), `CarPlayNavigationMonitor` (OEM `onAppStatesChanged`), `CarPlayMapDemandPolicy`/`CarPlayClusterController`: the D3 map opens on guidance or on CarPlay's own navigation state. HUD, TBT card, themes, bridge and Android Auto unchanged.
- Validated: 156 unit tests (CarPlay, NavigationOwnership, AA cluster), `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). Not installed; not verified: that Waze sets the state, whose map the stream shows.

## 2026-12-12 — Camera guide lines hidden while Impulse streams the camera

- New `streams/CameraGuideLines.kt`, `streams/GuideLinesTool.java` (root app_process helper), hook in `ImpulseStreams`, proguard keep, `CameraGuideLinesTest` (2 tests).
- Validated: camera tests 14/14, assembleDebug OK; installed 19:04 in P; on the car: hide while streaming, show when the 360° screen opened (0.8 s), hide when it closed.
- Not verified: real reverse; release build.

## 2026-12-12 — Camera sharpening level "forte" as default

- `GlFanout`: SHARPEN 3.5, overshoot 0.10, LOCAL_CONTRAST 0.4 (8 extra taps). Owner's pick over "muito forte". Docs: `docs/architecture/camera-vision.md`.
- Validated: CameraVisionMathTest 12/12, assembleDebug OK; car GPU harness render matches the prototype, picture ~15–16 ms; installed 14:16 in P, no Impulse crash, live picture crisper.
- Known: thin dark edge beside the camera's yellow guide line at night. Not yet seen live at night.

## 2026-12-12 — Camera: denoise + sharpening day/night, mild day contrast

- `GlFanout` (`CLEAN_FN`, `uGamma`), `CameraVeil` (day veil, `dayGamma`), `CameraVisionMathTest` (12 tests). Docs: `docs/architecture/camera-vision.md`.
- Validated: `:app:testDebugUnitTest --tests '*CameraVisionMathTest*'` 12/12, `:app:assembleDebug` OK; car GPU harness on 2 night + 2 day frames; GPU time measured (night ≈ 22–25 ms of 33). Installed 2026-12-12 13:41 in P, no Impulse crash.
- Not verified: live at night or on a dull day.

## 2026-12-12 — 360° camera view on open (setting + wheel-button view)

- New `CameraView` (models), `CameraViewSelector` + root helper `CameraViewTool` (managers): when `sys.avm.preview_status` → 1, apply the wheel button's view or the general setting (`avmDefaultView`); front/rear/left/right via `HUT6_SGL_VIEW_SEL`, side-by-side via `HUT6_VIEW_SOFTSWITCHCMD`=1. Not in R; side-by-side released on close / R.
- Settings: "Vista da câmera 360° ao abrir" (Segurança); picking "Abrir a camera sem interrupções" for a wheel button pops up the view choice.
- Fix: theme bridge `TRIGGER_AVM_CAMERA` passed the enum name, so it never opened the camera; now passes the key (button 0 = general view).
- Tests: `CameraViewTest`. Car validation: see HANDOFF.
- 2026-12-13 (owner): general setting removed (`AVM_DEFAULT_VIEW` / `avmDefaultView`). Only a wheel-button open changes the view; when the car opens the camera by itself (R, radar, OEM button, theme `TRIGGER_AVM_CAMERA`) its own view stays. `CameraView.resolve(buttonView, gear)`; `CameraViewTest` 7 tests updated.

## 2026-12-12 — 360° camera view select (investigation, no code)

- Added `docs/avm-camera-commands.md`: every camera command found, with access path and test status.
- Car test 2026-12-11, in P: VHAL `HUT6_SGL_VIEW_SEL` 1/2/3/4 switches the open 360° screen to front/rear/side/side (cluster screenshots + `HAP_FD2_SIGVIEWINDCN` readback 9–12). Closed screen: no effect. Key codes 768–775: no effect.
- Not tested: side mapping, switch speed, touch frame. No app build or install by this task.

# Engineering changes — 2026-10-12

- Added Starlight development study from aligned-numeral revision 10
- Kept approved effects/menu typography; added explicit state renderer seam without changing the demo path
- Added mock-only canonical telemetry adapter, host guards and teardown
- Kept development pages out of contract/OTA catalogs; no native or installed-theme edits
- Added geometry/contract/boundary/browser checks and PR-only CI
- Obsidian is handled separately and excluded from this change

Baseline has no tracked `.ai-context` directory or `.agents/skills` packages. Existing AGENTS, theme/bridge/WebView architecture and exact repository code were consulted. These handoff files establish only this task's technical record.

## 2026-10-25 — Native steering preservation

- Added native-selection policy and durable backup/readback adapter for both buttons.
- Limit normal capture to custom short taps; preserve stealth and existing dispatch.
- Added warning UI documenting nonexclusive native/custom double and long actions.
- Added 33 focused tests and `docs/steering-native-preservation.md`; focused tests pass.
- Android integration and on-device UI/behavior validation remain separate checks.

- Isolated Android validation: 596 tests passed; unsigned debug assembly passed. No signing or deployment.

## 2026-10-25 — PR #165: confirmação durável do backup

- Removido o atalho por igualdade no cache do adaptador em ServiceManager.
- A captura exige commit síncrono bem-sucedido mesmo depois de uma falha que alterou a memória.
- FakeStore agora separa cache e disco; regressões cobrem repetição, recuperação e reinício com backup antigo/ausente nos dois botões.
- Atualizado o contrato de fonte para rejeitar o atalho defeituoso.
- Red/green local: 37 testes JUnit, 5 falhas antes e zero após a correção. Java 21 com source/target 11; não é compilação contra a API Java 11.
- Build/testes Android agregados não executados: wrapper falhou ao baixar Gradle 9.3.1 com Network is unreachable. Nenhuma alteração de APK instalado, central ou workflow CI.
## 2026-10-25 — Global cluster AC focus (local review branch)

- Added bridge1.0.2 focus read/save methods over the existing global preference;
  invalid reads fall back without writes and existing scoped preferences stay unchanged.
- Default1.4.44, Minimalist1.0.4 and ApexGT1.0.16 restore before first rendering,
  persist explicit selection, and preserve focus across off/unknown telemetry.
- Late development mock rehydration is one-shot, cleaned up, and cannot replace the
  selection after any valid AC input (including UP/DOWN).
- Rebuilt all three themes through their existing build scripts; Default APK output
  and separate Minimalist/ApexGT OTA packages match their generated source outputs.
- PASS: all three npm builds, cluster-widgets npm check, ApexGT npm check,
  generated package parity, git diff --check. Android validation coordinated separately.
- No bootstrap, firewall, steering integration, UID, signing, migration or deployment changes.

- Isolated Android validation: 570 tests passed; unsigned debug assembly passed. No signing or deployment.

## 2026-10-25 — PR166 follow-up: preserve focus through HVAC snapshots

- Removed the remaining Minimalist telemetry reset of focusArea on HVAC_POWER=0.
  Power telemetry changes power state only, not the restored or explicit selection.
- Added 36 regression scenarios to the existing 10: both saved values, initial
  cache seeding and live subscription callbacks, numeric/string off/on power,
  first UP/DOWN routing, and repeated off/unknown updates after explicit selection.
- Red-before-green: the new test failed on the original code with
  `seed power=0 must preserve temp`; all 46 scenarios pass after the fix.
- Bumped Minimalist to 1.0.5 and regenerated its HTML/manifest via the normal build.
- PASS: npm ci (locked dependencies), Minimalist build, aggregate npm check,
  package byte parity, host lifecycle regression (6 Python tests; 15 inner JVM cases),
  and git diff --check. No other theme, Android production code, bridge or CI change.
- Android assemble/unit tasks were attempted but the Gradle wrapper download was
  blocked by unavailable network (SocketException: Network is unreachable). No
  Android build/unit result or new vehicle/browser validation is claimed.

## 2026-11-10 - Navigation chevron distance (draft PR)

On preview 16a5bef612171ed144f73e0dba7bf786e91c32ce, frameFor replaced
Navigation's guideMeters with the AR-only arMeters (null without an override).
Consequently the always-visible chevron used Float.MAX_VALUE and stayed upright
near turns, while near-only chevrons disappeared. The existing both-layout test
provided an AR override and did not exercise the controller's Navigation path.

- Preserve reported guide distance for HERO/COMPACT/FAR when valid; retain explicit
  overrides, AR interpolation and roundabout exit handling.
- Add three regression tests without an AR override: both turn sides/always modes,
  distance thresholds, compact/far styles, hidden/stopped/disabled/stale cases.
- Static inspection and git diff --check only. Tests, Gradle tasks and APK builds
  were not executed at the requester's direction. No workflow, renderer, layout,
  bridge, theme or vehicle changes. The commit uses [skip ci] intentionally.
- Historical source trace: introduced in 4cc5798898e0862c03e5559bce64ebf7c3a664ef
  (2026-10-20), first merged to preview by PR162 / 2e45dfaa (2026-11-04).

## 10/11/2026 — validação da correção HUD na preview

- Autorizada execução da CI do PR168 sobre a árvore pública da preview.
- Novo commit documental sem [skip ci]; implementação e regressões mantidas.
- Resultados pendentes, sem assinatura, release, integração ou acesso ao veículo.

## 2026-11-12 — HUD guidance: first source to share navigation wins (local integration/carplay-v10)

- Branch = v10 c93373e9 + rafaelcs28 `port/carplay-onto-v9` (netseek PR #16) + Rafael's fixes e93ce5b5 (loader preflight recovery) and fa3df9f3 (TF_ACCEPT_FDS surface grant guard, hand-ported).
- PR #16 routed Android Auto's HUD updates through `CarPlayExperimentalHud.onAndroidAuto`, with AA always winning. Replaced by the neutral `hud/HudGuidanceArbiter`: the first source to share guidance owns the HUD until it stops, then hands over to a source still guiding.
- `AndroidAutoClusterController` is back to its v10 content, plus a read-only `isNavigationActive()` (the CarPlay map gate keeps its old inputs). `CarPlayHudPolicy` no longer rules on AA for the HUD. The map gate (`isAndroidAutoKnownInactive`) is unchanged.
- Tests: new `HudGuidanceArbiterTest` (9). `CarPlayHudPolicyTest`: AA-priority cases moved to the arbiter, and map-gate cases now assert the gate. `AndroidAutoCarPlayRegressionTest` section 2 pins direct AA→HUD (source contract + arbiter).
- Validation (Windows, JBR 21): `:app:testDebugUnitTest` 999 tests, 988 passed, 1 skipped, 11 failed. All 11 also fail on the pre-change baseline and are Windows-only: 10 CarPlay tests need `/bin/sh`, and 1 steering source-hash test is hit by the CRLF checkout (the LF blob matches the pin). Python guards `test_carplay_aa_observer_guards` 3/3 and the new preflight-recovery guard pass (with an `os.geteuid` stub and PYTHONUTF8=1).
- Not done: APK build (NDK auto-installed; CMake/npm/Frida asset generation not run yet), and no on-car test.

## 2026-11-22..24 — CarPlay the Android Auto way (local integration/carplay-v10)

- d279a95e: embedded the cold-gate TsCarPlayService (md5 b61f0e4d…) that PR #16 had omitted. The bridge's service check now passes on the car.
- da34a720: managers/NavigationOwnership. The first source to share navigation owns the HUD, app.navigation.directions and the D3 map. With AA alone the theme sequence is unchanged (NavigationOwnershipCoreTest replays old vs new).
- 4ee7924f: CarPlayNavigationMonitor, always on, mirrors AndroidAutoNavigationMonitor. It sends guidance to the owner and publishes app.carplay.session from the OEM GET_LINK_STATUS.
- 1f0c9930: CarPlayClusterController + CarPlayMapDemandPolicy (AA rules: setting, theme request, session, navigation, owner, 5 s debounce). Persistent demand in CarPlayCleanMapCoordinator; carPlayClusterInDash in the projector; "Mapa no cluster" in the CarPlay card (code default true).
- cbc416d8 / fc7fe0bd: themes Default 1.4.51, Minimalist 1.0.11 and ApexGT 1.0.20. They request the CarPlay map and treat carPlayClusterInDash like aaClusterInDash. The shared tbtCard hides the glyph for text-only guidance and draws slight/sharp/keep/off-ramp turns at the HUD angles.
- Validation: :app:testDebugUnitTest 1014 tests, all pass except the same 11 Windows-only failures. ApexGT npm run check passes. On the car: install + AOT, cold boot healthy, MOUNT_EARLY all 11/12. AA navigation on 11-24 06:35–06:48 went through NavigationOwnership (navigation_owner AA→NONE). Minimalist 1.0.11 had no console errors and no watchdog reloads.
- Not verified: the CarPlay map and HUD text with a real iPhone route (the test iPhone has no SIM, so it can't navigate over wireless CarPlay), and whether the AA map was on D3 on 11-24 (no durable trace).

## 2026-11-24/25 — Theme-agnostic turn-by-turn card (local feature/tbt-host-card)

- Design note `docs/architecture/tbt-host-card.md`, agreed with the owner. Injecting the shared JS card was chosen over a native layer.
- Finding: only ApexGT really blurs behind the card today. Parcel's minifier keeps only `-webkit-backdrop-filter` in Default/Minimalist, and Chromium ignores it. Desktop proxy (`cluster-widgets/dev/bench-tbt-glass.mjs`): blur ≈ 4–6× the compositor CPU of a tinted card.
- Host card on themes declaring `<TurnByTurn owner="host"/>`, with bridge 1.0.3 `getTurnByTurnHost()`. Telas "Card de navegação no cluster": position presets/custom, 70–130 %, styles glass/solid/theme/glass_blur, fill opacity, 15 s sample. Old themes keep their own card.
- Themes: Default 1.4.52, Minimalist 1.0.12, ApexGT 1.0.21. "Exibir Card de Navegação" retired (owner).
- Validation: `:app:testDebugUnitTest` 1029 tests, only the 11 known Windows-only failures; cluster-widgets and ApexGT `npm run check` pass; three theme builds; headless-Chrome check of the injected card on the built packages. No car test.

## 2026-11-30 — CarPlay cluster helper stage 2 (local, not mounted in CarPlay)

- Helper announces the alternate display and altScreen, and observes its stream; loader shim instead of an
  APK patch; manual mount script with rollback. Off-process tests on the car: 0 failures. No Impulse build
  change, no Gradle run (native and docs only).
## 2026-11-25 — Backlog de configurações nav/AA/CarPlay/A-C (só documentação)

- Criado `docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md` com as 4 notas do owner e os locais de código.
- Nenhum código, build ou teste alterado/executado.

## 2026-11-27 — Itens 1, 4a, 4b do backlog de configurações

- Removido "Mover navegação para o cluster ao iniciar"; auto-start nunca move AA/CarPlay para o D3.
- Removido toggle "A/C pelo Haval H6 3D"; pedido do viewer pela API é o opt-in.
- Nova opção HIDE_HVAC_SCREEN (holder do HvacPanelSuppressor); resume do ServiceManager respeita isHeld().
- Validação: assembleDebug ok; 814 testes, 1 falha pré-existente (hash LF vs checkout CRLF). Sem teste no carro.

## 2026-11-30 — Toggle único de navegação no cluster

- Mapa AA no D3 e curva a curva seguem CLUSTER_SHOW_NAVIGATION; linha movida para o card "Exibição do cluster".
- Parte CarPlay em branch separada. v10: 817 testes, 1 falha pré-existente (CRLF). Sem teste no carro.

## 2026-12-01 — Barra v2 Grande e timeout de popups

- Opção de tamanho da barra v2 (60/90 px) com overscan derivado; popups fecham após 5 s sem toque.
- Validação: assembleDebug ok; 825 testes, 1 falha pré-existente (CRLF); 5 testes no emulador com renders. Sem carro.

## 2026-12-02 — Bottom bar Grande 80 px, normal gap 12 dp, "Configurações" shortcut

- Grande is now 80 px; the large metrics scale by height from the 90 px design, with fonts rounded to whole sp.
- Normal v2 dock gap 10 -> 12 dp. The apps popup's "Ajustes" is renamed "Configurações", with the GWM logo.
- Validation: bar unit suites pass; assembleDebug passes; BottomBarRenderTest 6/6 on the emulator. Not tested on the car.

## 2026-12-03 — Bottom bar: Grande 75 px, adaptive gap, swipe down closes, bigger icons

- Grande 75 px; standard dock gap 12-22 dp depending on room; app glyphs +4 dp; swipe DOWN on a tile closes the app.
- Validation: bar unit tests pass, assembleDebug passes, installed on the car (07:39). Gestures not yet tried by hand.

## 2026-12-03 — Bottom bar Grande 70 px with side groups moved in; Minimalist 1.0.13 WARN/PRESS label

- Grande 70 px; temp/seat move inwards by up to 40 dp when the dock leaves room; fan/volume nearer the dock.
- Standard dock gap 12-16 dp. Minimalist WARN label alternates 2 s WARN / 3 s PRESS + back arrow.
- Validation: bar unit tests, emulator renders, the theme label timing checked in a browser.

## 2026-12-03 — WARN / PRESS label in Default and legacy themes

- Ported the Minimalist 1.0.13 WARN/PRESS alternation to v1.0 Default (1.4.53) and the legacy Basic (1.0.9), BasicLight (1.0.9) and Default (1.1.7) themes.
- Validation: `npm run build` for each theme, `node --check` on each built module, browser timing check in all four (WARN at 0.5 s, PRESS at 2.5 s, WARN at 5.5 s, off clears it).
- No APK build or install: another session's uncommitted changes are in the working tree.

- 2026-12-03 13:45: reverted the legacy non-contract theme changes (deed9688), as the owner asked; only v1.0 Default and Minimalist carry WARN / PRESS.

## 2026-12-03 — Telas theme list + Minimalist traction styles

- Telas: theme cards keyed by theme (config dialog no longer switches theme when the catalog loads); installed themes keep their own settings; selected theme first.
- Minimalist 1.0.14: traction_icon_style Nenhum/Carro/Texto/4x4 with animated picture buttons (new optional theme.xml `<optionImages>`).
- Validation: assembleDebug, `*Theme*` unit tests, dev-preview style/label checks. APK not installed (another session's uncommitted work in the tree).

## 2026-12-04: Minimalist 1.0.15, regen and RPM indicator styles
- regen_icon_style (Nenhum / Estático / Dinâmico, green pulse while regenerating) and rpm_icon_style (Nenhum / Dinâmico) with animated picture buttons; the old on/off switches migrate to Nenhum.
- Validation: npm run build in cluster-widgets/source/v1.0/minimalist; checked in the Vite dev preview (state classes, animation only during regen, pulse colours). Not tested on the car.

## 2026-12-04: D3 cluster map blank with an opaque card (GL 0x502) fixed
- ClusterMapRenderer always binds the frost sampler to its own texture unit; draw errors are reported.
- AaClusterVideoHost falls back to the TextureView path if the GPU renderer draws nothing for 3 s; durable `aa_cluster_map` / `aa_cluster_map_local` events.
- Validation: assembleDebug + unit tests (14 known Windows failures); on the car, AA guiding with an opaque card, 84 frames in 3 s and the map on D3. CarPlay not retested.

## 2026-12-04 — Grande bottom bar layout + 5 s popup timeout
- Override button pinned at the right edge, right temp/seat mirror the left; Grande docks 6 apps (+projection) at 55dp tiles, gap +1dp; tap popups (temp/volume/fan, classic sliders) close after 5 s.
- Validation: `:app:testDebugUnitTest --tests '*BottomBar*'` in a clean export, 104/104. Not on the car.

## 2026-12-04 — Bottom bar: bigger icons, tune drive-mode icon, override popup links to bar config
- Apps/phone/drive-mode/home icons larger; drive-mode uses Material Tune; override 40 dp further right; popup "Configurar barra" opens the bar config dialog (hoisted out of the settings LazyColumn); overscan label shows the applied value on Grande.
- Validation: see the test line in HANDOFF (clean export, `*BottomBar*` tests + assembleDebug). Not on the car.

## 2026-12-04: AA cluster map comes back after Impulse restarts mid-stream
- Patched AA Service frees its CLUSTER decoder slot when the codec was released even though stop() failed on the dead host Surface; bundled Service md5 2a057066.
- Validation: aa-patches Python tests 170 OK; on the car Impulse was killed while the map streamed and the map was live again 6 s later without a reboot.

## 2026-12-04 — Default: foco do menu restaurado após reboot

- Bug: `useFocusCycle` restaurava `focus_manifest_menu`, mas o alinhamento de boot em `default/src/core/main.js` lia só o default estático `option_7`, sobrescrevia e regravava o foco. O menu sempre voltava em Gráficos.
- Correção: o boot lê `bridge.getPreference('focus_manifest_menu')`; se for um id válido do manifest, vira `focusedMenuItem` e índice do controller; senão mantém `option_7`.
- Novo teste `default/tests/menuFocusRestore.test.mjs` (3 casos) executa o bloco real do main.js. `node --test` nos dois arquivos de teste do Default: 9/9 passam.
- `npm run build` do Default: atualizou `app/src/main/res/raw/app.html`.
- Dev preview (porta 1235): com `pref_focus_manifest_menu=option_2` e reload, menu volta focado em "Modo EV", sem erros de console.
- Não validado: build do APK, instalação e teste na central. Card ativo continua sem persistência (sem comando HU→carro conhecido; ideia descartada pelo dono).

## 2026-12-04 — TBT card apart from the theme + Telas revamp

- Telas rows renamed and aligned; TBT controls moved into a "Personalizar" popup with a live card preview.
- "Padrão do tema" removed; card placement no longer comes from the theme (ApexGT 130 → 80).
- New "Permitir que o tema use o próprio card" (default on, pref stored inverted).
- Validation: assembleDebug, assembleDebugAndroidTest, TbtHostCardPolicyTest and ServiceChoiceTest passed in an isolated worktree; emulator render checked. Not tested on the car.

## 2026-12-04 — Tanque pronto para abastecer como INFO no mecanismo de aviso

- Medido no carro (2 vezes): o botão da tampa adiciona `Msg_IP_Notification_Important_063` em `car.ipk_setting.alarm_his_info_list`; a lista é histórico (063 fica até reiniciar a central), então só a entrada nova dispara.
- Decisão do dono: usar o mecanismo de aviso (o popup do próprio carro aparece), mas com etiqueta branca INFO alternando com PRESS ⟲. O primeiro rascunho (popup desenhado pelo host) foi descartado antes de qualquer commit.
- Host: `RefuelReadyAlert.kt` + `InstrumentProjector2` (`refuelInfoActive` por 8 s ou até BACK, entra em `recomputeWarningState`; novo valor `warningKind` empurrado antes de `warningActive` e no snapshot). Aditivo ao contrato v1.0.
- Temas: Default 1.4.54 e Minimalist 1.0.16 com `.dashboard-warning-label.info` (branco) e texto INFO; título do Minimalist vira "Informação". `npm run build` dos dois ok.
- Testes (worktree descartável, HEAD f5fb318a + só esta mudança): `RefuelReadyAlertTest` 5/5, `ClusterWarningPolicyTest` 18/18. Suite completa: 1145 testes, 14 falhas fora desta mudança (13 precisam de `sh`, ausente no Windows; 1 hash de `ServiceManager.java`). `assembleDebug` ok com `-x installCarPlayAgentDependencies` após `npm ci` manual.
- Preview Default (1235) e Minimalist (1234) a 1920×720: INFO branco ↔ PRESS, volta a WARN vermelho com `warningKind='warn'`; sem erros de console.
- Instalado no carro 18:41 (APK de v10 91ba4278 + esta mudança; `app.html` do Minimalist 1.0.16 copiado para `files/themes/minimalist/`). Não validado ainda com o botão da tampa. Minimalist 1.0.16 ainda não publicado no catálogo.
- Doc: `docs/architecture/refuel-ready-alert.md`, `themes-contract-v1.md`.

## 2026-12-04 — Failed D3 projector create cleans up after itself

- `InstrumentProjector2`: a throw in `onCreate` (WebView before unlock) now runs the `onStop` cleanup and logs `projector_create_cleanup` before rethrowing; the orphan's watchdog no longer reloads every 15 s all trip.
- Validation: assembleDebug OK; unit tests 1152 with only the known Windows failures; car cold boot 23:48 showed the cleanup event, RETRY_1 success and zero watchdog reloads.

## 2026-12-05 — Durable D0 Android Auto link/video-focus trace

- `AndroidAutoNavigationMonitor` + new `AndroidAutoLinkTrace`: LinkCallback codes 1/2/3/14/15 go to cluster-diagnostics on change (`aa_link_status`, `aa_video_focus`, `aa_video_focus_request`, `aa_nav_focus`, `aa_wifi_error`, `aa_link_callback`).
- Validation: assembleDebug OK; unit tests with only the known Windows failures (new `AndroidAutoLinkTraceTest` 2/2); installed on the car 00:13, callback registered; link events not yet seen (no phone connected).

## 2026-12-05 — Refuel INFO ends 4 s after the unlock % reaches 100

- `RefuelReadyAlert`: `UNLOCK_PERCENT_PROPERTY_ID = 0x214053fc`, `parsePercent`, `decide` (4 s after 100 %, 5 s with no reading, 30 s cap); `INFO_MS` removed.
- `InstrumentProjector2`: `refuelInfoJob` polls the % only while the INFO is up; ends with `immediate = true`; cancelled on BACK and teardown.
- Docs: `refuel-ready-alert.md` updated with the % signal and a "future own notifications" section.

## 2026-12-11 — CarPlay: route guidance without a maneuver distance

- `CarPlayHudPolicy.textDirections`: a guiding state with a road is a route even with no distance (or an unknown unit); published with an empty distance, never a guessed one. Aims at Google Maps over CarPlay (reported to send road + maneuver only). Arrows and the D3 map request now follow such a route.
- Validated: CarPlay guidance/map/HUD unit tests (82) + assembleDebug. Not tested with Google Maps on an iPhone.

## 2026-12-07 — AA map: retry a dropped or never-live D3 stream

- AndroidAutoClusterController re-requests the CLUSTER stream when the Service leaves LIVE mid-route, when a stall restart does not come back, or when a request is not LIVE 10 s after delivery; 5 s/10 s first, backing off to once a minute while the map is still wanted (AaClusterStallPolicy.dropRetryDelayMs).
- Durable `aa_cluster_state` (Service state + reason, demand inputs on a drop), `aa_cluster_drop_restart`, `aa_cluster_drop_resumed`.
- Field cause: map stops 12-05..07 with AA still guiding and owning navigation; 12-06 18:20 never went live. Not the boot race.
- Validated: AA cluster unit tests (60) + assembleDebug in a build worktree. Not yet tested on the car.

## 2026-12-06 — Map card-edge fade shows the insets, not the car gauges
- MapInsetFade redraws the native masks over the AA/CarPlay map fade band (ea87d6ad). Tests 25/25 + assembleDebug in a clean export; not on the car yet.

## 2026-12-06 — Impulse starts at system ready (AA map boot race)
- New `EarlyStartListenerService` (directBootAware no-op listener, auto-enabled via Shizuku); `App` defers start-up to the boot broadcast on an early start; `BootReceiver` runs it.
- Fixed the attach-time mount (StrictMode on the loopback socket; telnet read stopping at the login prompt → `executeUntilMarker`); script ignores SIGHUP; `aa_early_mount` event; startup apps wait for the mount retry.
- Validation: assembleDebug + unit tests (known 3 failures only); car cold boot: Impulse 8.96 s, MOUNT_EARLY 10.33 s (result=1), AA 13.85 s (d016fd5d).
- Committed MainScreenGate (78dfc5c0): close on a live map not yet observed on the car.

## 2026-12-06 — CarPlay early mount; self-compile without -f
- `CarPlayEarlyMount` + `carplay-early-mount.sh`: CarPlay patches + cluster helper bound at Impulse start, before the CarPlay processes; plan recorded by `ensureMounted`; CP_LATE/CP_RACE keep the reload path (de7eda1b).
- Post-install self-compile no longer forces (`-f`): a reboot during it left no compiled code and delayed Impulse 7 s (boot 11:19, both mounts LATE).
- Validation: unit tests (known 3 failures only); car boots 11:29 and owner's 13:53 with iPhone: CP_EARLY, no host reload, CarPlay and AA D3 maps live, no CarPlay restart.

## 2026-12-07 — qcarcam direct-client probe (no app change)

- Added `scripts/experimental/qcarcam-direct-probe/` (probe C source, bench script, README) and `docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md`.
- Validated on the car (root telnet): ION and AHardwareBuffer buffers, 30.0 fps, 3 interleaved bench rounds; frames verified as images. No Gradle build (no app code touched).
- Follow-up: added `gl_sample.c` (EGLImage test) and `nstest/` (namespace test); both run on the car, results in the report. Still no app code changed.

## 2026-12-07 — In-Impulse direct camera path

- Added `camera-native/` module (JNI `libimpulsecam.so` + `AisCamera`); AIDL `openDirect()`/`directBuffers()`.
- `CameraFeedService` serves direct mode; `CameraSource` prefers it with durable-logged fallback; `GlFanout` samples EGLImage buffers.
- Fixed ack-ordering bug found on the car (15 → 30 fps).
- Validation: `:app:assembleDebug` OK (CarPlay npm tasks skipped); `:app:testDebugUnitTest` 1172 run, 11 failed, all unrelated (Windows `/bin/sh`, steering pinned hash); on-car harness 30.2 fps, correct image. Installed-app test not done.
- 2026-12-08 on-car validation of the installed app: direct mode live; A/B 44.0% → 14.1% total CPU; fixed a durable-log key collision (cbd4445a, not yet installed).

## 2026-12-08 — Câmera menu in Minimalist (bridge 1.0.4)

- Added `setClusterCamera` and `ClusterCameraHost`: car camera on a Surface under the theme WebView
  on D3, fed by the existing `CameraSource` → `GlFanout` path. `GlFanout` accepts surfaces it does
  not own; the camera is now shared by the stream hub and the cluster.
- Minimalist 1.0.10 (numbered 1.0.17 while uncommitted): new menu item "Câmera" (360°/Principal, Direita/Centro, Sobrepor mapa,
  Sempre visível, Voltar). Bridge contract stays v1.0; the item is hidden on older apps.
- Passed: `dev/check-minimalist-camera.mjs`, `:app:assembleDebug`, theme build, browser simulator
  (right, centred, config menu, map on/off) with a stand-in picture.
- `:app:testDebugUnitTest`: 1172 run, 14 failed, 1 skipped. Failures are in `CarPlayBootstrapRootTest`,
  `CarPlaySafetyPublicationGateTest`, `CarPlayResidentProofTest` (IOException starting a host process
  on Windows) and `SteeringWheelNativeConfigSourceContractTest` (source hash); none of those sources
  were changed. Gradle was run with `-x installCarPlayAgentDependencies` (`npm` does not start from
  Gradle on Windows; `node_modules` already present).
- `cluster-widgets` `npm run check` stops at `check-ac-focus-themes.mjs` (outdated version pins and
  CRLF checkout). Its scenarios pass with both normalised.
- Not tested on the car. Not installed, committed or published.

## 2026-12-08 — Câmera menu follow-up (owner requests)

- Centro now fills theme.xml `AppDefaultPosition` (1920×596): width matched, top and bottom cropped.
- Centro keeps the options visible on the right (OK moves focus into them); the "OK para config"
  popup remains only with the camera on the right.
- Added "Ambas" (360° + Principal side by side, host variant `full`).
- Passed: `dev/check-minimalist-camera.mjs` (now compares the centred rect with theme.xml),
  `:app:assembleDebug`, theme build, browser simulator with a stand-in picture. Unit tests not rerun.
  Not tested on the car.

## 2026-12-08 — Centred camera follows the map area (owner request)

- Replaces the XML `AppDefaultPosition` rect: full width between the theme's bars (1920×720 with the
  default settings), stopping at x=1498 on the car's own card, with a fade to black at that edge.
- Theme only. Passed: `dev/check-minimalist-camera.mjs` (keeps 1498 in step with
  `AaClusterVideoHost`), theme build, browser simulator (bars hidden, bars shown, car card).
  Not tested on the car.

## 2026-12-09 — Camera position could not leave Centro on the car

- Wheel keys reach `handleSteeringWheelKey` twice; the 50 ms debounce stopped covering the copy once
  the right-hand shade made the first call slow, so ENTER toggled the position twice. Debounce now also
  restarts at the end of the handler; shade masks cached per rect.
- Theme only (Minimalist main.js, cameraScreen.js). Passed: simulator with slow mask + doubled keys,
  `dev/check-minimalist-camera.mjs`, theme build. On the car: theme copied (md5 0b67083e…), Impulse
  restarted; the owner has not confirmed the keys yet.

## 2026-12-09 — Camera: no loading text, timed notice, "Direções", map kept running

- Minimalist: loading text removed; "oculta pelo mapa" fades after 4 s; option "Direções" (ocultar /
  compacto / padrão) for Centro + Sobrepor mapa; the map is stopped only while the camera is pinned.
- Theme only (no bridge/contract/Kotlin change). Passed: `dev/check-minimalist-camera.mjs`, theme build,
  simulator. On the car (md5 be124679…), not yet confirmed by the owner.

## 2026-12-08 — Refuel INFO closes 500 ms later

Owner request: `AFTER_UNLOCK_MS` 4000 → 4500 and the no-reading fallback 5000 → 5500. BACK still
closes at once. `RefuelReadyAlertTest` 10/10; not installed or seen on the car.

## 2026-12-08 — Camera menu installed on the car

- `pm install -r -t` of the debug APK, Minimalist 1.0.17 copied over 1.0.15, `compile -m speed`.
- On-car checks: right 360° and centred Principal screenshots from display 3; `cluster_camera` /
  `camera_stream mode=direct state=live` events; no crash entries.

## 2026-12-08 — Camera menu, second round (owner requests)

- Minimalist (still 1.0.10): centred camera gets black side bars and deeper fades; the options use the
  Ajustes slot and classes (plain menu when centred, popup box when on the right); "Sobrepor mapa"
  applies only to Centro, the right camera always shows and never stops the map.
- A warning no longer removes the centred camera: the app ends it at x=1498 and fades it out over the
  native masks like the map (`ClusterCameraHost.setCarArea`, `GlFanout.setEdgeFade`, camera surface
  now translucent).
- Passed: `dev/check-minimalist-camera.mjs`, theme build, `:app:assembleDebug`, browser simulator.
  `:app:testDebugUnitTest`: 1172 run, the same 14 Windows failures as before, 1 skipped.
  Not committed, not installed on the car.

## 2026-12-08 09:11 — Camera second round installed on the car

- APK + Minimalist 1.0.10. Camera live; full-screen crop/fade follows card 0 in the logs; wheel keys ok.
  Warning, right-over-map and popup not checked on the car. Dexopt left at `quicken` (see HANDOFF).

## 2026-12-08 evening — Camera sizing (owner, after seeing it on the car)

- Full screen was cropped too much at the top: the centred picture is now whole, at the full height of
  the map area, in the middle, with black sides it fades into. Right position: narrower column
  (560 px) with black above and below. "Ambas" is offered only for Centro.
- App: the full-screen picture is recognised by being centred; beside the car's card / a warning it
  fades out between x=1344 and 1498 without being resized.
- Passed: `dev/check-minimalist-camera.mjs`, theme build, browser simulator. APK built in a temporary
  copy (another session had unfinished edits in the checkout). Theme not copied to the car; the app
  changes reached it through another session's 21:33 install.
- ~21:42: theme copied to the car (md5 match), camera live.

## 2026-12-08 night — Soft edges for the side camera (owner request)

- Direita: nothing black painted around the picture; the app fades it to transparent on its left
  (the theme mask's curve) and 48 px at top and bottom. Centro unchanged.
- Passed: `dev/check-minimalist-camera.mjs`, theme build, simulator DOM check of both positions, the
  new shader compiled and sampled in WebGL, `:app:assembleDebug` (APK md5 7f950b69...). Unit tests:
  1172 run, 14 failed (the CarPlay / steering-wheel ones that already fail on Windows), 1 skipped.
  Not installed on the car (installed 21:55, below).
- 21:55 app and theme installed. 22:00 theme fix after the owner looked: the theme's right-hand black
  fade is back, with the picture coming out of it; "OK para config" hides 5 s after arriving.
  Checked in the simulator (stand-in picture, hint timing) and `dev/check-minimalist-camera.mjs`;
  on the car the camera is live. Warning fade over the full-screen camera still not seen.

## 2026-12-08 — Camera detection + night enhancement probe (probe only)

- Added `scripts/experimental/camera-detection-probe/` (TFLite detector runner, Mirage runner, Zero-DCE++/LUT bench,
  PyTorch-free Zero-DCE++ loader, render helpers) and `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md` with images.
- Measured on the car with real frames: YOLOv8n/YOLO11n at 320/416 on GPU/CPU/NNAPI, EfficientDet-Lite0, Mirage,
  LUT vs Zero-DCE++. Validation = these on-car runs plus PC cross-checks (TFLite output vs PyTorch; C vs numpy Zero-DCE++).
- No app code, no install, no Gradle build or unit tests (nothing in the app changed).

## 2026-12-09 — Camera: night enhancer + people/animal/vehicle highlight (options, off by default)

- New options in Configurações → Segurança: `cameraEnhance` and `cameraDetect` (`CameraVisionSettings`). Both off by default; off, GlFanout draws as before.
- Enhancer (`CameraToneCurves` + GlFanout effects shader): per-tile curves (gamma by darkness, local equalisation, soft knee against bloom, black point), ~3 Hz from a 160 × 64 readback, smoothed.
- Detector (`CameraDetector`, `CameraDetections`): YOLOv8n-seg 320 fp16 on the TFLite 2.16.1 GPU delegate, ≤10 Hz, tracker 2-of-3 + 350 ms hold. Mask tint + brighten + outline, label chips "pessoa 82%". Rear pane only. Model in the APK (6.9 MB, AGPL-3.0 notice); APK +11.7 MB.
- Validation: `:app:assembleDebug` and `CameraVisionMathTest` (9 tests) passed. On the car via the off-app harness (stored frames, no install, no camera): GPU = CPU output; 1800 runs at 10 Hz with no hang; +25 % of one core with both options on; model load 2.0–2.4 s with the GPU cache (14.6 s cold); day frame unchanged. **Not installed; not seen with the live camera.**

## 2026-12-10 — Camera vision v2: SUV found, thin outline, options in Minimalist

- Owner on the car: a dark SUV not highlighted; border too thick and noisy; wants the options in the theme only.
- Detector input shrunk with 4 bilinear taps per pixel (`camDet` programs): on the owner's frame one tap scored the SUV 0.32, four taps 0.44. Score cut-off 0.30 for every class (vehicles were 0.40).
- Mask 160 × 160: the instance logit interpolated between the 80 × 80 protos, 0.5 on the edge; 40 % of the last mask kept; boxes eased 0.6 per run; box crop padded 3 input px. Shader: thin outline where the mask crosses 0.5, fade carried in rgb.
- Bridge 1.0.5 `setClusterCameraVision(enhance, detect)` (additive); the two switches leave Configurações. Minimalist 1.0.11: Câmera / Posição / Sempre visível / Avançado; Avançado popup = Sobrepor mapa, Direções, Melhoria noturna (Sim), Detecção de objetos (Não), Voltar; BACK leaves the popup first. "OK para config" no longer sticks when centred.
- Validation: `CameraVisionMathTest` 9/9; `dev/check-minimalist-camera.mjs` ok; Minimalist dev preview (keys driven); harness on the car with the new APK: SUV now "carro 40%" with the thin outline (`DOCS/handoff/camera-detection-probe/app-detect-v2-suv.png`). Installed 09:37 (clean worktree build) + theme 1.0.11; theme sent enhance=true detect=false. Not yet seen live with detection on.

## 2026-12-10 — Camera effects on the cluster only; detection loading chip

- Owner: recordings must keep the raw camera (effects, if ever, as post-processing); show that detection is loading.
- `GlFanout`: enhancement, mask and labels only on outputs Impulse does not own (the cluster's `ClusterCameraHost` surface); hub subscribers (impulse-home widgets, recorder) get the plain camera; nothing computed while only subscribers watch. "Detecção iniciando" chip (pulsing, top right of the rear picture) while the model loads (`CameraDetector.ready` / `failed`).
- Validation: harness on the car with `FX_SUB=1`: cluster output has chip at 1 s and the outline at 8 s, subscriber output identical in both runs and plain. Installed 10:06 (clean worktree build), no crash; not yet seen live.

- 2026-12-10 13:43: detection loading chip moved to the bottom centre of the picture, above the theme bottom bar (was hidden at the top right). Harness-checked, installed.

## 2026-12-08 — Overscan reverted while the car is off

- `BottomBarService`: all its `wm overscan` writes go through `writeOverscan`; 0 while `car.basic.engine_state` means main screen off, restored when it is on. Durable event `bottom_bar_overscan_power`.
- `BottomBarBootReceiver`: no longer writes overscan at boot; the service does it once the bar is up.
- Validation: `:app:assembleDebug` passed. `:app:testDebugUnitTest`: 1172 run, 11 failed (CarPlayBootstrapRoot / CarPlaySafetyPublicationGate: no `/bin/sh` on Windows and shell transport; SteeringWheelNativeConfigSourceContract: hash mismatch), none in the changed code. Not installed or tested on the car. Gradle run with `-x installCarPlayAgentDependencies`.
## 2026-12-11 — Bottom-bar fan opens Impulse Home's A/C panel
- `ViewerClimateBridgeService`: `MSG_SHOW_PANEL` (additive, opt-in by `showPanel`); `BottomBarUI` fan tap uses it, falling back to the quick menu; temporary SystemUI click log in `AccessibilityService`.
- assembleDebug OK; unit tests 1182 run, 12 failures in unrelated classes. Not installed on the car.

## 2026-12-11 — Minimalist camera "Mostrar"; "Turn-by-turn" label
- "Sempre visível" -> "Mostrar": Neste menu (default) / Em curvas / Ponto cego / Ambos / Sempre (Centro only). A saved "Sempre visível = Sim" becomes "Sempre". "Direções" renamed "Turn-by-turn".
- Em curvas: turn light (ignored with hazards) or wheel >= 60 deg (off below 40). Ponto cego: `bsdLeft`/`bsdRight`. Both stay 3 s after the cause ends. A called side camera hides the screen in the right slot.
- App: four read-only keys added to `ThemeBridgeImpl.getAvailableKeys()` (turn lights, hazard, steering angle); contract doc and THEME_GUIDE updated.
- Validation: `node cluster-widgets/dev/check-minimalist-camera.mjs` ok; browser simulator (doubled keys, fake car values) ok; `npm run build` ok.

- 2026-12-11: camera detection parked (DETECTION_ENABLED=false); night enhancer de-bloom (CameraVeil, curves EQ off, target 0.30, unsharp). Tests 10/10, harness on car, installed 10:59.

## 2026-12-11 — Max AC na partida a frio

- Causa: o Max AC só era avaliado na transição de `driving_ready` para ligado; o app sobe (~13 s) com o carro já pronto, então a transição nunca chegava (cluster-diagnostics de 09–11/12: toda partida a cortina dispara por `driving_ready_poll`).
- `ServiceManager.scheduleMaxAcStartupCheck()`: leitura ao vivo de `driving_ready` 20 s após o init; se ligado, avalia o Max AC (uma vez por processo). O evento continua avaliando; `!isMaxAcActive` evita duplicar.
- `inside_temp` nulo/não numérico agora reentra no mesmo retry (5×1 s) em vez de sair calado.
- Traces duráveis: `max_ac_startup_check`, `max_ac_activate`, `max_ac_skip` (reason `below_threshold` / `already_active` / `temp_unavailable`).
- Validação: `:app:assembleDebug` ok; instalado no carro (push + `pm install -r -t`, compile speed). No carro: `max_ac_startup_check ready=true` e `max_ac_skip insideTemp=25.0 reason=below_threshold threshold=35.0`. Ativação real não exercitada (cabine abaixo do limite). Testes unitários não rodados.
- Cortina do teto 11/12 10:12: não é bug — janela de fechar 09:00–18:00 ativa, abrir usa o padrão 18:00–09:00.

- 2026-12-11: camera detection parked (DETECTION_ENABLED=false); night enhancer de-bloom (CameraVeil, curves EQ off, target 0.30, unsharp). Tests 10/10, harness on car, installed 10:59.

## 2026-12-11 — Camera card-edge fade: car's gauge showed through with a warning up
- Cause (from the cluster-diagnostics order of events, not seen on the OEM layer): with a warning already active at theme load, `cluster_camera card_edge faded=true` comes ~0.4 s after `PAGE_STARTED`, before the native masks are visible (they wait for `onPageFinished`), so `MapInsetFade.capture` returned null and the faded band stayed transparent.
- Fix: `ClusterCameraHost.masksChanged()` (150 ms debounce) copies the insets again; called from `InstrumentProjector2.updateNativeMaskViews()`. AA/CarPlay maps untouched (same weakness possible, not reproduced).
- Validation: assembleDebug OK; installed 17:29 and 18:03 (with `logInsets`). Owner: fine on the 18:03 build; cluster-diagnostics with a warning up shows the insets copy 144x720, bottom strip 100% opaque. Not seen on the OEM layer by me (screencap does not show it).

- 2026-12-11 17:31: SCI (CVPR 2022, MIT) on the night camera after the de-bloom, luma gain, night-gated; tests 11/11, harness on car, installed.

- 2026-12-11 18:01: Minimalist 1.0.12: "Detecção de objetos" row removed, always sends detect=false; check script ok; on the car (theme files + reinstall of the same APK to reload), theme sent enhance=true detect=false.

## 2026-12-11 — Bar popups yield to Impulse Home's A/C popup
- `BottomBarUI`: fan/temperature slider and swipe HUD hidden when `ViewerClimateBridgeService.hasPanel()`; classic taps open the panel; v2 menu and HUD backgrounds solid. `accessibility_service_config.xml`: `flagIncludeNotImportantViews`.
- assembleDebug OK; `*BottomBar*` unit tests run. Not installed.

## 2026-12-12 — Minimalist 1.0.13: shorter side fades on the principal camera
- "Principal" centred: fade 10% left / 16% right (was 22/22). Other views unchanged. Not installed on the car.

## 2026-12-12 — Cluster camera: side-by-side without the centre strip
- Flanks only while side-by-side is held (app). Not installed. Soft switch confirmed to do nothing with the 360° screen closed.

## 2026-12-13 — Max AC: limite, saída manual e rótulos

- Limite: a tela mostrava 34 °C (padrão dela) sem valor salvo e o serviço usava 35. Agora os dois usam 34 (`MaxAcPolicy.DEFAULT_START_TEMP`). Em 13/12 13:05:52 o sensor do carro deu 35,0 na partida.
- Mudar ventilador/temperatura (barra, tema, volante, Impulse Home ou botões do carro), desligar o A/C ou ligar o AUTO encerra o Max AC, mantém o que foi escolhido e restaura o resto. Antes só algumas telas cancelavam, e o ajuste automático desfazia a mudança (log de 13/12: 7→5 às 13:06, de volta a 6 às 13:08).
- Snapshot de outra viagem é descartado (13/12 restaurou 23,5 no lugar de 24,5). Temperaturas automáticas em passos de 0,5.
- Estado visível: `maxauto` também nos snapshots do tema; pill MAX depois de RECYCLE (Minimalist); MAX à esquerda do ventilador na barra v2; MAX AUTO ON no menu A/C; chave `app.impulse.max_ac_active` para o Impulse Home (aditiva).
- Traces: `max_ac_end` (reason/source/key/value) e `max_ac_temp`.
- Validação: `MaxAcPolicyTest` 10/10; suíte completa: 15 falhas fora desta mudança (14 por `/bin/sh` ou CRLF no Windows, 1 `CompatTranslationLayerTest` com a bridge 1.0.5); renders no emulador (`renderMaxAc`) e tema no simulador. `check-ac-focus-themes.mjs` falha em "live telemetry subscription" (não investigado).

## 2026-12-14 — Minimalist 1.0.15: shorter "Principal" fades, side-by-side without the strip

Committed set: the two 2026-12-12 entries above. A "Lateral" choice cut from the 360° view was built and
removed at the owner's request (they want the car's real side camera, which needs the 360° screen open).

## 2026-12-18 — YT Music always gets the restored (x3) overscan
- Cause: `effectiveOverscanDp` x3 only while the app is in `BottomBarState.restoredApps`; a bar launch never clears it, so YT Music got 30 px or 70 px depending on whether it had been moved back from the cluster.
- Change: `BottomBarGeometry.usesRestoredOverscan`, used by BottomBarService; unit test added.
- Validation: BottomBarGeometryTest + assembleDebug pass; on the car 09:35 display 0 overscan 70 px on a plain YT Music launch, screenshot in docs/handoff/ytmusic-overscan-70px.png.

## 2026-12-21 — Overscan before launch; insets hold during the car's screen-on animation

- `DisplayAppLauncher.launchAnyApp` → `BottomBarService.prepareOverscanForLaunch` writes the target app's overscan before it resumes (YT Music latches the first inset it sees; proven on the car 2026-12-20). Reverted a635bb40.
- `ScreenOnMaskHold` + `InstrumentProjector2`: masks wait for the car's card to leave 0 after screen-on (max 4 s).
- Validation: see HANDOFF 2026-12-21 (unit tests + assembleDebug in a clean worktree). Not tested on the car.
