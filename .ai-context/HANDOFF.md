# 28/12/2026: VectorGT 1.0.0 (Potência transparente e mais alta com rota) e ar do carro sem deslocamento

- VectorGT: a tela Potência abre com o fundo transparente por padrão; quem já escolheu "Visível" continua com ele. Com o cartão de rota, faixas ou radar, as leituras sobem para logo abaixo do cartão e ficam mais próximas, entre os ícones do carro. A tela Velocidade já tinha como padrão a velocidade no centro/topo com fundo transparente.
- Barra inferior: a janela do app de ar do carro (`com.beantechs.hvac`) não é mais redimensionada, como já era com Configurações, Veículo e Energia. O redimensionamento move a folha 64 px para a direita e 30 px para baixo.
- Impulse Home 257ae02: o popup do ar volta a abrir assim que se sai do app de ar do carro (confirmado pelo dono).
- Mapa do Android Auto ausente em 28/12: na partida das 10:19 o serviço modificado foi montado tarde (`aa_early_mount beforeBoot=false result=2`) e ficou o serviço original. Volta ao desligar e ligar o carro. Ocorreu em 2 de 12 partidas registradas; causa da demora a confirmar.
- Testes: 1377, com as mesmas 11 falhas deste PC; 46 cenários dos temas; telas conferidas no simulador com rota, faixas e radar.

# 2026-12-28 — Botão OEM do ar: a janela fecha ao sair do app de ar do carro

- A janela de 60 s do botão OEM termina assim que outro app aparece, e o botão de ar da barra volta a abrir o nosso popup. Os 60 s ficam como reserva.
- A checagem roda fora da thread principal, porque o bloqueio fica preso durante os comandos `pm`.
- A confirmar no carro: tocar em OEM, sair do app de ar e tocar no botão de ar da barra.

# 2026-12-28 — VectorGT: dica do fundo na tela de potência

- A dica passa de "segure: fundo" para "segurar alterna o fundo".

# 2026-12-28 — ApexGT: recirculação corrigida; Telas mostra "Legado"

- ApexGT 1.0.24: `car.hvac.cycle_mode` 0 aparece como RECIRC. (aceso) e 1 como EXTERNO. Estava invertido. O comando não mudou.
- Telas: o selo dos temas antigos passa de "Descontinuado" para "Legado".
- VectorGT: dica da Navegação mais curta, para não encostar no mostrador com o mapa.

# 2026-12-28 — Segurar OK abre CarPlay/AA, consumo elétrico nas trips, toque arrastado na barra

- VectorGT, Navegação: segurar OK abre na central o CarPlay ou o Android Auto conectado (`OPEN_PROJECTION`, mesma escolha do ícone da barra; sem celular, abre a tela de conexão).
- VectorGT, Trip A e B: linha "Elétrico" (kWh/100), das chaves `avg_energy_consume_info_since_startup` e `..._since_reset`. A confirmar rodando: unidade e valor da Trip B.
- Barra inferior v2: arrastar pouco um ícone para cima, sem chegar a fechar, abre o app. Puxar além do limite e voltar não faz nada.
- Testes novos: `DockReleaseTest`.

# 2026-12-28 — v11 dentro da v10; temas novos em 1.0.0; botão OEM do ar-condicionado

- A v10 volta a ser a única branch de trabalho: recebe tudo o que estava na v11.
- VectorGT, G20 e R&R recomeçam em 1.0.0 (pedido do dono). Um carro com número maior precisa da cópia direta: a atualização pelo app compara versões.
- Ar-condicionado: o botão OEM do popup abre a janela de 60 s para o app nativo (`MSG_OPEN_OEM_CLIMATE`); precisa também do viewer com `ClimateHandoff.handBackToOem()`. A confirmar no carro.

# 2026-12-28 — Recirculação certa no R&R e no G20 (1.0.1); VectorGT 1.0.5

- `car.hvac.cycle_mode`: 0 recircula, 1 toma ar externo. O R&R mostrava e enviava o contrário no card 3; corrigido (▲ liga, ▼ desliga). O pacote do G20 foi refeito com a correção do menu compartilhado.
- O Default já estava certo (1 desenha o ar entrando no carro). O ApexGT ainda está invertido (`apex-menus.js`): não alterado, a confirmar.
- `G20/src/g20.js` (compartilhado): a potência animada do VectorGT era ativada em qualquer tema sem `G20Geometry` e quebraria o R&R no próximo build; agora depende de `G20Gauges.percent`.
- VectorGT: barras de velocidade e potência com 5% de transparência; letras das configurações em 23 px (eram 20, foram 26), 21 px ao lado do mapa.
- Validação: builds, 46 cenários, verificações do R&R e do G20 e navegador.

# 2026-12-28 — VectorGT 1.0.4: barras dos mostradores sólidas, brilho mais suave

- Os triângulos da barra vazia passaram para baixo do preenchimento (só um traço de 30% fica por cima) e o tom escuro do topo ficou mais claro; vale também para as barras do Lateral.
- Brilho um pouco menor nos mostradores e nos medidores de combustível e bateria.
- Validação: build, 46 cenários e navegador (Normal, Sport, Eco, mapa, Lateral).

# 2026-12-28 — VectorGT 1.0.3: mostradores mais vivos, opções do mapa entre colchetes

- Velocidade e potência: o vidro escuro passou para baixo do preenchimento, que fica sólido até o pé; brilho mais forte em volta. Sem filtro nem animação nova.
- Configuração da navegação: os valores que o OK muda aparecem entre colchetes na cor de destaque; ao lado do mapa a lista ficou um pouco mais larga.
- Validação: build, 46 cenários e navegador (Normal, Sport, Eco, mapa).

# 2026-12-28 — VectorGT 1.0.2: marcha com a velocidade à esquerda, unidades no gráfico, letras maiores

- Velocidade à esquerda: o lado direito mostra o mesmo da Potência (marcha; % em Sport; consumo em Eco), só no layout Normal.
- Gráfico de potência: "kW" pequeno ao lado de MAX, MIN e AVG. No de consumo, "kWh/100 km" não cabe em cada linha e aparece uma vez, sob "Trip".
- Cartão de navegação: distância, tempo e chegada de 22 para 27 px; rotas longas reduzem só o necessário (mínimo 20) para não cortar a chegada.
- Configurações: 20 para 26 px, coluna mais larga, nomes à esquerda e valores à direita; ao lado do mapa, 22 px.
- Validação: build, 46 cenários e navegador (Normal, Lateral, mapa, rotas longas, linhas sem sobreposição). O menu compartilhado (`G20/src/g20-menu.js`) mudou; o pacote do G20 não foi refeito.

# 2026-12-28 — VectorGT 1.0.1: ajustes do teste no carro

- Potência com o fundo oculto: rpm, %, kW e facetas sobem para cima dos ícones do carro; o gráfico também sobe. Com rota ativa, ficam abaixo do cartão de navegação, como antes.
- Combustível e bateria voltam ao azul e verde de sempre em Sport e Eco, e o brilho da barra fica mais forte e suave em todos os modos.
- Recirculação: o ícone estava invertido. No carro, `car.hvac.cycle_mode` 0 é recirculando e 1 é ar externo (como em BottomBarUI.kt e no Minimalist). A correção está em `G20/src/g20-menu.js`; o pacote do G20 não foi refeito, e RR e Default ainda leem o valor direto (a confirmar com o dono).
- A numeração segue a 1.0.0 da publicação: esta versão reúne o que foi testado como 1.0.162 a 1.0.165.
- Validação: build, 46 cenários e navegador. No carro (parado): 1.0.165 e o APK novo rodaram sem falhas; a janela de Telas com "Ocultar barras internas" abre certa.

# 2026-12-28 — temas novos voltam à versão 1.0.0 para publicação

- VectorGT (era 1.0.161), G20 (era 1.0.1) e RR ficam em 1.0.0, a pedido do dono, antes de entrar na PR para o `preview`. As notas abaixo usam a numeração antiga.
- Quem instalou uma versão de teste não recebe atualização (1.0.0 é menor): precisa excluir o tema e baixar de novo.

# 2026-12-26 — VectorGT 1.0.165: papel de parede Dark Diamonds e pé vermelho/verde

- Sport e Eco: tom bem leve de vermelho ou verde no pé do fundo quase preto, nos quatro papéis de parede.
- Novo papel de parede "Dark Diamonds" (Telas e menu do cluster): o fundo quase preto com triângulos, em qualquer cor e modo. Em Sport e Eco é a mesma imagem de Gradiente, com o tom do modo.
- Validação: build, 46 cenários e navegador. 11 testes unitários de CarPlay e volante falham nesta máquina também sem as mudanças (conferido na 230c1a82). Nada testado no carro.

# 2026-12-26 — VectorGT 1.0.164: Sport e Eco com barras fortes em fundo escuro; opções das barras dependem de "Ocultar"

- Escolha do dono entre quatro propostas: vermelho e verde fortes só nas barras internas e no preenchimento dos mostradores; níveis de combustível e bateria prateados; vidro grafite. Vale também para a cor Vermelho Sport.
- Papel de parede de Sport e Eco: quase preto com triângulos quase imperceptíveis, a mesma imagem no D1 e no D3 (`tone-walls.py --dark`); Prisma, Fluxo e Matriz no mesmo tom.
- Eco: as barras ficam verdes em qualquer consumo; só o número muda (âmbar a partir de 20, coral a partir de 40 kWh/100 km).
- "Ocultar barras internas" é a primeira opção de Aparência (Telas) e de Visual (menu do cluster). Ativada, desabilita Cor das barras, Cor Personalizada, Barras na tela Velocidade e Animação das barras; as escolhas ficam guardadas.
- Contrato v1.0: novo elemento opcional `<disabledWhen>id=valor</disabledWhen>` no theme.xml (ver THEME_GUIDE.md). Apps antigos ignoram; temas antigos não mudam. Precisa de um APK novo para a janela de Telas desabilitar; o menu do cluster já funciona só com o tema.
- Miniaturas e figuras das opções refeitas. A linha "Cores" da página local saiu.
- Validação: build do tema, 46 cenários, navegador, testes unitários e APK debug. Não verificado: a janela de Telas na tela e nada no carro.

# 2026-12-26 — VectorGT 1.0.163: brilho só nas barras

- Pedido do dono: o brilho fica só no preenchimento das barras (velocidade e potência). Os números da escala, a velocidade grande e a potência voltam a ficar sem luz colorida.
- Página local: linha "Cores" com quatro propostas de Sport/Eco (`vector-demo.js`, `dev/vectorgt-cores/`), só para escolha; nada disso vai no pacote do tema. Falta o dono escolher.
- Validação: build, 46 cenários e navegador. Não testado no carro.

# 2026-12-26 — VectorGT 1.0.162: marcha, facetas, fundo da Potência, cores Sport/Eco e brilho

- Velocidade no centro: a marcha fica no fim do mostrador direito, como nas outras páginas (Normal e Lateral).
- Potência: facetas em dez folhas (só opacidade); seis anéis acendem em sequência, 1,2 s por volta em repouso, e quatro trocam de lugar a cada 1,5 a 2,8 s, mesmo com a % parada. O centro continua vivo em 0 %.
- Potência: segurar OK oculta/mostra o fundo do centro no D3 (o D1 mantém o papel de parede); vale também no gráfico e fica salvo em `vectorGTPowerBackground` (Visível/Oculto). Sem efeito sobre o mapa.
- Sport: papel de parede vinho escuro (`tone-walls.py --sport`), vidro do mostrador grafite, vermelho só como destaque. Vale também para a cor Vermelho Sport.
- Eco: barras sempre verdes e mostrador verde; consumo alto aparece na luz da base e no número (âmbar a partir de 20, coral a partir de 40 kWh/100 km).
- Brilho parado no preenchimento, nos números e no dígito de velocidade/potência. Sem filtro novo nem animação.
- Corrige a 1.0.161: a % mostrava "--" até chegar `energy_output_percentage`; agora usa V x I até lá.
- Validação: build, 46 cenários, navegador (Normal, Sport, Eco, Lateral, mapa, avisos). Não testado no carro: fluidez com as dez folhas e o brilho, e o desenho original do carro atrás da Potência.
- Pendente: as miniaturas do tema (thumb-*.webp, thumbnail.png) ainda mostram o visual antigo.

# 2026-12-23 — VectorGT 1.0.161: potência mais viva, espaço para o aviso, Trip maior

- Causa da potência a 1 Hz: o carro envia `cur_charge_current` uma vez por segundo (medido: 1,05 s, carro parado) e o tema calculava tudo por V x I. O Impulse não segura nada. Agora %, ponteiro e facetas seguem `energy_output_percentage` (escala do próprio carro, já usada no HUD); o kW parte de cada valor medido e acompanha essa % até o próximo, em passos de 100 ms, sem nada rodando em repouso. Médias, extremos e histórico usam só valores medidos.
- A taxa real de `energy_output_percentage` andando ainda não foi medida: só há duas leituras antigas a 0,22 s uma da outra. A escala 140/50 kW entre leituras é aproximação, corrigida a cada leitura.
- Facetas: cinco folhas mudam de lugar (eram quatro), ciclos de 2,3 a 4,2 s (eram 4,3 a 7,3 s).
- Aviso do carro no layout Normal (com ou sem mapa, cartões 0, 1 e 3): escala, números, ponteiro e detalhe dourado do medidor direito somem suavemente; ficam a linha branca externa e um brilho que se apaga para dentro.
- Trip: fontes maiores. Ao lado do gráfico: só dados desde a partida, MAX/MIN/AVG, fontes maiores alinhadas às bordas do painel, novo ícone, "Partida" virou "Trip".
- Validação: build, 46 cenários, navegador (Normal, Lateral, mapa, avisos), facetas sem sobreposição. Não testado no carro.

# VectorGT 1.0.160 - facetas da potência somem e voltam em lugares sorteados

- Quatro das oito folhas de facetas somem uma por vez e voltam com facetas em outros lugares, sorteados entre os vazios. A folha só é redesenhada enquanto está invisível (animationiteration de facet-drift). As outras quatro ficam no lugar e levam a luz para fora.
- Conferido no navegador e pelo dono na prévia local. Falta medir quadros no carro.

# VectorGT 1.0.159 - lembra o layout e o menu depois de reiniciar

- Guarda o que o motorista escolhe pelas teclas: layout (vectorGTLayout), página do cartão 1 (vectorGTPage), viagem A/B (vectorGTTrip), modo da velocidade (vectorGTSpeedMode e vectorGTMapSpeed) e A/C, mídia ou telefone no cartão 3 (vectorGTService). VectorMemory em src/picker.js; grava uma vez, 0,8 s depois da última tecla.
- Páginas que o tema abre sozinho (chamada, rota nova) não são guardadas. O cartão (0, 1 ou 3) é do carro e continua fora.
- g20-menu.js é comum ao G20, que não tem VectorMemory e não muda.
- Animação da potência: só as facetas acesas são desenhadas (potência baixa ou zero deixa o fundo limpo) e os vazios são sorteados e mudam com o tempo. A luz não usa mais formas escuras por cima, que apareciam como sujeira. Seis folhas animadas só por opacidade, no lugar de cinco. Falta medir quadros no carro.
- Conferido no navegador, com reinícios simulados.

# VectorGT 1.0.158 - cartão 3 no Lateral igual com e sem o mapa

- No Lateral, o mapa trazia de volta a posição antiga do cartão 3 (65 px à esquerda, 50 px acima). A/C, mídia, telefone e lista ficam agora no mesmo lugar com e sem o mapa. Visto no carro na 1.0.157; correção conferida no navegador.

# VectorGT 1.0.157 e app - ocultar barras internas, cinza e cor personalizada das barras

- "Barras internas" (3 opções, 1.0.155) deu lugar a "Ocultar barras internas", liga/desliga, padrão desligado (vectorGTHideInnerBars, texto true/false). Vale em todas as cores e modos. No menu do painel: Internas, Visíveis ou Ocultas. A preferência antiga vectorGTInnerBars não é mais lida.
- "Cor das barras" ganhou Cinza escuro e Personalizada. Como as outras, valem com Adaptativo no modo Normal.
- "Cor da opção Personalizada" (vectorGTCustomSheet, #RRGGBB): escolhida em Telas; profiles.js cria os cinco tons e limita cores muito claras, porque há texto branco sobre as barras.
- App, TelasScreen.kt: com mais de 6 opções com imagem, os cartões ficam menores e cabem em uma linha. Vale para qualquer tema.
- Conferido no navegador; o app compila. Tela Telas não vista no carro.

# VectorGT 1.0.156 - ícone de voltar no aviso da chamada

- "Segurar voltar desliga" no cartão 3 do layout Normal usa agora o mesmo ícone do menu: uma regra trocava a fonte e perdia o ícone (VectorBack). No Lateral já estava certo. Conferido no navegador.

# VectorGT 1.0.155 - opções das barras internas; cartão de navegação entre as luzes

- Nova opção "Barras internas" (Coloridas, Cinza escuro, Sem barras), em todas as cores e modos, no Normal, no Lateral e sobre o mapa. "Sem barras" tira também o painel escuro que termina na borda delas.
- Nova opção "Barras internas na tela Velocidade" (2 barras, 1 barra). Padrão: 2, como era.
- As duas estão em Telas (com imagem) e no menu Configurações do tema ("Internas" e "Velocidade"). Preferências: vectorGTInnerBars e vectorGTSpeedBars. O menu é o g20-menu.js, comum ao G20, que não muda porque não tem essas opções.
- Cartão de navegação completo: 640 passa a 580 px, para ficar entre as luzes do carro (livre de x 665 a 1270). Forma e altura iguais; rua em 26 px.
- bake-options.py: imagens das opções novas; o reflexo novo ficava parado e estragava as de Animação.
- Conferido no navegador; não testado no carro.

# VectorGT 1.0.154 - cartão de navegação mais estreito, em hexágono

- Cartão completo: 760x128 passa a 640x148; compacto sobre o mapa: 548x100 passa a 480x118. A forma de baixo é a mesma; em cima entrou uma faixa de 20 px (18 no compacto) com os cantos inclinados. A borda de baixo não mudou, então faixas, velocidade e mapa ficam onde estavam.
- Nome da rua um pouco menor (32 para 28 px; 25 para 23 no compacto) para caber no cartão estreito; nomes muito longos continuam cortados com "...".
- Conferido no navegador: curva, faixas, rotatória, só texto, radar e nome longo, com e sem mapa. Não testado no carro.

# VectorGT 1.0.153 - cartão 3 do Lateral alinhado com o cartão 1

- Sem mapa, a lista (A/C, Mídia, Telefone) fica 65 px mais à direita, na mesma posição da do cartão 1; o conteúdo do A/C foi 65 px à direita e 50 px abaixo, mídia e telefone 40 px à direita e 45 px abaixo.
- Com mapa nada muda. Conferido no navegador com título longo, chamada ativa e MAX AUTO; não testado no carro.

# VectorGT 1.0.152 - sombra das barras desde o início; animações medidas no carro

- Sombra entre as barras: aparecia 1 s depois, com a barra de dentro já parada. Agora é da barra de fora: entra com ela e fica sempre lá, mesmo sem a de dentro, que já sai sombreada. O reflexo só chega à barra de dentro quando ela está no lugar.
- MAX AUTO por cima dos ícones: visto no carro com 1.0.145; já resolvido em 1.0.151 (linha própria acima), conferido no navegador.
- Medido no carro (1.0.145, parado, cartão 3, uma barra por lado, quadros reais do D3 por gfxinfo): Reflexos 57,1, Listras 56,2, Brilho 56,7, Pirâmides 56,8 fps; CPU 20-21% em todas. Falta medir com duas barras (Velocidade) e em movimento.
- Opções com imagem conferidas em Telas no carro.
- Partida de 2026-12-23 13:31: fundo visível 0,2 s após a tela ligar; o primeiro cartão do carro só aos 2,2 s. Por isso os 3 s de `CarStartHold` (entrada abaixo).
- Testes unitários: 1367, 11 falhas iguais no código sem esta mudança (CarPlayBootstrapRootTest, CarPlaySafetyPublicationGateTest, SteeringWheelNativeConfigSourceContractTest, neste PC Windows).

# Partida do carro - tema e fundo esperam 3 s pela animação do carro

- Pedido do dono (2026-12-23): o tema aparecia uns 2 s antes de a animação de partida do carro terminar.
- Causa: tema (D3) e fundo (D1) apareciam assim que `car.basic.engine_state` indicava tela ligada; só as máscaras esperavam (`ScreenOnMaskHold`).
- `CarStartHold` (novo): espera única de 3 s para D1 e D3, contada da mudança desligado -> ligado. Todos os caminhos que mostram tema ou fundo passam por ela (`BaseProjector.isHeldByCarStart`), e o próprio projector é chamado no fim. O fundo carrega escondido nesse tempo.
- Estados repetidos (11/12/13) não estendem a espera. Impulse iniciando com a tela já ligada: até 2 min após o boot da central conta da primeira leitura; depois disso (app reiniciado em viagem) não espera.
- Eventos duráveis: `car_start_hold` e `car_start_hold_end`.
- Máscaras: continuam com a regra própria (até o cartão sair de 0, no máximo 4 s).
- Pendente no carro: conferir com a partida real se 3 s bastam (`CarStartHoldState.HOLD_MS`); a duração da animação é estimativa do dono, não medida.

# VectorGT 1.0.150 - troca de card mais leve sem mapa

- Entrar e sair do card 0 sem mapa era a troca mais cara: a linha clara e o brilho que corre nela eram um tracejado em movimento, que refazia o layout do desenho inteiro a cada quadro. Agora a linha é revelada por `clip-path` e o brilho é um traço curto que só muda de `transform` (`spark` em `rails.js`).
- O mostrador esquerdo some só por opacidade; a escala de 92% refazia o layout dos números a cada quadro.
- As barras cruzadas do mapa só deslizam ao entrar e sair do mapa (`.edge-rail.is-live`, solto 700 ms depois); antes deslizavam invisíveis em toda troca de card.
- As marcas da escala do Lateral não retêm mais a animação (`both` virou `backwards`) e soltam as camadas.
- Regra para o futuro: não animar `stroke-dashoffset` nem escala de grupo com texto dentro do SVG dos mostradores.
- Card 3 (pedido do dono, 2026-12-23): sem leitura de potência em nenhum modo, como na página de velocidade do card 1; A/C 20 px mais baixo, seguindo a barra diagonal; MAX AUTO em linha própria sobre os dois ícones, sem movê-los; o Lateral usa o mesmo arranjo, na área de mídia e telefone, livre da lista aberta; saiu a dica "Segurar OK / Segurar ↩" (os comandos continuam).
- Potência: o ruído saiu (parecia dado real) e entrou uma faixa larga e fina de facetas de 9 px em quatro linhas, 640x31, com mais falhas para as pontas, que acende do centro para fora com a potência (`powerFacets`/`lightFacets` em `g20-menu.js`, só VectorGT). 28 níveis, curva 0,7, 140 kW para fora e 50 kW na regeneração; apagada em 0 kW. Tons e borda irregulares com semente fixa. A luz que passa são quatro folhas escuras que só mudam de opacidade. Ela acelera com a potência (volta de 3,4 s a 0,75 s) por `updatePlaybackRate`, sem saltos. Opção `vectorGTPowerAnimation` (Telas, "Animação da potência", ligada por padrão): desligada, a faixa some e rpm/potência descem 40 px. Desde a 1.0.151 é uma lista Ligada/Desligada com imagem (`opcao-potencia-*.webp`, de `bake-options.py`), porque Telas só mostra imagem em lista; `true`/`false` ainda valem. Contrato igual. Oculta com mapa; 62% no Lateral.
- Sem mudança de bridge ou contrato. Falta medir FPS no carro.

# VectorGT 1.0.149 - menos trabalho nas animações, sobretudo com mapa

- Legenda do card (`card-caption`): a animação de 2 s ficava retida e mantinha uma camada própria para sempre, mais uma de 1920x720 para o que vinha depois, em todos os estados. Agora termina de verdade.
- Brilho das barras: sobre o mapa ele é invisível, mas seguia animando; agora só acompanha o valor. Saíram os dois canvas de reflexo sem uso (`late`).
- Menu e mostradores são desenhados no mesmo quadro (`menu.render(true)` em `g20.js`, só o VectorGT usa); antes o menu saía um quadro depois, dobrando os quadros por leitura.
- Barras do Lateral e do card 0 só são redesenhadas quando estão à vista; um MutationObserver na classe da raiz as atualiza na troca de layout, antes da pintura (`rails.js`).
- `data-view`, `hidden` e semelhantes só são escritos quando mudam. Ruído da potência em passos de 3 px, suavizados pela transição.
- Regra para o futuro: não usar `both`/`forwards` em animação de opacity/transform que fica na tela, porque a camada nunca é solta.
- Sem mudança de bridge ou contrato. Medição só no Chrome do PC; falta medir FPS no carro, com mapa real.

# VectorGT 1.0.148 - ventilador mais baixo na faixa

- Layout Normal: linha do ventilador 20 px mais baixa e 11 px à esquerda, ainda na linha central da faixa.
- Pendente: carro.

# VectorGT 1.0.147 - A/C alinhado à faixa diagonal

- Layout Normal (com e sem mapa): ícones, temperatura e ventilador descem em diagonal, pela linha central da faixa. Lateral não tem a faixa e não mudou.
- Validação: ver CHANGELOG-AI. Pendente: carro.

# VectorGT 1.0.146 - prévia completa ao percorrer o menu

- Potência em Sport e Eco: a velocidade já ia para a esquerda com a lista aberta, mas a leitura grande da direita só aparecia ao confirmar. Agora aparece junto. Valia também para Navegação, Trip e Configurações.
- Layout Lateral: com a lista aberta o conteúdo da página ficava escondido em todos os modos. Agora aparece ao lado da lista e desliza para o lugar dela ao confirmar; a dica do OK só aparece depois.
- Sem mudança: Normal e mapa já mostravam a prévia; em Serviços (card 3, layout Normal) só a imagem fica com a lista aberta, por decisão do dono em 2026-12-22.
- Gráfico: sem as barrinhas de página (só há dois gráficos; as setas junto ao título indicam cima/baixo). "60 s" e a escala somem após 5 s e dão lugar a Mín/Máx do último minuto, com um ponto em cada extremo. Trocar de gráfico recomeça a contagem.
- Extremos de potência vêm de cada leitura; os de consumo, só das amostras de 2 s (um pico em baixa velocidade achataria a curva). Código em `G20/src/g20-menu.js`, condicionado ao VectorGT.
- Faixa direita (layout Normal, sem mapa): máximo, mínimo e média dos últimos 60 s e desde a partida, com ícones. Em Lateral e com mapa ficam só Mín/Máx abaixo do gráfico. "Partida" zera quando `cur_journey_drivetime` volta para trás ou quando o tema recarrega; em P nada é contado. Consumo médio = energia / distância, com a regeneração descontada, a partir de 0,1 km.
- Gráfico de potência: sem o kW pequeno repetido. Consumo do gráfico agora usa a velocidade medida, como a leitura grande do Eco (antes 48,1 x 51,4 para o mesmo instante).
- Menus dos cards 1 e 3 de baixo para cima: 01 embaixo, "cima" vai para o próximo. Listas internas (Configurações, Navegação), seletor de layout e ajustes do A/C não mudaram. `check.py` ainda usa a direção antiga nos trechos após a linha 276, onde ele já parava: corrigir quando for atualizado.
- Tela Potência: a barra fixa virou um traço de ruído com altura pela potência (140 kW / 50 kW na regeneração), verde ao regenerar; some com o mapa. Só `transform` anima (duas camadas de 1120x60). FPS não medido no carro.
- WebView do carro é 91, sem `:has()`: o que esta versão tinha usado foi trocado por atributo.
- Lateral: a dica do gráfico não cobre mais o nome da página.
- kW = `power_battery_voltage` x `cur_charge_current` / 1000: potência líquida da bateria de alta tensão, sem o motor a combustão. Exatidão não aferida no carro.
- A/C (layout Normal): ícones, temperatura com °C e ventilador num bloco só, no eixo da temperatura. O rótulo FAN virou a hélice da barra inferior v2 (mesmo desenho, sem o anel), que gira 3 s a cada mudança e para. Ícones desligados bem mais escuros.
- Cards 1 e 3: ao lado do nome, OK ou voltar à esquerda e cima/baixo à direita, só quando a tecla faz algo ali; somem 5 s depois da última tecla (`keys-idle` em `services.js`) e voltam com qualquer tecla.
- Sombra atrás do nome: o degradê era cortado na borda do retângulo; agora zera antes de todas as bordas.
- Sem mudança de bridge ou contrato.
- Validação: ver CHANGELOG-AI. Pendente: carro (inclusive FPS do ruído e da hélice).

# VectorGT 1.0.145 - cores que obedecem à opção, opções com imagem, barras limpas e planas

- Cor: antes só mudava alguns detalhes; fundo, barras, luz, mostradores e níveis seguiam sempre o modo de condução. Agora `data-look` (profiles.js) manda em todas as cores: Adaptativo segue Normal/Sport/Eco; Azul Polar, Vermelho Sport e Violeta ficam iguais em qualquer modo, inclusive no display 1 (novos `violeta-*.webp`). `data-drive` ficou só para o que o modo muda nas leituras.
- "Cor das barras" vale com Adaptativo em Normal; com cor fixa a linha mostra "Segue a cor".
- Configurações com exemplos: cada opção mostra uma imagem tirada do próprio tema (`bake-options.py` gera `option-chips.webp` para o menu do cluster e `opcao-*.webp` para Telas, via `<optionImages>`).
- Animações: Reflexos virou um reflexo largo e limpo (saíram os retângulos que pareciam sujeira); Listras são linhas de 1 px e a luz sobe sem degraus; Brilho perdeu o feixe que cruzava as barras; Pirâmides com malha quase invisível que acende de leve com a luz. Só opacity/transform, sem repintar.
- Barras planas: saiu o sombreado que arredondava a de fora; a sombra agora cai na barra de dentro, ao longo da emenda.
- As animações deixaram de andar em passos (steps), que poupavam composição na central. Falta medir o custo no carro.
- Validação: build, check-ac-focus-themes e Chrome (4 cores x 3 modos, prévia/cancelar/confirmar, mapa, Lateral, card 3, movimento em todos os quadros). Pendente: carro e tela Telas.

# VectorGT 1.0.144 - terceiro modo de Velocidade com o número no centro

- Modos de Velocidade (OK alterna): 1 número no centro, centro transparente; 2 número à esquerda, centro transparente; 3 número no centro, com fundo do tema.
- No layout Normal o modo 3 deixava o número à esquerda: uma chave `}` sobrando em `vector.css` fazia o navegador descartar a regra que o centraliza. No Lateral já estava certo.
- Validação: build, check-ac-focus-themes e navegador (três modos no Normal e no Lateral; modo 3 com rota e faixas). Pendente: carro.

# VectorGT 1.0.143 - Velocidade mostra o carro no centro; papel de parede troca de uma vez

- Velocidade com o número à esquerda: o tema não pinta mais o fundo no centro. O fundo vem só do display 1, e o carro, as faixas e os ícones aparecem. O modo com o número no lugar do carro continua com fundo próprio.
- Papel de parede escolhido em Telas: o display 1 trocava na hora e as laterais do tema até 2 s depois. O tema agora assina `app.preferences.enableCustomBackgroundD1`, `customBackgroundTypeD1` e `customBackgroundValueD1`, que o app já anuncia. Não precisa de app novo; a consulta a cada 2 s continua como reserva.
- Resta o tempo de abrir a imagem no WebView. Não há espera comum entre os dois displays.
- Validação: build, check-ac-focus-themes e navegador (Velocidade no Normal e no Lateral; imagem, cor e desligado). Pendente: carro.

# VectorGT 1.0.142 - posições do cartão de chamada aprovadas pelo dono

- Cartão de 302x74. Com mapa, e no Normal sem mapa no card 1: esquerda 370, topo 544. Sem mapa no card 0 e no Lateral do card 1: esquerda 212, topo 562.
- Validação: build, check-ac-focus-themes e navegador (aviso, radar, faixas, nome longo, duração e a passagem da barra quando o mapa entra e sai). Pendente: carro.

# VectorGT 1.0.141 - chamada junto com o aviso, card 0 completo durante avisos, seta de voltar

- Teste real no carro (1.0.139): a chamada ficou escondida atrás do aviso do cinto. Agora o cartão de chamada aparece junto com o aviso nos cards 0 e 1.
- Cartão de chamada no canto inferior esquerdo: x 360-670, y 552-620; no Lateral e no card 0 sem mapa, 170 px à esquerda, porque a barra ocupa o lugar. Fica visível também com a escolha de layout aberta.
- Card 0 sem mapa: o aviso não esconde mais potência, linhas douradas da direita, medidor da bateria, rodapé e fundo da esquerda. Os 178 elementos visíveis são os mesmos com e sem aviso.
- Seta de voltar como no botão do volante: fonte `vector-back.woff2` só com U+21A9, gerada por `back-icon.py`. Vale para a dica da chamada e as dicas do menu do VectorGT. G20 e o símbolo de retorno da navegação não mudaram.
- Sem mudança: card 3 (com aviso, a chamada continua escondida ali), Lateral no card 1 e mapa com aviso (medidor e linhas da direita ainda somem).
- Validação: build, check-ac-focus-themes e navegador (cards 0 e 1, Normal e Lateral, com e sem mapa, aviso, nome longo, sem nome, sem número, duração). Pendente: carro.

# VectorGT 1.0.140 - Lateral com mapa: duas barras cruzadas, com animação de ida e volta

- O "<" agora são duas barras retas: "\" na frente e "/" atrás, com sombra da frente sobre a de trás. O pé e o topo ficam por dentro das linhas douradas.
- Ida: a barra "\" desliza da direita para a borda e a "/" sobe por trás dela. Volta: a ordem inversa. A posição inicial coincide com a barra de cada layout (card 0 no Normal: +78 px e inclinação própria).
- A placa de velocidade projeta sombra na barra só enquanto está ativa (classe `haval-tsr-inactive`, já publicada pelo app). O "50" foi para o vidro, fora da placa.
- WebView do carro é 91: três `mask-image` ganharam `-webkit-mask-image` e dois `:has()` do card 3 viraram a classe `bare` (`services.js`). Antes o carro ignorava essas regras.
- Validação: build, check-ac-focus-themes e navegador (cards 0 e 1, três modos, mapa claro, faixas, aviso, chamada no card 3, ida e volta quadro a quadro, trocas rápidas). Pendente: fluidez, bordas e as regras da WebView 91 no carro.

# VectorGT 1.0.139 - Lateral com mapa: barras na borda esquerda em "<" (rascunho para teste no carro)

- Com mapa, o card 0 (sempre) e o card 1 em Lateral usam as barras encostadas na borda esquerda: "\" sobe do rodapé até a borda e vira "/" até o topo. Antes o card 0 com mapa usava o desenho Normal e o card 1 em Lateral deixava a barra sobre o mapa.
- A escala de 0 a 200 acompanha a dobra. READY, ESP, placa de velocidade e combustível ficam nos lugares do carro.
- Sombra mais leve à esquerda, só neste desenho: o mapa aparece até as barras. Card 0 com mapa usa o rodapé, relógio e temperatura do Lateral.
- Sem mudança: Lateral sem mapa, Normal com e sem mapa.
- `rails.js`: a curva do mostrador virou a função `contour`, usada também pelas barras novas.
- Validação: build, check-ac-focus-themes e navegador (cards 0, 1 e 3, três modos, mapa claro, rota com faixas, aviso, escolha de layout). Pendente: carro, principalmente a sobra na borda física da tela.

# R&R 1.0.0 - segundo velocímetro (hexágono em espiral), opções com imagem, miniaturas novas - 2026-12-22

- Pedido do dono (ideia 5 de seis): opção nova "Velocímetro" (`rrDial`: Redondo, padrão, ou Hexágono). Quatro hexágonos, cada um girado um pouco mais, abrem e fecham devagar (18 s) e um pouco mais com a potência; a luz passa de uma face de baixo para a outra. Figuras pintadas uma vez em `scripts/bake-light.py`, só giradas e apagadas (`turn()` em `src/rr-light.js`). As figuras do redondo não mudaram. Contrato igual (só uma opção de tema).
- "Velocímetro" e "Luz" aparecem com imagens em Telas (`<optionImages>`, que o app e o Minimalist já usavam; contrato igual), feitas por `scripts/make-option-pictures.py`. Miniaturas refeitas.
- As folhas do hexágono são só dele: na primeira versão ele repintava a do redondo, e o carro mostrou por baixo a figura antiga (sem isso nas capturas depois da correção).
- `check.py` (com o hexágono) e `check-ac-focus-themes.mjs` OK. No carro, sem mapa: 60 fps parado; troca de card 44 a 54 fps (redondo: 47 a 55). Falta: dirigindo, com mapa e com rota.

# R&R 0.10.8 - barras quase horizontais no card 0, bordas pretas, estrelas vivas sobre o mapa - 2026-12-22

- Pedido do dono: no card 0 (e em qualquer aviso) as duas barras ficam mais altas nas pontas e quase horizontais. Um número `low` 0..1 move linhas, números, luz e agulha (`middle/rail/foot/end` em `rr-gauges.js`). O último número vai um pouco para dentro (x ~1766): acima dele estão as luzes EV e assistência do carro.
- Bordas da tela escurecem até o preto no card 0 (à direita só fora do card do carro). Aviso com rota: o céu acima da linha direita fica inteiro, sem transparência; nada é pintado abaixo dela a partir de x 1402. Vale para todo aviso, com ou sem rota: a escala curta da potência saiu.
- As estrelas dentro das barras estavam paradas de propósito quando havia mapa; agora voam enquanto o carro anda. No carro, a 120 km/h simulados, voando ou paradas deu a mesma taxa (cerca de 39 e 36 fps, com o app H6 Viewer aberto e usando mais de um núcleo; sem ele a 80 km/h eram 58).
- Instruções de rota sobre o mapa: sem a camada escura própria (ela escondia as estrelas e fazia uma faixa preta no mapa); as estrelas passam atrás, mais fracas perto do centro, e o céu some no mapa em 160 px em vez de 84, só entre as barras.
- Papel de parede escolhido em Telas preenche tudo abaixo das barras (`src/rr-wall.js`, usa `getClusterBackdropSource`, que o VectorGT já usa; contrato igual). A imagem do próprio tema não muda nada. A troca chega pelo aviso do app (`app.preferences.customBackground…`), para o centro e as laterais mudarem juntos; antes o tema perguntava a cada 3 s. A confirmar no carro: se o fundo azul do painel do meio do carro aparece sobre a imagem.
- Animação da troca de card: números e linhas são pintados uma vez e só movidos; pintados a cada quadro, o carro caiu de 59 para 30 fps.
- `check.py` (872 leituras, agora com papel de parede) e `check-ac-focus-themes.mjs` OK. No carro (tema com a imagem própria, sem mapa): 60 fps parado, ~50 fps na troca de card. O dono viu a troca de papel de parede: quase junta, aprovada (2026-12-22).

# Impulse Home A/C popup: small and large fan icons now step the level — 2026-12-22

- The popup that replaces the factory A/C app is Impulse Home's `ClimateOverlay.java` (repo `netseek/impulse-home`, branch `feat/release-1.0.3`, commit ffb0f13), not this repo.
- Cause: the two fan icons were only drawn; the touch handler covered the level bars alone.
- Fix: small = one level down (stops at 1), large = one level up (climate off: only turns it on).
- Tests: APK builds; 238/243 pass (4 Robolectric artifact download failures, 1 `TelemetryBatchTest`).
- The in-page popup of Impulse Home's home screen already has click handlers for both icons (read in code, not tapped).

# Impulse - tempo no cluster sempre ativo, sem opção em Configurações

- Decisão do dono (2026-12-22): sem opção para desligar. A consulta ao Open-Meteo roda sempre que o tema ativo assina `app.weather.current`; tema que não usa a chave não gera consulta nem envio de posição.
- Removidos a opção "Mostrar tempo (sol, nuvens, chuva) no cluster" e a preferência `clusterWeather`. O valor salvo em quem já testou é ignorado.
- Visto no carro antes desta mudança (17:40, com a opção ligada): o VectorGT 1.0.138 trocou as montanhas pela nuvem em segundos.
- Atenção: a posição aproximada (0,1°, cerca de 11 km) agora sai sem escolha do usuário; avisar nas notas da versão. O limite gratuito do Open-Meteo é de 10.000 consultas por dia, uso não comercial.
- Validação: APK debug monta; `WeatherFeedTest` passa; suíte completa com as mesmas 11 falhas de CarPlay e volante já registradas; check-ac-focus-themes passa.
- Instalado no carro em 2026-12-22 18:31 (v11 012ac659, só o app). Impulse e cluster voltaram sem falhas, com o R&R ativo. Pendente: ver o ícone no VectorGT nesta versão e testar chamada, ícone do A/C e mapa do Android Auto depois da instalação.

# Left bar A/C icon opens our A/C popup; factory A/C back at power-off — 2026-12-22

- Problem 1: with `com.beantechs.hvac` held disabled, the A/C icon of the car's left bar opened nothing (SystemUI starts `com.beantechs.hvac/.MainActivity` by component name).
- Fix: `AccessibilityService` handles the click of `air_wind_button`: Impulse Home's popup (`MSG_SHOW_PANEL`), else the new bar's A/C menu. Nothing changes with the factory app enabled. Policy in `LeftBarAcTapPolicy`.
- Measured: Android 9 delivers that click only to a service with `canRetrieveWindowContent` + `flagRetrieveInteractiveWindows`. After an app update it keeps the old service configuration until the entry is re-registered or the car reboots; `AccessibilityService.reRegister()` does it (that automatic path was NOT exercised: it was done by hand once on the car).
- Problem 2 (owner): at car start there was no A/C screen while Impulse loaded. `pm disable-user` survives the reboot, and the "Não mostrar a tela" option disabled the app again at service start.
- Fix: `HvacPanelSuppressor.start()` follows `car.basic.engine_state` like the overscan reset: main screen off gives the factory app back, on takes it again. At a start with the car, the user's option waits for Impulse Home's popup (or the bar without Impulse Home), 60 s at most. A restart mid-drive does not wait.
- Evidence for the signal: 2026-12-22 00:23:28 and 09:53:04, `cluster_map_main_screen screenOn=false` within 1 s of the ready state going off, and the head unit still logging ~2.5 min later.
- On the car (17:30, apk md5 853667de...): v11 d4f1d004 + 3a8b9870 (calls and media, unpushed) + this change. Icon opens and closes the popup, seen in screenshots. NOT tested: a real power-off and start.
- Next: after a power-off and start, `grep hvac_suppress` in cluster-diagnostics: expect `hvac_suppress_off reason=reconcile:main_screen_off confirmed=true`, then `hvac_suppress_on` once Impulse Home is up.
- Risks: window tracking adds a little work in system_server on window changes (not measured). After an install or crash the icon does nothing for ~40-50 s.
- Pushed to v10 and v11 at the owner's request, without 3a8b9870.
- Tests and build: see `CHANGELOG-AI.md`.


# R&R 0.10.7 - as duas barras mais baixas no card 0, com animação - 2026-12-22

- Pedido do dono: no card 0 a barra esquerda fica com a mesma altura menor da direita, e a mudança é animada. Vale também para aviso com rota.
- A linha de baixo, a luz e a agulha escalam juntas a partir de y 240 (`LOW`, `GLIDE` e `wanted()` em `rr-gauges.js`), com mola suave de cerca de 0,7 s. Números e linha de cima não mudam de lugar.
- A borda do mapa troca entre duas imagens (`.c-horizon.is-low` e `.is-high`): uma entra antes de a outra sair, para o mapa não piscar através do céu. Em repouso só uma aparece.
- `check.py` (854 leituras) e `check-ac-focus-themes.mjs` OK; vídeo gravado no PC. Copiada para o carro; o dono aprovou ("looks good"). Fluidez no carro não medida (duas máscaras por cerca de meio segundo).

# R&R 0.10.6 - card 0 sem círculo e potência durante avisos - 2026-12-22

- Pedido do dono (por foto e pela sessão de testes de temas): no card 0 com mapa, sem o círculo preto; o mapa segue por trás do cartão do carro, com a mesma borda suave das barras (`bake-sky.py`). Sem mapa, a abertura redonda continua.
- Com aviso e rota, a barra de potência continua visível, na posição alta do card 0, para o dono comparar. Atrás dela, sobre o mapa, só uma sombra de até 70 %, que some abaixo da barra. `check.py` agora permite esses números acima de y 310 nesse caso.
- `check.py` OK (854 leituras) e capturas no PC com cartão simulado. Copiada para o carro sem recarregar; ainda não vista no carro. A confirmar: se números e aviso real se sobrepõem, e se o anel azul do carro aparece em volta do cartão.

# R&R 0.10.5 - luz das asas perto de zero e mancha do ESP - 2026-12-22

- A luz de cada asa agora surge junto com a agulha nos primeiros 96 px; antes terminava num corte vertical perto de 0 (`rr-gauges.js`).
- A mancha escura atrás da luz ESP sobre o mapa caiu de 28 % para 10 % (`bake-sky.py`). Num mapa claro, o ESP verde fica um pouco menos destacado.
- `check.py` OK e capturas no PC. Copiada para o carro sem reiniciar o Impulse; só carrega ao escolher o R&R de novo. Ainda não vista no carro.

# R&R 0.10.4 - mapa fora das barras, e o mapa que ficava desligado - 2026-12-22

- Pedido do dono: o mapa não pode entrar nas barras de velocidade e potência. A linha de baixo das asas agora é o horizonte: acima dela é tudo escuro, o mapa começa nela e clareia em 84 px (`scripts/bake-sky.py`, mesma fórmula de `foot()` em `rr-gauges.js`). A mancha atrás do READY saiu, porque a luz agora fica no escuro.
- Correção no Impulse, para todos os temas: ao iniciar, a cópia dos últimos valores podia reenviar um "stopped" antigo de `app.androidauto.session` depois do "active", e o tema desligava o mapa de vez. `InstrumentProjector2` agora entrega sempre o valor do momento (`currentSessionValue()`) e não descarta repetidos dessa chave. Chave, valores e contrato iguais. O CarPlay não foi alterado.
- Testes no PC: 1350 testes, só as 11 falhas já conhecidas; `check.py` OK; capturas com mapa escuro e claro.
- Instalado às 16:50 (APK md5 b04ccb24, com a 0.10.4 já copiada); o Impulse iniciou sem travar. O teste foi com o VectorGT ativo, que está em "Só no menu" (`vectorGTNavAlways=false`) e por isso não mostra o mapa. Com o R&R ativo (16:59, em P, sem chamada), o Impulse foi reiniciado uma vez: vieram "stopped" e depois "active", e o único pedido do tema foi `setAaClusterMapEnabled(true)`, que ficou ligado. Não havia rota ativa, e o Impulse só mostra o mapa durante a navegação (`wantsOutput()`), então a imagem só foi vista depois, com uma rota ativa: às 17:03 o mapa estava ao vivo e as barras totalmente pretas por dentro (medido em 12 pontos), com o mapa começando abaixo da linha de baixo. Visto parado, com mapa escuro e card 1; falta ver dirigindo, com mapa claro, no card 0 e com aviso. A mancha escura atrás da luz ESP (380,490) aparece sobre o mar com a luz apagada (não corrigida). Visto também: com potência perto de 0 %, a luz da asa direita termina num corte vertical junto ao "0" (não corrigido). Não há teste automático da ordem das mensagens.

# Lados do mapa suaves, só no R&R - 2026-12-22

- Pedido do dono: os lados pretos do mapa bem sutis, só no R&R. Item opcional novo no `theme.xml`: `<mapSides>soft</mapSides>` (contrato v1.0, aditivo). Sem ele nada muda; apps antigos ignoram.
- Só o mapa do Android Auto no cluster. CarPlay, VectorGT, os outros temas, o mapa do display 1 e o caminho de reserva (TextureView) ficam com os lados pretos.
- As pontas não têm mapa de verdade (o vídeo começa em x 175 e o cartão do Google em x 1745): `ClusterMapRenderer.setSoftSides` mostra ali o mapa vizinho espelhado e desfocado, com sombra de 30% na borda que some em 420 px. O logotipo do Google (até x 324, a partir de y 685) também fica coberto. Usa a miniatura que o vidro do VectorGT já usa.
- No PC: shader desenhado no Chrome com mapa real, escuro e claro, com faixa vazia, cartão e logotipo falsos: faixa e cartão não aparecem.
- Testes: 1350 testes no app combinado, só as 11 falhas já conhecidas neste PC (shell do CarPlay e volante); `check.py` do R&R OK.
- No carro desde 2026-12-22 09:40: APK debug com v11 e3102230 + este trabalho + 3a8b9870 (chamadas e mídia, commit local de outra sessão, sem push), e R&R 0.10.3 (md5 conferido). Mapa do Android Auto de borda a borda, sem cartão nem logotipo do Google (captura 09:41, estacionado). Percurso simulado com mapa e rota: 53,1 e 52,5 fps, 59,3 parado (antes 56 e 59). Medir só depois do `self_compile`: durante ele deu 26 a 30 fps.
- Defeito encontrado, anterior a esta mudança: depois de o Impulse reiniciar, o mapa pode não voltar no R&R. O tema recebeu `app.androidauto.session` = active e logo depois um "stopped" atrasado do início do app, desligou o mapa (`setAaClusterMapEnabled false`, 09:40:20) e nada o corrige, embora `getCarData` diga active. Às 09:30 a ordem foi a certa. Contorno: escolher o tema de novo; às 09:41 o valor certo foi reenviado à página. Corrigido na entrada acima.
- Pendente: condução real, abertura do card 0 e aviso reais, mapa claro (a luz ESP fica fraca sobre ele). A mancha escura atrás da luz ESP aparece sobre o mar quando a luz está apagada. Trabalho em C:/w/rr, sem commit; o código das chamadas também está aplicado ali e não deve ir no commit do R&R.

# R&R 0.10.3 - rodapé quase sem escuro sobre o mapa - 2026-12-22

- Pedido do dono: o degradê preto de baixo bem sutil. No rodapé, sobre o mapa, o escuro foi de 100% para cerca de 34%; as leituras têm sombra própria.
- `scripts/live.mjs` (novo): mostra no painel, em cerca de 1 s, os estilos do último build, sem instalar nem recarregar. Só em builds debug, só CSS, dura até o tema ser recarregado. `--off` desfaz.
- Segundo ajuste (dono, 09:18): rodapé um pouco mais escuro (cerca de 55% no fim) e lados do mapa bem leves no tema (55% para 15%; manchas atrás do READY/ESP e do menu também mais fracas).
- O preto forte dos lados NÃO é do tema: o Impulse pinta o mapa de preto até 260 px de cada borda, sumindo em 520 px (`ClusterMapRenderer.kt`, `LEFT_FADE_WIDTH`/`RIGHT_FADE_LEFT`), para todos os temas. Conferido no carro com o tema escondido. O dono pediu para suavizar só no R&R: ver a entrada "Lados do mapa suaves".
- Correção: sobre o mapa, uma parada deixava as estrelas congeladas como riscos; agora assentam antes de parar.
- No carro, 09:17, estacionado, percurso simulado, mapa e rota reais, card 3: 56,3 e 55,5 fps em movimento, 59,3 parado. O CSS está ao vivo; a correção das estrelas precisa dos arquivos copiados.
- Validação: build, `check.py` (818 leituras em 24 layouts) e captura no carro às 09:15, estacionado, com mapa e rota reais, card 2. No carro os arquivos ainda são da 0.10.2; a 0.10.3 está só ao vivo. Pendente: mapa claro (contraste do rodapé).

# R&R 0.10.2 - card 0 sem anel e curva a curva sem caixa - 2026-12-22

- Pedido do dono depois de ver no carro: o círculo do card 0 briga com o mapa; deixar só o degradê. Cartão de curva a curva pesado, principalmente embaixo.
- Card 0: sem anel e sem faixa. O cartão do carro aparece por um degradê simples (172 a 216 px do centro), fechado antes do anel azul do próprio carro. O mapa termina antes dele.
- Curva a curva: o vidro fosco (0.9.5) e o escuro antigo do mapa valiam ao mesmo tempo, daí a caixa preta com borda. Agora é uma sombra só, que some para baixo; distância, seta, rua e faixas menores, sem divisórias. Substitui o vidro (opção A de 2026-12-21).
- Validação no PC: build, `check.py` (818 leituras em 24 layouts) e capturas com um anel azul simulado. Pendente: carro (tamanho real do anel azul e do conteúdo do card 0). Arquivos da 0.10.2 copiados para o carro em 2026-12-22 09:10 (md5 conferido), com o VectorGT ativo; ainda não vista no cluster. Trabalho em C:/w/rr, sem commit.

# R&R 0.10.1 - asas mais altas nas bordas, sem vermelho no fim da escala - 2026-12-22

- Pedido, com foto do carro: "100" ficava atrás da luz EV; asas maiores nas bordas; menu mais para dentro; sem o vermelho que brigava com as luzes do carro.
- Números e linha de cima descem mais na borda (290 em vez de 246); piso vai a y 446 (era 338) e passa abaixo do READY. Menu 120 px para a esquerda. No card 0 a asa direita usa um piso mais raso (360). Borda do mapa acompanha a nova inclinação.
- Fim da escala: luz sempre na cor do tema, "200"/"100" brancos e um pouco mais fortes, linha grossa branca. Opções cinza e branca foram desenhadas e descartadas por sujarem a ponta.
- `display-system.md`: posição da luz EV corrigida (1813,218). O simulador do G20 desenha a luz no lugar novo. O G20 e o VectorGT não foram conferidos contra ela.
- Validação no PC: build, `check.py` (818 leituras em 24 layouts, com a posição nova da EV) e capturas com as luzes. No carro (2026-12-22 09:00, estacionado, percurso simulado, mapa do Android Auto e rota reais, card 0): 56,0 e 56,6 fps em movimento, 59,3 parado; pior quadro 67 ms. A 0.10.1 está instalada e selecionada. Pendente: asas inteiras sem rota (com rota são mais curtas), menu do card 1 no carro, foto do "100" com a luz EV acesa, condução real e luz do dia. Trabalho em C:/w/rr, sobre a v11, sem commit.

# R&R 0.10.0 - vidro e névoa no lugar das duas linhas e da aurora - 2026-12-22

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

# VectorGT 1.0.137 - "Chamando..." e cartão de chamada nos cards 0 e 1

- Chamada feita e ainda não atendida (`app.phone.state = active` com `call_duration` vazio) mostra "Chamando..." em vez de "Em chamada". Sem chave nova e sem mudança de contrato.
- Cards 0 e 1 mostram um cartão compacto (foto, nome ou número, estado e tempo) em recebida, chamando e em chamada. Antes só existia no card 1, solto sobre o mapa, e escondia o menu. O menu agora continua visível e utilizável.
- O cartão fica à direita do centro, mais baixo com mapa. Some no aviso do carro e na escolha Normal/Lateral. O card 3 não mudou.
- Limite: se o app usar só a notificação do telefone e ela não trouxer o início, uma chamada atendida também aparece como "Chamando...".
- Validação: build, check-ac-focus-themes e navegador (estados, sem nome, número longo, menu, mapa, faixas, radar, aviso, Lateral, trocas 0-3-0 e 1-3-1). Pendente: carro.


# VectorGT 1.0.136 e Impulse - ícone do tempo ao lado da temperatura externa

- Nova chave opcional `app.weather.current` (aditiva ao v1.0) com uma palavra: `clear`, `clear_night`, `cloud`, `fog`, `rain`, `storm` ou vazio. Qualquer tema pode usar e desenha o próprio ícone; hoje só o VectorGT usa, e volta às montanhas quando vem vazio.
- `WeatherFeed.kt` lê a última posição do GPS (sem pedir novas leituras), arredonda para 0,1° (cerca de 11 km) e consulta o Open-Meteo a cada 30 min. Só trabalha com a opção ligada e se o tema ativo assina a chave. Dado com mais de 2 h some.
- Opção "Mostrar tempo (sol, nuvens, chuva) no cluster" em Configurações > Recursos & integração, desligada por padrão porque envia a posição aproximada do carro. O serviço de tempo da GWM não é usado.
- Validação: APK debug monta; `WeatherFeedTest` passa; suíte completa com 11 falhas de CarPlay e volante, o mesmo número já registrado no v11; check-ac-focus-themes e check-host-tbt-card passam; pacote conferido no navegador (seis ícones, valores desconhecidos, app antigo sem a chave). O `check.py` do VectorGT falha antes desta parte porque ainda espera o mapa em 1440 x 540 (o tema usa 1920 x 720 desde antes).
- Riscos: API gratuita só para uso não comercial e até 10.000 consultas por dia; neve não tem ícone.
- Pendente: instalar e ver no carro; publicar o VectorGT em bobaoapae/preview; Minimalist e Default ainda não usam a chave.

# VectorGT 1.0.135 - o fundo escolhido em Impulse > Telas aparece no cluster inteiro

- Imagem, foto do usuário, URL de imagem e cor sólida agora valem também nas camadas do D3 que cobrem os mostradores do carro (`.g20-fade`, `.vector-wall`, `.vector-outer-right`), com o mesmo recorte do D1 (centro, 1920x720) e a mesma vinheta da cor. Antes só aparecia a faixa central.
- `syncHostWall` em `profiles.js` lê `getClusterBackdropSource()` no batimento de 2 s que já existia (o app não avisa quando uma imagem troca por outra). Fundos do próprio VectorGT seguem como antes, com as cores de Sport e Eco. Fundo escolhido não recebe tom de Sport/Eco.
- No aviso do carro, o fundo escolhido continua no lado esquerdo.
- Limites: página web como fundo não tem imagem para copiar e continua como antes. G20 cobre os lados com preto e não foi mudado; R&R não foi verificado.
- Validação: build, check-ac-focus-themes e navegador com grade de alinhamento 1600x1000 (cards 0, 1 e 3, Normal, Sport, Eco, aviso, mapa, Lateral, cor sólida, arquivo ausente, volta ao fundo do tema). Pendente: carro.

# VectorGT 1.0.134 - capa e foto descem atrás do estado; lista aberta sem textos por trás

- Capa e foto do contato terminam 44 px mais abaixo, escurecem e somem na cor da barra; "Em chamada" e "Reproduzindo" ficam sobre elas.
- Com a lista de menus aberta (até 2 s), os textos do menu, os controles e a dica do A/C somem; a imagem fica. Com mapa a lista mostra só um nome e nada muda; Lateral também não muda.
- Validação: build, check-ac-focus-themes e navegador (capa, foto, chamada com desligar, lista, mapa, Lateral). Pendente: carro.

# VectorGT 1.0.133 - menus do card 3 centrados na barra diagonal

- A/C, Mídia e Telefone: cada linha fica no meio do vidro diagonal (x = 1606 - .553 * (y - 400)), com espaços iguais; capa e foto preenchem a face de cima; o nome da página segue a mesma linha. A lista aberta cobre as últimas linhas por até 2 s, sem sobrepor texto.
- .service-detail precisa ter largura: services.js só oferece desligar a chamada quando offsetWidth > 0. Com largura 0 a função some.
- Lateral não muda (não tem barra diagonal à direita).
- Validação: build, check-ac-focus-themes e navegador (três menus, chamada com desligar, lista aberta, mapa e Lateral). Pendente: carro.


# Chamadas e mídia reais no cluster (2026-12-22)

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
# Telas - prévias alternadas nos cards de tema (2026-12-22)

- Cada card de tema em Telas alterna entre até 5 prévias, com fade. A cada 5 s começa uma rodada: um card muda, 300 ms depois o próximo, na ordem da tela. Só roda com a tela visível.
- `<thumbnails>` opcional no theme.xml (aditivo ao v1.0; apps antigos ignoram e seguem com `<thumbnail>`). Prévia que não carrega é pulada.
- Três prévias para VectorGT, G20, R&R, Apex GT, Default e Minimalist: tela inicial, climatização e mapa. No Apex GT a segunda mostra o display Vector; no R&R, a luz Rubi a 140 km/h (a climatização sozinha é quase igual à inicial).
- `cluster-widgets/dev/capture-thumbnails.py` refaz as imagens; os builds as copiam e `check-catalog.mjs` cobra fonte e pacote iguais.
- Versões dos temas não mudaram (nenhum app.html mudou): com catálogo online as prévias vêm dele; a cópia instalada só as recebe na próxima atualização do tema.
- Arquivos: `TelasScreen.kt`, `ThemeManager.kt`, `ThemeMetadata.kt`, `ThemeManagerCatalogTest.kt`, theme.xml e scripts de build dos seis temas, `THEME_GUIDE.md`, `themes-contract-v1.md`.
- Risco: três imagens de 960x360 por card decodificadas ao abrir Telas.
- Validação: testes unitários de ThemeManager passam; na suíte completa 11 falhas de CarPlay e volante, as mesmas do v11 sem esta mudança (10 por falta de /bin/sh no Windows); APK debug monta; `ThemeCardSlideshowRenderTest` no emulador mostrou a troca escalonada, a volta à primeira e uma prévia ausente sendo pulada. check-catalog, check-ac-focus-themes e check-host-tbt-card passam.
- Achado, não corrigido: o app.html publicado do G20 está atrás do código compartilhado (check-package.mjs falha também sem esta mudança); precisa de build e versão nova.
- Pendente: ver na central (fluidez do fade) e publicar os pacotes em bobaoapae/preview; até lá só o Default, que vai no APK, alterna as prévias.
# VectorGT 1.0.132 - sem faixa preta acima do hodômetro no aviso sobre o mapa

- Com mapa e aviso, o rodapé é o normal e o mapa desce até ele. Vale no layout padrão e no Lateral. As regras antigas da faixa (::after) saíram de vector.css.
- O 1.0.131 foi conferido no carro com mapa ativo pela sessão do mapa: mostradores e transição certos.
- Validação: build, check-ac-focus-themes e navegador (mapa claro, padrão e Lateral). Pendente: carro.

# VectorGT 1.0.131 - aviso sobre o mapa com o mesmo desenho do aviso sem mapa

- Com mapa e aviso, potência e bateria ficam no lugar, sem degrau preto no rodapé; acima do mostrador o mapa some aos poucos. Regras no fim de vector.css, vindas da sessão do mapa. Só layout padrão; Lateral e card 0 não mudam.
- Validação: build, check-ac-focus-themes e navegador (aviso com e sem mapa, card 0 com mapa). Pendente: carro, junto com o APK do mapa e a correção da janela de ajustes.

# VectorGT 1.0.130 - animações mais calmas, barras no menu do tema, janela de ajustes do app

- Animações das barras mais lentas, mais fracas e com pausas: Reflexos 6,2 -> 11 s; Listras 3,4 -> 9 s; Brilho 6 -> 13 s; Pirâmides 3,8 -> 9 s. No Sport o ritmo passou de 0,73 para 0,85.
- Configurações no cluster: novas linhas Barras (cor) e Animação, com prévia ao navegar, OK grava e voltar cancela. Um traço fino com "Visual" separa condução de aparência. A lista ao lado do mapa mostra 7 linhas e rola.
- g20-menu.js (compartilhado com o G20): a lista de escolhas conta só os nomes da opção aberta.
- Fundo Sport mais escuro (138 -> 90) e triângulos mais discretos.
- App, ThemeSettingsDialog: largura até 920 dp, altura até 80% da tela (a barra inferior cobria o rodapé), Fechar no topo, opções em mais de uma linha quando não cabem. Exige APK novo.
- Validação: assembleDebug, check-ac-focus-themes, ThemeSettingsRenderTest no emulador 1920x720 e menu no navegador. Pendente: carro (tema e APK) e quadros por segundo.

# VectorGT 1.0.129 - fundo Sport igual ao azul, em vermelho forte

- sport-gradiente refeito (tone-walls.py): mesma luz suave e mesma grade fina de triângulos do car-bg (linhas a 76 e 38 px, medidas no original), subida longa do preto ao vermelho e linhas mais saturadas que a luz. Saíram os triângulos cheios claros e escuros.
- Só o Gradiente mudou; Prisma, Fluxo e Matriz do Sport seguem iguais.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal e Sport, estacionado, com valores simulados. Pendente: condução real e mapa ativo.

# VectorGT 1.0.128 - sem a coluna preta sobre o mapa

- Com mapa, `.g20-lens` não pinta mais fundo preto em aviso e card 0 (saiu o `:not(.is-projecting)`). Para sair junto com o APK do mapa em D1+D3 (branch local claude/dual-map-d1-d3-ba5913), que abre o mapa com fade. O usuário aprovou remover a coluna naquela sessão.
- Validação: só build e check-ac-focus-themes. Pendente: ver no carro com mapa ativo, aviso e card 0 (o anel azul original pode aparecer), com e sem o APK novo.

# VectorGT 1.0.127 - malha discreta e facho em duas passagens

- Pirâmides: sem triângulos claros e escuros. Cada barra é um gradiente liso com uma malha fina e fraca por cima (opacidade .16); a luz suave continua subindo.
- Brilho: o facho cruza a barra interna, apaga na emenda e, cerca de meio segundo depois, cruza a externa.
- Validação: build, check-ac-focus-themes e gravação de 53 s do display 3 no carro, com percurso simulado, dos dois estilos em Normal, Sport e Eco. Taxa de quadros sem gravação não foi medida de novo. Pendente: condução real, mapa ativo e troca pelo menu de Telas.

# VectorGT 1.0.126 - facho do Brilho sem corte

- O facho que cruza as barras no estilo Brilho saía cortado por uma borda reta (o canvas acabava antes dele). Agora ele é desenhado onde cabe inteiro e só se desloca.
- Validação: build, check-ac-focus-themes e gravação de 72 s do display 3 no carro, com percurso simulado, nos três estilos em Normal, Sport e Eco (consumo normal e regeneração). Pendente: condução real, mapa ativo e troca pelo menu de Telas.

# VectorGT 1.0.125 - listras finas e Pirâmides como malha de triângulos

- Listras: 4 px a cada 14 px (antes 14 a cada 26).
- Pirâmides: malha triangular fina, como a da escala e do fundo. Uma luz sobe por trás da malha parada e cada triângulo deixa passar uma parte, então eles acendem conforme ela passa. A malha some perto do topo para não apagar a linha dourada.
- Canvas dos reflexos agora em tamanho real (antes metade), para as linhas finas; ocupam cerca de 4x a memória de antes. A troca para regeneração repinta só o canvas do brilho, não os três.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal e Sport; 43 a 50 fps em percurso simulado nos três estilos novos, medido antes do último ajuste do topo da malha. Pendente: Eco, condução real, mapa ativo e troca pelo menu de Telas.

# VectorGT 1.0.124 - padrão desencontrado entre as duas barras

- Listras e Pirâmides: na barra externa o padrão fica meio passo acima e é cortado na emenda, para as duas barras não parecerem um bloco só (pedido do usuário). Só o desenho dos canvas mudou (rails.js); camadas e animações são as mesmas.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal, Sport e Eco nos três estilos novos; 43 a 53 fps em percurso simulado. Eco foi visto só com consumo alto simulado (barras vermelhas, regra extreme-draw já existente). Pendente: Eco em consumo normal, condução real, mapa ativo e troca pelo menu de Telas.

# VectorGT 1.0.123 - fundo Sport, animações das barras e sombra

- Sport tem arte própria (tone-walls.py: rampa do preto ao vermelho saturado e malha de pirâmides). O tema embute os mesmos arquivos usados no D1, sem blend ao vivo no Sport.
- Nova opção "Animação das barras" (vector_gt_bars): Reflexos (padrão), Listras, Brilho e Pirâmides. As três novas seguem a cor das barras e usam 3 camadas por instrumento, pintadas uma vez por cor e estilo. Em Normal, cores de barra diferentes de Dourado também tingem os Reflexos.
- A barra externa projeta sombra sobre a interna, só quando as duas aparecem.
- Validação: build, check-ac-focus-themes e capturas no carro em Normal e Sport para os três estilos novos. Desempenho medido em sequência no carro: 1.0.122 com 25 a 33 fps e 1.0.123 com 23 a 33 fps em percurso simulado (59 a 60 parado). Mais cedo a 1.0.122 marcou 33 a 51 fps, então a carga do carro varia. Pendente: Eco com os estilos novos, condução real, mapa ativo e troca pelo menu de Telas.

# VectorGT 1.0.122 - desempenho e seletor de layout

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

# VectorGT 1.0.106 - faixas escuras espelhadas

- Validação: `npm run build`, suítes npm e `git diff --check` passaram. No Chrome, ambos os instrumentos usam a mesma geometria e o tom #050b13 da referência. Uma comparação de pixels confirmou o fundo central idêntico com e sem as faixas e a ausência delas sobre o mapa. O APK compilou na iteração de Telefonia. A suíte Android completa daquela iteração registrou falhas de shell e quebra de linha no Windows.

- src/rails.js usa a mesma faixa entre escala e lâmina nos dois instrumentos. O tom preto azulado amostrado na referência é #050b13. A trilha de regeneração continua no plano da escala. src/vector.css, manifests, teste de versão e pacote atualizados.
- A publicação em feature/new-screen-enhancements-v11 reúne a evolução local do VectorGT desde 1.0.65, incluindo Serviços, ajustes de navegação, simulador e suporte de capa, foto e telefone no host. Validação no carro pendente.

# VectorGT 1.0.105 - faixa preta junto da placa

- Validação: build, suítes npm e git diff --check passaram. Chrome confirmou a faixa preta em Sport e Eco e a ausência do preenchimento na projeção. A primeira captura automatizada da tela Velocidade excedeu o tempo ao tentar selecionar o modo. A verificação foi repetida pelo Card 3, que usa a mesma escala.

- src/rails.js compõe um preenchimento preto apenas entre a escala de velocidade e a lâmina esquerda, na altura da placa e do ESP. O SVG acompanha a curvatura da escala e a diagonal da lâmina. A exibição segue o gauge Normal sem mapa. Fundo central, trilha de potência e arquivo de wallpaper preservados. Manifests, teste de versão e pacote atualizados.

# VectorGT - reversão da sombra localizada

- Validação: build de 1.0.104, suítes npm, git diff --check e Chrome passaram. O simulador confirmou a remoção da sombra no modo que a exibia.

- Remove apenas a sombra adicionada perto da faixa central. O trecho entre a escala de velocidade e a lâmina esquerda fica para uma correção futura. Restaura a versão local 1.0.104 e recompila o pacote.

# VectorGT 1.0.105 - sombra localizada em Velocidade

- Validação: build, suítes npm e git diff --check passaram. O Chrome conferiu o acabamento final em Velocidade sem fundo no Normal Sport e a ausência da sombra nas duas outras visualizações de Velocidade.

- Escurece a área indicada à esquerda da faixa no layout Normal, modo Velocidade sem fundo. A sombra fica abaixo dos elementos do tema e termina antes da faixa do simulador. Não interfere com mapa, aviso ou layout Lateral. src/vector.css, manifests, teste de versão e pacote atualizados.

# VectorGT 1.0.104 - dica de A/C

- Validação: build, suítes npm, git diff --check e prévia das duas linhas no Chrome passaram.

- Atualiza o texto de AUTO e recirculação em duas linhas no VectorGT. Altera o rótulo no menu compartilhado com G20, o estilo, check.py, manifests e pacote. Os comandos usam o fluxo existente.

# VectorGT 1.0.103 - acabamento e comandos de Serviços

- Validação: build e suites npm, `:app:assembleDebug` e `git diff --check` passaram. A primeira tentativa do Gradle precisou de ANDROID_HOME. O Chrome confirmou Segurar Voltar na chamada, Segurar OK sem ação e a navegação sem comandos de mídia. `:app:testDebugUnitTest` falhou em testes dependentes de sh ou /bin/sh no Windows e em uma comparação byte a byte de ServiceManager.java que confere após normalizar CRLF para LF.

- src/vector.css alinha capa, avatar e texto ao eixo da lâmina e usa “Segurar ↩ desliga”. index.html, src/services.js e src/vector-demo.js removem as dicas e as ações de reprodução do menu. As teclas verticais continuam a navegar pelos serviços.
- InstrumentProjector2 consulta o atalho declarado antes de executar o encerramento. VectorGT 1.0.103 usa BACK_LONG. Pacotes antigos continuam com ENTER_LONG no host atualizado. Sem mudança de permissão, chaves de dados ou destino de projeção.
- README, guias da interface, check.py, manifests, teste de versão e pacote atualizados.
- Pendente no carro: validar o botão Voltar durante chamada ativa com apoio do APK atualizado.

# VectorGT 1.0.102 - lâmina preenchida e troca imediata de Serviços

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, capa e imagens de reserva ocuparam a mesma área com e sem mapa. O simulador confirmou troca imediata e recolhimento por inatividade.

- src/vector.css estende capa, foto e suas imagens de reserva até as bordas da face superior da lâmina. Capa ou foto decodificada substitui a imagem de reserva no mesmo recorte.
- src/services.js aplica a seleção de Serviços a cada passo, conserva o menu por 2 segundos de inatividade e mantém o atalho de faixa quando a Mídia tem foco. check.py, README, manifests, teste de versão e pacote atualizados.
- Pendente no carro: conferir o enquadramento com fotos reais e as teclas do volante.

# VectorGT 1.0.101 - imagens integradas à lâmina

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, a capa e o retrato de teste ocuparam a lâmina com e sem mapa. Ao remover a imagem, o tema voltou à miniatura de 44 px.

- src/vector.css recorta capas e fotos decodificadas na face superior da lâmina direita do Normal. O gradiente suaviza a base da imagem e o texto acompanha a diagonal abaixo. Quando a imagem estiver indisponível, o tema mantém a miniatura com ícone.
- README, manifests, teste de versão e pacote VectorGT atualizados. Usa os JPGs do contrato existente e não adiciona filtros ou buscas de rede.
- Pendente no carro: conferir contraste e enquadramento com fotos reais.

# VectorGT 1.0.100 - Mídia e Telefone na diagonal

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. O Chrome conferiu A/C, Mídia vazia e pausada, e chamada ativa no Normal com e sem mapa. Também verificou a fonte do OK e a largura do número de telefone de teste.

- src/vector.css retira as linhas do A/C e desloca as linhas de Mídia e Telefone em degraus na lâmina direita do Normal. A fonte do comando OK acompanha a instrução de faixa. README, manifests, teste de versão e pacote VectorGT atualizados.
- Pendente no carro: legibilidade com títulos longos e fundos de navegação variados.

# VectorGT 1.0.99 - acabamento e foco do A/C

- Validação: `npm run build`, `npm run check` no VectorGT e em `cluster-widgets`, e `git diff --check` passaram. O Chrome conferiu MAX AUTO em duas linhas, 22,0°, foco do FAN e o fade ao soltar e recuperar o foco nos estados com e sem mapa.

- MAX AUTO usa duas linhas sobre os ícones no Normal. FAN acompanha o número pela base à direita das setas, com a cor do modo selecionado. Voltar esmaece o painel ao soltar o foco e OK restaura a luminosidade.
- src/services.js fornece a formatação numérica de temperatura com décimos ao menu compartilhado. Sem dados, LO e HI mantêm suas indicações. G20 recebe apenas o ponto de extensão e usa a formatação anterior. src/vector.css, check.py, README, manifests, teste de versão e pacote VectorGT atualizados.
- Pendente no carro: conferência de contraste e do comando Voltar com os dados OEM.

# VectorGT 1.0.98 - A/C em diagonal no Normal

- Validação: `npm run build`, `npm run check` no VectorGT e em `cluster-widgets`, e `git diff --check` passaram. O Chrome conferiu o A/C com e sem mapa e confirmou AUTO/recirculação por botões e pressões de Enter/Esc, inclusive com foco solto.

- Em Serviços com layout Normal, a temperatura fica acima e à direita da ventilação na diagonal do gauge. AUTO e recirculação ficam no alto, com MAX AUTO abaixo dos indicadores. A dica do volante reaparece abaixo da ventilação.
- Alterações em src/vector.css, check.py, README, manifests, teste de versão e pacote. Mantém os sinais e comandos existentes do A/C e o layout Lateral.
- src/footer.js adiciona o rótulo FAN. O Normal usa FAN e setas à esquerda do nível, com indicadores AUTO e recirculação menores e em tom do tema. src/services.js aceita pressões longas em A/C mesmo após soltar o foco, com o seletor fechado. src/vector-demo.js simula segurar Enter/Esc e o cancelamento de MAX AUTO.
- Pendente no carro: confirmar a legibilidade sobre dados OEM e a entrega das pressões longas pelo volante.

# VectorGT 1.0.97 - potência do Menu em Serviços

- Validação: `npm run build`, `npm run check` no tema e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, os cards 1 e 3 usaram as mesmas coordenadas para a leitura Sport no Normal sem mapa. Conferidos 33%, 1800 rpm e 46 kW, além da ocultação no card 3 com mapa.

- Em Sport, Normal sem mapa, Serviços usa o mesmo mostrador de Menu para percentual e RPM, com a leitura auxiliar de kW na posição original. Em Serviços, a projeção oculta as duas leituras. Os demais estados sem mapa preservam o percentual compacto.
- Arquivos desta iteração: src/vector.css, check.py, README, manifests, teste de versão e pacote OTA. Sem mudanças na ponte ou no cálculo de potência.
- Pendente no carro: conferir a leitura junto dos controles OEM e ao iniciar uma rota.

# VectorGT 1.0.96 - Serviços sobre o gauge de potência

- Validação: `npm run build`, `npm run check` no VectorGT e em `cluster-widgets`, e `git diff --check` passaram. No Chrome, os três serviços foram conferidos com e sem mapa nos dois layouts, com o percentual visível. O teste automatizado cobre próxima/anterior e o rótulo conforme o estado da mídia.

- No Normal, A/C, Mídia e Telefone passam a ocupar a diagonal direita. No Lateral, A/C compartilha a região de Mídia e Telefone. Nos dois layouts, os valores de potência usam numerais grandes, símbolo percentual com a cor do tema e kW abaixo.
- Mídia com foco usa UP para próxima, DOWN para anterior e OK para pausar ou reproduzir. O rótulo do OK acompanha o estado do player. Mudança restrita ao tema e pacote VectorGT. Sem alteração em resolução, bridge ou eventos do contrato.
- Próximo teste no carro: legibilidade da potência em várias cargas e comandos de mídia pelo volante.

# VectorGT 1.0.95 - coluna direita de Serviços

- Validação: `npm run build` e `npm run check` no VectorGT, `npm run check` em `cluster-widgets`, `:app:assembleDebug` e `git diff --check` passaram. Playwright conferiu A/C, Mídia e Telefone nos layouts Normal e Lateral, com e sem mapa. O teste automatizado cobre a capa recebida e o ícone alternativo. A entrega da capa por um player real e a legibilidade na central ainda precisam de teste no carro.

- src/vector.css posiciona A/C, Mídia e Telefone à direita com e sem mapa nos layouts Normal/Lateral. src/services.js e index.html acrescentam progresso de mídia a partir da telemetria existente. Oculta o valor grande redundante no card 3. InstrumentProjector2 publica app.media.artwork opcional com bitmap do player redimensionado fora da thread principal. ThemeBridgeImpl anuncia e omite o payload do log. Arte de prévia fica no simulador. Guia e contrato documentam o campo. README, check.py, manifests, teste de versão e pacote atualizados.

# VectorGT 1.0.94 - sombras suaves nos menus

- src/vector.css usa sombras radiais suaves compartilhadas entre cards 1 e 3, na lista e no título recolhido. O mapa mantém os menus sem a sombra de fundo. check.py, README, manifests, pacote e teste de versão atualizados. Chrome comparou as listas abertas em Sport. Build, suítes npm e git diff --check passaram.

# VectorGT 1.0.93 - título de Serviços alinhado ao menu

- index.html, src/services.js e src/vector.css usam número com cor de destaque, título branco e mesmo fundo do card 1 na posição final. Removidos prefixo e traço no título recolhido. A lista aberta mantém barras. README, manifests, teste de versão e pacote atualizados. Playwright comparou os títulos no modo Sport e confirmou as barras ao abrir. Build, suítes npm e git diff --check passaram.

# VectorGT 1.0.92 - rodapé preto e odômetro dourado

- src/rails.js e src/vector.css aplicam o fundo preto abaixo da linha do layout atual e o dourado com texto escuro no odômetro dos três cards. Avisos preservam o recorte nativo. README, check.py, manifests, teste de versão e pacote atualizados. Chrome conferiu Normal/Eco/Sport nos cards 1/3/0, além de Lateral com mapa nos três cards. npm run build, suítes npm e git diff --check passaram.

# VectorGT 1.0.91 - continuidade entre cards

- bake-background.py incorpora a malha no wallpaper Gradiente compartilhado e bake-modes.py usa a arte base para variantes D1 Sport/Eco. src/vector.css permite o mesmo par de lâminas Lateral no card OEM quando o layout está ativo, sem recobrir a área OEM. src/footer.js troca o símbolo MAX AUTO por texto da família Vector. Configurações usa a mesma família declarada. Máscaras laterais usam a mesma arte e cor do fundo nativo com mapa desligado e sem alerta. README, check.py, manifests, teste de versão e pacote atualizados. Geração com bake-background.py e bake-modes.py Gradiente, build, suites npm e git diff --check concluídos. Chrome confirmou geometria idêntica das lâminas e continuidade visual nos cards 1, 3 e 0.

# VectorGT 1.0.90 - navegação em Serviços

- src/services.js e src/vector.css permitem navegar A/C, Mídia e Telefone com as setas após Voltar tirar o foco dos controles. As setas não escrevem clima ou enviam comando de mídia nessa condição. OK seleciona a opção. README, check.py, manifests, pacote e teste de versão atualizados. Chrome confirmou o ciclo A/C → Telefone → Mídia → A/C. Build, suítes npm e git diff --check passaram.

# VectorGT 1.0.89 - alinhamento do A/C e injeção de sinais

- src/vector.css alinha temperatura e ventilação na diagonal, MAX AUTO acima e AUTO/recirculação abaixo. src/vector-demo.js acrescenta MAX AUTO por checkbox e query. Theme Lab acrescenta formulário de telemetria, estado, tecla e card via entradas já existentes. README, manifests, pacote e catálogo de teste atualizados. O adaptador do Lab reconhece preferências do VectorGT e abre o painel compartilhado expandido. Playwright confirmou caixa, URL, painel compartilhado e injeção de MAX AUTO, além de card, tecla e velocidade. Build, suítes npm e git diff --check passaram.

# VectorGT 1.0.88 - Voltar em dois passos no A/C

- src/services.js e src/vector.css separam foco dos controles de A/C da navegação. Voltar desarma e depois abre Layout. OK retoma o mesmo controle. Setas e teclas longas fora do foco não escrevem clima. check.py, README, manifests, teste de versão e pacote atualizados. Playwright confirmou Voltar em dois passos, troca de layout e retorno de foco com mapa. Build, suítes npm e git diff --check passaram.

# VectorGT 1.0.87 - chamada, mídia e A/C lateral

- Seletor com fundo mais leve, abaixo das faixas do TBT e com conteúdo central ocultado durante a prévia. src/picker.js, G20/src/g20-menu.js, src/services.js, src/vector.css e index.html. Voltar abre Layout no card 3 com a lista fechada. Home abre Serviços. A/C em diagonal ascendente da ventoinha para temperatura, AUTO/MAX acima, recirculação abaixo.
- Telefone tem sobreposição no card 1 e foco de serviço no card 3, mantendo layout. MEDIA_CONTROL do ThemeBridgeImpl encaminha payloads VectorGT para o controlador de mídia existente. Host antigo segue sem executar esses comandos. src/vector-demo.js tem faixa simulada e reprodução de arquivos locais; app OTA exclui a simulação. Manifests, pacote, check.py, README e documentação do contrato atualizados.
- Build APK :app:assembleDebug com init script Windows, npm run build e npm run check do VectorGT e de cluster-widgets, git diff --check. Chrome verificou seletor com TBT, 26 capturas com e sem mapa, chegada/retorno de chamada em Lateral, troca e pausa com dois WAV locais. Validar no carro o app de mídia ativo e chamadas reais. Alterações locais.

# VectorGT 1.0.86 - diagonal fora dos indicadores

- src/rails.js e src/vector.css retomam o tratamento original das lâminas, preservam a animação e os marcadores e ajustam o ângulo para passar à direita de READY e ESP. check.py verifica a folga no simulador. README, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome confirmou READY e ESP fora das lâminas. Falta validar a posição dos indicadores OEM no carro.

# VectorGT 1.0.85 - lâminas mais à esquerda

- src/rails.js e src/vector.css acrescentam geometria própria para o Lateral, com a lâmina dourada recuada e nove reflexos escalonados que respondem à potência. A borda esquerda começa dentro do friso dourado superior e passa por trás de READY e ESP sem máscara escura. Card nativo conserva a geometria anterior. README, check.py, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome confirmou contorno, marcadores e sequência de abertura. Validar no carro a legibilidade dos indicadores OEM.

# VectorGT 1.0.84 - marcas nas lâminas originais

- src/rails.js e src/vector.css restauram a geometria das duas lâminas juntas à esquerda. Cinco rótulos de velocidade por fora e três traços sem números na lâmina de potência. Mantém recorte, luz e animação da borda existentes e acrescenta a entrada sequencial das marcas. README, check.py, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Playwright confirmou as contagens, o traço de potência e os atrasos de 65 ms. Validar a animação no carro.

# VectorGT 1.0.83 - duas diagonais no Lateral

- src/rails.js e src/vector.css acrescentam escala azul de velocidade e escala âmbar de potência com cinco marcas cada. Os traços usam a telemetria existente e a seção verde indica regeneração. Papel de parede lateral estendido à direita. Card 0 preserva a barra anterior e a barra direita se oculta no aviso. README, check.py, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome confirmou os marcadores, preenchimento para tração e regeneração e ocultação da escala direita durante aviso. Validar visual no carro.

# VectorGT 1.0.82 - três vistas de velocidade no Lateral

- src/vector.css aplica as duas posições centrais também ao rail lateral. OK alterna centro transparente, esquerda com fundo e centro com fundo. Mapa conserva o seletor de duas posições e aviso usa a posição de segurança. check.py, README, manifests, teste de versão e pacote atualizados. Build, suítes npm e git diff --check passaram. Chrome conferiu as três vistas num ciclo de OK.

# VectorGT 1.0.81 - opções de layout empilhadas

- src/vector.css centraliza a prévia ativa e coloca a alternativa menor acima. README, manifests, pacote e teste de versão atualizados. Playwright verificou posição, diferença de tamanho e alinhamento nas duas seleções. Build, suítes npm e git diff --check passaram.

# VectorGT 1.0.80 - Matriz, Fluxo e layout Lateral

- bake-studies.py e bake-modes.py geram duas novas texturas e variantes Eco/Sport. Seis WebP atualizados na fonte e no pacote Themes. src/picker.js, G20/src/g20-menu.js, index.html e src/vector.css removem o passo Conteúdo, aplicam prévia imediata e mantêm Lateral com mapa nos cards 1 e 3. O desenho do card 0 permanece sob controle do host. Layout confirmado dura a sessão.
- npm run build e npm run check no VectorGT, npm run check em cluster-widgets e git diff --check. Chrome no simulador conferiu Normal/Lateral, cancelamento com Voltar, Potência, gráfico, Navegação, Trip, Configurações, A/C, Mídia e Telefone com e sem mapa. Wallpaper conferido nas imagens e no simulador. Validar mapa e recortes nativos no carro. Alterações locais.

# VectorGT 1.0.79 - dicas por cinco segundos

- src/picker.js, src/vector.css e G20/src/g20-menu.js limitam dicas de comando a cinco segundos por contexto. src/content.js e navigation.css movem a dica de Navegação para o rodapé. Rótulos das configurações ficam alinhados, com os valores seguindo a diagonal. README, versão, pacote e teste de versão atualizados. Playwright confirmou o temporizador e o retorno das dicas. A asserção de alinhamento aceita arredondamento subpixel.

# VectorGT 1.0.78 - perfil diagonal das configurações

- src/vector.css e G20/src/g20-menu.js mostram sete linhas no modo mapa e distribuem as linhas em perfil de chevron. README, manifests, pacote e teste de versão atualizados. Build e suítes npm passaram. Chrome confirmou as sete linhas com mapa claro e rota.

# VectorGT 1.0.77 - dica de velocidade no mapa

- src/picker.js e src/vector.css movem OK: alternar modo para acima do título Velocidade. README, manifests e pacote atualizados. Build, testes do tema e de cluster-widgets e git diff --check passaram. Playwright verificou a posição nas duas vistas com mapa.

# VectorGT 1.0.76 - alinhamento de configurações no mapa

- src/vector.css alinha configurações de navegação e veículo na diagonal inferior direita, com valores à direita. README, manifests, package.json, teste de versão e pacote Themes atualizados.
- Chrome no simulador com mapa claro e rota ativa, ambos os menus inspecionados. Validar contraste no carro. Alterações locais.

# VectorGT 1.0.75 - gráficos de potência e consumo

- Local. G20/src/g20-menu.js condiciona os gráficos novos ao VectorGT. src/vector.css, README, manifests, package.json, catálogo de testes e pacote Themes atualizados. SVG de 60 s, potência assinada e consumo EV em kWh/100 km acima de 10 km/h. Reusa a amostragem existente.
- Chrome Playwright em Vite confirmou traçado com potência positiva e regeneração e troca para Consumo. Build e regressões via npm. Sem validação física.

# VectorGT 1.0.74 - leitura com mapa

- Local. src/picker.js, src/vector.css, README, package.json, theme.xml, pacote Themes e dev/check-ac-focus-themes.mjs. OK alterna posição com mapa. Potência sem RPM ampliada, com branco para consumo e verde para regeneração. Configurações usa divisórias e valores alinhados à direita. index.html e services.js reorganizam A/C, Telefone e Mídia pela direita no mapa.
- Chrome Playwright em Vite com mapa claro, rota e faixas. npm run build e npm run check no tema e em cluster-widgets. Validar no carro a legibilidade das leituras sobre mapas reais.

# VectorGT 1.0.73 - TBT, reflexos e navegação

- Local v11. VectorGT src/navigation.css, vector-demo.js, content.js, rails.js, vector.css, picker.js, index.html, G20/src/g20-menu.js e ClusterMapRenderer.kt. TBT do tema com VectorDigits, cantos maiores, vidro escuro nas bordas e maior dispersão central. Reflexos alinhados às lâminas. Cinco itens, Velocidade transparente inicial e segundo Home. Resumo de navegação alinhado, dica por 5s. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes atualizados.
- npm run build e npm run check no tema e npm run check em cluster-widgets passaram após ajustar testes de modo inicial e numeração. gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug e git diff --check OK. Chrome Playwright e Vite 127.0.0.1:1234 confirmaram layout, dica e padrões Sim/Sempre. Pendente no carro validar shader AA, reflexos e legibilidade com sol. Sem publicação.

# VectorGT 1.0.72 - TBT em dois tamanhos

- Local. src/navigation.css, navigation.js, vector-demo.js, ClusterMapRenderer.kt, README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes. Completo 760x128 com rua e indicadores SVG, compacto 548x100. Opacidade central de 48%. Simulador acompanha o recorte, AA usa transição suave entre as áreas pois não recebe a página local.
- Chrome Playwright com mapa claro, faixas, radar, rotatória e rota textual. WebGL sampler2D e gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug OK. npm run build e npm run check no VectorGT e npm run check em cluster-widgets passaram. Teste do compacto ajustado para medir offsetWidth independente da animação. Validar no carro a leitura e o limite do blur. Sem publicação.

# VectorGT 1.0.71 - Navegação

- Local na v11. VectorGT src/content.js, navigation.js/css, G20/src/g20-menu.js, g20.js e g20-demo.js com integração opcional. OK configura abertura automática e mapa por sessão via métodos existentes. TBT completo e resumo do destino. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes atualizados.
- npm run build e npm run check no VectorGT, npm run check em cluster-widgets, git diff --check OK após corrigir separador decimal. Chrome verificou rota, alternância para Trip, mapa só no menu e recarga com preferências desligadas.
- Pendente validar no carro a solicitação de mapa de cada sessão e persistência Android. Não força troca de card físico. Sem publicação.

# VectorGT 1.0.70 - vidro no TBT

- Local. navigation.css e vector-demo.js suavizam quinas, fundo 79% opaco e blur. InstrumentProjector2, AaClusterVideoHost e ClusterMapRenderer reutilizam a textura lateral no recorte AA em navegação. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets, gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug OK. Shader WebGL sampler2D linkado. Chrome confirmou recorte com mapa claro após ajustar a camada do simulador. Validar na central início/fim da rota e custo de composição.

# VectorGT 1.0.69 - menus projetados e vidro

- Correção em src/vector.css e check.py restringe o fundo da lista ao modo sem mapa. Chrome confirmou barras visíveis e fundo ausente ao entrar e voltar à projeção.
- Local na v11. VectorGT index.html opta por data-hide-media em G20/src/g20-menu.js, sem mudar padrão de outros temas. src/content.js mantém telemetria de mídia para Serviços. src/footer.js, rails.js e vector.css alinham seis opções, Configurações 06, barras animadas e título inferior em projeção. Conteúdo e dicas de OK elevados. README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes atualizados.
- ClusterMapRenderer.kt e src/vector-demo.js reforçam blur lateral AA com as mesmas quatro amostras. Vidro projetado contínuo até o topo e opacidade de 14% independente do blur. Verificar no carro contraste diurno e fluidez, sem publicação.
- npm run build e npm run check do tema e npm run check em cluster-widgets passaram após atualizar o teste da animação de sete para seis barras. Chrome Playwright conferiu mapa claro e escuro, posições de conteúdo e rodapé, seleção e fechamento nos cards 1 e 3. WebGL sampler2D linkou as duas variantes. gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug e git diff --check OK.

# VectorGT 1.0.68 - quina do vidro e foco do Clima

- Local na v11. src/vector.css aplica fade de cerca de 2 px nas superfícies estáticas durante projeção. src/vector-demo.js e ClusterMapRenderer.kt aumentam a mistura lateral de 58% para 65% sem novas amostras. src/services.js e CSS suspendem o realce ao navegar em Serviços. check.py verifica retorno do cursor. Versão no README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes.
- Passaram npm run build, npm run check no VectorGT e em cluster-widgets, gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug. Playwright Chrome com e sem mapa confirmou cor e setas antes, durante e após Voltar. Conferida quina em 1920x720 e link WebGL sampler2D nas duas variantes.
- Validar no carro custo do filtro estático no WebView e contraste do mapa AA real. Sem publicação.

# VectorGT 1.0.67 - Telefone, Serviços e projeção

- Local na v11. VectorGT src/services.js, vector.css, vector-demo.js, index.html, README, check.py, package.json, theme.xml, pacote Themes e dev/check-ac-focus-themes.mjs. Telefone em coluna de 240 px, avatar com silhueta, menu ancorado como card 1, setas cíclicas no simulador e vidro menos difuso.
- Android em BottomBarNotificationListenerService, InstrumentProjector2, ThemeBridgeImpl e ClusterMapRenderer. app.phone.caller_photo e app.phone.can_hangup opcionais documentados em THEME_GUIDE e themes-contract-v1. Sem leitura de contatos. ENTER_LONG exige foco, chamada ativa e ação explícita da mesma notificação. Sem novo comando JS. Mistura lateral AA de 58%, sem mudar CarPlay.
- npm run build e npm run check no VectorGT e npm run check em cluster-widgets passaram. Chrome Playwright local e Vite testados com setas 0/1/3 nos dois sentidos, Shift+Enter ativo e tocando, avatar e mapas. WebGL sampler2D compilou e linkou com/sem laterais. gradlew.bat -I %TEMP%/vector66.gradle :app:assembleDebug passou. git diff --check OK. Falhas unitárias Windows registradas em 1.0.66.
- Pendente com carro parado conferir foto e ação de desligar disponibilizadas pela MMI, foco OK longo, chamada encerrada, transparência e desempenho em AA real. Não publicado.

# VectorGT 1.0.66 - Serviços, telefone e mapa AA

- Publicada 1.0.65 na v11 (42cb7ed2, git push netseek). Alteracoes posteriores locais. TODOs sobre clima e override no README. VectorGT src/services.js, content.js, footer.js, vector-demo.js, vector.css, index.html, README, theme.xml, package.json, check.py, Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- Android: BottomBarNotificationListenerService guarda apenas chamadas vivas CATEGORY_CALL. InstrumentProjector2 reusa envio de midia e chaves app.phone existentes para VectorGT. ThemeBridgeImpl omite dados telefonicos do log. AaClusterVideoHost e ClusterMapRenderer: laterais AA opcionais na textura TBT 240x90, quatro amostras. CarPlay sem habilitacao.
- npm run build e npm run check no tema e npm run check em cluster-widgets passaram. Chrome Playwright: Clima/Midia/Telefone, retorno e mapa claro/escuro. Shader adaptado para sampler2D compilou e linkou em WebGL nas duas variantes. git diff --check OK.
- gradlew.bat :app:assembleDebug passou com -I %TEMP%/vector66.gradle para resolver npm.cmd e python no Windows. Comando padrao falhou ao iniciar npm. :app:testDebugUnitTest teve 14 falhas iniciais (13 shell e 1 CRLF). Com Git sh no PATH, 1301 testes, 11 falhas (10 CarPlay shell e 1 hash do volante que coincide ao normalizar LF), 1 ignorado. Build isolado repetido OK.
- Pendente no carro: acesso a notificacoes, se MMI publica chamadas, ordem card 3/estado e restauracao, navegacao com Voltar, custo GL e leitura sob sol. Nao inferir chamada pelo card. Nao publicar 1.0.66 sem solicitacao.

# VectorGT 1.0.65 - temperatura externa primeiro

- index.html, src/vector.css, src/vector-demo.js, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT. Montanhas e condutor com cinto. Sol, nuvens e chuva apenas no simulador.
- npm run build, npm run check no tema e em cluster-widgets, git diff --check OK. Chrome Playwright confirmou as quatro variantes.
- Conferir leitura no carro. Nao ha dados de clima no contrato. Avaliar fonte OEM antes de integrar.

# VectorGT 1.0.64 - escalas e alternativas IN/EX

- src/vector.css aplica VectorDigits nas escalas e percentuais. src/vector-demo.js oferece seis pares SVG apenas no simulador. Atualizados check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT.
- npm run build e npm run check no tema e npm run check em cluster-widgets OK. Chrome Playwright: 6 pares e percentuais em 100%. Primeira captura usou chave de combustivel incorreta, repetida com car.basic.remain_fuel_percentage.
- Validar leitura no carro e escolher icones. Pacote continua com IN/EX.

# VectorGT 1.0.63 - IN e EX antes das temperaturas

- index.html, src/vector.css, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT. Entrega cumulativa na v11.
- npm run build, npm run check no tema e em cluster-widgets, git diff --check OK. Chrome Playwright conferiu externa, dupla e lateral.
- Validar no carro leitura dos subscritos e sensor de cabine.

# VectorGT 1.0.62 - hora e temperaturas

- index.html, src/footer.js, src/vector.css, src/vector-demo.js, theme.xml, check.py, README, package.json, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT. Informações: vectorGTClock e vectorGTTemperatures. Reuso do tick e car.basic.inside_temp.
- npm run build, npm run check no tema e em cluster-widgets OK. Teste de assinatura inicialmente falhou pois o mock fornecia apenas velocidade. Adicionada chave interna ao mock. Playwright Chrome: 12/24 h, IN/EX, lateral e normal.
- Verificar persistencia e disponibilidade do sensor na central real. Ausencia indicada por --.

# VectorGT 1.0.61 - Eco e numerais

- src/rails.js, src/vector.css, src/vector-demo.js, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT. Amarelo 20, vermelho 40, retorno abaixo de 38 e 19.5. Numerais em leituras principais, A/C e odometro.
- npm run build e npm run check no tema, npm run check em cluster-widgets e git diff --check OK. Playwright Chrome verificou cores normal/lateral, A/C e potencia.
- Avaliar limiar de 40 e legibilidade das leituras no carro.

# VectorGT 1.0.60 - numerais, Eco e A/C

- bake-digits.py, src/vector-digits.woff2, build.mjs, src/vector.css, src/vector-demo.js, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT. Numerais originais de velocidade. Amarelo disponivel no simulador, laranja no pacote. A/C mais estreito.
- python bake-digits.py, npm run build, npm run check (tema e cluster-widgets), git diff --check OK. Playwright Chrome: A/C nos dois focos, lateral com ACC, dois e tres digitos, tres cores com mesma carga.
- Validar leitura dos numerais no carro e escolher cor Eco definitiva.

# VectorGT 1.0.59 - ACC, Eco e A/C

- src/vector.css, footer.js, rails.js, vector-demo.js, check.py, README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT. Velocidade lateral x585. Icones Minimalist. Eco laranja a partir de 20, retorno abaixo de 19.5, intensidade em 17 passos. Quatro cores no simulador.
- Primeiro teste de consumo falhou por iniciar em 19.5 depois de consumo alto. Corrigida a sequencia para cobrir histerese. npm run build e npm run check no tema, npm run check em cluster-widgets e git diff --check OK. Playwright Chrome verificou ACC, ambos focos A/C, cores, intensidade e regeneracao.
- Confirmar no carro posicao ACC e estado da recirculacao (mantida convencao G20). Sem mudancas de bridge.

# VectorGT 1.0.58 - A/C compacto

- src/footer.js e src/vector.css: AUTO, carro com seta, foco junto ao valor e fade de 240 ms nas secoes e foco. README, package.json, theme.xml, check.py, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets OK. Chrome Playwright confirmou os dois focos, animacao com faixas e transicoes de Potencia, Navegacao e Trip.
- Conferir no carro alinhamento com indicadores OEM reais e leitura de AUTO. Sem mudancas de comandos.

# VectorGT 1.0.57 - Velocidade sem fundo e barras

- src/vector.css compacta velocidade, unidade e marcha com folga para TBT. Barras deslocadas para a direita e junto ao friso. README, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets OK. Playwright Chrome conferiu sem fundo com e sem faixas de navegacao e card 0 lateral.
- Pendente confirmar no carro a leitura entre os icones OEM reais.

# VectorGT 1.0.56 - acabamento e simulador OEM

- src/rails.js prolonga nivel ate y=692 com curva. src/vector-demo.js desenha carro, faixas, 30 e volante apenas no navegador. src/vector.css e bake-modes.py removem sombra duplicada. Atualizados README, package.json, theme.xml, 8 WebP Eco/Sport, Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- python bake-modes.py, npm run build, npm run check no tema e em cluster-widgets OK. Playwright Chrome conferiu Direção e Velocidade sem fundo, inclusive apos ajuste final de comprimento das faixas. Glob rg de bake falhou no Windows, consulta refeita por arquivo.
- Conferir no carro a transicao do wallpaper D1 e o alinhamento com a imagem OEM real. Sem alteracao da bridge.

# VectorGT 1.0.55 - Direção e Velocidade

- VectorGT/index.html, src/picker.js, src/vector.css, README, check.py, package.json, theme.xml, pacote Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs. OK alterna os tres modos na sessao. Dica por 4 s. No lateral a unidade passa para a direita no terceiro modo.
- npm run build e npm run check no tema, npm run check em cluster-widgets e Playwright Chrome (teclado, normal e lateral) OK. Consulta rg com glob de JS falhou no Windows e foi repetida por diretorio.
- Conferir leitura sobre as faixas OEM no carro. Sem fundo retira somente a camada web, mantendo D1.

# VectorGT 1.0.54 - indicadores de card

- src/vector.css posiciona barras brancas de 4 px acima do espaco do relogio esquerdo. Atualizados README, package.json, theme.xml, pacote Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- npm run build e npm run check no tema, npm run check em cluster-widgets e git diff --check OK. Playwright Chrome validou OEM, MENU e A/C em Eco.
- Conferir contraste em sol forte no carro. Sem mudanca de contrato.

# VectorGT 1.0.53 - seletor direito

- Card 1 exibe a escolha atual com fade de 380 ms. UP/DOWN abre a lista da base para a selecao em passos de 95 ms. Projecao continua compacta.
- VectorGT/src/footer.js, src/vector.css, README, package.json, theme.xml, pacote Themes/v1.0/VectorGT e dev/check-ac-focus-themes.mjs.
- npm run build e npm run check no VectorGT, npm run check em cluster-widgets, git diff --check e Playwright Chrome (0 para 1, Down e recolhimento) passaram.
- Pendente validar fluidez e comandos rapidos na WebView do carro.

# VectorGT 1.0.52 - AC, indicadores e cards

- V11 local. VectorGT index.html, src/footer.js e src/vector.css usam icones HVAC do app, sete pas, zero ao desligar, leituras alinhadas e marcador OEM/MENU/AC com legenda temporaria. Sem mudar comandos. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados.
- Primeiro check mostrou controle projetado 5 px abaixo do limite. Ajustado e validados npm run build, npm run check do tema e de cluster-widgets, Chrome/Playwright nos tres cards, AC desligado, mapa, ECO e Sport, ZIP testzip. Conferir leitura no carro. Sem push.

# VectorGT 1.0.51 - ECO e publicação v11

- Consolida 1.0.41 a 1.0.51 na feature/new-screen-enhancements-v11. src/vector.css e src/profiles.js usam tom verde discreto no ECO. bake-modes.py gera variantes Sport e Eco dos quatro fundos, distribuídas via build.mjs. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados.
- python bake-modes.py, npm run build e npm run check local e em cluster-widgets passaram. Chrome/Playwright em ECO, cards 0, 1 e 3 com e sem alerta. git fetch netseek, git diff --cached --check, commit e push para v11.
- Próximo teste no carro com fundo Tema, troca dos modos, alertas, regeneração e mídia. APK atualizado necessário para a telemetria de mídia. Veja 1.0.41 para resultados Android e falhas da suíte completa. Sem teste físico.

# VectorGT 1.0.50 - faixa de regeneração

- V11 local. src/rails.js desenha hachura SVG verde sob a barra e usa a mesma base y=640 para velocidade e recuperação máxima. Zero de potência em y=516. Atualizados README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA.
- npm run build e npm run check no tema, npm run check em cluster-widgets, git diff --check, ZIP testzip e Chrome/Playwright (46, -27 e -50 kW) passaram. Confirmar contraste no carro. Sem publicação.

# VectorGT 1.0.49 - potência e menu inferior

- V11 local. src/rails.js muda zero da potência para y=516 (antigo 25%), recuperação até y=680, sem mudar 140/50 kW. Menu regular 45 px abaixo e barras de regeneração maiores. src/footer.js e src/vector.css ampliam a área SVG e reduzem a opacidade do fundo. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados.
- npm run build, npm run check do tema e de cluster-widgets, git diff --check e ZIP testzip aprovados. Chrome/Playwright com 46, 0 e -27 kW e os três níveis de regeneração. Conferir contraste no carro. Sem push.

# VectorGT 1.0.48 - continuidade Sport no D1

- V11 local. src/profiles.js sincroniza o fundo confirmado via setThemeBackground quando clusterBackground está ativo. src/vector-demo.js simula o mesmo caminho e src/vector.css remove a faixa preta da lente em avisos sem projeção. bake-sport.py gera quatro sport-*.webp com origem da textura em (240,64). build.mjs, README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote OTA atualizados. Sem alteração do contrato ou do Android.
- python bake-sport.py, npm run build, npm run check no tema e cluster-widgets aprovados. Chrome/Playwright nos cards 0/1/3, quatro fundos Sport e saída para Normal. Mock cobre troca D1 e deduplicação. ZIP testzip aprovado.
- Validar troca Sport/Normal e cache em hardware com fonte de fundo Tema. Fontes pessoais seguem preferência do host. Sem publicação.

# VectorGT 1.0.47 - fundo OEM e escala direita

- V11 local. src/vector-demo.js remove anel simulado só no VectorGT. src/rails.js e src/vector.css mantêm a linha e dados do rodapé, topo de 100% e barra ativa com máscara de 22% ao centro durante aviso normal. Fundo nativo atrás do card 0 com lente transparente. bake-background.py e bake-studies.py regeneraram car-bg.png e WebPs. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT atualizados.
- python bake-background.py e bake-studies.py, npm run build e npm run check local e check em cluster-widgets aprovados. O teste de posição inicialmente mediu a entrada do card 1 em curso. Agora aguarda o fim da transição antes de comparar. Chrome/Playwright com card 0, Velocidade, Potência e AC, WebM e ZIP testzip aprovados.
- Validar no carro contraste do wallpaper nativo e sobreposição de avisos largos com a escala e a bateria. Sem alteração do Android ou publicação nesta etapa.

# VectorGT 1.0.46 - contorno original durante avisos

- V11 local. src/rails.js e src/vector.css preservam o aro direito no layout normal, recortam somente o interior e reposicionam os dados do rodapé. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets, git diff --check, Chrome/Playwright, WebM e ZIP testzip aprovados. A sobreposição nas bordas do anel OEM foi solicitada. Conferir a leitura de mensagens largas no carro. Sem publicação.

# VectorGT 1.0.45 - aviso no layout normal

- V11 local. src/rails.js e src/vector.css ajustam chanfro, reflexo de carga e moldura do aviso. Área OEM do simulador livre imediatamente, interior e lâminas em 1 s para recolher e 2 s para voltar. Rodapé dourado no layout normal inclusive AC. Sem nova bridge, timer ou filtro.
- README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- Primeiro check apontou asserção antiga do chanfro em y=638, atualizada para 639. npm run build e npm run check no tema e npm run check em cluster-widgets passaram. Chrome/Playwright com velocidades, potência, AC, movimento reduzido, captura WebM, ZIP testzip e git diff --check.
- Conferir em hardware o contorno externo contra alertas reais, especialmente os mais largos que a área simulada (x=1402..1864, y=188..654), temperatura, autonomia e percentual. Sem push.

# VectorGT 1.0.44 - acabamento do zero

- V11 local. src/rails.js e src/vector.css restringem o branco de 8 px à pista, iniciam o dourado na saída e estendem a lâmina interna e seu reflexo até y=661. README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- Primeiro check falhou ao medir o relógio em movimento ao substituir odômetro. Desativado o deslocamento nessa entrada. npm run build, npm run check (tema e cluster-widgets) passaram em duas rodadas seguintes. Chrome/Playwright com 46, 0 e -43 kW, recorte nativo e ZIP testzip conferidos.
- Verificar no painel físico o acabamento em ambos os lados. Sem alterações de contrato ou publicação nesta etapa.

# VectorGT 1.0.43 - zeros e acabamento inferior

- V11 local sobre a 1.0.42. src/rails.js alinha zeros e linhas brancas em y=640, ajusta lâminas, reflexos e escala, e encurta as curvas douradas. Recuperação de até 50 kW usa 40 px abaixo do zero. Sem alteração da bridge ou do layout lateral.
- README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e Themes/v1.0/VectorGT/{app.html,theme.xml} atualizados.
- npm run build e npm run check no tema, npm run check em cluster-widgets, Chrome/Playwright com 46, 0 e -43 kW, ZIP testzip aprovados. Verificar no carro a leitura de regeneração no trecho menor e a distância da placa ao 40. Sem push nesta etapa.

# VectorGT 1.0.42 - base, menu e fundo nativo

- Na v11, sobre o trabalho local da 1.0.41. VectorGT index.html, src/vector.css e src/rails.js usam has-insets, preservam D1 em avisos, alinham a base dourada, suavizam reflexos e baixam o menu regular. Sem mudar o contrato, a resolução ou o Android nesta etapa.
- bake-background.py e bake-studies.py regeraram car-bg.png e três WebP para a mesma escala no host e no tema. Atualizados README.md, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs e pacote Themes/v1.0/VectorGT.
- python bake-background.py, python bake-studies.py, npm run build, npm run check no tema e em cluster-widgets, Chrome/Playwright em 1920 x 720 nos quatro fundos, seletor e alerta e ZIP testzip. O primeiro check detectou máscara de aviso sobrescrita por especificidade CSS. Corrigido e suíte aprovada. git diff --check limpo.
- Validar no carro a transição ao fundo D1, cores no Sport, região OEM desde x=1402 e legibilidade das sete opções. Sem publicação nesta etapa.

# VectorGT 1.0.41 - local navigation, media, glass and warning layouts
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

# VectorGT 1.0.40 - lower climate controls
- Pushed 1.0.39 first (0fec0e49) and verified the v11 remote with git ls-remote. Separate 1.0.40 release lowers the climate group 24 px in the centre, with route or lane guidance and in the right dial during projection. No power card or bridge changes.
- Changed VectorGT/src/vector.css, check.py, README.md, package.json, theme.xml, Themes/v1.0/VectorGT bundle and manifest, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build and npm run check in VectorGT, npm run check in cluster-widgets and git diff --check passed. Chrome captures reviewed in central, lane and map modes. Next verify real foreground clearance on the vehicle.

# VectorGT 1.0.39 - climate status and timed hint
- Local only. VectorGT/src/footer.js uses the existing maxauto push for an active-only status. No new key or command. VectorGT/src/vector.css moves AUTO and RECIRCULAR above the controls, highlights focused uppercase labels and fades the shortcut after four seconds. Also updated README.md, check.py, package.json, theme.xml, generated VectorGT package, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build and npm run check in VectorGT and cluster-widgets npm run check passed. Chrome kept visibility visible at near-zero opacity in the first test. Fixed with backwards fill and a hidden resting state. Checked actual timeout and reentry, mocked MAX-AUTO on/off, map and no map, ZIP CRC and git diff --check. Hardware readability and actual host maxauto event pending. v11 remote still 1.0.37.

# VectorGT 1.0.38 - local climate preview after 1.0.37 release
- Pushed 334f79f7 (1.0.37) to netseek/feature/new-screen-enhancements-v11 and verified git ls-remote. Initial path-based staging returned nonzero, checked staged files and git diff --cached --check before committing.
- Local only 1.0.38 uses compact transparent controls above the OEM view, inside the right dial during projection. VectorGT/src/vector.css, check.py, README.md, package.json, theme.xml, generated Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No changes to climate commands or bridge.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, ZIP CRC passed. Chrome preview caught wallpaper specificity issue, fixed and reviewed OEM, lanes and projection. Check actual lane and climate overlap on physical display next. No second push.

# VectorGT 1.0.37 - shared lateral speed position
- Moved the angled rail left by 34 px and aligned speed and km/h at x=700 on native card 0 and lateral card 1. Fixed gold frame unchanged. Removed only Reduzido from theme options, preserving reduced motion and existing bridge keys. Old unsupported profile values fall back to Adaptativo at startup.
- Files include VectorGT/src/{vector.css,profiles.js,footer.js}, theme.xml, README.md, package.json, check.py, generated Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check and ZIP CRC passed. Three-digit check initially failed at x=694, corrected by moving right 6 px. Verified both card captures in Chrome at 103 km/h. Local ZIP and PNGs only. Next check physical OEM clearance on the car.

# VectorGT 1.0.36 - lateral trim and staggered return
- VectorGT/src/rails.js and src/vector.css add gold rails outside the lane opening and shorten lateral exit to 380 ms. Dials return from 240 ms, speed view glass starts at 460/820 ms. Explicitly disable pane animation while hidden so Chrome restarts it. No host, bridge, resolution or telemetry changes.
- Updated check.py (running animations and gold trim), README.md, package.json, theme.xml, generated Themes/v1.0/VectorGT and dev/check-ac-focus-themes.mjs plus AI logs.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, ZIP CRC and Chrome playback passed. Initial visual review found inactive hidden animations and then a CSS delay override. Corrected both and inspected intermediate frames. Local 1.0.36 WebM includes slowed return. Unpublished. Verify native lamp clearance and timing on hardware next.

# VectorGT 1.0.35 - preview and lateral reveal
- G20/src/g20-menu.js and VectorGT/src/profiles.js place Cor and Fundo last for VectorGT. Up/Down preview locally, Back restores, OK saves and returns. Card change or warning cancels. Native background changes only on commit or preference load/update.
- VectorGT/src/rails.js and vector.css use a regular triangular SVG tile and staggered rim, glint and glass clips without scaling. No extra frame loop or contract change. Updated README, check.py, package.json, theme.xml, dev/check-ac-focus-themes.mjs, generated G20 and VectorGT packages and AI logs.
- npm run build and npm run check in both themes, cluster-widgets npm run check, git diff --check, Chrome visual checks and ZIP CRC passed. Corrected cropped tip by using percentage insets. Initial test timeout from Chrome serializing extra zero lengths resolved by checking the top inset. Local VectorGT-1.0.35.webm and ZIP, unpublished.
- Next check on the car for WebView clip frame pacing, D1 background and OEM visibility. Projection retains priority over wallpaper.

# VectorGT 1.0.34 - card motion, OEM Lateral and settings

- Local v11 only. Card 0 releases the energy display immediately, uses a single speed rail with reversible 680 ms movement and keeps the left C during projection. Card 1 restores its layout, Card 3 stages climate fields. No native changes. Reviewed BMW video MSIg-Y_8s2A from 1m42. Cor and Fundo now under 08 Configurações, with theme-scoped preferences in Telas and optional setThemeBackground. Test on hardware for actual lane, OEM and D1 wallpaper behaviour and frame pacing.
- Changed G20/src/g20-menu.js optional settings and G20 bundle, VectorGT src/{footer,profiles,rails,vector-demo}.js, vector.css, bake-studies.py, WebP assets, package, manifest, README, build.mjs, check.py, generated VectorGT package, catalog version test and AI logs.
- python bake-studies.py, npm run build and npm run check for both themes, cluster-widgets npm run check, git diff --check, Chrome previews with and without map, interrupted changes, reduced motion and ZIP CRC passed. Fixed 40 label crossing sign bounds and waited for actual exit transition in layout test after initial assertions failed. Local VectorGT-1.0.34.webm and ZIP. No deployment or physical car test. Local project skills absent, used repository guides.

# VectorGT 1.0.33 - translucent sliding glass and lower gold trim

- Local v11. The speed view reuses 10 main and 6 trailing facets per dial in fixed SVG apertures. Two 640 ms pane transforms start 175 ms apart. Static gradients, no new timer or filter. Reduced motion disables slide. Gold notch 46 px, lower mode and propulsion labels, black OEM notch preserved.
- Updated VectorGT src/rails.js, src/vector.css, check.py, README, package and manifest, generated app.html and theme.xml, dev/check-ac-focus-themes.mjs and AI logs.
- npm run build, npm run check in VectorGT and npm run check in cluster-widgets passed. Playwright Normal, Sport, Eco, OEM, acceleration, regeneration and projection transition previews, ZIP CRC and git diff --check. No deployment or vehicle performance measurement. Verify physical bottom edge clearance, reflections and transitions on the car.

# VectorGT 1.0.32 - layered dials and local layout picker

- Local v11 only. 01 central speed, wider textured rails, dark scale bed, warm paired panes, gold sill and odometer. Home or idle Back opens Content/Layout, UP/DOWN and OK or 3 s select. Home again chooses Entorno within card 1. Native LEFT/RIGHT and real OEM/AC remain vehicle-owned. No HUD, compact layout or camera. Session-only Lateral suspends during projection, warnings and non-custom cards. No bridge edits.
- VectorGT index, src/{rails,footer,picker,vector-demo}.js, vector.css, README, check.py, theme.xml, package.json, G20/src/g20-menu.js optional integration, both generated bundles and VectorGT manifest, dev/check-ac-focus-themes.mjs, AI logs.
- npm run build and npm run check passed for both themes and npm run check passed at cluster-widgets. Updated stale initial Entorno and Power index assertions after failures. Chrome Playwright screenshots and additional projection roundtrip, warning and OEM checks passed. ZIP CRC and git diff --check passed. No OTA or hardware test. Next confirm physical HOME/BACK routing and OEM lamp clearance on vehicle. Local Haval skills absent, used project guides.

# VectorGT 1.0.31 - blue gradient, horizontal rims and black navigation notch

- Local v11 only. Preserved OEM / Custom / AC, bridge, masks and 1920x720 geometry. Replaced perspective rays with an indexed PNG. Sport custom card retains red, host wallpaper remains blue. Confirm contrast with real radar and lamps. BMW OS8 FAQ lists Map View and Route Preview as content. Compact map is a standalone concept only, verify native viewport and marker before implementation.
- Changed VectorGT bake-background.py, car-bg.png, src/rails.js, vector.css, vector-demo.js, navigation.css, index.html, theme.xml, package.json, check.py, README, generated Themes/v1.0/VectorGT bundle, dev/check-ac-focus-themes.mjs and AI logs.
- python bake-background.py, npm run build, npm run check (theme and cluster-widgets), Chrome Playwright captures, five standalone study views and package ZIP CRC passed. Initial multi-page preview retried using browser.new_context. Corrected Sport background specificity after visual inspection. Local Haval skills absent, used repository guides. No Android, vehicle or OTA test.

# VectorGT - Card 1 navigation feasibility

- Read-only runtime review on v11. Only .ai-context/HANDOFF.md and CHANGELOG-AI.md updated. Used git status, rg and Get-Content on ClusterCardNavigationPolicy, ServiceManager, InstrumentProjector2, THEME_GUIDE, ThemeBridgeImpl and g20-menu.js. Local haval-docs-handoff skill absent, consulted docs/operations/handoff-workflow.md. BMW OS8 FAQ verified, YouTube unavailable.
- Vehicle controls card changes (133). Forwarding horizontal presses risks OEM desync. Proposal only: keep Card 3 AC, prototype Card 1 categories via UP/DOWN and OK with optional camera. Confirm real HUD support separately. No build, hardware test or deployment. Next verify physical input order before considering any native interception.

# VectorGT 1.0.30 - menu closing sequence, Sport and TBT

- Local v11. Entorno opens first. Regular menu is lower, CSS transitions stagger the bars and retain the selected number and name in the bottom slot. Projected title stays on top. Trip and Trip B remain separate. TBT shoulders fade near the rims. Neutral host background, Sport reds, layered SVG highlights and a small needle shadow. Check the wallpaper, perceived brightness and transition smoothness in the car.
- VectorGT src/footer.js, rails.js, vector.css, vector-demo.js, index.html, bake-background.py, car-bg.png, check.py, README, package and manifest, G20/src/g20-menu.js, both generated bundles, catalog check and AI logs.
- python bake-background.py, npm run build and npm run check in G20 and VectorGT, cluster-widgets npm run check, Chrome Playwright dist/video130.py, ZIP CRC and git diff --check passed. Extended interrupt test left Trip B selected. Updated later test to verify persistence then toggle back to Trip, reran successfully. Local dist/VectorGT-130.webm and VectorGT-1.0.30.zip. No OTA or hardware test.

# VectorGT 1.0.29 - compact projected selector

- Local v11. Menu bars use the C rail geometry. With maps keep the selected numbered title and bars visible above the active card. Power is 01, UP reaches 09 Entorno, tires hidden only in VectorGT. Removed its car picker and bundled WebP copies. REGEN moved right by 17 px with 3 px bars. Check compact title and regen visibility on hardware.
- Changed VectorGT index.html, src/rails.js, footer.js, vector.css, vector-demo.js, check.py, build.mjs, theme.xml, package.json, README, dev/check-ac-focus-themes.mjs, G20/src/g20-menu.js opt-in and both generated packages, AI logs.
- npm run build and npm run check in G20 and VectorGT, cluster-widgets npm run check, Chrome Playwright dist/video129.py, ZIP CRC and git diff --check passed. First G20 check lacked hasAttribute in simulated DOM. Switched to explicit getAttribute and reran all. Local dist/VectorGT-129.webm and VectorGT-1.0.29.zip. No push or physical test.

# VectorGT 1.0.28 - numbered selector and regeneration setting

- Local v11. List follows right scale, four future rows dimmed and skipped, active number/title moves up. No compact variant. Red Sport palette, smoother gauge caps and thicker TBT rim. REGEN level uses existing telemetry, One-Pedal shown in blue. Verify readability on physical cluster. No device testing or OTA push.
- Changed VectorGT index.html, src/footer.js, rails.js, profiles.js, vector.css, check.py, README, package and theme manifest, G20/src/g20-menu.js optional selector, both generated bundles, catalog check and AI logs. No Android contract change.
- npm run build and npm run check in G20 (27 runtime cases) and VectorGT, cluster-widgets npm run check, git diff --check and zip CRC passed. Chrome Playwright previews Sport, Normal, projected Eco with TBT and warning lamps. Moved auxiliary power and limited overlay to clear gear. Local dist/VectorGT-128.webm and VectorGT-1.0.28.zip.

# VectorGT 1.0.27 - route rim, notch, RPM and wallpaper studies

- Local v11. TBT shoulders follow the sketch. Metal lips stop before mode labels, black notch is lower over native lanes. Power moves right with positive RPM or down on a map. Prior 1.0.26 wallpaper retained. Compare demo-only ?fundo=prisma, fluxo, matriz before choosing. Check on car.
- VectorGT index.html, src/navigation.css, rails.js, vector.css, vector-demo.js, check.py, README, theme.xml, package.json, catalog check, generated app.html and manifest, AI logs. No host changes.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, ZIP CRC. Playwright Chrome vector127.py (Eco, Sport, map, native, clock, RPM transitions) and vectorwalls.py (three themes with power and native lanes). Fixed preview input event leaking to shared slider handler and repeated cleanly. Local dist/VectorGT-127.webm and VectorGT-1.0.27.zip. No OTA or physical testing.

# VectorGT 1.0.26 - compact gear and dedicated wallpaper

- Local v11. Compact gear centred at x=1368 below known lamps and clear of the OEM right aperture. Normal retains its large in-dial gear. New 1920x720 static wallpaper and existing v1 native mask regions. The opaque menu backing reuses the image only within the previous 570x580 window. Entorno, maps, warnings and card 0 keep the window open. No Android, bridge or other theme changes.
- VectorGT bake-background.py, car-bg.png, build.mjs, theme.xml, package.json, check.py, README, index.html, src/vector.css and vector-demo.js, published folder app.html, theme.xml and car-bg.png, dev/check-ac-focus-themes.mjs and AI logs.
- python bake-background.py, npm run build and npm run check in VectorGT, cluster-widgets npm run check, Playwright Chrome previews (lamps, Eco, Sport, Normal, map, native card and Entorno), ZIP CRC and git diff --check passed. Verify on-car lamp placement, host masks and wallpaper behind actual lane graphics. No physical validation or OTA push.

# VectorGT 1.0.25 - Entorno, menu and guidance

- Added optional OEM centre view via G20/src/g20-menu.js and VectorGT index.html, retaining five visible pager slots. Only VectorGT opts in. UP from Power opens Entorno. Keep the active projection and warning priority. Validate OEM detections and margins on the physical panel. The browser shows simulated data.
- VectorGT src/vector.css, navigation.css, footer.js, check.py, README, package and manifest, dev/check-ac-focus-themes.mjs, generated G20 and VectorGT bundles. Centred smaller cards, asynchronous swatch highlights, compact right pager during guidance and separate lane tab. Eco EV leaf switches at 20/19.5 kWh per 100 km. No new telemetry or host contract.
- npm run build and npm run check passed in G20 (27 runtime cases) and VectorGT. cluster-widgets npm run check passed. Chrome Playwright previews with and without map, route and lane arrows, OEM, card switching and wrap. Corrected projected 75% tick clearance and graph footer. ZIP CRC passed, git diff --check clean. Local dist/VectorGT-125.webm and VectorGT-1.0.25.zip. Android validation and outstanding failures recorded below under 1.0.24.

# VectorGT 1.0.24 and Impulse theme ordering

- Local v11. App bounds 240,90 1440x540 on unchanged 1920x720. Android Auto uses vertical limits unless customized, stream crop stays host-owned. Validate navigation overlays in the vehicle, especially phone directions around the speed readout. The demo bitmap has its own labels. G20 full-screen default unchanged.
- Mirrored roof rises 20px, auxiliary reading avoids parking lamp. H6 or H6 GT at 74% in tyres only. Arrow keys show five wrapping page names for 2.6s, 230/360ms fade. Theme Manager ranks active first, known releases in repository recency order and trusted legacy Sports last. No publication dates from Contents API, maintain releaseOrder on new publications. Check on physical unit.
- Changed VectorGT src/rails.js, vector.css, vector-demo.js, footer.js, build.mjs, check.py, README.md, manifest, package and thumbnail, shared G20 controller/menu, both generated bundles, dev/check-ac-focus-themes.mjs, ThemeManager.kt, TelasScreen.kt, ThemeManagerCatalogTest.kt and AI logs. Local dist/VectorGT-124.webm, VectorGT-1.0.24.zip and app/build/outputs/apk/debug/app-debug.apk. No OTA. See CHANGELOG-AI.

# VectorGT 1.0.23 - softer map overlays

- VectorGT source src/vector.css, README.md, theme.xml, package.json, catalog check, built package and AI logs. Peak local mask 16% on both sides. Added text contrast for trip labels. Local only, verify on physical day maps.
- npm run build and npm run check in VectorGT, cluster-widgets npm run check, git diff --check, Chrome light and dark previews and zip CRC.

# VectorGT 1.0.22 - slower motion, wider map and interactive preview

- V11 local only. 840 ms sweep, 620 ms menu, 540 ms gear. Wider side fades with local contrast. Standalone route, mode and propulsion selectors moved to their own row. No Android edits. Check contrast on real projection.
- Updated VectorGT src/vector.css, rails.js, footer.js, vector-demo.js, README.md, check.py, theme.xml, package.json, dev/check-ac-focus-themes.mjs and Themes/v1.0/VectorGT plus logs.
- npm run build and npm run check in VectorGT, npm run check in cluster-widgets, git diff --check and ZIP CRC. Vite 127.0.0.1:1234 started locally (PID 53336). Chrome Playwright verified Theme Lab loads VectorGT and standalone map, day, route and mode controls at 1366x800. Local dist/VectorGT-122.webm and VectorGT-1.0.22.zip. No hardware or OTA test.

# VectorGT 1.0.21 - projection sweep, native lane clearance and directions

- Local v11 changes in cluster-widgets/source/v1.0/VectorGT (index.html, theme.xml, package.json, README.md, check.py, thumbnail.png, src/footer.js, rails.js, vector.css and new navigation.js/css), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No Android, bridge, telemetry or other theme changes. Built locally only.
- Map entry reveals the Android surface under a fading shade. On exit Android may already have removed the map, so restore the opaque panel immediately and animate the horizon and facets. Test timing and native vehicle clearance on hardware. Confirm theme TBT preference, lane guidance and long streets in the car. Custom menu still covers native centre by design.
- Preview and CRC-checked package in dist/VectorGT-121.webm and dist/VectorGT-1.0.21.zip. Commands and results in CHANGELOG-AI.

# VectorGT 1.0.20

- Compared eight cards with and without map and two day views. Verified unit alignment within half a pixel after strict equality failed. Local dist/comparativo.html and 1.0.20 zip checked. Next iteration per user: animate menu changes and moving readings, stagger mirrored facet opacity, test a centre reveal on projection changes and verify host timing for map exit. Preserve warnings and reduced motion.
- VectorGT source and package, dev/check-ac-focus-themes.mjs and AI logs. npm run build, npm run check (theme and cluster-widgets), Chrome preview, git diff --check. Commit and push to netseek/feature/new-screen-enhancements-v11. Check on hardware next.

# VectorGT 1.0.19

- Centre EV cue under Power and keep map and other cards clear using the odometer notch. Includes accumulated VectorGT updates since 1.0.1.
- VectorGT source and package, dev/check-ac-focus-themes.mjs and AI logs. npm run build, npm run check (theme and cluster-widgets), Chrome preview, git diff --check. Commit and push to netseek/feature/new-screen-enhancements-v11. Check on hardware next.

# VectorGT 1.0.18 - EV guidance and vertical unit alignment

- Added a leaf below 20 and amber lift pedal from 25 until below 23 kWh/100 km for EV only. Check readability and thresholds on hardware next. No Android changes or publication.
- Updated cluster-widgets/source/v1.0/VectorGT (src/footer.js, src/vector-demo.js, src/vector.css, index.html, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. Local dist/VectorGT-1.0.18.zip. Commands in CHANGELOG-AI.

# VectorGT 1.0.17 - 2026-12-20

- Mirrored ambient pulses and outline, independent telemetry halos and greener adaptive Eco. Card 0 and warnings hold ambient pulses steady until both wings return. Verify ESP and sign contrast on hardware next.
- Updated cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. Local dist/VectorGT-117.webm and VectorGT-1.0.17.zip. No Android changes or OTA. Commands in CHANGELOG-AI.

# VectorGT 1.0.16 — perceived width review

- Chrome confirmed mirrored inner paths and equal lower Sport bounds. Left ESP dimming, speed sign outline break and different telemetry create unequal light coverage. No theme edits. If balancing later, preserve foreground contrast.

# VectorGT 1.0.16 — 2026-12-20

- Stronger vertical and lateral fades on both insets. Normal gear, Sport EV percent with RPM, Eco instant kWh/100 km. Interpreted the ambiguous secondary Eco field as recovery kW pending user feedback. Check vehicle contrast, RPM and actual charging. Local dist/VectorGT-116.webm and VectorGT-1.0.16.zip.
- v11 cluster-widgets/source/v1.0/VectorGT (index.html, src/rails.js, src/footer.js, src/vector.css, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No G20 or Android edits. No publication. Commands in CHANGELOG-AI.

# VectorGT 1.0.15 — 2026-12-20

- Retained 1.0.14 geometry. A static alpha gradient follows each upper cap and softens both ends of the lower blade. Check brightness in daylight and WebView mask support on Display 3. Local dist/VectorGT-1.0.15.zip and crop-14.png / crop-15.png comparison.
- v11 cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No G20 or Android edits. Local only. Commands in CHANGELOG-AI.

# VectorGT 1.0.14 — 2026-12-20

- Inset edges follow the two outer tangents on both sides, retaining the centre-facing perspective. Glass continues behind ESP and the speed sign as requested. The left outline breaks at the sign and light rows under ESP use 45% opacity. Confirm actual foreground contrast on Display 3. Local dist/esp-114.png, VectorGT-114.webm and VectorGT-1.0.14.zip.
- v11 cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No G20 or Android edits. No publication. Commands in CHANGELOG-AI.

# VectorGT 1.0.13 — 2026-12-20

- Perspective on both upper and lower insets, mirrored across the cluster. The outer foot is 42.5 px closer to the dial and the inside edge leans farther toward the fold. Recheck physical ESP and speed clearance, especially with Sport active. See dist/VectorGT-113.webm and dist/VectorGT-1.0.13.zip.
- v11 cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No G20 or Android edits. Local only. Commands in CHANGELOG-AI.

# VectorGT 1.0.12 — 2026-12-20

- Replaced moving radial light with individual feathered facets and six levels of halo growth. Straightened the lower wall using the previous review preview, narrowing the foot by 40 px. Multiply for glass texture, screen for lights. Confirm contrast, ESP clearance and GPU cost on Display 3. See dist/VectorGT-112.webm and dist/VectorGT-1.0.12.zip.
- v11 cluster-widgets/source/v1.0/VectorGT (index.html, src/rails.js, src/vector.css, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs version and AI logs. No G20 or Android edits. Local only. Commands in CHANGELOG-AI.

# VectorGT 1.0.11 — visual review during testing

- Review only. No source, version or OTA changes. Temporary comparison in ignored VectorGT/dist/mask-review (before and revision HTML, CSS, JS and screenshots). The mirrored lower wall and overlapping dark gradients cause a round edge. The proposed straight tangent at offset 348 narrows each foot by 40 px. Confirm preferred width before adopting it. See CHANGELOG-AI.

# VectorGT 1.0.11 — 2026-12-20

- Independent CSS opacity pulses per upper and lower pane, randomized once on creation. Direction and additional lighting follow the existing left/right signals. Test dist/VectorGT-111.webm and dist/VectorGT-1.0.11.zip. Verify GPU load and motion comfort on Display 3 before release.
- v11 cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, check.py, package.json, theme.xml, README.md, thumbnail.png), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No G20 or Android changes. Local only. Commands in CHANGELOG-AI.

# VectorGT 1.0.10 — 2026-12-20

- Added menu and graph arrows and EV percentage with secondary kW readout. G20 scale references +140 and −50 kW, history remains in kW. Retains 1.0.9 inset work. No shared controller edits.
- v11 cluster-widgets/source/v1.0/VectorGT (index.html, src/rails.js, src/footer.js, src/vector.css, README.md, theme.xml, package.json, thumbnail.png, check.py), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. Local test package in dist/VectorGT-1.0.10.zip. No publication. Check physical visibility and scale reference with vehicle. See CHANGELOG-AI for tests.

# VectorGT 1.0.9 — 2026-12-20

- v11 only. Continuous CSS reflections and telemetry-driven highlights. Widened lower insets curve around ESP. Upper and lower glass use tapered walls and bevels. Sport blends electrical load and RPM for brightness. Eco turns green below 20 kWh/100 km at 10 km/h or faster. Normal retains independent speed and electrical response.
- cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, src/footer.js, check.py, README.md, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT package, dev/check-ac-focus-themes.mjs version and AI logs. No G20, native or contract changes. Local build only.
- See dist/VectorGT-109.webm. Verify OEM lamp clearance, brightness and frame pacing on Display 3. Battery power can include charging from the engine. 34 usable kWh and 170 km are the user's reference, not a measured battery capacity. See CHANGELOG-AI for commands.

# VectorGT 1.0.8 — 2026-12-20

- v11 only. Independent speed and battery highlights with mode-specific transitions. Files under cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, check.py, README.md, package.json, theme.xml), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs version and AI logs. Local build only. No bridge, layout or G20 edits.
- Check low speed quantization, engine charging, visibility and frame pacing on Display 3. See dist/VectorGT-108.webm and CHANGELOG-AI. Rerun shared checks once the separate G20 source and OTA manifest agree.

# VectorGT — inner reflections review

VectorGT inner panels reviewed. No theme changes. BMW describes layout-specific reflections but a calibrated function for the i4 M50 inner bands remains unconfirmed. Existing hardware checks below still apply.

# VectorGT 1.0.7 — 2026-12-20

- v11 only. Fuel and battery now pair percentage with remaining km along each outer bar. The C clears estimated lamp zones. Custom centre cards have an opaque backing outside projection, native card and warnings.
- cluster-widgets/source/v1.0/VectorGT (src/rails.js, src/vector.css, README.md, check.py, package.json, theme.xml, thumbnail.png), Themes/v1.0/VectorGT package, dev/check-ac-focus-themes.mjs version and both AI logs. No Android or G20 edits. Local build only.
- Verify amber lamp, TPMS, right indicators, central backing and readability at the wheel on Display 3. Photo coordinates are estimates. See CHANGELOG-AI for commands and tests.

# VectorGT 1.0.6 — 2026-12-20

- The lower frame connects at a central notch. Drive and propulsion now flank the odometer. When disabled in the new theme setting, disabled via the existing enableOdometer signal or missing, the clock moves into the notch. Card 0 still keeps the right outline. Warnings clip the new extension at the existing cover.
- v11 only. cluster-widgets/source/v1.0/VectorGT (index, new src/footer.js, rails, CSS, demo, manifest, package version, check.py, thumbnail, README), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. No G20 or Android edits. Keep all pending theme files. No publish.
- Check driver eye position, real warning cards, legibility behind the steering wheel and saved Hodômetro on the vehicle. Commands in CHANGELOG-AI. Demo video in dist/VectorGT-106.webm.

# VectorGT 1.0.5 — 2026-12-20

- v11 local only. Wider C-shaped outer scales, rounded bends, parallel layered inner panels with distinct Normal/Sport/Eco shapes. Fuel and EV bars follow the lower outside edges. No host, G20 or contract changes.
- Card 0 uses the G20 aperture with VectorGT radii (185,196) over the simulated OEM ring. The metal rim, narrow lip, gear, power digits and EV bar remain. Warning state gives the OEM area back. Confirm real native diagram clearance and any larger OEM card variants on Display 3.
- Files in cluster-widgets/source/v1.0/VectorGT (index, rails.js, vector.css, README, test, versions and thumbnail), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. Preserve earlier pending changes including the font and demo. Commands in CHANGELOG-AI. Local previews in VectorGT/dist.

# VectorGT 1.0.4 — 2026-12-20

- Local v11 update. Mode-specific gauge inserts and subtle acceleration/charge highlights. Existing calibrated speed and battery power only. Negative kW in motion may also be engine charging. No G20 or bridge edits. Not published.
- Files in cluster-widgets/source/v1.0/VectorGT (index.html, src/rails.js, src/vector.css, new src/vector-demo.js, build.mjs, versions, thumbnail, check.py, README), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs. Preserve local Plex WOFF2. Preview under dist/VectorGT-104.webm.
- Next verify charge vs regen, sunlight contrast, Android WebView compositing and frame pacing on Display 3 with maps and warnings. Commands and timing in CHANGELOG-AI.

# VectorGT 1.0.3 — 2026-12-20

- Removed the centre vehicle at the owner's request. Reworked the scale, rim, facets and static amber reflections using the supplied i4 M50 photo. The amber blades are visual accents. Their role on the BMW is unconfirmed. They disappear in reduced view and during projection.
- Updated cluster-widgets/source/v1.0/VectorGT (index, rails.js, vector.css, check.py, README, thumbnail and versions), Themes/v1.0/VectorGT and dev/check-ac-focus-themes.mjs. Keep the local font and build changes from 1.0.2. No Android, bridge, projection or contract changes.
- v11 worktree only, no publication. Verify sunlight contrast, OEM foreground positions, map, native warnings and frame pacing in the car. See CHANGELOG-AI for commands.

# VectorGT 1.0.2 — 2026-12-20

- Refined the gauges from the supplied i4 M50 photo in the v11 worktree. The concurrent G20 commit 3d3d77c6 captured an interim 1.0.1 build. Use the 1.0.2 source and package together. Final changes local only.
- Files under cluster-widgets/source/v1.0/VectorGT (HTML, CSS, rails, Plex WOFF2, build, version, thumbnail, Chrome test and README), Themes/v1.0/VectorGT, dev/check-ac-focus-themes.mjs and AI logs.
- The centre menu moves right for projection. The OEM card and warnings suppress the right scale. The car drawing is decorative. Contract, bridge and resolution unchanged.
- Next verify real foreground clearance, longest host navigation card, day maps, warning transitions and WebView performance in the car. Commands and checks in CHANGELOG-AI.

# Voice-adapter binder fetched again (windows, sunroof, curtain) — 2026-12-21

- Owner approved the fix from the investigation below (third pass). Files: `ServiceManager.java` (own hunks only; the cluster-probe hunks in the same file belong to another session), new `VoiceAdapterBinderPolicy.kt` + test, `docs/architecture/android-flow.md`.
- Not changed: the power-off trigger (still `car.dms.work_state` -> 0) and the lock trigger. The new events show at the next power-offs whether the DMS trigger ever has a change to report (`power_off_dms_state`) and why a lock did nothing (`lock_trigger_refused`, `window_close_*`).
- Risk: with `IDvr` absent on a car, AVM-on-stop speed events cost one pool lookup every 2 s while stopped (logged only on change).
- Not installed: another session was installing on the car at 20:25-20:28. Next, on the car: cold boots, then `grep -E "voice_adapter_binders|window_close|lock_trigger_refused|power_off_dms_state"` in cluster-diagnostics; a power-off and a lock with a window open.
- Tests: see `CHANGELOG-AI.md`.

# CarPlay map on the cluster "reconnecting" with Waze — investigation, 2026-12-20

Investigation 12-20; the fix was approved and done on 12-21 (last three points). Nothing installed.
Evidence: car log `cluster-events-20261220.log` (and 12-19), pulled 22:46; `dumpsys dropbox` (no CarPlay or Impulse entry in the window; the 15:36 crash is the known boot-time one).

- What restarts is the **map** stream (`carplay_cluster_video`), not Waze's turn card. The card decoder started once (15:44:03), stayed `shown` until the trip ended at 15:57:44, and received no new config.
- Trip 15:37-15:58: map wanted 15:44:00 -> 15:57:49 without a single change (no demand flapping), socket never closed, no `decoder_failed`, no session drop, no app restart. Inside it: 43 configs from the phone, 43 decoder restarts, and the map went blank 29 times: 15:44:05, :17, :28, :32, :52, :56, :59; 15:45:11, :17, :21, :24, :27, :37, :58; 15:46:08; 15:49:50, :52; 15:50:05, :15, :36, :38, :41; 15:51:15, :17, :25, :27, :55; 15:52:02, 15:52:59. Each lasts about 1 s (median 1.05 s, the longest 12.5 s, 210 s in all today). Quiet 15:46-15:49 and 15:53-15:57.
- Whole day: 235 map configs over 5 trips (11:26-12:19 the same). On 12-19: 19.
- Cause, from code: `CarPlayClusterVideoHost.onConfig` restarts the decoder whenever the phone's avcC is not byte-identical (`Config.sameAs`); the helper already forwards only a changed avcC. The phone does change it mid-stream: on 11-30 the avcC level moved with load (0x2a, 0x29, 0x28), each a decoder restart (`docs/architecture/carplay-early-mount-cluster.md`, Stage 3). Restarts come in chains of 2-4 within 1-2 s: each new decoder asks for a key frame, and the next key frame comes with yet another avcC.
- Not proven: that today's changes are level only. The durable log keeps only width/height; the helper logs the first 10 avcCs to logcat only (gone).
- Proposed fix, for the owner to approve (map decoder on D3 only; no Activity, Surface, focus or handoff change, so the regression contract is untouched):
  1. Durable: add to the `config` event the SPS profile/constraint/level bytes, SPS/PPS sizes and a short hash, plus `restart=true/false`.
  2. A setup that differs only in the SPS level byte (same size, profile, everything else) does not restart the decoder: start the codec with the level raised to the highest one, so lower levels decode on the same codec.
  3. Any other change still restarts, as today.
- Test: one Waze drive; expect few or no `live=false` in the trip, and the new fields show what changed.
- 2026-12-21, owner approved; done on v10: points 1-3 as proposed. `Config.decoderSps` gives the decoder (D3 map and the hub widget's) the level raised to 0x2a; `Config.keepsDecoderOf` keeps it on a level-only change up to that level; the reader logs `action=start|restart|keep|same|invalid` with profile, constraints, level, SPS/PPS sizes and hash. The turn card decoder is unchanged.
- Risk: if the phone also changed another SPS field with the level, it still restarts (log shows it). A decoder that rejects level 4.2 for a lower-level stream is not expected on this SoC, not proven: watch for `decoder_failed`.
- Not installed (other sessions are testing builds). Next: install with the owner's OK, one Waze drive, then `grep "kind=config"` in that day's log: expect `action=keep` and almost no `live=false`.

Commands: `adb pull` of cluster-diagnostics, `dumpsys dropbox`, `logcat -d`; `:app:testDebugUnitTest --tests *CarPlayClusterStreamProtocolTest*` (11 pass), `:app:assembleDebug` OK.

# Windows not closing at power-off; curtain not opening after 18:00 — investigation, 2026-12-20

Investigation only: no code changed, nothing installed. Fixes below wait for the owner's approval.
Evidence: car logs `cluster-events-20261218/19/20.log`, prefs, live logcat.

## Curtain, today 18:13: stopped by the temperature limit

- `sunroof_curtain_check now=18:13 timeInRange=true` -> `sunroof_curtain_skip reason=temp_above_max outsideTemp=37.5 maxTemp=28.0`. Time window, trigger (`driving_ready_event`) and `hasRun` were all fine.
- It never tried again: `evaluateCurtainSchedule` sets `curtainOpenActedThisWindow = true` before the temperature is checked. The timer runs at 18:28 and 18:43 logged only `curtain_schedule_next`, without reading the temperature.
- 22:18, 22:24, 22:30, 22:35 (new processes): 28.5 against 28.0, skipped too. Same on 12-18 08:48.
- Not proven: that 37.5 came from a sensor heated while parked (car off since 16:20). No later reading exists for that drive, so a retry at 18:28 might also have been refused.
- Proposed: mark the window as done only when the open command is sent without error; until then re-check at each 15 min timer run. Separately, the owner decides whether 28 °C is right for the evening (the setting also has "Desabilitada").

## Windows: "ao desligar" listens to the wrong signal, and the car binder can be missing

1. Trigger. `CLOSE_WINDOW_ON_POWER_OFF` (and the sunroof one) runs on an event `car.dms.work_state == 0` (driver-monitor camera), not on ignition. On the owner's car it was already 0 with the car on (12-20 22:38 and 22:40, and 12-03 23:40; `driving_ready_state=1`, `engine_state=11`), so there is no change to 0 left to report at power-off. `car.frs_setting.distraction_detection_enable` was 0 as well.
   - Not proven: that turning distraction detection off is what keeps it at 0, or how it behaves on a drive. If so, Impulse's own "disable monitoring" option would stop this automation. No power-off was captured live.
   - The owner also has "ao trancar" on, which would hide the problem. That path ran on 11 lock events in the 3 days.
2. Binder. `vehicle` (IVehicle, voice adapter) is fetched once in `initializeServices`; if missing, init goes on and nothing fetches it again. Proven on 12-19 07:55: `sunroof_curtain_actuate_error ... IVehicle ... null object reference`. In that session neither the power-off at 08:11 nor the lock at 08:14 could close anything. `closeAllWindow` only writes the error to logcat.
   - Likely a boot race, not proven: on 12-20 22:17 the voice adapter process started at 14.2 s and Impulse finished init at 20.1 s. Frequency unknown: only two sessions logged a use of the binder, and one had it null.
3. Lock after the head unit is off. Logs stop about 3-6 min after most power-offs; a later lock is not seen. On 12-19 13:25 and 12-20 12:17 there was no lock action before the log ended (not locked, or a guard refused it: guards only write to logcat).
- Same trigger and binder code in `bobaoapae/preview` (c93373e9) and `master`: not fixed anywhere.
- Proposed: (a) trigger on `driving_ready_state` going on -> off, re-read about 3 s later (12-19 08:11 shows off -> on within 11 s); this event did arrive before all 11 locks (`carPoweredOff=true`); (b) fetch `vehicle` again when null or dead, for windows, sunroof and curtain; (c) read the window state a few seconds later, retry once; one window failing must not skip the others; (d) durable events `window_close_request` (trigger, ready, lock, dms, binder, status before), `window_close_result` (status after) and `window_close_skip` (reason).
- Risk to accept: (a) closes the windows at every power-off, also with people still inside.
- Test on the car: only "ao desligar" on, a window open, power off without locking; then only "ao trancar"; then a cold boot with the binder forced to null.

## Second pass, 2026-12-21 (car off, offline evidence only)

- History: the DMS trigger dates from the first commit (dd39eb27, 2025-07-31). No commit or doc measured it. `docs/features.md` only states "motor desligado (DMS state = 0)". Bluetooth and hotspot "ao desligar" (606a3b7f) use `driving_ready_state` instead.
- OEM: in `BeanAdapterService.vdex`, `getWorkState car.dms.work_state: dmsType = ` sits in the driver-monitoring wrapper (`DMSInfoWrapper`, `mDmsType`), next to `get/setDistractionDetectionEnable`, fatigue and face detection. It is the camera module's state, not an ignition signal. What its values mean is still to confirm: decompiling needs a tool not on this PC (jadx/vdexExtractor), and the IVC and voice-adapter APKs are not in `apks/beantech`.
- Recordings: the only `dms.work_state` values on this PC are 0, all with the car on (12-03 23:40, 12-20 22:38, 22:40). There is no recording of it at 1, or across a drive or a power-off.
- Binder: no durable trace of any other `vehicle`/`dvr`/`vehicleModel` use, so how often it is null stays unknown (1 of the 2 sessions that logged a use).
- Curtain temperature: only 9 readings in 3 days (curtain traces plus one theme console line). Whether 37.5 was a heat-soaked sensor cannot be settled from logs.
- Open questions for the trigger fix: the window-close option should probably wait until the driver has left (door opened and closed, as users describe it) rather than fire on the ignition alone. `car.basic.door_status` ({0,0,0,0,0,0} when shut) is already subscribed.
- Proposed next step, before any fix: a local-only (uncommitted) durable trace of `dms.work_state`, `distraction_detection_enable`, `driving_ready_state`, `engine_state`, `door_status`, `door_lock_status`, `window_status`, `outside_temp`, and each `closeAllWindow` result (binder null / exception / status). A few days of normal use answer all three questions. Faster alternative: owner at the car, with the DMS off and then on: ignition on, a short drive, park, power off, open and close the door, lock; adb logcat on H6Viewer `CarSignal`.

## Third pass, 2026-12-21: "worked in 63, broke later" — the binder regression

- Releases 63 to 85: `initializeServices` returned false when `VoiceAdapterService` was not alive yet, and `ForegroundService` called `restart()` until it was. Impulse never ran without the `vehicle` (IVehicle) binder.
- From release 89 (stable, 2026-10-06) on, and on v10: commit 691c5f4d ("Stabilize CarPlay baseline and Shizuku autostart") changed this to "continuing without vehicle/dvr/model binder pool". The binder is never fetched again for that boot. Windows, sunroof and curtain all use `vehicle`, so all three silently do nothing until the next boot.
- That matches bobaoapae issue #138 (releases 80-89): closing windows on mirror fold or power-off, closing sunroof/curtain and opening the sunroof on start "work only right after install, then stop". Release 63 is fine. After an install the app starts with the car already up. After a reboot it starts early and can win the race against the voice adapter. Seen on the owner's car on 12-19 07:55 (null for the whole session).
- Since d016fd5d (12-06, v10 only) Impulse starts at system ready, earlier still, which should make the race more frequent. Not measured.
- Fold mirror -> lock (130a3da1, 2026-08-28, in release 89): not the main cause. Both triggers end in the same `closeAllWindow()` on the same binder. Differences that can matter on other models: lock requires a live `driving_ready_state` of 0/-1 and a readable speed <= 0; mirror fold only checked speed and P. `door_lock_status` 1 = locked was measured on one car only. On the owner's HEV the lock path passed its guards 11/11 (BT shutdown events). Nothing recorded from a PHEV.
- Proposed fix (needs approval): fetch the voice-adapter binders again when null or dead, right before each use (windows, sunroof, curtain, doors, AVM, car info), with a durable event when it is missing or recovered. That restores the pre-89 guarantee without restarting the whole init. Separately, a durable event when the lock or DMS trigger refuses to act, so a PHEV report can be read.

Commands: `adb pull` of cluster-diagnostics, `run-as cat` of prefs, `logcat`, `dumpsys dropbox` (only `ts.car.diag` crashes readable; older entries lost). Tests: none, no code changed.

# Key alert in dealer mode; CarPlay map widget — 2026-12-19

- Owner decided both points left from the PR #178 review. No theme, bridge or contract change; the CarPlay map on D3, its Activity and the handoff are untouched.
- Key alert: its preference is now `KEY_WARNING_ENABLED` (same stored name, `key_warning_enabled`) and is in Modo Concessionária's off-list, so it stops on enter, at boot in the mode, and comes back on exit with the user's choice.
- CarPlay widget: `CarPlayHubMapPolicy` (new). Its decoder stops while the main screen is off (`MainScreenGate`) and returns with it. It also re-checks when Android Auto links or unlinks (`AndroidAutoClusterController.addSessionListener`), so with two phones and no route the map comes back when Android Auto leaves.
- Files: `StealthModeManager.kt`, `SharedPreferencesKeys.kt`, `KeyWarningAlert.kt`, `BasicSettingsScreen.kt`, `CarPlayHubMap.kt`, `CarPlayHubMapPolicy.kt`, `CarPlayClusterController.kt`, `AndroidAutoClusterController.kt`.
- Risk: the widget's map may take a few seconds to return after the screen comes on (new decoder, key frame, 3 s retry limit). The listener wiring has no automatic test.
- Next, on the car: MAPA widget with CarPlay, screen off then on; two phones without a route, disconnect Android Auto; enter and leave the mode with the key alert on.

# VectorGT 1.0.0 — 2026-12-19

- New standalone OTA package and source under cluster-widgets/{Themes,source}/v1.0/VectorGT. See source README for controls and dependencies. No Android or existing theme edits.
- Source depends on the existing untracked G20 work, including the shared runtime generator. Keep G20 available for rebuilds. Both themes use the same menu and controller, with independent settings. No release or push.
- Next verify real OEM warning/card 0 clearance, READY/ESP/sign alignment, map and host guidance, battery power sign, menu writes, A/C and WebView frame pacing on hardware. Only simulated data so far.
- Commands, changed Lab files and validation in CHANGELOG-AI below the VectorGT heading.

# New cluster theme G20 1.0.0 — 2026-12-19

- Owner asked for one theme to replace Sport Colors and Sport Colors Leve. On branch `feature/new-screen-enhancements-v11` (from v10 `d7c70bba`) with VectorGT, which needs G20's files; v10 has neither. Worktree: `../haval-app-tool-multimidia-v11`. Not published, not seen on the car.
- Source `cluster-widgets/source/v1.0/G20` (README there), package `cluster-widgets/Themes/v1.0/G20`. No app code, bridge or contract change.
- Full-panel map, visible inside the dials too, black only outside their curve (to check on the car: READY and ESP over a light day map). Seen on the car on 2026-12-20; then changed from its photos, not seen there since: colours aligned to the curve, power and its scale in %, kW in the dial's band (setting g20PowerKw), seven rpm bars while the engine runs, card 0 frame made of the dial's own lines and two diagonals, page names that open from a line under the title, map faded at the top, power digits as the speed's twin, fuel/battery symbols clear of the Auto Hold lamp. large gear in the middle that travels, animated, to a small place below G20's own turn-by-turn card (owner="theme", so no phone picture for Waze on CarPlay), clock and mode beside the dials, odometer at the foot, driven wheels beside the ESP lamp (thin lines), tyre page with the H6 or H6 GT from above (setting g20Car, by hand: `car.basic.configure_code` is not open to themes) and each pressure tied to its tyre, no dark box during warnings; dials traced from a photo of the real cluster (a straight-edged version was rejected by the owner); menu inside the right dial, its rows cut to the dial's curve; colour is a theme setting (`g20Color`); speed limit sign only in the browser demo.
- Theme Lab: `apex-gt-simulator.js` now serves ApexGT and G20 through profiles. Page Up/Down (cards) does nothing there for either theme, as before for ApexGT.
- No Mídia page: the host sends no `app.media.*`.
- Risks, only the car can tell: smoothness on the Android 9 WebView, the OEM graphics hidden by the top and bottom black strips, READY/sign/ESP positions, the map under the fades.
- Gauges have an inner shadow (static SVG over the fills, needles in their own layer above it). Aparência previews a colour while moving; OK saves and closes, BACK or a card change restores the saved one.
- VectorGT loads G20's `g20-menu.js`, `g20.js` and `g20.css`: the curve and the preview are optional there (no `menuItem` / `colors.preview`: straight rows, plain selection). After changing those files, rebuild and check VectorGT too. Its package was rebuilt on v11 and passed its check.
- Wallpaper `car-bg.png` plus `<nativeMasks>`: Impulse covers the car's clock, fuel and battery with it, no black bars. Nothing at the top now: clock, gear and mode over the odometer, temperature and drive type in the foot of the dials (steering wheel; `docs/architecture/display-system.md`). Not seen on the car. On card 0 the right dial keeps its white edge and dissolves around a round opening over the car's ring; rpm and kW move to its left. During warnings nothing dark is drawn from x 1402 on (same limit as Minimalist). To check on the car: the ring's place (from one photo), what warnings cover, and the map edge between x 1402 and 1498 during a warning.
- New settings (README): odometer, temperature (EXT/INT), regeneration bars, driven wheels (`haval.power.flow`, existing key). To check on the car: whether the car draws its own vehicle or lanes under the gear at 914..1006 x 590..670.
- To try it: the demo has a test panel (README, "Test").
- Next: try it on the car (Android Auto and CarPlay maps, warnings, every menu write, A/C), then publish to the release branch. Retire the two Sport themes only in a later release: removing them before G20 is on disk drops their users to Default.
- `check-ac-focus-themes.mjs` fails on a CRLF checkout, also on the committed version; it passes on an LF copy.
- Run: see `CHANGELOG-AI.md`.

# Plan: one BMW-style theme instead of the two Sport ones — 2026-12-19

- Investigation that led to G20 (entry above). Not committed.
- SportRed and SportRedLite are the same 0.16.44 bundle; Leve only adds 47 lines that remove effects. Only their "Analógico V2" mode is the BMW cockpit, and its menu is the base theme's circle drawn over the right gauge.
- Plan, menu proposal and owner decisions: `docs/handoff/PLAN-BMW-THEME-MERGE-2026-12-19.md` (renders in `docs/handoff/bmw-theme/`).
- Risk: removing the old packages before the new theme is installed puts their users on Default at the next start.
- Next: ask Marcelo Pessoa for the original source.
- Run: bundle diff and headless Chrome renders. Not tested on the car.

# PR #178 review: the four smaller items — 2026-12-19

- Owner asked for them after the entry below. Branch `fix/v10-review-minor-items`, for v10. Minimalist 1.0.18, ApexGT 1.0.23. No bridge or contract change.
- Minimalist, radar: "Ocultar" and "Compacto" hide only the card's guidance, so the speed camera alert shows over the camera. The compact line gives way to it; with the host's card the theme now also subscribes to `app.navigation.radar`, only once "Compacto" is in use.
- Minimalist, map: a camera with no picture for 10 s (`createCameraWatch`; "starting" counts too) no longer blocks or covers the map. It is still asked for, and takes the map's place again when live. `ClusterCameraHost` hides its view when a live picture stops, so a frozen frame is not left over the map.
- ApexGT: the speed graph (value and bars) uses the dial's `shownSpeed`.
- Max A/C: a climate choice made since the app started holds back only the 20 s start-up check (`max_ac_skip`, reason `user_choice`). Changes on the car's own controls count when one valid value replaces another; the fan does not count with AUTO on. A driver profile that restores a temperature at boot would look the same and skip that one check. The next ignition is not affected.
- Bottom bar: a cluster map shown before `BottomBarService` is up waits in `ClusterServiceStartLatch`, starts when the bar is ready, and is dropped if the trip ends first.
- Tests: see `CHANGELOG-AI.md`. The wiring (SurfaceView, ServiceManager events, the bar's start) has no automatic test.
- Next, on the car: pinned camera over the map near a speed camera; change the A/C in the first 20 s of a hot start with Max A/C on; "Iniciar serviço na projeção no cluster" right after a cold boot with a route running.
- The two points left (CarPlay widget, key alert in dealer mode) are in the entry "Key alert in dealer mode; CarPlay map widget".

# PR #178 review: four fixes — 2026-12-19

- Source: another developer's review of PR #178 at `0dfebe8f`, checked against the code. The owner asked for its four main fronts (A-D). Branch `fix/v10-review-speed-camera-map`, for v10.
- A, speed: `SpeedSelection` ignores the SDK for the cross-check once it has been silent for 2 s and the gauge moved after its last value. A gauge stuck while the SDK moved is still rejected. With both sources dead the last number stays, as before.
- B, 360° view: the root helper repeated its write after ~1.6 s without looking at the gear. R or a closed screen now creates a cancel file that it checks before each write. See `docs/avm-camera-commands.md`.
- C, camera: watchdog for a stream with no frames, frame arrays given back after an interruption, and the hub asks again when Shizuku comes up (`ImpulseStreams.onShizukuReady`).
- D, Android Auto: with the MAPA widget already streaming, a route starting got no new LIVE, so D3 stayed without the map and without retries. D3 now takes over the running stream (`aa_cluster_state`, reason `d3_adopted_*`). When the route ends with the widget open, D3 also gives up its "map shown" flag.
- Tests: pure logic only (see `CHANGELOG-AI.md`). The wiring (telnet, Shizuku, Android Auto Service, GL) is not covered by them.
- Next, on the car: MAPA widget open, then start and end a route; wheel-button view, then R at once (parked, foot on the brake; `camera_view` should log `cancelled=true`); Launcher camera widget right after a cold boot; normal speed at 60/100.
- The smaller items are in the entry above.

# ApexGT navigation card position; two stale CI tests — 2026-12-18

- Draft PR v10 -> `bobaoapae/preview`: #178. Its images live on the fork branch `pr-assets/v10-preview`; keep that branch.
- Owner approved fixing three points found while preparing it. Branch `fix/v10-apexgt-card-and-ci-tests`, for v10.
- Card: since 2026-12-04 every theme had it at y = 80, over ApexGT's drive mode ("NORMAL"). The default Topo position now uses the theme's `<TurnByTurn x/y>` again (ApexGT 130; Default and Minimalist 80). No theme, bridge or contract change. See `docs/architecture/tbt-host-card.md` §4.1, §11.
- `check-cluster-visibility.mjs`: the Minimalist sandbox also loads `getBarInsets`.
- Virtual cluster regression: new `MainScreenGate` fake, plus a check that each engine state reaches it once.
- On Windows, run these two checks on an LF checkout with JDK 17: with CRLF files `check-ac-focus-themes` fails ("live telemetry subscription"), and JDK 11 stops the Java one.
- Risk: a third-party theme with `owner="host"` and its own `x`/`y` now places the card there (clamped to the safe area).
- Tests: see `CHANGELOG-AI.md`. Next: CI on PR #178; on the car, the card on ApexGT over the map.

# Tank size change did not reach an open cluster — 2026-12-18

- Bug (from PR #29, kept in #32): `prefsListener` in `InstrumentProjector2.kt` handled the two tank keys inside a block whose key list did not include them. A new size (manual, or a model recognised late) only showed after the theme reloaded.
- Fix: both keys added to the list. New `ClusterPreferenceListenerTest` checks that every key handled in the block is listed. Branch `fix/v10-tank-size-live-update`, for v10.
- Seen on a temporary emulator (patched `simulator` build, fake car and FDBus data): Default 48 -> 44 L live; ApexGT and Minimalist 44 L at 55; speed 100 on the fallback, 97 from FDBus, 100 again when it goes; key alert on display 0 only, nothing in the three themes.
- Not tried on the car. The project's own `simulator` build cannot show the cluster: it never sends the EV/drive mode values (`NumberFormatException` in `MainMenu`).
- Owner: the key alert (PR #31) stays as it is, on display 0 only; legacy themes are no longer used (PRs #29-#32 did not change them).
- Owner: keep the manual tank size setting (PR #29) for now. Automatic detection has no 61 L (HEV2 MY26), and no confirmed code for the HEV2 Flex (55 L).
- For the owner to try: AVD `Impulse_v10_teste` (patched simulator build, fixed fake data).
- Tests: see `CHANGELOG-AI.md`.

# Tank size sent to the themes (`fuelTankLiters`) — 2026-12-18

- Owner: the themes get a tank size variable set by the backend, default 60 L, 55 L where it applies.
- App: `control('fuelTankLiters', …)` in the page-load snapshot and when the model or the manual value changes. An unrecognised model is now 60 L (was 55); known codes keep their size in `FuelTankPolicy`.
- Themes: litres = `fuelPercent` × `fuelTankLiters`, the same sum as the dashboard card. Default 1.4.55, Minimalist 1.0.17 (info screen), ApexGT 1.0.22. ApexGT's build also picked up the shared text-only turn card fix that was already in v10.
- Removed: PR #29's `fuelVolumeLiters` and the HEV2 curve from ClusterService message 113 (`clusterFuel113`). Trade-off: the HEV2 no longer uses those measured points, so cluster and dashboard agree but follow the percentage.
- Contract: additive `control()` key, no version change. Older themes keep 55 L until updated; Minimalist and ApexGT reach cars only from `bobaoapae/preview`.
- Files: `FuelTankPolicy.kt` + test, `FuelTankSettings.kt`, `InstrumentProjector2.kt`, `ServiceManager.java`, `ClusterMsgData.java`, `BottomBarUI.kt`, `DashboardCardLayout.kt` + test, the three themes, `THEME_GUIDE.md`, `themes-contract-v1.md`, version pins in `check-ac-focus-themes.mjs` and `check-package.mjs`.
- Tests: see `CHANGELOG-AI.md`. Next, on the car: same litres on cluster and dashboard in the three themes; change the manual value with the cluster open.

# One speed source; "Ajuste de velocidade" removed — 2026-12-18

- PRs #29, #30 and #31 are merged into v10 on GitHub (23063d555). Branch `feature/v10-single-speed-source` is this change and the tank size one on top. Not installed.
- Owner: the new FDBus speed replaces the old formula everywhere, in the backend, and the adjustment setting goes away.
- `VehicleSpeed` feeds the cluster, themes, HUD arcs, radar (diagnostics path too) and the dashboard card. Moving/parked checks and trip distance still use the SDK speed.
- v1.0 themes keep their formula; the bridge sends `ClusterSpeedPolicy.themeInput`. See `docs/architecture/themes-contract-v1.md`. The theme edit from PR #30 (`selectedVehicleSpeed`) was dropped.
- `SpeedSelection` cross-check: the allowed gap now grows 3 % with speed. With the owner's HUD reading (100 at a real 94) the original limits dropped a healthy signal.
- Tests: see `CHANGELOG-AI.md`. `check-cluster-visibility` already fails on v10 (`getBarInsets`, stale test) and will turn the preview PR red.
- Fallback (PR author, via the owner): FDBus can take a while to deliver in rare cases, so the old 1.07 formula (`ClusterSpeedPolicy.displayed`, without the adjustment) covers a missing or late signal. It replaces PR #30's `raw * 1.03 + 1.8` estimate, in the cross-check too.
- Risk: on PR #30's HEV2 the fallback may read up to about 2 km/h over the gauge near 100.
- Next, on the car: compare cluster, HUD and dashboard at 60/100/120; start without FDBus; a radar over the limit; the three v1.0 themes.

# Minimalist camera: Mostrar reduced to two options; guide lines retry — 2026-12-18

- Owner: the side camera sometimes stayed up without "Sempre"; keep it simple. Minimalist 1.0.16: Mostrar = Neste menu (default) / Sempre; the whole row is greyed out and skipped when the camera is not centred (Sempre is centred-only; OK did nothing on the right, owner 2026-12-18). Em curvas / Ponto cego / Ambos removed with `cameraTriggers.js`; a saved old value falls back to Neste menu. Bridge and contract unchanged (the turn light / steering keys stay in the app for other themes).
- Guide lines late in R: see `docs/architecture/camera-vision.md` (2026-12-18). The write tool repeats the write; failed writes retry after 1 s x3; log gains `tries` / `sinceWantedMs`.
- Tests: `check-minimalist-camera.mjs`, `CameraGuideLinesTest`, `CameraViewTest`, `CompatTranslationLayerTest`, `:app:assembleDebug` OK. Theme built to `Themes/v1.0/minimalist`. Installed on the car 2026-12-18 (app 09:31, theme 09:42, in P); the owner tested it and asked for the push.
- Next: read `camera_guide_lines` `sinceWantedMs` after real reverse manoeuvres (not yet read: nothing driven in R since the install).

# Side camera stayed up during the fuel-door popup — 2026-12-14

- Cause: `alarm_his_info_list` is only pushed on a change, so the first 063 after an app start was taken as the baseline and raised no INFO (car, 18:26:53).
- Fix: `seedAlarmListForRefuel()` in `InstrumentProjector2.kt` reads the list before the car changes it.
- Tests: `RefuelReadyAlertTest` OK in a clean copy (HEAD + this edit). Not tried on the car by this session.
- Next: check on the car after a head-unit restart (063 stays in the list until then). The warning-visibility session is putting the edit in its own car build.

# Warning badge follows the car's own card — 2026-12-14

- On the car since 18:43 (P): same code as df492bbb (CarPlay turn card and `seedAlarmListForRefuel` included) + this change. Committed on v10.
- Files: `projectors/CarWarningCard.kt` + test (new), `RefuelReadyAlert.kt` + test, `ServiceManager.java`, `ServiceManagerEventType.java`, `InstrumentProjector2.kt` (event, recompute, clear re-check, `carCard` log field, `watchCarCardForRefuel`). Doc: `docs/architecture/cluster-warning-visibility.md`.
- Park: `DRIVES_BADGE = false` in `CarWarningCard.kt`. Revert: drop the files/hunks above.
- Commands: `oatdump` of two OEM services (read-only), `setprop log.tag.ClusterService V` (reset), focused unit tests 42/42 (full suite not run), `:app:assembleDebug -x installCarPlayAgentDependencies`.
- Not tested: two separate cards queued, driving, power-on with cards already up, head unit asleep and back. Driving-assist popups are not in this signal (they never raised the badge).
- Fuel door: INFO on every press. Weak spot: pressed while already unlocked, the % only dips to 99 for <0.3 s; a missed read would show WARN.

# Camera guide lines in reverse and 360° — 2026-12-14

- Owner request: keep the path lines in R and on the 360° view; hidden only on "Principal" out of R.
- Files: `CameraGuideLines.kt`, `ClusterCameraHost.kt`, `CameraGuideLinesTest.kt`, `docs/architecture/camera-vision.md`. Theme unchanged.
- Risk: the switch takes 1–2 s, so lines appear a moment after changing view or gear. Hub widgets showing 360° are not covered.
- Installed 2026-12-14 17:59 (P), worktree build of 5838feef + these files only (no CarPlay WIP). Seen on the car: lines back on the 360° view. Next: check Principal (hidden), Ambas (shown) and R.
- Validation: `CameraGuideLinesTest` 3/3 and `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`); 360° seen on the car.

# Modo Concessionária and HUD — 2026-12-14

- HUD overlay and radar alert stayed on in the mode; fixed (files: `StealthModeManager.kt`, `ServiceManager.java`, `HudOverlayController.kt`). Not installed.
- Risk: at each boot in the mode the whole off-list is written again (same values as on enter; the exit snapshot is untouched).
- Next: install, then on the car enter the mode with a HUD style and radar on, confirm the HUD is factory-only, exit and confirm both come back.
- Commands: `gradlew :app:testDebugUnitTest :app:assembleDebug -x installCarPlayAgentDependencies` (11 test failures, none from this change by location).

# Waze turns over CarPlay — 2026-12-13

- Google Maps guidance verified with `cc7ccb21` (full turn data at 19:48:39), so that change stays. Waze sent nothing, also with the factory CarPlay files mounted. Impulse was still running and listening in that test.
- Car left as found: 3 CarPlay mounts back, `advertise=1`, test script removed. No code changed.
- Next: Waze while driving; compare iOS/Waze versions with the other owner; confirm that route was in Waze. Details: `docs/architecture/carplay-early-mount-cluster.md`.

# 360° camera view on open — 2026-12-12 (v10 dfa562c9) + 2026-12-13 button-only change (v10, installed)

- 2026-12-13 owner: when the car opens the camera by itself it must keep the car's own view, so the general setting is REMOVED (code, UI, `AVM_DEFAULT_VIEW`). Only a wheel-button open with a view chosen for that button changes it; theme `TRIGGER_AVM_CAMERA` (button 0) keeps the car's view. Built in a throwaway worktree `../haval-cv-build` (HEAD + only this change, so the Minimalist session's uncommitted `showSides` hunks stay out): `CameraViewTest` 7/7, `assembleDebug` OK. Installed on the car 2026-12-13 13:18:22 (after the Minimalist session's hold test). Checked 18:35 (car in P, Minimalist session's build = a407e388 + its showSides/GlFanout hunks): opening via theme `TRIGGER_AVM_CAMERA` wrote no view (no `camera_view` event) although `avmDefaultView=sides` is still saved. A real wheel press on button 1 (side-by-side) after this change is not yet seen. Car prefs: `avmDefaultView=sides` left in haval_prefs, now unread (remove with the edit + `kill -9` trick if wanted), `steeringAvmView_b1_short=sides` with button 1 short = `open_avm_once` (set by the owner through the new pop-up, so the UI works).
- Worktree build trap: a fresh worktree needs `local.properties` and `scripts/carplay-native-analysis/agent/node_modules` copied from the main checkout, or `generateCarPlayBridgeAssetsDebug` fails.

- (2026-12-12, superseded) What: general setting "Vista da câmera 360° ao abrir" (Segurança; pref `avmDefaultView`) + per-wheel-button view for "Abrir a camera sem interrupções" (picking that action pops up the view list; prefs `steeringAvmView_b<1|2>_<short|double|long>`; "Padrão" = use the general setting). Never in R; side-by-side released (soft switch 0) on close or R.
- Files: `models/CameraView.kt`, `managers/CameraViewSelector.kt`, `managers/CameraViewTool.java` (root, app_process via telnet), hooks in `ServiceManager.java` (data-change gear + preview_status, OPEN_AVM_ONCE), `SharedPreferencesKeys.kt` (AVM_DEFAULT_VIEW), `BasicSettingsScreen.kt` (selector + dialog + 6 `avmViewPrefKey`s), `ThemeBridgeImpl.kt` (TRIGGER_AVM_CAMERA bug fix: `.key`, button 0), test `CameraViewTest.kt`.
- Validated: `:app:testDebugUnitTest --tests CameraViewTest` 7/7, `:app:assembleDebug` OK; installed 19:55 on the car. On car (stopped, P): theme TRIGGER_AVM_CAMERA now opens the camera; with `avmDefaultView=sides` the open applied side-by-side 1.3 s after open (readback 20, event `camera_view ok=true`); close → `soft 0` released; helper direct: side-by-side→front 9, right 12, sides 20, `sel 9` refused.
- Not validated: the Settings UI and pop-up on the car screen; a real wheel press with a per-button view; reverse gear path; which side 3/4 really is (labels "esquerda"/"direita" inferred). The installed build predates the `reason` label fix (compiled only).
- Car state left: `avmDefaultView=sides` set by hand in haval_prefs (owner's requested behaviour; change in Settings).
- Trap: editing haval_prefs.xml by hand — Impulse respawns seconds after `am force-stop` and writes its old in-memory map back. Edit, then `kill -9` the pid in the same command.

# Camera view control investigation — 2026-12-11

- Owner reports an unreleased AutoPanel feature: 4-camera mosaic (views switched ~200 ms apart, each tile labelled with its age) + a bar button for one view. Method unknown; lead = `tsh.reg` ExecCmd. See project memory `project-avm-view-control`.

- Question: can Android choose the 360° camera view? **Yes (proven 2026-12-11 18:20, car in P):** write VHAL `HUT6_SGL_VIEW_SEL` (557854845 / 0x2140307d) while the 360° screen is open: 1 = front, 2 = rear, 3/4 = the two sides; readback `HAP_FD2_SIGVIEWINDCN` becomes 9/10/11/12. Values 5–11, 15 and 0 were ignored in that layout. With the screen closed it does nothing. Write path: root `app_process` tool → `car_service` `ICarProperty.setProperty` (scratch prototype `AvmView`, not in the repo).
- **Side-by-side view (2026-12-12):** `HUT6_VIEW_SOFTSWITCHCMD` (557854773) = 1 shows both side cameras (readback 20); 0 goes back. `SEL=20` and `sys.avm.view_mode_state` 8–24 do not work.
- Impulse bug found, not fixed: theme bridge `TRIGGER_AVM_CAMERA` passes `OPEN_AVM_ONCE.name` but `SteeringWheelCustomActionType.fromKey` wants `open_avm_once`, so it does nothing. A direct IVC open is closed by Impulse in 0.2 s while stopped when `disableAvmCarStopped` is on.
- Full command inventory (view, open/close, display, touch frame, host `ExecCmd` numbers, do-not-call list): `docs/avm-camera-commands.md`.
- Not done: which side is 3 vs 4; switching speed (the 200 ms mosaic); values 5–11 from other layouts; touch frame `HUT32_*` untested; nothing wired into Impulse. No code changed.
- Earlier dead ends: `sys.avm.view_mode_state`, `preview_mode_state`, `radar_view_mode`, `sys.rvc.view_mode` 0..7 (2026-11-05) and `input keyevent` 768-775 (2026-12-11) do nothing. `HUT17_AVMSWTREQ` is probably an amplifier-frame audio signal.
- Trap: the cluster went black during the sweep because another session reinstalled Impulse at 18:21 (`app_start` in cluster-diagnostics), not because of the camera.

# Theme study handoff — 2026-10-12

## 2026-12-14 - Cartao de manobra do Waze (CarPlay) no cluster

Estado: codigo pronto (cluster e HUD), no v10; **instalado no carro 2026-12-14 18:27** (e258bffa + esta mudanca):
helper novo montado com `card=1`, socket `impulse_cp_card` aberto, HUD e projetores no ar, sem crash. Duas telas extras provadas no carro com o helper novo
montado a mao de manha; arquivos de teste removidos.
Recepcao, decoder e desenho do HUD provados no carro com a captura, sem iPhone.
Proximos passos (com o iPhone): rota no Waze, ver `carplay_turn_card` no log; sair e voltar ao
CarPlay; Google Maps deve manter o card normal; conferir o HUD no vidro; depois dirigir.
Riscos: iPhone recusar a segunda tela (cai para so o mapa); iPhone nao responder ao pedido de key frame.
Detalhes: docs/architecture/carplay-early-mount-cluster.md e tbt-host-card.md secao 13.
2026-12-14 23:43: teste com iPhone ok (Waze). 12-15 00:05 instalado e no v10 (copia limpa C:/wt-tc3 = 761ac903 +
mudanca de avisos de outra sessao + esta): card do cluster fechado em volta do conteudo (`compact`), HUD com seta sobre
distancia e "em seguida" embaixo (`stacked`, ate 0.8x). Visto no carro parado. Falta: dirigir; quadros de transicao do
telefone (587x167, 420x145) aparecem por ~0.3 s ao abrir.
12-15 00:10-00:17: gravacoes do cartao e do mapa completo (Waze, parado): cartao so tem imagem (sem SEI/dados);
mapa completo sem a pilula de manobra, com e sem a tela do cartao. Helper restaurado (url mapa, card=1, sem gravacao).
12-18 (dono: nome de rua longo deixa tudo pequeno; sem carro): cluster ate 640 px de largura na mesma escala (era 485);
HUD com pecas dimensionadas separadamente (seta/distancia fixas, linha longa ajustada ou omitida abaixo de 0.5x).
Testes ok; NAO instalado nem visto no carro. Ainda nao sabemos onde o Waze poe o nome da rua dirigindo.
Proximo no carro: rua longa no Waze; opcional testar tela do cartao mais larga (960x240) para o Waze nao encolher.

## Scope

Draft PR to `preview`, based on `681bf61f052f746ccd792d5186d88a9e20a28cfc`. Add Starlight revision 10 as a development-only study and explicit contract-fixture laboratory. Obsidian is being handled in a separate PR by the owner's existing workflow and is excluded from this Starlight change.

## Files and boundaries

- `cluster-widgets/dev/studies/Starlight/`: frozen visual modules/fonts/licenses, synthetic preview, read-only fixture adapter/renderer, tests and source provenance
- `cluster-widgets/index.html`: development-study links, outside the theme picker
- `.github/workflows/starlight-study.yml`: PR-only tests, read-only repository permission
- No `theme.xml`, OTA package, APK, host bridge, certificate, permission, projection policy or warning-policy changes
- PR152 and the AA integration remain independent

## Validation and remaining work

Local Node/Canvas suite and exact-preview Theme Lab checks are run against the combined tree; PR CI is the final browser/Android verification source. The local sandbox cannot launch Chromium or share its loopback server with the managed browser. A repeatable Playwright suite is included for CI. Do not describe browser checks as passed until the exact PR head's job succeeds.

The opaque ADAS overlap is an accepted visual choice. Native warning visibility remains unresolved: the exact-preview host does not enable native-card pass-through on `warningActive`, its managed-app width reduction does not clear opaque WebView pixels, and Default contains warning-aware right-side handling absent from this study. BSD and other assistance notifications do not all map to `warningActive`. READY/TSR/ESP foreground priority is documented but the physical diagnostic matrix remains unfilled. See the study README and composition report; do not infer vehicle safety from synthetic tests.

Next steps: establish native-alert composition; decide the bounded real-host port, including lifecycle/calibration/projection and explicit controls, before creating any installable artifact.

## Native steering preservation — 2026-10-25

Isolated change against preview `2d4e32e6`: preserve each live OEM selection when
short tap is native DEFAULT, including custom double/long combinations. Persist the
live choice before capture, guard observed races, and confirm system writes. Both
button settings show nonexclusive-action warnings. Stealth and tap dispatch/timing
remain unchanged; no bootstrap, UID, firewall, theme or migration changes.

Focused production-policy/source-contract JUnit suite: 33 tests passed with Java 11.
Resource XML and whitespace checks passed. On the isolated preview-based tree,
`:app:testDebugUnitTest :app:assembleDebug` passed with 596 tests (73 suites), no
failures/errors/skips; debug assembly used an external unsigned init script, with no
key generation. No isolated-commit hardware or visual UI validation claimed.
Settings has no atomic compare-and-set; double/long OEM overlap remains documented.

## PR #165 — revisão de durabilidade do backup

ServiceManager não considera mais getString igual como confirmação de disco.
Todo saveBackup precisa de commit() true antes de a política gravar 99.
Alterados somente o adaptador, dois testes existentes e documentação da correção.
Os testes mantêm cache e disco distintos, falham após atualizar cache e exercitam
segunda reconciliação, retry bem-sucedido e reinício com backups antigos/ausentes.

Validação atual: javac via módulo jdk.compiler (Java 21, source/target 11) e JUnit
4.13.2 executaram 37 testes das três classes SteeringWheelNativeConfig: cinco
falhas antes da correção, zero depois. git diff --check passou. A execução de
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon parou no download
da distribuição Gradle 9.3.1 (Network is unreachable), antes dos testes/build.
Os 596 testes históricos acima não foram reexecutados para esta revisão.
Não houve teste na central nem instalação; CI Android do novo head continua necessário.
# Global AC focus handoff — 2026-10-25

## Local review scope

Based on preview `2d4e32e6be039d6e741c5f764bf72ab34b92ede4`, branch `review/ac-focus`.
Bridge1.0.2 adds only global UI-focus read/save over the existing preference; v1.0
contract, generic scoped preferences and HVAC handlers stay compatible. Default1.4.44,
Minimalist1.0.4 and ApexGT1.0.16 use the API; older theme requirements remain supported.
Do not add a compatibility polyfill that falsely promises global persistence.

Changed groups: bridge/helper/tests; shared helper/browser mock; three-theme source,
versions and generated assets; Theme Lab checks; API/system docs. No bootstrap/Telnet,
firewall, steering integration, UID, signing or migration files belong to this change.

## Validation

Executed on this worktree using existing approved pinned dependencies:
- `npm run build --prefix cluster-widgets/source/v1.0/default`: PASS.
- `npm run build --prefix cluster-widgets/source/v1.0/minimalist`: PASS.
- `npm run build --prefix cluster-widgets/source/v1.0/ApexGT`: PASS.
- `npm run check --prefix cluster-widgets`: PASS (includes six helper/Default tests
  and ten global-focus scenarios, including actual arrow-before-late-mock interaction).
- `npm run check --prefix cluster-widgets/source/v1.0/ApexGT`: PASS (actual-menu AC
  focus, runtime, display/motion/speed/projection and package checks).
- Generated package byte-parity and `git diff --check`: PASS.

On this isolated preview-based tree, `:app:testDebugUnitTest :app:assembleDebug`
passed with 570 tests (71 suites), no failures/errors/skips, including the added
native Sport compatibility contract. Debug assembly used an external unsigned init
script; no key generation. No visual browser or isolated-commit hardware result is claimed.

## Distribution and next review

Default is embedded via APK raw HTML + manifest; Minimalist and ApexGT remain separate
OTA theme files and are NOT installed by an APK-only update. No ThemeManager or install
mechanism changed. Source plus generated artifacts must be reviewed together.

No push, PR, issue or release-branch mutation performed. Open PR162 overlaps shared
runtime/Default/Minimalist files; check merge interactions before any later publication,
without importing its unrelated changes. Parked head-unit checks still need both focus
values across updated themes/restart, first-arrow targets and unchanged long-key behavior.

### Native Sport compatibility evidence

SportRed/SportRedLite packages and native AcControlScreen are unchanged. The new
bridge persists the same LAST_CLUSTER_AC_CONFIG enum names already read/written by
the native screen; a focused source-contract/enum test checks this compatibility.
`sh cluster-widgets/Themes/validate_sport_themes.sh` passes for both immutable
0.16.44 packages. Starlight remains a development-only study, not an OTA consumer.

## PR166 follow-up — 2026-10-25

The telemetry handler still contained a legacy reset after the initial focus
restoration. This follow-up removes that reset and covers the actual seed and
subscription callback paths before the first arrow, not only the visual component.
Minimalist source/OTA version is now 1.0.5; contract v1.0 and bridge 1.0.2 are unchanged.

Changed: Minimalist main.js, source/OTA theme.xml, generated OTA app.html,
check-ac-focus-themes.mjs and these handoff/changelog notes. Default/ApexGT packages,
Android source and CI workflows are unchanged.

Validation: new regression demonstrably failed before fix, then all 46 focus
scenarios passed; aggregate npm check and normal Minimalist npm build passed;
source/dist/OTA parity verified. Host Python suite passed 6 tests including 15
inner Java lifecycle cases. Android test/build was attempted but Gradle download
failed with Network is unreachable, so those tasks did not execute. No physical
vehicle or rendered-browser test was performed for this follow-up.

Next: publish this scoped update to the existing PR166 after parent QA, then
verify the exact remote SHA and upstream CI. CI execution may require maintainer
approval. No standalone installer/APK or change to the installed vehicle is part
of this follow-up.

## Navigation chevron distance - 2026-11-10 (draft PR)

Base: public preview 16a5bef612171ed144f73e0dba7bf786e91c32ce. Narrow model fix:
keep AA guideMeters for non-AR styles without an override; reject stale distance;
preserve AR distance interpolation, explicit overrides and roundabout handling.
The reported symptom is an upright still arrow near turns in Navigation / large
arrow mode; this source-level defect has not been confirmed on physical hardware.

Changed: HudOverlayModel.kt, HudArArrowTest.kt and these handoff/changelog notes.
Three new tests cover the real no-override Navigation path; existing AR/roundabout
tests are retained. No renderer, geometry, thresholds, bridge, theme or CI changes.

Validation performed: historical Git source comparison, manual call-path and diff
review, git diff --check. Tests and compilation were deliberately NOT run; the head
commit contains [skip ci] to avoid triggering PR compilation. No vehicle access.
Commands used: git log/show/diff, source reads, branch/commit/push and draft PR API.

Next: maintainer review, then authorized CI/unit/build validation on the exact PR
head and separate physical HUD acceptance. Do not infer passing tests or installed
behavior from this static review. The PR must remain a draft until validation.

## Validação na preview oficial — 10/11/2026

Autorizada execução de testes e compilação sobre a árvore pública da preview mais
esta correção. Este novo commit não contém [skip ci], para acionar o workflow de
regressões do PR168. O código e os testes do HUD permanecem idênticos ao commit
7c565f2a. Nenhum workflow de release ou assinatura será disparado; sem veículo.

Resultados desta execução ainda pendentes. Usar somente o SHA e os relatórios da
CI desta árvore ao atualizar a validação pública. PR continua como rascunho.
Comandos: git diff/check/commit/push; consulta de runs/jobs da CI pelo GitHub.

## CarPlay test integration — 2026-11-12 (local branch `integration/carplay-v10`, not pushed)

Worktree `C:\Users\vanes\StudioProjects\haval-carplay-test`. Contents:

1. v10 `c93373e9` merged with rafaelcs28 `port/carplay-onto-v9` (netseek PR #16).
2. Rafael's two fixes from the `.149` diag line.
3. HUD referee change: the first source to share navigation wins (`docs/architecture/hud-guidance-arbitration.md`).

Files touched by the referee change:
- `hud/HudGuidanceArbiter.kt` (new)
- `hud/HudOverlayController.kt`
- `managers/AndroidAutoClusterController.kt` (v10 content plus `isNavigationActive()`)
- `navigation/CarPlayExperimentalHud.kt`
- `navigation/CarPlayHudPolicy.kt`
- tests: `HudGuidanceArbiterTest`, `CarPlayHudPolicyTest`, `AndroidAutoCarPlayRegressionTest`

Risks:
- PR #16 says the CarPlay preflight fails at boot on `.149`. The cause is still open (rafaelcs28 PR #5).
- CarPlay HUD text skips its earlier wait for confirmed-inactive AA. It is now shown whenever CarPlay is the first source guiding.
- The HUD owner switch was not exercised on the car. A trace is logged as `hud_guidance_owner` in cluster-diagnostics.

Next:
1. Build the debug APK (CMake, npm and python3 asset generation).
2. Install it on the car.
3. Test AA-only, CarPlay-only and the handover.
4. Propose the referee to Rafael on PR #16.

Commands run: `:app:testDebugUnitTest` (see CHANGELOG-AI), Python guard tests.

## CarPlay via the Android Auto approach — 2026-11-24 (local `integration/carplay-v10`, not pushed)

State on the car (192.168.33.x via HAVAL_SEEK):
- Debug build of 1f0c9930+ installed 11-22 18:36. Themes Minimalist 1.0.11 and ApexGT 1.0.20 were pushed into files/themes. Default 1.4.51 is only in the next APK.
- **The CarPlay bridge pref is OFF on the car** (carplayBridgeAutomaticEnabled=false), set by hand. See the blocker below.

Blocker found on the car (cold boot 11-22 18:38):
- com.ts.carplay maps its AirPlay libs at process start (pid start ~11.8 s; libs loaded by the bridge's first decision at 22 s), so it is never "cold" for the bridge.
- The paired iPhone keeps a DCM record, so quiescence is false (DCM_RECORD_NOT_RETAINED) and the bridge waits forever (CARPLAY_NOT_KNOWN_INACTIVE).
- Meanwhile CarPlayPatchManager defers its boot reload to the bridge (automatic_bootstrap_owner), so CarPlay runs that boot without the v14 HVAC/camera patches. With the code default true, this would happen every boot.
- Fix direction (not implemented): let the bridge piggyback the patch manager's existing boot restart. Arm the cold gate (opt-in nonce), then restart under the patch manager's current conditions, so the new CarPlay process waits at the gate and the bridge attaches cold. Or fall back to the normal reload when the bridge has not started an attempt within N s. Until then, the code default should be false.

Next:
1. Decide the default and the boot fix (above).
2. Test with a SIM iPhone: carplay_session, carplay_navigation, navigation_owner CARPLAY, HUD TEXT, theme TBT text, carplay_cluster_map_wanted.
3. Proposed follow-up: theme-agnostic TBT, so Telas can enable it and set size, position and style.

### Update 2026-11-24 18:30 — bridge boot handoff

- 4b48ceaa (installed 07:40): an idle automatic bridge no longer defers the boot patch reload. It arms `persist.haval.carplay.experimental_cold_hook` first (`prepareForPatchReload`).
- Car start at 18:11 proved it: the gate was armed, the patch reload ran (patches loaded; host 3902→7259), and the restarted host was **cold**. The bridge chose COLD_ATTACH, but it saw the host only at +5.5 s, and the attempt failed with "Conservative cold startup window expired" (proof deadline = start + 9 s). That failure opened the circuit for this revision.
- 71eafe40 (built, NOT installed; it includes the HUD session's 60d8dd6f): a 200 ms boost tick after arming, the md5 re-check skipped when already verified this boot, and durable `carplay_bridge_step` timings.
- To test: when parked, install + AOT + `pm grant ... ACCESS_FINE_LOCATION`. Then reset the circuit with `am broadcast -a br.com.redesurftank.havalshisuku.CONFIGURE_CARPLAY_BRIDGE -n br.com.redesurftank.havalshisuku/.broadcastReceivers.CarPlayBridgeBootstrapReceiver --ez extra_enabled true --ez extra_retry true`. The next car start is the test; read `carplay_bridge_*` events. The HUD session holds the car until "car released".

### Update 2026-11-25 08:45 — cold attach passes the gate

- Boots 11-24 19:13 (f463f903) and 11-25 07:43 still failed on time. Each cold/clear observation (visibility probe `am stack list` over telnet) costs ~0.8–1.9 s at boot, and the cold lease TTL is 2.5 s. Failures: "Fresh projection quiescence unavailable" (lease lapsed before launch's check) and "Injector launch deadline expired".
- 424b6561: COLD_ATTACH drops the serial proof after host_found; launch()'s own pre-launch observation renews the lease. A daemon renewer repeats the refreshColdAttachProof check in parallel (renews only on exact cold/clear, revokes on a visible projection or another host). The release waits for a lease ≤ 1 s old. recoverAttempt keeps the same-key lease, and publishSafety drops stale snapshots (both from marcelofp a4eccf1f).
- Car boot 08:03 (424b6561): **the gate released at +5.79 s** (attempt +0.84, launched +2.6, cold_renewed +3.4 with probe 780 ms, resident_armed +5.06, lease 913 ms). The native install then failed with "Automatic eligibility lost before native preparation" (cold-state.json phase=failed, unpinned, hooks reverted). The OEM libs loaded after the lease lapsed.
- a8edc807: the renewer keeps renewing after the release while the host is still cold (no OEM libs, so no session can exist) and stops at the first warm sample (`host_warm` step, with lease_age_ms). Post-release renewals claim only the sample's start.
- Also merged for one car build (asked by the AVM/stream-hub and HUD sessions): feature/impulse-stream-hub (97365f5c) + 18a07fc4 (730254b1), the regression-test wording fix 59f7c5f9, and HUD 820e3634 (7c13fba7). AA cluster kill switch for the hub's GPU tee: haval_prefs aa_cluster_gpu_tee=false, then restart Impulse.
- Installed 7c13fba7 at 08:41 (speed 0 confirmed), circuit reset, reboot 08:42. Read `carplay_bridge_*` events on the next boot (diagnostics log under /sdcard/Android/data/br.com.redesurftank.havalshisuku/files/cluster-diagnostics/, ordered by elapsedMs). Native state is in /data/local/tmp/impulse-carplay/runtime/<boot>-<pid>-<start>/cold-state.json (root).
- Tests: :app:testDebugUnitTest 1017, only the 11 known Windows-only failures. Python guards: 57 tests, the same 16 POSIX-only failures. Nothing pushed.

### Update 2026-11-25 18:52 — supervisor runs; slow boots miss the proof deadline

- Boot 08:42 (7c13fba7): the supervisor never ran (empty supervisor log, no injector log), and one read-only receipt read hung 5 s (CommandTimeout, beginSeen=false). c4674402: launch() keeps the root console open until the supervisor's injector log exists (checked on the car's shell). This closes the hang-up race: there is no job control, so closing the console SIGHUPs a child that has not reached setsid yet. The receipt read is bounded to 2 s, and a timeout counts as Pending.
- Boot 08:54 (old build, the install had silently failed): the bridge-mapping probe said "unknown" at +19 s, so the patch reload was deferred (bridge_state_unknown) and CarPlay ran without the v14 patches all boot. 7bd9c828: re-probe every 500 ms for up to 8 s off the main thread. The event now carries `probe=`.
- Boot 18:22 (7bd9c828, the first boot of it): patches loaded, and the supervisor and injector ran (receipts, injector armed, exit 0). The attempt failed with "Cold startup deadline expired" at +9.0 s. On this loaded boot, launch took 2.0 s (the probe took 2.1 s), the injector 3.3 s (exit at +7.68 s), and the resident proof had 1.3 s left. CarPlay then started normally after the OEM gate's own 10 s timeout (native install failed closed, unpinned).
- 234cce02 (built, NOT installed): when the lease is ≤ 1.5 s old, launch() skips the visibility probe and re-reads only the host; requireFreshSafety still needs an eligible packet. It saves ~1–1.5 s.
- If loaded boots still miss: the remaining lever is the 10 s hold inside the patched TsCarPlayService (Rafael's cold-gate smali, md5 pinned as SERVICE_MD5). Changing it means a new patched APK and pins, so it is a decision for Marcel.
- The TBT session has merged feature/tbt-host-card onto this tip as tbt-on-carplay-v10 (e20c0f0e), in its own worktree. It is not merged here.

## Theme-agnostic turn-by-turn card — 2026-11-24/25 (local `feature/tbt-host-card`, from `integration/carplay-v10`, not pushed)

Owner request 2026-11-22: TBT independent of the theme, the theme can override it, and Telas controls it (on/off, size, position, style, frosted glass). Design note agreed with the owner: `docs/architecture/tbt-host-card.md`. Owner decisions are in §9: dark translucent default on every theme with no blur; the themes' "Exibir Card de Navegação" retired; native map blur documented only; Sport left out.

What changed:
- Host injects the shared card (`assets/tbt/hostTbtCard.js`, generated by `cluster-widgets/source/v1.0/shared/tbt/build-host-card.mjs` from `shared/tbt` + `hostTbtCard.js/.css`). This happens only into themes whose `theme.xml` has `<TurnByTurn owner="host"/>`. An older theme (no element) keeps its own card (`TbtHostCardPolicy.loadedThemeSpec`, tested).
- Kotlin:
  - `models/ThemeTurnByTurn.kt`, `projectors/TbtHostCardPolicy.kt` (owner, placement, safe area, JSON) and `projectors/TbtHostCard.kt` (inject, feed, configure, sample).
  - `InstrumentProjector2` hooks: page start/finish, `handleDataChanged`, `prefsListener`, the debug-HTML flag.
  - `ThemeManager` parses `<TurnByTurn>`.
  - Bridge 1.0.3: `getTurnByTurnHost()`.
  - Six `CLUSTER_TBT_*` prefs.
  - `ui/components/TbtCardSection.kt` replaces the "Navegação do Android Auto no painel" row in Telas; same `CLUSTER_SHOW_NAVIGATION` key.
- Themes: Default 1.4.52 (APK), Minimalist 1.0.12 and ApexGT 1.0.21 (OTA, built into `Themes/v1.0/`, not published). They declare `owner="host"`, mount their own card only on an older host (`shared/tbt/tbtOwner.js`), and stop subscribing to the directions and radar keys when the host draws the card.

Validation (Windows, JBR 21):
- `:app:testDebugUnitTest`: 1029 tests, 11 failed (the same Windows-only 10 CarPlay `/bin/sh` + 1 steering CRLF hash), 1 skipped. New `TbtHostCardPolicyTest` (17/17 after the old-theme cases). `:app:assembleDebug -x installCarPlayAgentDependencies` builds; the APK carries `assets/tbt/hostTbtCard.js`.
- `cluster-widgets npm run check` passes, including the new `dev/check-host-tbt-card.mjs` (10 cases). The stale version pins in `check-ac-focus-themes.mjs` (still 1.4.49/1.0.9/1.0.18 on the base) were updated.
- ApexGT `npm run check` passes. Default, Minimalist and ApexGT build.
- Headless Chrome 157 on the built packages: each theme mounts no card of its own when the host answers `host`, and the injected card renders at y=80 (ApexGT 130) with glass and no `backdrop-filter`. "Do tema" brings back Minimalist's opaque fill.

Not verified: anything on the car. Look over the Android Auto/CarPlay map, Chromium 91 behaviour, the cost on the head unit (protocol in §6 of the note), and the Telas UI on device.

Risks:
- Stacking: owner chose "Always on top" (2026-11-25): z-index 2147483000, above every theme layer, so it can cover a theme popup while guidance shows.
- Minimalist/ApexGT need publishing to the catalog branch before cars get them. Until then cars keep the theme-drawn card (fine).

Next:
1. Car session: install, check the default look on all three themes plus "Mostrar no cluster", then run the style cost protocol.
2. Publish Minimalist 1.0.12 / ApexGT 1.0.21.
3. Native map blur experiment only after `glass` is measured.

### Update 2026-11-25 19:10 — CarPlay bridge READY at boot (first time on this car)

- Installed 1f86bc46 at 19:02:53 = integration/carplay-v10 (234cce02) + merge of tbt-on-carplay-v10 (TBT host card). Pushed Minimalist 1.0.12 and ApexGT 1.0.21 into files/themes (md5 match). Deleted 4 stale bridge revisions in /data/local/tmp/impulse-carplay/versions (≈235 MB; /data 782 MB → 1.1 GB free). Rebooted at 19:04.
- Boot 19:04: patches loaded. COLD_ATTACH at +0.79 s, launched +3.12, resident_armed +7.33, **gate released +8.05 s** (lease 32 ms), host_warm +9.59 (lease 1.57 s). Native `installed-pinned`, 9 replacements, pinned. Clean-map endpoint `armed`. **carplay_bridge_ready pid=5907 at +50 s.** The host maps both the OEM libs and libcarplay_video_bridge.so.
- Wart: the first Java-endpoint wait failed at +31.6 s ("Resident proof deadline expired: Resident receipt read timed out", the 2 s receipt bound timing out repeatedly on a loaded boot). The next tick's recovery reached READY anyway. Worth a look: a longer bound for the java role, or count the stall, not fail.
- TBT: `cluster_tbt_host_card action=inject` (glass, 0.62, x=960 y=80) on Minimalist; the cluster renders live (screenshot 19:10). Not yet seen with navigation or the Telas "Mostrar no cluster por 15 s" test.
- Next: a CarPlay session with a SIM iPhone, to see whether the READY bridge gets video (Rafael's display-type-111 hypothesis). The HUD and AVM sessions are holding off the car until "car released".

### Update 2026-11-27 07:05 — CarPlay UI regression: client refresh fixed, UI still unconfirmed

- 11-25 19:07: an iPhone linked (car Settings showed it connected, link active), but no CarPlay UI and no dock/bottom-bar icon. Cause found: the boot patch reload replaces the CarPlay host, and the SystemUI/AppList refresh was skipped while a bridge attempt was in flight. The bridge's cold attach never refreshes (refreshClientsOnce is for its own warm restart only). Every boot with the bridge armed was left with stale clients.
- ebf251ad: after our own host reload, refresh once the new host is warm. 11-25 19:29 showed a loaded boot keeping the host cold for >15 s, so the fail-closed check skipped it again. c91ef990: wait up to 45 s, then refresh anyway, on its own thread. Installed 11-25 19:40 after freeing /data (5 stale revisions in files/carplay-bridge plus 1 in versions). The installer refuses below ~1 GB free ("Requested internal only, but not enough space"), and every build stages a new 58 MB revision in both places.
- 11-27 06:31 boot (c91ef990): the refresh ran (`carplay_client_refresh_after_reload host=host-warm waitedMs=27220`, SystemUI refreshed, AppList not running so it refreshes on launch). The bridge missed on a slow boot ("Cold startup deadline expired"; hooks reverted). CarPlay sessions were active 06:44–06:45 and again from 06:48, but `am stack list` showed no CarPlay task at 07:02. Whether the UI actually showed is NOT confirmed.
- If the UI still fails with the hooks reverted, the remaining differences from v10 are the cold-gate TsCarPlayService (b61f0e4d vs v10's f0269fc6) and the gate hold itself. A/B next: bridge pref off (no gate) for one start.

### Update 2026-11-27 07:20 — CarPlay UI back; guidance pipe confirmed; TBT pending a route

- The user confirmed the CarPlay UI worked on the 11-27 06:31 boot (c91ef990 client refresh). TBT and map were missing: no CarPlay guidance event; the bridge missed its window (slow boot).
- Binder codes verified against /vendor/framework/TsCarPlayAdapter.jar: ICarPlayService.startRouteGuidanceUpdates=7, stop=8, getLinkStatus=29, IRouteGuidanceUpdateCallback.onRouteGuidanceUpdate=1. The OEM app's NavigationProxy calls startRouteGuidanceUpdates only when mIsCarPlayConnect is set and the iPhone's navigation app state is active.
- ec5e85be (installed 07:15:21, includes the stream hub's aed3574b as c19e4390): `carplay_guidance_trace` records the callback outcomes (sample state, maneuver, units, hasDistance, hasRoad, active; dropped_uid, unreadable, unexpected_code, resubscribe_refused). It is bounded to 40 traces per binding and never records road names.
- First trace right after the install, iPhone in a CarPlay session (parked): state 0 → 3 (loading) → 5 (rerouting), maneuver -1/0, no distance, no road, so active=false. The pipe works (uid, parcel, codes). What arrives during a real route is still unknown: TBT shows only for state 1 (ROUTE_SET) with a road, a distance and a known unit.
- Next: after a drive with a route, grep carplay_guidance_trace, carplay_navigation and navigation_owner in cluster-events-YYYYMMDD.log.

### Update 2026-11-27 08:20 — CarPlay TBT on the cluster works; HUD needs work

- Installed 68a1c47c at 08:16:40 (car parked). Commits since ec5e85be:
  - f5f0ad97: stop+start of the guidance stream on CarPlay link-up and after 60 s of silence. The stream died across a reconnect.
  - 3c65e47b: route state 6 (proceed to route) with a complete maneuver counts as guidance.
  - 68a1c47c: iAP2 maneuver→AA turn tokens (CarPlayManeuvers), distance/remaining meters (unambiguous numbers only), remaining seconds. Shared card text-only hides only the glyph. Host card asset rebuilt. The session-up restart is skipped when guidance is live (it blinked ownership).
  - Also picked: a2866f29 (hub detach fix, ad87f4a2).
- Verified on the car with an Apple Maps route: trace `state=6 maneuver=11 turn=DEPART remainingM=450 timeLeftRaw=180` (seconds confirmed against "3 min"), navigation_owner CARPLAY, carplay_cluster_map_wanted=true. Cluster host card shows the arrow, Rua L, 5 m, 450 m, 3 min, 08:20.
- Open:
  1. HUD (display 4096, `screencap -d 5`) shows a checkered flag "0.5 km / 2 m" and a route ribbon, but no turn arrow or street for CarPlay DEPART. HudOverlayModel.tbtFor/hudIcon need a look for CarPlay tokens (DEPART at small distances).
  2. The cluster map needs the bridge READY at boot; it keeps missing on slow boots.
  3. The grey/garbled CarPlay video on reopen (no keyframe) is not investigated.
  4. cluster-widgets check-ac-focus-themes fails on the unchanged tree too.

### Update 2026-11-27 20:45 — frosted card; bridge READY again with b952f162

- ec5e0f9b: host TBT card default opacity 70 % (was 62 %) plus a static frost grain and sheen (no live backdrop-filter; doc §6.1). Installed 20:25; the inject shows opacity 0.70.
- Boot 20:09: resident armed at +8.86 s, then the release root command timed out. Boot 20:26: no attempt, because the 20:25 circuit reset was silently deferred (the bridge was still mapped in the host after the 20:09 attempt). Boot 20:29: the gate released at +8.9 s, but the OEM libs loaded only at +36.8 s and the lease (~1.4 s visual samples) was 3.6 s old, so the install lost eligibility.
- b952f162: after release only every third renewer sample runs the visibility probe (host-only samples renew while the last probe was clear). carplay_bridge_reset_deferred is now durable. Installed 20:39:55. The circuit was cleared by deleting cpBridgeCircuitRevision/Identity from haval_prefs.xml with Impulse force-stopped, because a reset is refused while the bridge is mapped.
- Boot 20:40: gate released at +6.7 s (lease 396 ms), libs loaded at +33.8 s, **carplay_bridge_ready at 20:42:53**. Native installed-pinned (9), endpoint armed, SystemUI and AppList refreshed.
- Next: a CarPlay session with a route, to see whether the cluster map gets frames (Rafael's display-type-111 hypothesis). The HUD for CarPlay tokens is still open. The AVM session is waiting for a ~15 min car slot (MAPA 3D, Impulse Home only).

### Update 2026-11-27 20:58 — CarPlay map reaches the native grant

- f1e0915d: the CarPlay map's safetyUiClear now uses the shown-warning condition (active and not dismissed), like the AA map window. syncAaClusterMapWindow re-checks CarPlay eligibility. Before, the persistent belt/TPMS warning kept it at SAFETY_UI_ACTIVE.
- With the bridge READY plus an Apple Maps route: eligibility ALLOWED → clean_map_request → endpoint accepted → GRANT_FAILED. 70d7ddca records the grant error: the second attempt (20:53) got `IllegalStateException: Native runtime activation failed: 6`, which is HookInstallResult.registrationUnavailable (activeApiOwner still set).
- live_surface_activation.cpp keeps the owner only for installed(8), alreadyInstalled(9) and publicationFailedPinned(7), and Java accepts only 8, so the first attempt (20:50, error not recorded) most likely returned 7. That fits Rafael's hypothesis: the secondary display (type 111, "impulse-navigation-v1") cannot be published into a CarPlay session that started without it. Unconfirmed. After that, grants fail with 6 until the CarPlay host restarts.
- Next: reboot, then connect CarPlay with a route. The first grant now logs carplay_clean_map_grant_error. If it is 7, the fix is to request or advertise the cluster display once the bridge is READY and before the iPhone session starts (the AA pattern), not when navigation begins.
- Also open: HUD for CarPlay tokens (DEPART shows a flag, no street).

### Update 2026-11-27 21:22 — bridge timing at boot: 2 of 7 READY; the 10 s gate is the limit

Boots tonight, with the fix each one led to:

| Boot | Result | Fix |
|---|---|---|
| 20:29 | libs at +36.8 s, lease lapsed | b952f162: fast post-release renewal |
| 20:40 | **READY** | |
| 20:57 | first post-release sample was the slow one | fcce3686: first sample host-only |
| 21:02 | release timed out; the fresh-lease wait ate the budget | 7f23b997 |
| 21:08 | lease lapsed; telnet samples take seconds at load 15 | a2a601e9: Shizuku host check |
| 21:14 | 34 renewals, but inline full probes left a gap | 6fe46339: watcher thread |
| 21:19 | load 18.7: a challenge root command timed out before resident_armed, at +9.1 s | |

The remaining limit is the patched TsCarPlayService's 10 s onCreate hold (Rafael's smali, md5 pinned). Injection takes 3–5 s on a loaded boot, and the OEM libs load anywhere from 1.5 to 30 s after release.

Options (owner's call):
- (a) a longer hold (≤ ~15–18 s, below the 20 s service-start timeout) in a re-patched service APK;
- (b) defer the patch-manager reload (and so the cold attempt) until boot load settles, at the cost of an unpatched CarPlay early in each drive;
- (c) keep the current code (READY on some boots).

The map grant after READY is also unproven: status 6 seen, 7 suspected (see 20:58).

### Update 2026-11-27 21:35 — how a working CarPlay cluster implementation does it

Static study of an existing working CarPlay-cluster implementation on this head unit (public release APK, read offline only; none of its code or binaries are copied here):

- **Early bind mount before com.ts.carplay forks.** Its root helper runs at ~11.4 s, CarPlay forks at ~13 s. The mount covers a patched TsCarPlayService.apk plus the stock lib/arm64 dir with one extra native helper library, and an empty oat dir; the dalvik-cache entry is cleared. The mounted APK carries the stock file's mtime (otherwise a PMS rescan fails "Signature mismatch for shared user" and wipes CarPlay), and the stock APK sha256 is checked before mounting.
- **Loading.** The patched service adds a tiny loader dex that calls loadLibrary on the helper at process start. The helper's constructor reads a hook mask from a /data/local/tmp flag file (an empty mask once broke every session).
- **Display advertisement.** The helper hooks the AirPlay info-array builder (AirPlayInfoArrayAdd{Main,Alt}ScreenDisplay[WithViewAreas]) and advertises an alternate display at session setup (size, mm, fps 30/60). The phone then streams that display separately; the helper forwards it to the app and can ShowUI/ForceKeyFrame/ViewAreaUpdate.
- **Consequence for our bridge.** Our secondary display ("impulse-navigation-v1", type 111) is only added at Surface-grant time, mid-session, after the phone has read the display list. That matches the native grant failure (6 after a pinned 7) and Rafael's .153 zero frames. The Frida cold attach also races a 10 s gate that loaded boots miss (2/7 READY tonight).
- 16 s gate APK built and verified but **not** embedded or installed: TsCarPlayService gate const 0x2710→0x3e80 at dex 0x270f86 in ImpulseColdStartGate.awaitController, re-signed with the debug key; in the scratchpad (gate16). It would only raise the READY rate; the advertisement problem remains.
- Decision pending (owner): (a) re-architect to the early-mount + advertise-at-setup design, or (b) keep the Frida bridge and make it advertise display 111 from READY, which still needs READY before the phone connects.

### Update 2026-11-30 19:25 - CarPlay helper stage 1 on the car; hotspot sharing fixed

- Stage 1 (docs/architecture/carplay-early-mount-cluster.md) mounted by hand and validated without a phone: helper loaded in com.ts.carplay (pid 29996), all import slots found, nothing rewritten, no crash. Sources: scripts/carplay-cluster-helper/impulse_cp_cluster.c (fcc7b2d1), scripts/carplay-patches/patch_cluster_helper_loader.py. Undone by a reboot. NOT embedded in Impulse. The Frida bridge pref is OFF on the car (since 11-27), its gate property is empty.
- Open on stage 1: the owner checks CarPlay with an iPhone on this host. Then stage 2 (advertise the alternate screen; mprotect the RELRO page).
- scripts/Share-Internet-And-Connect.ps1 (a85585cc here; same edit uncommitted in the main checkout, where the owner runs it): the car had a 155-byte stub of share_internet.sh, the Telnet presence check matched its own echo, dnsmasq had no forwarders (Android chose the dead vlan13 upstream). Now md5-checked, DNS DNATed to 8.8.8.8, success only from the car's own line. The car's uplink to the `seek` phone hotspot (2.4 GHz ch 1) is itself intermittent.
- Still open: HUD for CarPlay turns (DEPART), D0 projection size above the bottom bar (owner, 11-27), grey CarPlay video on reopen, CarPlayPatchManager mount without stock mtime, gate16 APK parked in the scratchpad.

## CarPlay cluster helper stage 2 — 2026-11-30 (integration/carplay-v10, local)

- Files: `scripts/carplay-cluster-helper/impulse_cp_cluster.c` (stage 2), `impulse_cp_shim.c` (loader in
  place of libcarplay_jni.so, no APK change), `mount_test.sh`, `docs/architecture/carplay-early-mount-cluster.md`.
- Finding: the OEM stack never lists `altScreen` in `enabledFeatures`, so the phone ignores any second
  display. The helper adds it plus the display, and keeps type-111 streams away from the OEM decoder.
- Correction: stage 1 was never validated with a phone. CarPlayPatchManager put b61f0e4d back at 19:22:53
  (ForegroundService recreated) and restarted the host without the helper.
- Validation: off-process smoke on the car (real OEM libs, mock stack, shim), 0 failures. Not mounted in
  CarPlay: the car was in gear. Next: parked, `mount_test.sh on`, connect an iPhone with a route, read
  `status.log` and `alt.h264` (root).
- Risk: the helper runs in the system-uid CarPlay host. `mount_test.sh` rolls back if the host is unhealthy;
  a reboot undoes the mount.
- Noticed, not investigated: today's log has 400 `webview_watchdog_reload` events, all card 3 / screen
  aircon, one every ~15 s since 18:11 (11-28 had 7 on card 3).

### Update 20:25

First run with an iPhone (20:06-20:14): the session looped, because the display was listed without the
feature; the phone did not offer altScreen. Helper removed, CarPlay stock. The fix (feature first, variant
ladder, automatic shut-off, request log) passes the off-process tests on the car (0 failures) and is not
mounted. No iPhone session has started since the removal. Next: owner's OK, `mount_test.sh on`, connect.

### Update 20:40

The iPhone accepted the display and streams a clean 1920x720 map (stage 2 proven). Stage 3 (forward,
decode, draw on D3) is written: `CarPlayClusterVideoHost/Decoder/StreamProtocol`, helper stage=3. Build ok;
1042 unit tests, 11 known Windows-only failures; off-process helper tests 0 real failures. Not installed.
Next: install Impulse + helper stage 3 (parked), then the mount at boot (stage 4).

### Update 21:05: the CarPlay map draws on the cluster

Installed 20:51 (parked): Impulse with CarPlayClusterVideoHost + helper stage 3 by manual mount (a reboot
removes it). Live 21:03:58 with an iPhone and Apple Maps. Fixed: avcC/key-frame restart loop. In the tree but
not on the car: a main-screen restart inside a healthy session no longer counts as a short session. Unit
tests 1043, the 11 known Windows-only failures. Next: stage 4 (mount at boot), drive test, AA handover.

## CarPlay cluster helper stage 4, map layout, D0 safe area — 2026-12-01 (integration/carplay-v10, local)

- Files: CarPlayClusterHelperManager, assets/carplay_cluster (2 libs, script, SHA256SUMS), build.sh, helper
  (safe areas, crash guard), CarPlayPatchManager hooks, CarPlayClusterVideoHost fades, bridge default off.
- Validation: assembleDebug; 1046 unit tests, the 11 known Windows-only failures; Python guards 57/16
  POSIX-only (same as before). NOT on the car: helper off-process tests, boot mount, fades, D0 safe area.
- The car rebooted after 2026-11-30 21:10 (IP .155), so the manual mount is gone. The AVM session asked for
  ~15 min of car time; only the owner frees the car.

### Update 2026-12-01 19:25

Off-process helper tests on the car: 0 real failures (main safe area, map safe area, ladder, crash guard). Installed
19:23 (parked): Impulse mounted the helper itself (CPCL_MOUNTED), replaced the idle host once, hooks installed, the
start counter cleared after 20 s. Pending: a head-unit reboot (boot mount), an iPhone session (fades, safe areas, D0).

### Update 2026-12-01 19:55

Boot mount proven (reboot 19:29). Map live with AA fades and safe area; main safe area accepted. Fixed in the
tree, not installed: inset 41 instead of 60 (view 700 for 720 lines); the live config on the car was set to 41.
Open: owner's choice on the smaller 2x CarPlay UI, drive test, AA handover, card changes.

### Update 2026-12-01 19:55 (second)

Owner report: CarPlay grey/partial on D0 after coming back to it, and the dock shows the phone-link icon while
CarPlay is in the background. Written, not installed: the helper asks for a main-screen key frame after each
CarPlayScreenInit (300/1000/2500 ms), and the dock follows CarPlayNavigationMonitor's session. Not checked in
the car: the hook on libCarPlayAPI (run the jni smoke before installing), and whether the key frame cures it.

### Update 2026-12-01 20:05

Installed 19:55 (5c751c39): hook on CarPlayScreenInit active in CarPlay (jni smoke passed). Three reopens on D0
asked for key frames (rc=0); the one captured (19:58) was clean, and the picture ends at y=660 (inset 41). Not
exhaustive. Found: the update reload dropped a connected iPhone; fixed in cbf46949, not installed. Cherry-picked
the AVM session's 4a1c7c58 (hub MAPA widget from CarPlay): reviewed, unit tests only, never on a car.

### Update 2026-12-01 20:12

Installed 20:08:50 (1eb35b30 tree: cbf46949 + hub map 643875bd). CarPlay host kept (pid 19263, session active), D3
map live 10 s after Impulse restarted, dock shows CarPlay with Home in front, map also on card 1 graphs. Hub map
stream published as available (-> 1). Not checked: a MAPA widget on screen (-> 2), driving, AA handover.

### Update 2026-12-02 13:20 (read-only checks)

- MAPA widget with CarPlay: not testable today, the phone session is Android Auto (widget shows the OSM map).
- TBT host card "frost": by design (ec5e0f9b, tbt-host-card.md 6.1) a static noise texture plus tint; a CSS
  backdrop blur never reaches the native map layers under the WebView. A real frost over the map needs a native
  blurred copy of the map under the card (proposal, not built).
- system_server OutOfMemoryError in rikka.shizuku.Jj.run: 6 crashes, all in the boot of 12-01 05:30 (first
  +2.5 h, then about every 75 min). None in later boots, none of which ran that long. Impulse runs about 155
  Shizuku commands per minute (ShizukuCmdStats: am stack list, dumpsys activity/audio). Lead, not proven: a
  per-command leak in Shizuku's server-side stream reader. Heap over 5 min (15-24 MB) shows GC noise, no trend.

### Update 2026-12-02 13:45

Native frost under the TBT card over the AA/CarPlay map: `ClusterCardFrost` (+ frostSource() in both map
hosts, projector wiring), design in tbt-host-card.md §10. Build ok, 1049 unit tests with the 11 known failures.
Not installed; the car's session today is Android Auto, which exercises the transform path.
## Backlog de configurações (nav / AA / CarPlay / A/C) — 25/11/2026

Só documentação; nenhum código alterado. Notas do owner para tocar depois, com o
mapeamento de código em `docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md`:
remover "Mover navegação para o cluster ao iniciar"; renomear/reposicionar
"Navegação do Android Auto no painel" (não é só texto: hoje só gateia o curva a
curva do tema); inventário de outras opções AA/CarPlay; remover o toggle "A/C pelo
Haval H6 3D" mantendo API; nova opção para manter o app de A/C do carro desativado.
Riscos: 4a muda o contrato da API do viewer; 4b perde a aba de A/C da nav-bar.
Comandos: só leitura (grep/sed). Testes: nenhum (não aplicável).

## Configurações nav/AA/A-C — implementação parcial — 27/11/2026

Itens 1, 4a e 4b do backlog implementados (detalhes e decisões no topo de
`docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md`). Item 2 aguarda decisão.
Arquivos: DisplayAppLauncher.kt, HvacPanelSuppressor.kt, HvacSuppressionPolicy.kt (+teste),
ServiceManager.java (guard do resume), StealthModeManager.kt, SharedPreferencesKeys.kt,
ViewerClimateBridgeService.kt, BasicSettingsScreen.kt.
Riscos: auto-start de AA/CarPlay passa a abrir no D0; viewer ganha a entrega do A/C sem
toggle; com 4b ligado a aba de A/C da nav-bar não abre. Sem teste no carro.
Comandos: gradlew :app:assembleDebug, :app:testDebugUnitTest (814, 1 falha pré-existente
de hash CRLF em SteeringWheelNativeConfigSourceContractTest). Nada commitado.

## Item 2 do backlog — 30/11/2026

CLUSTER_SHOW_NAVIGATION controla curva a curva e mapa no D3. v10: AaClusterDemandPolicy (+teste),
AndroidAutoClusterController, TelasScreen, SharedPreferencesKeys, ThemeBridgeImpl (comentário),
HvacPanelSuppressor (reconcile). CarPlay: worktree haval-carplay-nav-toggle. Nada commitado; sem
carro nem validação visual. v10: assembleDebug ok; 817 testes, 1 falha pré-existente (CRLF).
Próximo: instalar e testar no carro; juntar a parte CarPlay quando integration/carplay-v10 entrar.

## Barra inferior v2 "Grande" (90 px) e timeout de popups — 01/12/2026

Pref `bottomBarSize` (normal/large, padrão normal), só v2; em Configurações e no painel ⇅ da barra,
aplicada ao vivo. Altura e overscan em `utils/BottomBarGeometry.kt`: valores salvos seguem relativos à
barra de 60; a Grande soma 30 uma vez (depois do 3x de apps restaurados). Barra oculta mantém a faixa
de toque de 40. Tamanhos do layout em `V2Metrics`/`largeV2Metrics`; tile do app 72→56 conforme a quantidade.
Popups de ventilação/A-C, modos e HUDs de temperatura/volume fecham após 5 s sem toque (`PopupIdleTimeout`);
os HUDs continuam saindo 1 s após soltar.
Arquivos: BottomBarService, BottomBarUI, BottomBarV2Components, BottomBarState, SharedPreferencesKeys,
BasicSettingsScreen, DisplayAppLauncher, StealthModeManager, BottomBarBootReceiver + testes.
Riscos / conferir no carro: AA D0 em 1920x630 (toques, achatamento 12,5%), CarPlay D0 (30 px a mais sob a
barra), Impulse Home, YouTube, ocultar/mostrar a barra; app com override redimensionado pelo Impulse pode
guardar a faixa extra ao ocultar (comportamento que já existia com o overscan salvo).
Comandos: :app:assembleDebug, :app:testDebugUnitTest (825, 1 falha pré-existente CRLF),
BottomBarRenderTest no emulador (5 ok). Sem teste no carro.

### Update 2026-12-02 14:20: merged into v10 and pushed

origin feature/new-screen-enhancements-v10 = 5c889981 (fast-forward from 9bd2a061): local v10 up to e119ed2d plus
this branch. Conflicts: v10's single cluster navigation switch (new key) kept, host TBT settings kept; AA map
= v10 demand policy && navigation owner; stream hub keeps the CarPlay source; GlFanout camera BGR + CarPlay
branch. 1061 unit tests with the 11 known failures; CarPlay guards unchanged by the merge (127 run, same
failures before and after). The car runs the 13:47 build (frost) without 481247c5/e119ed2d/the bar option.
Frost on the car (13:48, CarPlay day map): soft blur under the card confirmed by screenshot; cost not
separable from gfxinfo (31% janky frames over 40 s for the whole app, no baseline).
Main checkout's local v10 is behind origin: fast-forward it when no session is editing there.

### Update 2026-12-02 18:55

Installed the merged v10 build (code of 5c889981) at 18:52:25, parked. The boot of 18:02 mounted the helper
by itself (CPCL_MOUNTED, one host reload); the install found it in place (CPCL_ALREADY) and kept the host.
No crash. Not checked: an iPhone session on this build, the camera at full rate/resolution.

## Cluster navigation switch: single switch and CarPlay gate (v10) — 2026-12-02

- Files: navigation/CarPlayClusterController.kt, ui/components/TbtCardSection.kt, ui/screens/TelasScreen.kt and docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md.
- Behaviour: CLUSTER_SHOW_NAVIGATION (default ON, new key) now gates the AA map, the CarPlay map and the TBT card. The only switch for it is in Telas "Exibição do cluster".
- Commands: `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`. The build passed. Tests: 1061 ran, with the same 14 failures as the baseline.
- Risks: not validated on the car. Turning the switch off while CarPlay is streaming should detach the map through reconcile("setting").
- Next: install on the car and check AA and CarPlay with the switch on and off. Delete the superseded branch and worktree feature/cluster-nav-toggle-carplay once the owner OKs it.

### Update 2026-12-02 20:05 (read-only investigation: steering keys, WARN dismiss, Shizuku OOM)

- Steering volume + BACK dead after installs: ROOT CAUSE PROVEN. `com.beantechs.inputservice` writes its per-scene key
  maps (`key_default_scene`, ...) into its own cache dir (ACache) only in `InputServiceApplication.onCreate`, and
  re-reads them on every key (`InputController.injectKeyEvent`). `/data` is 92% full (905 MB free; `/data/local/tmp`
  holds 2 GB of old APKs/traces), so `adb install` makes installd trim app caches: at 18:51 it emptied the cache of
  inputservice and ~12 other apps. From then on every key is received (logcat `BeanInputService ... s1={2006,1}`,
  2006 = METER_BACK) but maps to nothing: no volume, no BACK to Impulse (no `cluster_input_key` after the 13:47 and
  18:52 installs). The 19:56 WARN report is this. Recovery: reboot (or restart the inputservice process).
- Shizuku server OOM (`rikka.shizuku.Jj.run`): MECHANISM PROVEN IN CODE, not measured. Shizuku 13.6.0 r1086
  RemoteProcessHolder (`Fl`) links a DeathRecipient to the client's long-lived IShizukuApplication binder on every
  `newProcess` and never unlinks, so each command's holder + java.lang.Process stays reachable until Impulse dies.
  ~160 cmds/min (am stack list, dumpsys activity/audio); heap growth limit 96 MB; Jj.run is only where the 8 KB
  transfer buffer allocation fails. Fix belongs in Impulse: stop forking per command (binder calls via
  ShizukuBinderWrapper for the pollers, one persistent shell or a UserService for the rest).
- No code changed. Commands: adb/telnet reads, kill -3 of inputservice (stack dump only), apktool of the OEM
  inputservice and Shizuku APKs in the scratchpad.

### Update 2026-12-02 20:17: /data cleanup and reboot (owner approved)

Deleted from /data/local/tmp only the stale test APKs (impulse-*, viewer-*, havalh6*, h6-introfix), sys.trace,
sched.trace, v2all.log, abtest.log.1. Kept frida binaries, osm.tar, impulse_ce.tar, aa_patches, carplay_patches,
tailscale, themes, scripts. /data 92% -> 77% (2.4 GB free). Rebooted 20:10:25; inputservice ACache rebuilt
(18 key-map files at 20:10). After the reboot the car is on the home LAN at 192.168.1.69 (the PC left the
SoftAP). Steering keys not yet pressed/checked on this boot.

### Update 2026-12-02 20:20: bottom bar Grande at 80 px, wider normal gaps, "Configurações" shortcut

- Grande (v2 large) is now 80 px, not 90. The owner chose it from emulator renders at 70/75/80/90
  (BottomBarRenderTest#renderCandidateHeights). The large sizes still come from the 90 px design;
  largeV2Metrics blends each size between it and the normal bar by height. Fonts round to whole sp, because
  half sizes made Michroma's "ENVIAR" read "ENMAR". Overscan follows automatically: +20 px for Grande, AA at 1920x640.
- Normal v2 dock gap is 12 dp (was 10). 14 would push out the dynamic slot with 7 pinned apps (new unit test).
- In the apps popup, the "Ajustes" shortcut is now "Configurações" with the GWM logo.
- Files: utils/BottomBarGeometry.kt, models/BottomBarState.kt, ui/components/BottomBarV2Components.kt,
  ui/components/BottomBarUI.kt, BottomBarGeometryTest, BottomBarV2LayoutBudgetTest, androidTest BottomBarRenderTest.
- Commands: `gradlew :app:testDebugUnitTest -x installCarPlayAgentDependencies` (bar suites all pass;
  CarPlayBootstrapRootTest, CarPlaySafetyPublicationGateTest and SteeringWheelNativeConfigSourceContractTest fail
  the same without this change: /bin/sh and CRLF on Windows), `gradlew :app:assembleDebug` passed, and
  BottomBarRenderTest ran 6/6 on emulator hudtest.
- Build note: on Windows `installCarPlayAgentDependencies` cannot start `npm` (Gradle Exec needs npm.cmd), so builds
  need `-x installCarPlayAgentDependencies` while node_modules exists. Not fixed.
- Risks: not checked on the car (AA at 640, CarPlay D0, hide/show). Popups keep their normal size above the taller bar.
- Next: install on the car, check Grande + normal with 7 apps, and check AA above the bar.

### Update 2026-12-02 19:40: Impulse CPU with the CarPlay map (measured, not fixed)

Build 13ada156 installed 19:26. 30 s sample, CarPlay map live on D3, Impulse Home in front with camera + map
widgets: Impulse 26.7 s of CPU in 29.8 s (about 89% of one core). Per thread: impulse-streams 18.6% (GL fan-out for
the widgets), RenderThread 16%, main 10%, Chrome_InProcGpu 9.6% (theme WebView), Adreno driver threads 8.9%,
impulse-cam-reader 5.2%, hwuiTask1 3.8%, CarPlayClusterLink 2%. The app's windows drew 16 frames/s.
Lead: each map frame on the D3 TextureView redraws the projector window (RenderThread + WebView functor);
the frost's getBitmap at 5 Hz also goes through RenderThread. Not yet separated by an A/B.

### Update 2026-12-02 20:02: first A/B with the perf switches (87090b39 installed 19:56)

25 s per run, CarPlay map live, % of one core (Impulse total / RenderThread / adreno / surfaceflinger):
all on 21.6/5.9/1.5/6.3; frost off 20.9/5.1/0.8/6.7; widgets off 26.6; map off 14.9/0.9/0.1/27.4;
all off 26.2; all on again 53.3 (streams 14.2, adreno 5.9). Not controlled: YouTube was in front for the first
runs and Impulse Home's widgets appeared during the last ones (streams 0 -> 14%), so only frost (~1%) and the map
view (~6-7% in RenderThread + driver) are separable. surfaceflinger jumps from ~6% to ~27% at the third run for an
unknown reason (screen change on D0?). Rerun with Impulse Home in front for the whole series.

### Update 2026-12-02 20:08: A/B rerun with Impulse Home in front (camera + map widgets)

% of one core (total / streams / RenderThread / adreno): all on 54.5/13.6/6.8/5.8; frost off 44.0/11.8/3.9/4.8;
widgets off 39.3/7.4/5.1/1.5; map off 32.9/10.7/1.5/3.2 (YouTube was in front for this run); all off 30.0/6.3/1.4/0.2;
all on again 33.7/5.3/6.3/2.5. Same settings gave 54.5 and 33.7: the widgets' load varies a lot, so only the
direction is reliable. Reading: widget drawing ~6-8% in impulse-streams plus ~4% driver (texture uploads stay when
switched off, ~6%); the CarPlay map's window redraws ~5% RenderThread plus driver; frost 1-3% (its getBitmap goes
through RenderThread). Base without the three ~30%. surfaceflinger ~30% system-wide throughout.

### Update 2026-12-02 20:35: SurfaceView build installed, NOT verified

ea1c777a installed 20:30:46 (car rebooted ~20:10, IP .151; helper mounted at boot). No CarPlay session after the
install (carplay_session stopped), so the new map path, the frost source and the CPU saving are all unchecked;
the A/B run at 20:33 had no map and is not comparable (theme WebView GPU 20-34%, cause unknown). Next: with
CarPlay guiding, check surf_d3 screenshot, logcat CarPlayClusterGl errors, then rerun impulse-ab.sh. Not pushed.

### Update 2026-12-03 07:25: SurfaceView map VERIFIED on the car, CPU A/B

ea1c777a (installed 2026-12-02 20:30) with CarPlay guiding: map live on D3 at 07:20:47 ("map window=0,0,1920,720"),
SurfaceFlinger lists the new SurfaceView, no CarPlayClusterGl errors, screenshot shows fades, theme on top and the
frosted card. A/B 25 s per run (`smoke/ab.rt`), YouTube/Home in front, no widgets active, % of one core
(Impulse total / RenderThread): all on 18.2/2.0; frost off 13.2/0.9; widgets off 18.1; map off 12.8/0.7;
all off 13.1; all on again 19.3/2.6. RenderThread with the map fell from ~5.9 (TextureView) to ~2.0. The map itself
now costs little; most of the remaining ~5% is the frost (readback + ImageView invalidate at 5 Hz).
All debug.impulse.* switches set back to 1. Pushed to origin v10 after merging edad9788.
Next (optional): cheaper frost (lower rate, or capture only when the map frame changed); same SurfaceView path for AA.
### Update 2026-12-02 20:35: plan written (no code)
`docs/handoff/PLAN-BOOT-BACK-AND-SHIZUKU-2026-12-02.md`: pre-start BACK detection (needs one cold-boot trace to find
a warning-onset source first), Shizuku persistent-shell transport then binder reads for the 3 hot pollers, and an
inputservice cache watchdog. Measured on the new boot: 159 Shizuku cmds/min, ~100% from 3 DisplayAppLauncher helpers.

### Update 2026-12-03 07:20 — warn delay report (boot 06:32)
- inputservice ACache intact (files rewritten 07:15), /data cleanup holds → not the cache-trim failure.
- cluster-events-20261203: tirepress card 06:32:23 → first BACK reaching Impulse 06:35:22, cleared at once; belt card 07:00:13 → first BACK 07:00:44, cleared at once. No warning/BACK events 07:07–07:14.
- logcat had rolled (starts 07:13:51), so we cannot see whether earlier BACK presses reached the OEM inputservice. Next step: durable key trace (plan doc step 1) or pull logcat within 2 min of a repro.
- Side finding: `webview_watchdog_reload card=3 screen=aircon` every ~15 s all boot (162 since 06:32) — the theme heartbeat stalls on the aircon screen. Not investigated.

### Update 2026-12-03 — boot key trace (plan section 1, step 1) implemented
- New `app/src/main/java/.../diagnostics/BootPrestartTrace.kt` + `app/src/test/.../diagnostics/BootPrestartTraceTest.kt`.
- `ServiceManager.java`: new `onInputListenerRegistered(mode)` after both registrations → durable `input_listener_registered` + `BootPrestartTrace.captureOnceAsync`. Only change in that file.
- One Shizuku command per boot (`sh -c "logcat -d -b all -v epoch | grep -iE …"`), only if uptime < 5 min. No behaviour change.
- Build: `:app:assembleDebug -x installCarPlayAgentDependencies` OK in the shared checkout (the npm Exec task cannot start `npm` from Gradle on this Windows box: pre-existing). Unit tests could not compile in the shared checkout because a parallel session's in-progress UI work leaves `DriveModeBadgeTest`/`FanDragStepTest` unresolved; a clean-worktree test run then failed with "disk full" on the PC (C: 3.9 GB free), worktree removed. BootPrestartTraceTest has NOT run yet.
- Not committed, not installed on the car. Car test (owner): cold boot with a visible warning, press BACK before Impulse is up and again 3+ s later; then pull cluster-events and grep `boot_prestart|input_listener_registered`.

### Update 2026-12-03 07:40: Grande 75 px, adaptive dock gap, swipe DOWN closes an app, bigger app icons (installed)

- Grande (v2 large) is now 75 px (BottomBarGeometry.LARGE_HEIGHT_DP; it blends from the 90 px design).
  AA above it should be 1920x645.
- The standard v2 dock gap adapts (normalV2Metrics): 22 dp with few apps, narrowing to 12 dp with a full
  dock (7 apps + projection), always leaving room for the dynamic slot. The large bar keeps its own gap.
- App glyphs are 4 dp bigger (appTile - 10) inside unchanged tiles, so the dock width does not change.
- Closing an app is now a swipe DOWN on its tile (dockSwipeDownToClose), so a swipe up that starts on a tile
  reaches the bar's swipe-up action. Swiping down elsewhere on the bar still hides it.
- Built in a separate worktree (../haval-bar-build, HEAD + only these hunks), because Config Reorg had
  uncommitted work in the same files. Committed with git apply --cached; that work was left unstaged.
- Commands: `gradlew :app:testDebugUnitTest --tests "*BottomBar*" :app:assembleDebug -x installCarPlayAgentDependencies`
  passed. Installed on the car 07:39 (push + pm install -r -t), then `cmd package compile -m speed -f`.
  The car screenshot shows the bar up. Gestures and Grande are not yet tried by hand.
- Disk: C: hit 0 MB free mid-build. Stopping the hudtest emulator freed ~3.8 GB; 2.5 GB free after the build.
- Correction 07:45: the 07:39 install was cut from edad9788 and lacked ea1c777a (CarPlay SurfaceView). Merged
  origin v10 (6cda29d4) and reinstalled from it at 07:45:34 + compile -m speed.
- Next: owner tries swipe-down close, the gap, and Grande 75 on the car.

## Service on the main screen: swipe-up buttons and the cluster projection service — 2026-12-03

- Files: models/BottomBarState.kt (SwipeUpAction only), models/SharedPreferencesKeys.kt, services/BottomBarService.kt, ui/components/BottomBarUI.kt (performSwipeUpAction only), ui/components/ServiceChoiceButtons.kt (new), managers/ClusterServiceStartLatch.kt (new), managers/AndroidAutoClusterController.kt, navigation/CarPlayClusterController.kt, ui/screens/BasicSettingsScreen.kt and ui/screens/TelasScreen.kt. Test: models/ServiceChoiceTest.kt.
- Behaviour: the swipe-up options are now selector buttons, with Impulse Home first while it is installed. "Iniciar serviço na projeção no cluster" is in Telas, below the AA/CarPlay switch, and uses the same options (CLUSTER_PROJECTION_START_ACTION/_PACKAGE). It fires when the app is moved to D3, and once per trip when the AA/CarPlay cluster map starts.
- Commands: built in an isolated worktree that had only these hunks, with `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`. The build passed. 1067 tests ran with the same 14 pre-existing failures.
- Risks: not tested on the car. The chosen app can cover AA/CarPlay on the main screen when the map starts. An older build reads "impulse_home" as Impulse Drive. The main checkout is shared with other sessions, so stage hunks only. The C: drive ran out of space during one build.
- Next: on the car, test swipe up with Impulse Home installed and uninstalled, and the service start for AA and CarPlay on a trip.

### Update 2026-12-03 07:55: CarPlay card frost drawn by the GL renderer (5a883220, merged as 01767cae)

- Change: with CarPlay's map, ClusterCardFrost no longer reads a 240x90 copy back and redraws its ImageView at 5 Hz.
  It hands the card rectangle to CarPlayClusterRenderer.setFrost (Source.drawFrost); the renderer draws each new
  frame small into its texture and, inside the card's rounded rectangle, shows a 9-tap blur of it in the same
  pass. Android Auto (TextureView) keeps the ImageView path. Files: projectors/CarPlayClusterRenderer.kt,
  ClusterCardFrost.kt, CarPlayClusterVideoHost.kt.
- Commands: `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`:
  build passed; 1063 tests, the same 14 Windows failures (CarPlayBootstrapRootTest, CarPlayResidentProofTest,
  CarPlaySafetyPublicationGateTest, SteeringWheelNativeConfigSourceContractTest).
- Car: installed 07:52:10 (parked check in the script), merged with the bar session's 6cda29d4/5dc3ffcc so its
  bar changes stay. Map live 07:52:24. Frost proven by screenshots with debug.impulse.frost 0/1: the difference
  follows the map's edges and stops at the card's rounded border.
- A/B (Impulse's own app in front on D0, so the base is high: ~43%): total all_on 46.3 / widgets_off 43.3 /
  map_off 43.8 / all_off 43.2 / all_on_again 49.3; RenderThread 9.9 / 8.9 / 10.4 / 10.2 / 11.3. The frost and the
  map no longer show in RenderThread (before: frost off took RenderThread 2.0 -> 0.9 and total -5). The frost_off
  run (72%, streams 9.4) had widgets streaming and is not comparable. surfaceflinger ~17% with the map vs ~10%
  without: composing the map surface, outside Impulse.
- Risks: blur look differs slightly from the CPU box blur (not compared side by side by the owner).

### Update 2026-12-03 07:55 — install of the boot trace was overwritten
- 07:48 installed this checkout's APK (built 07:28, contains BootPrestartTrace). Verified on the car: `input_listener_registered mode=explicit` at 07:48:26.
- 07:52 the CarPlay session installed `haval-carplay-test` (integration/carplay-v10 @01767cae, APK 187402504 B, built 07:49) over it. That APK has NO boot trace (`grep -c boot_prestart_trace base.apk` = 0): my 3 files are still uncommitted here, and the other session committed its own work on v10 (489fc88e, e42f5342), which was merged into integration.
- Installed build is `status=speed`; inputservice ACache intact; /data 83%.
- To get the trace onto the car it has to be committed on v10 and merged into integration/carplay-v10 (the car build source), then built and installed from there.

### Update 2026-12-03 — one branch for all sessions (owner's decision)
- All sessions work in the main checkout on `feature/new-screen-enhancements-v10`; `integration/carplay-v10` (haval-carplay-test) and `bar-work` (haval-bar-build) are retired. Backups: `backup/v10-local-20261203`, `backup/integration-carplay-v10-20261203`, `backup/bar-work-20261203`.
- origin v10 = `35d5c014`: origin 6628165c + CarPlay frost (3683e308, c3f59c3d) + boot trace (35d5c014). The local duplicate e42f5342 (same code as 6628165c) was dropped. App code identical to the integration tip.
- Tests (run in haval-carplay-test, same app code): 1072, 14 failed = the known Windows-only CarPlayBootstrapRoot/ResidentProof/SafetyPublicationGate/SteeringWheelNativeConfigSourceContract; BootPrestartTraceTest 4/4.
- Main checkout: test compile fails on DriveModeBadgeTest/FanDragStepTest "Unresolved reference" although the built classes contain the functions. Not resolved; try deleting app/build/kotlin.
- The car still runs the 07:52 CarPlay build (no boot trace). Next: build v10 and install, then the owner's cold-boot test with a warning showing.
- Rules sent to the CarPlay and bar sessions: add only own files, small commits, `git pull --rebase` before push, build/install from v10.

### Update 2026-12-03 13:07: car runs v10 531112e9 (CarPlay session)

Installed the main checkout's debug APK (v10 531112e9: bar + settings + GPU card frost + boot trace) at ~13:05 via
`adb install -r -t` after the script read gear 3 / speed 0, then `cmd package compile -m speed -f`. Impulse
started 13:05:58; CarPlay session active 13:06:02, cluster map live 13:06:05; the D3 capture shows the map with
the frosted card. Helper mounted (CPCL_ALREADY), starts=0. Boot trace, bar and settings not checked by this session.


### Update 2026-12-03 13:10: Grande 70 px with the side groups moved in, narrower standard gap, WARN label alternates

- Grande (v2 large) is 70 px. Temperature and seat move inwards by up to 40 dp (largeSideInwardDp), taking only
  the room the current dock leaves. With 4 apps that is the full 40; a full dock gets little or none, so the move
  never costs a tile size or the dynamic slot. The dock computes it and publishes BottomBarState.largeSideInwardDp;
  the side groups glide to it (250 ms). Fan and volume sit halfway between centred and against the dock
  (fanVolumeTowardDock 0.5). Large-bar dock gap unchanged, as the owner asked.
- The standard v2 dock gap is now 12-16 dp (22 was too wide on the car).
- Minimalist 1.0.13: while a warning is up, the WARN label alternates 2 s "WARN" / 3 s "PRESS" + a back arrow
  (own inline SVG, not the Flaticon art). One setTimeout chain, stopped when the warning clears and in cleanup.
- Checks: bar unit tests pass (15 layout, 4 geometry); BottomBarRenderTest 6/6 on the emulator; Minimalist built
  (node --check ok). In the browser, window.control('warningActive', true) showed WARN at 0 s, PRESS at 2 s,
  WARN at 5 s, PRESS at 7.5 s; turning it off hides the label and clears the timer.
- Gotcha: a built theme served from a folder that also holds its theme.xml and images stayed blank in a
  plain browser; served alone it works. A preview artifact, not a theme bug.
- Minimalist 1.0.13 still needs publishing to the bobaoapae/preview catalog (netseek cannot push there).

### Update 2026-12-03 — Shizuku persistent shell (plan section 2, step 1)
- New `utils/ShizukuPersistentShell.kt` + `utils/ShizukuPersistentShellTest.kt` (11 tests); hook in `ShizukuUtils.runCommandAndGetOutputImpl`; `PerfSwitches.shizukuShell()` (debug kill switch `debug.impulse.shizuku_shell 0`). Details in the plan doc.
- Tests: full suite in the main checkout, 1084, 14 failed = the known Windows-only four classes. The main checkout's "Unresolved reference" test-compile error went away after deleting `app/build/kotlin`.
- Not on the car yet. Car checks: ShizukuCmdStats rate unchanged, `shizuku_shell_*` events in cluster-diagnostics (expect 2 starts per Impulse start), shizuku_server heap flat over 2+ h, kill shizuku_server mid-run → shells respawn (events show stopped/started), and AA/CarPlay top-app detection still correct.
- Boot trace: on the car since 13:07 (bar session installed v10 3adf87ef). Owner's cold-boot test still pending.


### Update 2026-12-03 13:35: WARN / PRESS label in every theme (bar session)

Commit f47edc0a, pushed to v10. Every theme with the red WARN label now alternates 2 s "WARN" with 3 s "PRESS" + a back-arrow icon, as Minimalist 1.0.13 does. It is one setTimeout chain, stopped when `warningActive` clears and in cleanup.
- **v1.0 Default 1.4.53:** bundled in the APK, so `res/raw/app.html` and `assets/Default/theme.xml` changed.
- **Legacy themes:** Basic 1.0.9, BasicLight 1.0.9 and Default 1.1.7, rebuilt from `source/noncontract/*` and copied by hand into `Themes/Basic/index.html`, `Themes/BasicLight/app_light.html` and `Themes/Default/{app,index}.html`. The noncontract `inline.js` copy to `source/app/...` always fails (stale path); that is harmless.
- **Skipped:** SportRed/SportRedLite have no source and are SHA-pinned by `validate_sport_themes.sh`; ApexGT has no WARN label.

Validation:
- `node --check` passes on every built module.
- In the browser, all four themes show WARN at 0.5 s, PRESS at 2.5 s and WARN at 5.5 s, and turning the warning off hides the label and clears `show-press`.
- BasicLight never runs its inline module in a plain browser (neither the HEAD build nor the new one), so it was tested by re-importing the module. Not a regression.

Not done:
- **No new APK is on the car.** The working tree holds another session's uncommitted projector refactor (ClusterMapRenderer rename), so no APK was built from it. The car's active Minimalist is already 1.0.13 with WARN / PRESS.
- **Catalog:** Minimalist 1.0.13 and the legacy themes still need publishing to the bobaoapae/preview catalog.
- **Correction:** the 13:07 block above says "car runs v10 531112e9"; the bar install at 13:07 was 3adf87ef.

### Update 2026-12-03 13:45: legacy themes reverted (bar session)

The owner said the non-contract themes don't need WARN / PRESS. deed9688 restores Basic, BasicLight and the legacy Default (sources and `Themes/`) to their state before f47edc0a; v1.0 Default 1.4.53 keeps it. ApexGT (v1.0, 1.0.21) has no warning label at all: it never subscribes to `warningActive`, so adding one would be a new feature, not a port.

### Update 2026-12-03 13:50 — first boot trace (reboot 13:43 by the CarPlay session, no BACK test)
- `boot_prestart_trace lines=7 firstLineElapsedMs=17186`, captured 1.1 s after `input_listener_registered` (uptime 18.6 s); shells started at 13:44:07.
- Lines: OEM `Its_IntelligentVehicleControlService` (IVC, pid 2521) logs at W `onDataChanged==> key: <car key>, value: <v>` and `onDataChanged send_package: <subscriber>, key ...` — here engine_oil_low_pressure_warning / oil_low_warning = 0 at 17.2 s, i.e. as Impulse subscribed. IVC is a candidate onset source; still unknown whether it logs warning changes before any app subscribes. No keyevent lines (nobody pressed keys).
- Still needed: owner's cold boot with a warning showing + BACK before Impulse.
- Shizuku shell: car rebooted 13:43 (and CarPlay session installed v10 8095b9ca + its uncommitted AA-map change at 13:37), so the server heap reset; memory loop restarted 13:46 (/data/local/tmp/shzloop.sh, 12 samples × 10 min, log shzmem.log). Before the fix: 23-24 MB post-GC after 21 min of Impulse uptime; after: 2.7 MB at 13:31, 3.5 MB at 13:45.


### Update 2026-12-03 14:00: Telas theme list fixes + Minimalist traction styles (bar session)

Commit f87cfae7, pushed to v10.

Telas:
- **Config dialog:** cards are keyed by theme, so an open config dialog no longer jumps to another theme when the downloadable catalog loads.
- **Settings list:** an installed theme now uses its own settings list, not the catalog copy's (which could be a different version).
- **Order:** the selected theme always leads the row.

Minimalist 1.0.14:
- **New setting:** `traction_icon_style` (Nenhum / Carro / Texto / 4x4) replaces `show_traction_icon`.
  - Texto shows FWD, RWD or AWD while driving, and REG while only recovering energy.
  - 4x4 shows only while both axles drive.
  - A stored "off" maps to Nenhum.
- **Fix:** `hide-traction-icon` was never cleared once set.

Contract extension, documented in THEME_GUIDE:
- **Tag:** optional `<optionImages>` on a combo. The dialog draws picture buttons, and animated WebP plays via ImageDecoder.
- **Older apps:** they ignore the tag.
- **Previews:** made by `scripts/make-traction-previews.py`, copied into `Themes/` by inline.js.

Validation:
- `assembleDebug` and the `*Theme*` unit tests pass.
- In the dev preview, every style switches, and the labels read AWD (with 4x4 on), FWD, RWD, REG, then blank.
- 1.0.14 is pushed to the car's theme folder.

Not done:
- **APK not installed:** the working tree still holds another session's uncommitted projector refactor, so the picture buttons and Telas fixes are not on the car.
- **Not seen on the car:** on the current APK the setting shows as text pills.

### Update 2026-12-03 13:55: Android Auto's cluster map in its own SurfaceView, GPU card frost (CarPlay session)

- Change: CarPlayClusterRenderer is now the neutral projectors/ClusterMapRenderer (thread name and a source
  rectangle as parameters; CarPlay passes "CarPlayClusterGl" and the panel, so it draws as before). In tee mode
  AaClusterVideoHost shows the map in a SurfaceView the size of mapBounds(): the GPU tee draws into a renderer's
  input (fanout.addLocalMapOutput), the shader does the left/right fades, the native-card edge fade, the 175 px
  shift + crop (streamRect) and the card frost. Without the tee, or if GL fails, the old TextureView path runs
  unchanged. No map fades (a transparent SurfaceView shows the car's cluster). debug.impulse.map/frost work for AA.
- Commands: `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`:
  build passed, 1084 tests, the same 14 Windows failures. The car APK was built in a clean worktree (v10
  8095b9ca + these files) so other sessions' uncommitted theme edits stayed off the car.
- Car: installed 13:37:33 (parked check), parked reboot 13:43:43. CarPlay map + frost still work after the
  rename (live 13:37:43). AA: log `CLUSTER map view=surface`; Android phone guiding at 13:49, D3 capture shows
  the map centred on the vehicle, left fade and the fade into the native card. Frost: with debug.impulse.frost
  1 vs 0 the edge energy in the card margins drops (8.98 -> 6.84) while the map below the card is unchanged.
- A/B (Impulse Home in front, its widgets streaming in the first four runs, so totals are noisy):
  RenderThread all_on 1.3 / frost_off 1.1 / map_off 1.1 / all_off 1.3: the AA map and frost no longer cost
  RenderThread. No AA TextureView baseline was measured (CarPlay's was ~5 % RenderThread).
- Risks: the AA map now appears/disappears without the 300 ms fade; not checked while driving or across a card
  change mid-route; non-tee mode untouched and untested here.

## Bar config popup and bar tweaks — 2026-12-03

- Files: ui/components/BottomBarConfigDialog.kt (new), ui/screens/BasicSettingsScreen.kt (the bar card's inline options moved into the popup), res/drawable-nodpi/bar_preview_*.webp (the real bar, cropped), androidTest ui/BottomBarConfigRenderTest.kt, ui/components/BottomBarV2Components.kt and BottomBarUI.kt (swipe up to close again, Normal gap -2dp, Grande temp +2sp and seat glyph x1.15), test BottomBarV2LayoutBudgetTest.
- Commands: built in throwaway worktrees with assembleDebug and assembleDebugAndroidTest. Full unit run: 1084 tests, only the 4 known failing classes, after the gap test was updated. Renders were made on the hudtest emulator (BottomBarConfigRenderTest, BottomBarRenderTest#render7Apps), and the emulator was stopped afterwards.
- Risks: not tested on the car. A swipe up that starts on a dock tile closes the app again instead of running the bar's swipe-up action. When the bar's look changes, regenerate the popup's bar pictures with BottomBarConfigRenderTest#renderRealBarsForPreviews.
- Next: owner checks on the car. The owner's message had an empty item 3, so ask what it was.

### Update 2026-12-04 00:40 — why BACK reaches the warning code late (investigation, no code)
- Path: inputservice binder thread → ServiceManager logs `cluster_input_key` → `dispatchServiceManagerEvent` → InstrumentProjector2 `eventListener` → `ensureUi` = post to the app MAIN looper → `cluster_input_key_projector` → `dismissWarnings()` (which reads System.currentTimeMillis() there, so lockout age and the next card's topSince are measured at handling time, not press time).
- Delay key→projector, 12-02..12-04, 39 pairs: median 3 ms; slow ones all BACK, all 2–6 min after a boot: 6310/4258 ms (18:52:31/33, main thread frozen: watchdog check itself ran 1.5 s+ late, missedHeartbeatMs=21520), 1540 ms (20:25:12, during a 1.37 s warning theme push), 541 ms (23:41:05, nothing logged), 270 ms (12-02 13:01).
- `webview_watchdog_reload` (725×/day on 12-03, every 15 s while the theme is visible) is NOT a reload: v1.0 Default/Minimalist never call `Android.heartbeat()` (only ApexGT does), and no `cluster_webview_loading reason=WATCHDOG_RELOAD` ever follows, i.e. `webView` is null where it fires. Log noise only; useful as a main-thread stall hint when missedHeartbeatMs > ~20000.
- Each BACK is handled by two projector instances (screen=main_menu and screen=unknown), each with its own warning state and lockout; at 20:25:13 one ignored and the other dismissed the same press. To review.
- Suspects for the main-thread stalls, unproven: WebView GPU alloc freezes (known), Shizuku commands run ON the main thread (ShizukuCmdStats `[MAIN]`: am stack list ~11/min, dumpsys activity, HvacPanelSuppressor pm/am) — with the new 2-shell pool a main-thread call can now queue behind two background commands (risk introduced by 8095b9ca; heavier at boot).
- Proposed next: (1) durable main-looper slow-message monitor (message >200 ms → target/callback + sampled main-thread stack); (2) shell pool: main thread never waits for a shell (tryLock only, else one-shot newProcess) + durable event when any caller waits >100 ms; (3) then the press-time fix for dismissWarnings.

### Update 2026-12-04: Minimalist 1.0.15, regen and RPM picture styles (bar session)

- `show_regen_icon` and `show_rpm_icon` (booleans) are replaced by picture combos, like `traction_icon_style`:
  - `regen_icon_style` (`regenIconStyle`): Nenhum, Estático (default, the old look), Dinâmico. Dinâmico pulses the REGEN label and the lit bars white → #3ee08a → white (1.4 s) while `powerState === 'regen'`. dashboardInfo.js toggles `.regenerating` on the indicator; the keyframes only apply under `.regen-style-dynamic`.
  - `rpm_icon_style` (`rpmIconStyle`): Nenhum, Dinâmico (default, the existing ring).
  - A stored `showRegenIcon` / `showRpmIcon` of false becomes Nenhum (`migrateLegacyIconSwitches`), unless a style was already chosen.
- Previews: `scripts/make-traction-previews.py` now also draws regen-{none,static,dynamic}.webp and rpm-{none,dynamic}.webp; the traction files came out byte-identical.
- Validated: `npm run build`; in the dev preview, classes and display for every style, `.regenerating` follows powerState, the animation runs only for Dinâmico + regen, and its colours at 0/350/700/1050 ms.
- Not done: not on the car, and not published to the bobaoapae/preview catalog (same as 1.0.14). The app picture buttons need f87cfae7 or newer; older apps show text pills.

### Update 2026-12-04 — main-thread stall monitor + shell no-wait rule
- New `diagnostics/MainThreadStallMonitor.kt`, started first thing in `App.onCreate`: a daemon thread pings the main
  looper every 100 ms; a ping pending >= 200 ms samples the main stack every 150 ms (max 8). Durable event
  `main_thread_stall` (stallMs, uptimeMs, startedAgoMs, samples, stack0..2 = "xN frames innermost first"), max 1/s.
- `ShizukuPersistentShell.run`: the main thread only takes a free shell; if both are busy it returns null (one-shot
  `newProcess` fallback). Events (max 1 per 5 s, with counts): `shizuku_shell_main_fallback`, and
  `shizuku_shell_wait` when any caller waited >= 100 ms for a shell (waitMs, onMain, command head).
- Tests: MainThreadStallMonitorTest (3), ShizukuPersistentShellTest +3 (acquire); build + those suites green.
- Read on the car: `grep -E "main_thread_stall|shizuku_shell_(wait|main_fallback)" cluster-events-YYYYMMDD.log`.
- Risk: monitor costs one tiny main-thread message per 100 ms; samples take `Thread.getStackTrace` only during a stall.

### Update 2026-12-04 07:15 — first on-car readings (26deb79e installed 07:13, speed-compiled)
- Monitor works. Startup stalls 07:13: 3.44 s in `ServiceManager.startClusterHeartbeat` (synchronized; main thread
  blocked on the ServiceManager monitor from `onServiceConnected`:955), 2.59 s `ProjectorManager.ensureProjectors`,
  1.85 s first WebView draw; later 221 ms = main thread itself running `am stack list`
  (`BottomBarService.isAndroidAutoMediaSessionReadyForDashboard` -> `DisplayAppLauncher.getStackList`), 646 ms a11y binder.
- Morning boot 06:32 (owner: "dismissed but another warning behind"): Impulse had 2 cards (door + tirepress) and the
  car's list had 2 (`Msg_IP_..._001`, `_007`), so the card behind is expected. 4 BACKs: 06:32:58.4 and 06:33:00.1
  ignored (door card re-appeared at 58.7 after the door toggled, lockout restarted), 06:33:01.98 cleared door,
  06:33:06.68 cleared tirepress. The DISMISS theme push took 1207 ms and the next BACK waited 1.23 s.
- Next: find who holds the ServiceManager monitor at startup; move main-thread shell calls off the main thread.

### Update 2026-12-04 07:35 — who holds the main thread at startup (investigation, no code)
Data: cold boot 07:20 (uptime 12-74 s) + app restart 07:13, all from `main_thread_stall`.
- **ServiceManager lock.** `ServiceManager.initializeServices` is `synchronized` and runs for seconds. `ForegroundService`
  starts it from two places: `backgroundHandler.post(shizukuBinderReceived)` (background) and
  `Shizuku.addBinderReceivedListenerSticky(this::shizukuBinderReceived)` with NO handler = main looper. At cold boot the
  binder arrives late, the sticky listener wins, so initializeServices runs ON MAIN (stall 2.6 s at uptime 21 s: one-shot
  shell read + queryBinder + dispatchAllData broadcasts). At 07:13 it ran on the background thread and main blocked 3.4 s in
  `onServiceConnected` -> `startClusterHeartbeat` (also `synchronized`) waiting for it.
  Also: `removeBinderReceivedListener(this::shizukuBinderReceived)` builds a new method ref, so it never removes anything (pre-existing).
  Fix proposed: sticky listener with `backgroundHandler` (API 13.1.5 has the overload, checked with javap), one listener field;
  `onServiceConnected` posts `startClusterHeartbeat` to ServiceManager's background handler.
- **Shell commands on main (steady state, likely BACK lag source).** `DisplayAppLauncher` `am stack list` / `dumpsys activity`
  / `dumpsys audio` called on main from: accessibility `onAppWindowChanged` (2.56 s at 55 s), `InstrumentProjector2.updateVirtualClusterVisibility`
  inside the ensureUi event listener (1.7 s at 30 s), `BottomBarService.isAndroidAutoMediaSessionReadyForDashboard` (Main coroutine,
  220-520 ms, repeats), `InstrumentProjector.onCreate`. Fix needs a cached/background stack snapshot — touches CarPlay/AA paths, separate.
- Others: 5.0 s WebView init blocked in `ConnectivityManager.getActiveNetwork` binder (28.7 s), 4.0 s BottomBar compose at 17.9 s,
  1.0 s `updateNativeMaskViews` decoding the background bitmap on page finish; D3 projector needed RETRY_1 (28 s).

## Fix: blank AA/CarPlay map on D3 after cb5b4259 — 2026-12-04
- Cause: `ClusterMapRenderer.drawQuad` set the `uSmall` sampler only while the frost was on, so `samplerExternalOES`
  and `sampler2D` both sat on unit 0 and every draw failed with GL_INVALID_OPERATION (0x502). Blank D3 map whenever
  the card was opaque. The 13:49 check missed it because that card was translucent.
- Fix: `uSmall` always points at unit 1 (texture 0 bound when there is no frost); GL draw errors are reported (max 3).
- Safety net in `AaClusterVideoHost`: 3 s after the surface turns on, if the renderer drew no frames while the tee
  is fresh, fall back to the TextureView path (`fallback reason=no_renderer_frames`).
- Durable trace (cluster-diagnostics): `aa_cluster_map` (view, surface, check, renderer_error, renderer_failed,
  fallback) and `aa_cluster_map_local` (added, add_failed, lost, first_frame) from `GlFanout`.
- Car 2026-12-04 07:24 (main-checkout build 00:59, which contains these files), cold boot, AA guiding, opaque card:
  `check rendererFrames=84 teeAgeMs=18`, no 0x502, map visible on D3 (screencap -d 4).
- Not checked: CarPlay map on D3 after the fix (same renderer); Impulse Home launch on projection; the D3
  `setAppDefaultDimensions` 280,0 1360x720 -> 0,0 1920x720 switch when the map goes live (theme behaviour, unchanged here).
- Files: projectors/ClusterMapRenderer.kt, projectors/AaClusterVideoHost.kt, streams/GlFanout.kt.
- Build: clean worktree `assembleDebug testDebugUnitTest -x installCarPlayAgentDependencies`: APK OK; 1127 tests,
  14 known Windows failures (CarPlayBootstrapRoot/ResidentProof/SafetyPublicationGate, SteeringWheelNativeConfigSourceContract).

### Update 2026-12-04: Grande bar — override pinned right, 6 apps at 55dp, 5 s popups (bar session)

- Grande (large v2) bar:
  - The override (SwapVert) button no longer drifts left with the inward shift. Its trailing space is fixed at the unshifted mirror of the Enviar/Trazer strip, and the shift goes into `overrideGap`, so the right temperature and seat mirror the left ones.
  - The dock holds one app fewer (6 + projection, or 7), via `LARGE_DOCK_APP_REDUCTION`. Tiles are capped at 55dp (`LARGE_APP_TILE_CAP_AT_90_DP` = 65 at the 90dp reference) and the gap is the blend + 1dp (11.5dp at 70dp). A full dock is 787dp (was 802). Apps past the limit stay in Telas but are not docked.
- Popup timeouts: tapping temperature or volume used to close the swipe HUD after 1 s, and the fan's AC menu after 5 s. They now all use `POPUP_IDLE_TIMEOUT_MS` (5 s), and so do the classic bar's vertical sliders (was 3 s). The 1 s close after a swipe/drag is unchanged.
- Validated: `BottomBar*` unit tests in a clean export (104 tests, 0 failures, including the new `largeBar_overrideStaysAtTheRightEdgeWhileTemperaturesMoveInward`).
- Not tested on the car.

### Update 2026-12-04 07:45 — startup off-main fix (c00c58cf, pushed; NOT on the car yet)
- `ForegroundService`: sticky Shizuku binder listener registered with `backgroundHandler`, one `binderReceivedListener`
  field used for add and all 4 removes (old fresh method refs never removed anything).
- `ServiceManager.onServiceConnected`: posts `startClusterHeartbeat()` to `backgroundHandler` (checked: initializeServices
  never waits on that handler, so no deadlock).
- Build green; no unit tests exist for these classes. Install failed 3x at 07:38-07:45 (adb write failures, a pushed file vanished
  from /data/local/tmp) while the CarPlay and Config Reorg sessions were active on the car; retry later.
- Verify after a cold boot: no `main_thread_stall` with `ServiceManager.initializeServices` / `startClusterHeartbeat` in stack0;
  `input_listener_registered` still logs and the cluster heartbeat still starts.


## Bar setting round 2 and Telas TBT title — 2026-12-04

- Files: ui/components/BottomBarConfigDialog.kt, CommonComponents.kt (SettingItem.headerAction), SettingsRedesign.kt (header action, alwaysShowCustomContent), ServiceChoiceButtons.kt, TbtCardSection.kt, ui/screens/BasicSettingsScreen.kt, models/BottomBarState.kt, services/BottomBarService.kt (version default only), test ServiceChoiceTest, androidTest BottomBarConfigRenderTest, renders in DOCS/handoff/bar-renders/ui/.
- Moderna is now the default for installs with no stored bar version. Lista de apps Haval is hidden as a swipe-up/cluster-service option unless it is already the stored choice.
- Commands: assembleDebug + assembleDebugAndroidTest + testDebugUnitTest --tests *ServiceChoiceTest* (isolated worktree, -x installCarPlayAgentDependencies, because npm ci fails offline; node_modules copied from the main checkout); emulator hudtest renders.
- Risks: not tested on the car. Animated previews use infinite transitions, but only while the popup is open.
- Next: the bottom-bar session hoists the dialog for its "Configurar barra" link. Details in DOCS/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md.

### Update 2026-12-04 12:40 — BACK on a revealed card: car does NOT restart its cooldown (evidence, no code)
- Boot 12:31: Impulse cards seat belt (top) + tirepress; car list 001+007. BACK 12:31:25.9 (handled +0.44 s, main busy in
  getStackList) dismissed belt; BACK 12:31:27.5 ignored by Impulse (tirepress top 1.51 s < 2970) but the car cleared its
  second popup -> owner saw car clear, Impulse WARN left. Same shape as 2026-12-03 23:41. Only 2 BACKs reached Impulse
  (listener at 19.1 s; prestart trace saw no key lines).
- Root: `ClusterWarningPolicy.dismissLockoutOnsetMs` = max(keyOnset, cardTopSince), added in d1908502 (Sep 16, no measurement)
  for "door closes by itself, buried belt revealed". Proposed (awaiting owner OK): revealed-by-BACK -> key onset only;
  revealed by the top card clearing itself -> keep re-arm; measure against the press time (cluster_input_key) not handling time.
- Install of c00c58cf: still not on the car. Retry at ~12:35 failed (`device offline`, car likely switched off). Reboot cleared
  the vmdl tmp dirs; /data/local/tmp/impulse.apk (176 MB, 07:44, owner unknown) still there.

### Update 2026-12-04 12:45 — door tests 12:37-12:38: dismissed belt card re-armed by the door (evidence, no code)
- c00c58cf IS on the car: install landed 12:39:14 (adb printed "device offline" at the end); speed-compile started ~12:44.
- 3 door-open rounds (12:37:50, 12:38:02, 12:38:21). Each time the door card rose, `ClusterWarningPolicy.cardsToRearm`
  re-armed the already-dismissed belt card (`car.basic.seat_belt_warning={1,0,0,0,0}` standing since boot), so Impulse
  showed door + belt (cardsShowing=2). Owner: the car showed ONLY the door warning. Result: extra BACKs for the belt
  (54.43 ignored by the revealed-card lockout, 57.32 accepted), and in round 3 closing the door left the belt card and WARN
  up (12:38:28 door telemetry pushed active=true) until BACK at 12:38:34.
- Door lockout itself matched: presses at 1.29 s and 2.64 s ignored, 3.63 s accepted (car needed 3 presses too).
- Conflict: cardsToRearm cites 2026-09-13 (belt card back after door open/close). Today contradicts it for a belt vector
  standing since boot with the car parked. A confirmar with the owner which case the car re-queues; candidate fix = add the
  belt card to `cardsTheCarDoesNotRequeue` (like tyre, 2026-10-19), or re-arm only cards whose lamp is lit.
- Owner parked the BACK timing fix ("keep this in mind"); evidence for it is in the 12:40 note.

### Update 2026-12-04 12:50 — owner test: door + belt are ONE card on the car
- Owner: door and belt show in the same car card; one BACK dismisses both; closing the door leaves a belt-only alert;
  with belt dismissed, opening the door shows door+belt again in one badge and one BACK clears both.
- Impulse has them as two cards (`warningCardGroups` has belt and tyre/oil groups, door alone), hence the extra BACKs.
  Log 12:42:20-12:43:54 shows the two-card stacking (cardsShowing=2, door over belt).
- Proposed fix (awaiting OK): add `car.ipk_light.door_warning` to the belt group (card id stays `car.basic.seat_belt_warning`,
  min of the set, so saved prefs keep working; card ids never reach the theme); and when the door key rises 0->active while
  that card is dismissed, re-open the card (only the door key: the belt lamp blinks ~1 Hz and must not reopen it).
  This supersedes the "belt re-armed by door" candidate in the 12:45 note (re-show is right, a separate card is not).

### Update 2026-12-04 13:05 — door + belt one card (implemented)
- `ClusterWarningPolicy.warningCardGroups`: `car.ipk_light.door_warning` joined the belt group (card id stays
  `car.basic.seat_belt_warning`). New `reopensDismissedCard(key, prev, new)`: only the door going inactive->active.
- `InstrumentProjector2` telemetry handler: reads the previous value before `trackWarningOnset`; a door opening while the card
  is dismissed un-dismisses it, persists, logs durable `cluster_warning_card_reopened` (warningCard, key, value), and runs
  `cardsToRearm` as for a newly rising card.
- Tests: ClusterWarningPolicyTest 18/18 (new doorAndBeltAreOneCard, onlyADoorOpeningReopensTheDismissedCard; the re-arm
  tests use the oil card as the preempting card now). Build green.
- Car checks: belt+door showing -> one BACK (>= 2.97 s from door opening) clears both; close door -> belt-only card stays;
  belt dismissed + door opens -> card back (one `cluster_warning_card_reopened`), one BACK clears it; door closes while
  dismissed -> nothing comes back.
- Behaviour change to watch: a door opening over a STANDING (not dismissed) belt card no longer re-arms other dismissed cards
  (it is no longer a "new card"); only a reopen or a newly standing card does.

### Update 2026-12-04 — bottom bar icons, override popup link, overscan label (bottom-bar session)
- Files: BottomBarUI.kt, BottomBarV2Components.kt, ic_phone_link.xml, MainActivity.kt, ui/navigation/PendingSettingsRequest.kt (new),
  BasicSettingsScreen.kt (hoist only), BottomBarV2LayoutBudgetTest.kt.
- Bigger dock icons (apps 32, drive-mode 34, home 28 dp; phone-link drawable scale 1.12). Drive-mode button now uses Material
  `Icons.Filled.Tune` (owner pick F) instead of the hand-drawn wheel; mode badge unchanged.
- Override button 40 dp further right on both bar sizes (OVERRIDE_RIGHT_SHIFT_DP); passenger temp/seat do not move.
- Override popup: version/size pickers replaced by "Configurar barra", which opens Configurações with
  EXTRA_OPEN_BOTTOM_BAR_CONFIG; BasicSettingsTab seeds `showBottomBarConfig` from PendingSettingsRequest (one-shot).
  BottomBarConfigDialog + swipe-up AppPickerDialog moved out of the LazyColumn row to the tab's top level.
- Overscan: all apply paths already add (barHeight - 60); only the popup label showed the stored value. It now reads
  e.g. "Overscan: 20 dp (+10 da barra = 30 dp)" on Grande.
- Commands: clean export in C:SERSANESHB, `:APP:TESTDEBUGUNITTEST --TESTS "*BOTTOMBAR*"` (106/106) + `:APP:ASSEMBLEDEBUG` OK. COMMIT 6E1C36E8.
- Risks: dialog opens over whatever part of the settings list is visible (not scrolled to the bar row). Not tested on the car.
- Next: install on the car (ask first: restarts Impulse; only while the AA map is off), check the link opens the dialog,
  then recheck D3 insets + Impulse Home launch on projection (CarPlay session request).

## AA cluster map recovers after an Impulse restart (patched AA Service) — 2026-12-04
- Cause (reproduced 07:39, Impulse killed while streaming): the dead host Surface made the CLUSTER codec error
  (queueBuffer -32); `ClusterAvcDecoder.close` saw `stop()` throw although `release()` completed, so the Service
  quarantined its single decoder slot until process restart. The new Impulse request then failed
  ("Previous CLUSTER codec has not released its slot", queue capacity exceeded) and the map stayed off until reboot.
- Fix: a `stop()` failure is logged and ignored once `release()` returned and the callback thread stopped; release or
  thread failures still quarantine, now with a Log.e. Files: `scripts/aa-patches/integration/src/.../ClusterAvcDecoder.java`,
  `ClusterIntegration.java`; bundled Service `app/src/main/assets/aa_patches/AndroidAutoService.apk` md5 `2a057066`.
- Build: `build_unsigned.py --enable-handoff --package-trust-only` with Android Studio JBR 21 through a `java.cmd`
  wrapper adding `-Dline.separator="\n"`, output in a SHORT path (`C:\pr152lf\svc1204\out`); signed v1+v3 with
  `bin/debug.keystore` alias `debug`. baksmali diff vs `05fd3775`: only the two changed classes differ.
- Car 2026-12-04: installed 12:39 (staged automatically, "New Service staged=true"), reboot 12:44, MOUNT_EARLY all 12 s.
  First session after boot had no video on D0 or D3 (phone link half-connected, "projection USB disconnected");
  reconnecting the phone fixed D0 and D3. Kill test 13:00:52: new Impulse, CLUSTER LIVE at 13:00:58, no reboot.
- Tests: aa-patches Python suite 170 OK (1 skipped). App unit tests: 12 failures = known Windows ones plus
  `BottomBarUIProjectionConfigTest` (bottom-bar code, not this change).
- Not covered: the black first session after boot is unexplained (not seen to repeat); CarPlay not affected (separate path).

## Durable trace of Android Auto's D0 link and video focus — 2026-12-05
- Why: on the 2026-12-04 trip the AA map on D0 was lost a few times, with no durable record (logcat rolls in minutes, no
  AA crash or ANR in dropbox).
- What (15d4687b): the LinkCallback `AndroidAutoNavigationMonitor` already registers also carries code 1
  `onStatusChanged(device, status, error)`, 2 `onRequestVideoFocus`, 14 `notifyWifiConnectErrorMessage` and
  15 `onVideoFocusStatusChanged`; they were dropped. Now each change goes to cluster-diagnostics: `aa_link_status`
  (status/error by name from the vendor enum ordinals, e.g. SHOW_VIDEO, DEACTIVATED, VIDEO_DATA_TIMEOUT, plus the
  device's mCurrentMode/mStatus), `aa_video_focus`, `aa_video_focus_request`, `aa_nav_focus`, `aa_wifi_error`.
  Repeats are skipped. Registration and binder death/disconnect log `aa_link_callback`.
- Parsing: the device parcelable holds USB/Bluetooth parcelables, so only its first two ints are read; status and error
  are the parcel's last two ints. New file `services/AndroidAutoLinkTrace.kt`, test `AndroidAutoLinkTraceTest`.
- Car 00:13 (clean build of 7d476abf + this change, speed-compiled): `aa_link_callback state=registered`. No phone was
  connected, so the link events are NOT yet seen on the car. First check on the next drive:
  `grep -E 'event=aa_(link|video|nav_focus|wifi)' cluster-events-YYYYMMDD.log`. Video-focus values are logged raw
  (meaning to be learned from the first sessions).
- Tests: unit tests 1154, failures only the known Windows classes; assembleDebug OK.

## Failed D3 create no longer leaves a watchdog running all trip — 2026-12-04
- Cause: on most cold boots the first `InstrumentProjector2` create throws inside `onCreate` (WebView not ready before
  user unlock: `AndroidRuntimeException: InvocationTargetException`) and `RETRY_1` succeeds. The failed instance had
  already posted its watchdog and clock and registered listeners; Android never calls `onStop` for a dialog that was
  never shown, so it logged `webview_watchdog_reload` every 15 s for the whole trip (436 on the 21:38 boot, 81/277 on
  earlier ones) and refreshed projection state every 5 s from off-screen.
- Fix (d693a3c4): `onCreate` body moved to `setUpProjector()`, `onStop` body to `releaseProjectorResources()`. A throw in
  setup runs the cleanup, logs `projector_create_cleanup` (cluster-diagnostics) and rethrows, so ProjectorManager's
  retry is unchanged. Normal `onStop` behaviour unchanged.
- Car 23:48 cold boot (clean build of c85bae60 + this change, speed-compiled): INITIALIZE failed, `projector_create_cleanup`
  logged, `RETRY_1` built D3 6 s later, Minimalist live, zero watchdog reloads afterwards.
- Tests: assembleDebug OK; unit tests 1152, 11 failures all in the known Windows classes (CarPlayBootstrapRoot,
  CarPlaySafetyPublicationGate, SteeringWheelNativeConfigSourceContract).
- Not covered: the D0 AA map losses on the trip are still undiagnosed (no durable D0 trace); the 20:20–20:28 D3 map gap
  in a clean boot is unexplained. Rafael's dashcam-branch review (keep route watchdog, drop the 0x502 SurfaceView
  workaround, his slot fix duplicates 8cca7fb8, late-mount AA kill needs on-car proof) is not posted anywhere.

## Telas cluster rows and TBT Personalizar — 2026-12-04

- Files: ui/screens/TelasScreen.kt (three rows, Personalizar, old TBT section removed), ui/components/TbtCardSection.kt (TbtCardCustomizeDialog + TbtLivePreview), models/SharedPreferencesKeys.kt (two titles), androidTest ui/TbtCustomizeRenderTest.kt, renders telas_*.png.
- Risk: a second WebView in the app process while the popup is open (the cluster WebViews share the process). Static page, no timers, destroyed on close.
- Next: check on the car that the preview matches the cluster card and that Personalizar's changes move the real card.

### Update 2026-12-04 13:05 — door+belt fix installed over HAVAL_SEEK
- Installed 13:04:06 over HAVAL_SEEK (192.168.33.101; push 33 s at 5.3 MB/s, then `pm install -r -t`, speed-compiled).
  The APK was the shared checkout's latest `app-debug.apk` (built after af18920b; may include other sessions' WIP).
- Cleanup before it: deleted unclaimed /data/local/tmp/impulse.apk (176 MB, owner OK) and abandoned 5 stalled 177 MB
  install sessions of mine (`pm install-abandon`); /data 94% -> 87% (1.3 GB free).
- Owner rules saved in memory and sent to all live sessions: prefer HAVAL_SEEK for installs; never switch the PC Wi-Fi away
  from HAVAL_SEEK; `adb kill-server` after Wi-Fi changes; push + pm install instead of streamed installs.

### Update 2026-12-04 18:20 — boot 18:15: 2 BACKs cleared the car, WARN stayed (3rd case of the parked lockout bug)
- Car showed tyre then belt; Impulse had belt on top, tyre behind (order differs from the car).
- BACK 18:15:25.062 (handled +0.63 s; main busy: GPU draw 538 ms + BottomBar `getStackList` 1012 ms) cleared belt; tyre
  revealed at 25.737. BACK 18:15:28.019 (handled +0.39 s) ignored: tyre "top" 2.675 s < 2970. The car accepted it. Even
  measured from the press, the gap to the previous press is 2.957 s, so only "revealed-by-BACK -> time from the warning's own
  onset" (tyre onset 15.9 s old) would have matched. Press-time alone would not.

## Default menu focus restore — 2026-12-04

Files: `cluster-widgets/source/v1.0/default/src/core/main.js` (boot focus alignment),
`cluster-widgets/source/v1.0/default/tests/menuFocusRestore.test.mjs` (new),
`app/src/main/res/raw/app.html` (Default build output).

Commands: `node --test tests/acFocus.test.mjs tests/menuFocusRestore.test.mjs` (9 pass);
`npm run build` in `cluster-widgets/source/v1.0/default`; dev preview check of reload with a
saved focus. No bridge/contract change: uses existing `getPreference`/`savePreference` and the
`focus_manifest_menu` key that `useFocusCycle` already wrote.

Risk: low. With no saved value the start item is still `option_7`. Not yet validated on the
car (needs APK build + install). Out of scope: active card restore (dropped by owner),
sub-screen restore, ApexGT menu indices (in memory only).

Next steps: build/install the APK and confirm on the car that the menu comes back on the
last focused item after a reboot.

## TBT card apart from the theme — 2026-12-04

Owner: remove "Padrão do tema", configure the default card apart from the theme, and add "allow
theme to override the card with their own (default true)". Lands with the Telas revamp (the
Personalizar popup, renamed rows, Unidade de consumo).

Files: `projectors/TbtHostCardPolicy.kt` (Position.THEME removed; placement theme-independent;
`resolveOwner(..., hostReplacesThemeCard)`, `themeCardReplaced`), `projectors/TbtHostCard.kt`,
`models/SharedPreferencesKeys.kt` (`CLUSTER_TBT_HOST_REPLACES_THEME_CARD`, stored inverted),
`bridge/IBridgeContext.kt` + `bridge/ThemeBridgeImpl.kt` (directions read as inactive for a theme
whose card is replaced), `projectors/InstrumentProjector2.kt` (owner/flag wiring, theme reload on
the new key), `ui/components/TbtCardSection.kt` (popup: new switch, no "Padrão do tema", controls
editable for any theme), `ui/screens/TelasScreen.kt`, `TbtHostCardPolicyTest.kt`,
`docs/architecture/tbt-host-card.md` §11.

Commands: `gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest --tests
'*TbtHostCardPolicyTest' --tests '*ServiceChoiceTest' -x installCarPlayAgentDependencies` in a
throwaway worktree with only these hunks (passed); emulator hudtest at 1920x720 +
`TbtCustomizeRenderTest` (DOCS/handoff/bar-renders/ui/telas_2_tbt_customize.png).

Risks: ApexGT's card moves from y=130 to 80 (the theme no longer places it). With the switch off,
an older theme's other uses of the directions go quiet too. Not tested on the car.

Next steps: install, then on the car check the card position on all three themes, and the switch
off on a theme that draws its own card (e.g. an older Minimalist).

### Update 2026-12-04 18:40 — BACK on a revealed card times from the warning's onset (91ba4278)

Owner approved the parked fix after the 18:15 boot (tyre then belt; two BACKs cleared both on the
car, Impulse kept WARN up). Changes:
- `ClusterWarningPolicy.dismissLockoutOnsetMs(..., revealedByDismiss)`: a card that reached the top
  because BACK closed the card above uses its key's own onset (the car does not restart the
  2.97 s cooldown); a card revealed because the one above cleared by itself keeps max(onset, became-top).
- `warningAgeAtPressMs`: the lockout is judged at the press time, carried by
  `DISMISS_WARNING` from `ServiceManager` (`System.currentTimeMillis()` at the key callback);
  press times in the future or >30 s old are ignored. Theme-initiated `dismissWarnings()` passes null.
- `InstrumentProjector2`: `topRevealedByDismiss` set in `refreshWarningCardTopAnchor`; logs
  `warning_card_became_top revealedByDismiss=`, `dismiss_warning[_ignored] revealedByDismiss= pressLagMs=`.

Validation: `:app:assembleDebug :app:testDebugUnitTest --tests '*ClusterWarning*'` passed (2 new
tests). Clean build of 91ba4278 in a throwaway worktree (AA Service md5 2a057066), installed over
HAVAL_SEEK (gateway was 192.168.33.132 this time, not .101) at 18:39:20 with push + `pm install`,
speed-compiled; staged AA Service md5 2a057066; Minimalist loaded.

Risk: if the car does restart the cooldown in some case we haven't seen, Impulse now hides a card the
car still shows (the opposite error). Next: on the next multi-warning boot, check
`dismiss_warning revealedByDismiss=true` lines against what the car showed, and `pressLagMs`.

## Refuel-ready INFO — 2026-12-04

Owner: the stock "ready to refuel" popup was hidden under Impulse themes. The fuel-door button
adds `Msg_IP_Notification_Important_063` to `car.ipk_setting.alarm_his_info_list` (a history list;
063 stays until the head unit restarts). Owner chose: trigger on 063 newly added, raise the normal
warning state so the car's popup shows, label it white INFO / PRESS instead of red WARN.

Files: `projectors/RefuelReadyAlert.kt` (new), `projectors/InstrumentProjector2.kt` (refuel info
state, recompute, `warningKind` push/snapshot, BACK), `test/.../RefuelReadyAlertTest.kt` (new),
Default 1.4.54 + Minimalist 1.0.16 sources and builds, `docs/architecture/refuel-ready-alert.md`,
`themes-contract-v1.md` (new additive key `warningKind`).

Commands: on the car, read-only `dumpsys car_service` diffs and `logcat -d`; builds in a throwaway
worktree with only these hunks (`-x installCarPlayAgentDependencies` after manual `npm ci`);
`npm run build` in both themes. Tests: refuel 5/5, warning policy 18/18; full suite has 14
failures unrelated to this change (Windows `sh`, `ServiceManager` hash).

Risks: another session is editing the warning-card BACK lockout in the same file
(InstrumentProjector2); hunks are disjoint but review both together. 8 s INFO duration and the
pass-through showing the refuel popup are unverified on the car. Second press in one trip shows
nothing.

Installed on the car 2026-12-04 18:41 (HAVAL_SEEK, push + `pm install -r -t`, AOT `speed`): APK
built from v10 `91ba4278` + these changes only. Minimalist `app.html` 1.0.16 copied into
`files/themes/minimalist/` (car `theme.xml` left at 1.0.15; backup `app.html.bak-1.0.15`). The running
cluster page still holds the old Minimalist until it reloads (next head-unit start or a theme switch).

Next steps: press the fuel-door button, confirm popup + white INFO + BACK; publish Minimalist 1.0.16 to
the catalogue branch; commit these hunks to v10 when the owner says so.

## TBT card customization parked — 2026-12-04

Owner, after the car test: the Personalizar choices barely changed the card. 45ca4ab7 removes the
Telas button and pins `TbtHostCardSettings.read` to the defaults (Topo, 100 %, glass 70 % with
the frost grain and the native frost over the maps; themes keep their own card). Stored values
are ignored, not deleted. The popup, `readCustomized` and the §11 owner logic stay for the
rework. TODO: docs/architecture/tbt-host-card.md §12.

Validation: worktree build (assembleDebug) + TbtHostCardPolicyTest (18/18) at de155f51 + these
files. Not installed on the car yet.

### Update 2026-12-04 23:35 — main-thread task reads never wait on a shell (1fbef0aa)

Why: the stall monitor (2026-12-03/04) put 80 of 215 main-thread stalls >= 200 ms on
`DisplayAppLauncher` shell reads: `am stack list` (`getStackList`), the `dumpsys activity
activities` fallback of `getTopPackageOnDisplay`, and `dumpsys audio`
(`hasActiveAndroidAutoAudioPlaybackForMedia`). Main-thread callers: `BottomBarService.
isAndroidAutoMediaSessionReadyForDashboard` (USB monitor coroutine, now-playing callback),
`InstrumentProjector2` (`isCarPlayInDash`, `isProjectionMirrorInDash`, `updateVirtualClusterVisibility`,
watchdog) and the accessibility `onAppWindowChanged` guard reads. BACK was handled 0.4–2.5 s late behind them.

Change: on the main thread these three reads return the last snapshot (`lastKnownStackList`, kept
across `invalidateStackListCache`; `lastKnownActivitiesTopDump`; the cached audio evidence) and queue
one deduplicated refresh on a daemon `task-snapshot-refresh` thread. Only a process that never read
the list blocks once. Background readers and all mutations unchanged. When a refresh changes the
stack list or the activities dump, `DisplayAppLauncher.addTaskSnapshotListener` listeners run on main;
`InstrumentProjector2` re-runs `updateVirtualClusterVisibility(reason="TASK_SNAPSHOT_CHANGED",
forceNativeMaskRefresh=true)` (CarPlay contract rule 23: projection classes follow the real D3).

Validation: `:app:assembleDebug :app:testDebugUnitTest --tests '*DisplayAppLauncher*' --tests
'*ClusterWarning*'` — 143 tests pass (new `DisplayAppLauncherTaskSnapshotTest`, 4). Clean worktree
build of 1fbef0aa (AA Service md5 2a057066) installed 23:32:16 over the home LAN (PC was on MILENET;
HAVAL_SEEK in range but not switched to), speed-compiled. On the car: both projectors created,
Minimalist loaded, AA `setClusterMapEnabled enabled=true session=active`; 7 main-thread stalls in the
first minute, none in `DisplayAppLauncher` (render/compose only). Not yet seen: AA/CarPlay map on D3
after this build (AA was not navigating), a projection moving 0↔3.

Risks: for up to one refresh (~200 ms) plus the main-thread hop, main-thread decisions can use the
previous task list (e.g. right after a move to D3); the listener corrects visibility/mask once the
refresh lands, the 5 s watchdog remains the backstop. BottomBar AA readiness can be one refresh late.
Next: on the car, CarPlay and AA 0→3→0 moves (mask hole, `theme-mirror-cluster` classes), and BACK
lag (`dismiss_warning pressLagMs=`) on the next multi-warning boot.

### Update 2026-12-05 10:40 — belt held on the door+belt card after the door closes (07ebaab8)

Owner on the car, 09:27–09:28: startup BACKs closed belt then tyre correctly (second press 2.84 s
after the reveal, accepted thanks to 91ba4278; `pressLagMs` 1–4). Then: belt standing → open door →
one card; close door → the car keeps the card showing the belt until BACK. Impulse hid it on door
close (`active=false reason=TELEMETRY:car.ipk_light.door_warning+holdoff`, belt vector `{1,0,0,0,0}`
lamp-gated, only the door was holding the card).

Change: `ClusterWarningPolicy.doorHoldsBeltOnCard` (door 0→active while the belt vector is active)
sets `beltHeldByDoorCard` in IP2; `lampLitOrBeltHeld` makes the belt lamp count as lit while held.
Released on BACK of the belt card, belt vector inactive, or `clearAcknowledgements` (POWER_ON).
Durable log: `warning_belt_hold held= reason=`.

Validation: `--tests '*ClusterWarning*'` 21 pass (new `doorOpeningHoldsTheBeltOnTheCardAfterTheDoorCloses`).
My LAN push failed (86/176 MB at ~50 KB/s); the car's 10:30:18 install (another session, HAVAL_SEEK,
gateway 192.168.33.77) already contains 07ebaab8 (checked `doorHoldsBeltOnCard` in the installed dex).

Open: at 09:28:13 BACK 1.06 s after the door reopened the card was ignored by Impulse (lockout from
the door's onset); unknown whether the car accepted it. Next: owner repeats belt+door open/close/BACK
and checks `warning_belt_hold` lines.

## 2026-12-05 — Refuel INFO timed by the unlock percentage

The refuel INFO (de155f51) no longer uses a fixed 8 s. `InstrumentProjector2.startRefuelInfo` now
reads vendor property `0x214053fc` (unlock %, 0..100) every 250 ms while the INFO is up, and
`RefuelReadyAlert.decide` ends it 4 s after the % first reads 100 (5 s if unreadable, 30 s cap),
with no clear hold-off. BACK still closes it at once. The % is not shown on the label (owner).
Signals for future own notifications (popup, %, lasting unlock, probable button press) are in
`docs/architecture/refuel-ready-alert.md` § Future.

Files: `projectors/RefuelReadyAlert.kt`, `projectors/InstrumentProjector2.kt`,
`RefuelReadyAlertTest.kt`, `docs/architecture/refuel-ready-alert.md`.
Risk: one extra Shizuku binder read every 250 ms for ~5 s per press only. Not yet seen on the car;
next fuel stop: check `refuel_ready_info` lines (`unlocked afterMs`, `hide REFUEL_UNLOCKED`) in
cluster-diagnostics against when the car's popup closes.

### Update 2026-12-06 — map card-edge fade no longer shows the car's gauges (ea87d6ad, bottom-bar session)
- Cause: the AA/CarPlay map SurfaceView cuts through the window (masks included); with the native card/warning up its last 154 px fade to transparent, so the car's own range/battery gauge showed through (owner photo 2026-12-04).
- Fix: `projectors/MapInsetFade.kt`, a view just above the SurfaceView in both hosts, redraws the native masks in the band (0 -> full over the first 30%). Rows without a mask still dissolve into the car's card.
- Validation: clean export, `*ClusterMap*`/`*AaCluster*`/`*CarPlayCluster*` 25/25, assembleDebug OK. NOT installed on the car yet, and not seen with a warning up.
- Risk: the view draws the mask container via View.draw(); if the masks change while the band is up it redraws only on the next window/look change.

### Update 2026-12-06 11:00 — D3 global mask built off main, task snapshots warmed (9a9deaf1)

Stall monitor, boot window 10–20 s after start (2026-12-04/05): global mask composite (decode + scale
+ Kotlin per-pixel luminance loop, 1920×720) on main at `onPageFinished` and on D1-ready, 0.4–1.4 s
each; first main-thread shell read still blocking once (~2.2 s); WebView `getActiveNetwork` 4.6–7.5 s
(Chromium, not changed); bottom-bar first compose 2.2–2.6 s at +3 s (not changed); GPU
`nSyncAndDrawFrame` waits mostly mid-drive, up to 35 s (known hab issue, not changed).

Changes: `projectors/ClusterMaskComposer.kt` (new: daemon `cluster-mask-build` thread; bundled
`d3_mask.png` — verified opaque — converted once per process with a ColorMatrix filter). IP2:
`obtainGlobalMaskBase` never builds on the caller's thread; `requestGlobalMaskBuild` /
`onGlobalMaskBuilt` (generation counter, superseded builds dropped); `prewarmGlobalMask` at
projector creation and on D1 background change; while a build is pending the mask on screen stays
(no per-mask fallback flash). Owner rule (2026-12-06): the mask must not appear after the theme —
measured window projector→page-finished 1.2–8 s, so the composite should be ready first;
`native_mask_built themeWaitedMs=` shows any wait (expected 0). The pre-existing D1-wallpaper hold
can still show the theme before the mask (by design, e.g. 2026-12-05 09:27). `DisplayAppLauncher.
warmTaskSnapshots` from `ForegroundService.shizukuBinderReceived`. `MainThreadStallMonitor.
formatStack` keeps the caller of ShizukuUtils/ShizukuPersistentShell.

Validation: in a throwaway worktree (HEAD + only these hunks; the main checkout's unit tests don't
compile because of another session's untracked Robolectric `MapInsetFadeTest`): `:app:assembleDebug`
+ `--tests '*MainThreadStall*' '*DisplayAppLauncher*' '*ClusterWarning*'` — 150 pass. Not installed:
another session installed at 10:48:39 on network PAULO (car 192.168.0.101). Next: install, then check
`native_mask_built` (buildMs, themeWaitedMs=0) and that no `convertLuminanceToAlpha` /
first-read shell stalls remain at boot; mask looks identical.

## AA map boot race: Impulse starts at system ready — 2026-12-06

Field: on 2026-12-05 the 11:23 trip had no AA D3 map. The root mount log (`/data/local/tmp/aa-cluster-early.log`,
read via telnet) showed `MOUNT_LATE 21`: that boot ran ~5 s slow (OEM IVC trace at 26.9 s vs ~22 s), Impulse
reached the mount at 21 s, Android Auto was already up, so it stayed stock all trip. 16 such boot-time
MOUNT_LATE lines in the log (~7% of boots). Not the theme, the card, or MainScreenGate.

Boot timeline (12-06, `/proc/<pid>/stat` start times): system_server 6.0 s, OEM persistent apps
8.5–10.9 s, idle until boot animation exit (13.4 s), Impulse 13.6 s (first of the boot broadcast, receiver
priority 999), AA 16.2 s (bound by a system component, no receiver to beat). telnetd is up at 2.7 s.

Change (d016fd5d):
- `services/EarlyStartListenerService.kt`: no-op directBootAware notification listener; NMS binds it at
  system ready, starting the process ~9 s. Enabled automatically by `ServiceManager` via Shizuku
  (`early_start_listener_enabled`); fresh installs start early from the second boot.
- `App`: early start (sys.boot_completed != 1) runs only the mount; the rest of start-up (`runStartup`)
  waits for BootReceiver (LOCKED_BOOT_COMPLETED) or a 500 ms `sys.boot_completed` watcher. Normal starts
  unchanged.
- Two old bugs that always failed the attach-time mount (the background retry did the work ~0.4 s
  later): StrictMode NetworkOnMainThreadException on the loopback telnet (now `permitNetwork` for that
  call only), and `TelnetClientWrapper.executeCommand` returning at telnetd's login prompt (new
  `executeUntilMarker`, exact-line marker typed as `A""A_...`; the echo wraps on this shell). Script:
  `trap '' HUP`, uptime with 0.01 s.
- `aa_early_mount` event (result, processStartMs, attachStart/EndMs, startupMs, reason).
- `StartupAppManager.onBootCompleted` waits ≤10 s while the mount retry is still running.

Validation: assembleDebug + unit tests (known 3 Windows failures only). Car, cold boot 11:08: Impulse
8.96 s, `MOUNT_EARLY all 10.33`, `aa_early_mount result=1` (attach 9.52–10.35 s, no retry), AA 13.85 s;
start-up at 11.5 s on the boot broadcast; CarPlay reload + SystemUI refresh unchanged and OK. Not yet
checked: a phone session's D3 map on this boot.

Also committed 78dfc5c0 (MainScreenGate: AA/CarPlay D3 maps close on engine_state main screen off).
On the car since 12-05 11:20; gate events fire, but no screen-off yet with a map live.

Next (owner decision): CarPlay early mount. Impulse now starts before the CarPlay processes (~14–15 s),
so binding the CarPlay patch + cluster helper at attach would remove the boot host reload and the
SystemUI overlay refresh (Regra 43). Needs an iPhone session test per the CarPlay contract.
Risk: if NMS ever stops binding the listener early, behaviour falls back to the old 13.6 s start.

### Update 2026-12-06 14:15 — local copy of internet (IMAGE_URL) wallpapers (b40b7af8)

Question from the owner: is a wallpaper picked from the internet (Web tab / Wallhaven) kept locally?
Before: only in Coil's default disk cache — CE `cacheDir/image_cache` (absent before user unlock,
which comes ~15.5 s, after the app starts at 14.7–23 s), trimmable by the system, and subject to the
server's freshness headers (Wallhaven: `max-age=2592000` with a large `Age`). Offline + stale → D1
black and D3 masks held by `ClusterBackgroundSync`.

Change: `ClusterBackgroundSync.enqueueRemote` success writes the decoded bitmap once (daemon thread
`wallpaper-mirror`, tmp + rename; JPEG 95, PNG if alpha) to device-protected
`files/wallpaper-cache/<sha256(url)[0..40]>.img`; newest 3 copies kept (`mirrorsToPrune`, current never
deleted). `resolveStillBackground` IMAGE_URL: memory → local copy (`FromFile`, no network) → Coil.
`InstrumentProjector.loadRemoteImage` paints the `FromFile` copy via `loadFileBackground`. What the user
selects and the prefs are unchanged; the first start after install still downloads once, then copies.

Validation: throwaway worktree (HEAD 736353d4 + these 3 files): `:app:assembleDebug` +
`--tests '*ClusterBackgroundSync*' '*ClusterWarningPolicy*' '*MainThreadStallMonitor*'` pass
(ClusterBackgroundSyncTest 10/10, 3 new). Not installed (owner: wait for the other session). Car
currently uses PRESET, so to see it: pick an internet wallpaper, check
`/data/user_de/0/br.com.redesurftank.havalshisuku/files/wallpaper-cache/`, then cold start offline.

## CarPlay early mount + self-compile window — 2026-12-06

- `CarPlayEarlyMount` + `assets/carplay_early/carplay-early-mount.sh`: at Impulse start (main process, background thread after the AA mount) binds the staged CarPlay APKs + cluster helper before the CarPlay processes start. Only with a plan recorded by `ensureMounted` for this build (lastUpdateTime stamp); CP_LATE/CP_RACE fall back to the old reload. Event `carplay_early_mount`; root log `/data/local/tmp/carplay-early.log`.
- Car cold boot 11:29: AA MOUNT_EARLY 10.30 (AA 15.29), `CP_EARLY CPCL_MOUNTED` 11.46 (CarPlay 13.84/14.93), helper ALREADY, no host reload, no SystemUI refresh, helper mapped in host, APK MD5s = contract pins, NavigationBar present, no CarPlay crash. NOT yet tested with an iPhone session (icons, D0/D3 video, D3 map) — required by the CarPlay contract.
- Self-compile no longer uses `-f`: a reboot during the forced recompile (60–100 s after an install) left no compiled code; boot 11:19 attach ran 7 s late and both mounts were LATE (likely also 12-05 11:23).

### Update 2026-12-06 14:28 — map fades into the insets in its shader (00673ac5), on the car
- The ea87d6ad overlay drew the insets over the map (owner saw their edges). Now ClusterMapRenderer draws the band's captured insets under the map (unit 2).
- Installed 14:25:56 (push + pm install), self_compile 14:27:36. D3 screenshot 14:28 with WARN up and CarPlay live: map fades smoothly into the bottom inset, no edge over the map, no car gauge visible.
- Still visible by design: the Minimalist bottom-right inset is slightly lighter than black where no map is.

### Update 2026-12-06 14:35 — BACK presses before the warnings were read are applied (e472f3e9)

Owner report, boot 13:53: car on, both cards (belt `{1,0,0,0,0}` + TPMS `{0,0,1,0}`) closed with BACK,
then Impulse showed WARN. cluster-events-20261206: BeanInputService `keyevent_notify` at 19.24/19.38 s
(press 1, before `input_listener_registered` 20.08 s) and 20.45/20.60 s (press 2, `cluster_input_key
BACK` 20.62 s, dispatched with no D3 projector: first create failed 22.4 s `InvocationTargetException`,
RETRY_1 at 28.5 s); warnings first read 28.37 s (`warning_state_changed` THEME_LOAD, 2 cards,
dismissed=false); page finished 31.5 s.

Change: `ServiceManager` keeps BACK press times (uptime < 3 min, max 10) until claimed;
DISMISS_WARNING carries `keptForProjector`. IP2 `replayBootPressesIfDue` (from syncInitialWarnings,
recomputeWarningState, and kept presses) waits for the belt key's value, claims once, closes one card per
press top first (`ClusterWarningPolicy.bootPressDismissals`, presses ≤ 60 s old), logs
`warning_boot_presses_replayed` (pressAgesMs, cardsShowing, closed, alarmList). Risk: a warning that
started between the press and the first read would be closed too (60 s bound). Card order at first read
is not known (all onsets equal), so with fewer presses than cards the wrong one may close.
`BootPrestartTrace` keeps the ≤2 same-pid lines within 20 ms after a `keyevent_notify` line (the key code
is on them) — diagnostic only; press 1 above would still be lost until we act on that.

Validation: worktree hmask (HEAD 00673ac5 + these 6 files): assembleDebug + ClusterWarningPolicyTest 23,
BootPrestartTraceTest 5, ClusterBackgroundSyncTest 10 pass. Not installed (owner: not yet). On the car,
check the next boot for `warning_boot_presses_replayed` and the `boot_prestart_trace_line` after each
keyevent_notify.

## AA map stops mid-route / never goes LIVE: retry the request — 2026-12-07 (8f43d9cf, d700bee0)

Owner report 12-07: the AA map on D3 stopped mid-trip several times (also minutes before 18:30 today),
and once never came up. cluster-events 12-05..07:
- Boot race is NOT the cause: every boot since d016fd5d logged `aa_early_mount result=1` and
  `carplay_early_mount CP_EARLY_CPCL_MOUNTED`.
- Drops: `aa_cluster_map kind=surface live=false shown=true` at 12-05 13:57:03 (4 s after live),
  14:01:15, 16:44:43; 12-06 18:16:55 (0.8 s after live), 22:25:19; 12-07 18:04:20 (40 s after live).
  Each time AA still owned navigation (`navigation_owner` unchanged), the main screen was on, no theme
  request / setting / secondary-app change was logged. The map stayed off until navigation re-took
  ownership (12-06 22:07:57, 12-05 22:13:06) — i.e. a fresh setOutput brings it back. Pre-existing
  (12-05 is before the early mount). Likely the Service leaving LIVE (state/reason went only to
  logcat). The stall watchdog only runs while live, so it never fired.
- Never LIVE: 12-06 18:20:03–18:23:19 AA owned navigation for 3 min, the request never reached LIVE
  (normally ~2 s after AA takes ownership).

Change (AndroidAutoClusterController + AaClusterStallPolicy, AA only):
- LIVE → not LIVE by the Service while the map is still wanted (`kind=drop`), a stall restart
  (`kind=stall`), or a request not LIVE 10 s after delivery (`kind=start`) re-requests the stream
  (setOutput(null), reconcile after 1.5 s — same as the stall restart), first after 5 s (drop) / 10 s
  (start), then 10/20/40 s and once a minute while still wanted. Stops when the route ends, the
  session stops, the screen goes off or the map is live. Our own resets clear surfaceAttached first,
  so they never read as a drop. Never restarts AA itself.
- Durable events: `aa_cluster_state` (Service state + reason on each change; on a drop also
  settingOn/requested/session/navigating/secondaryApp/mainScreenOff/owner/surfaceValid),
  `aa_cluster_drop_restart` (kind, attempt, state, dropAgeMs), `aa_cluster_drop_resumed`.

Validation: build worktree C:/pr152lf/pwr: AaClusterStallPolicyTest 5, AaClusterDemandPolicyTest 4,
AaClusterCommandReceiverTest 2, DisplayAppLauncherAndroidAutoClusterGuardTest 49 pass; assembleDebug OK
(needs `npm ci` in scripts/carplay-native-analysis/agent by hand + `-x installCarPlayAgentDependencies`:
Gradle Exec cannot start `npm` on Windows). Not yet on the car. On the car: after a drop, look for
`aa_cluster_state` (which state/reason the Service sent) then `aa_cluster_drop_restart` /
`aa_cluster_drop_resumed`. If a drop keeps recurring, the reason field says what to fix in the Service.
Also seen, not addressed: `projector_create_failed displayId=3 INITIALIZE` on every boot, RETRY_1 works.

## qcarcam direct-client probe — 2026-12-07

Probe only, app untouched. A root NDK program opens qcarcam input 4 via `libais_client.so`
directly (ION or AHardwareBuffer dmabuf fds) and gets a steady 30.0 fps at ~0.7 % of a core, vs
~22 % for today's qcarcam_test+dump+convert chain at cap 30. Report and integration plan:
`docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md`; code in `scripts/experimental/qcarcam-direct-probe/`.
Open: EGLImage sampling of RGB_888 gralloc (untested), two clients on input 4 (untested),
standalone qcarcam_test bench number untrustworthy (see report).
Follow-up same day: EGLImage sampling of the R8G8B8 AHardwareBuffer works (EXTERNAL_OES and 2D,
pixel-exact, 30 fps, ~2 % CPU); the AIS client loads and streams from an isolated classloader
namespace via the `sphal` linker namespace (plain dlopen refused) → helper can be a JNI lib inside
Impulse's root `:camera` service; SIGKILL mid-stream then reopen is clean. Recommendation in the report.

## In-Impulse direct camera path — 2026-12-07

Implemented the qcarcam direct client inside Impulse (new module `camera-native/`, AIDL `openDirect`/`directBuffers`,
`CameraFeedService`, `CameraSource`, `GlFanout`). Direct path first, silent fallback to qcarcam_test.
Harness on the car (no install): 30.2 fps, 2/303 drops, correct image. **Not yet tested as an installed app.**
Risks: two-process HardwareBuffer hand-off and service lifecycle untested; firmware-specific ABI (fingerprint
+ fallback guard it). Kill switch: `/data/local/tmp/impulse-cam/no-direct`. Build needed
`-x installCarPlayAgentDependencies -x generateCarPlayBridgeAssetsDebug` (npm not runnable from Gradle here).
Unit tests: 1172 run, 11 fail, all pre-existing/environmental (`/bin/sh` on Windows; steering pinned hash).
Details: `docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md` § Implementation.
Next: install on the car (coordinate with the CarPlay session), check `camera_stream mode=direct` in
cluster-diagnostics, reverse/AVM/recorder, CPU vs. the old chain.
2026-12-08: installed (CarPlay session, 07:03) and confirmed live (`camera_stream mode=direct`). A/B with the kill switch,
same view: all camera-related CPU 44.0% → 14.1% of a core. Resolution is fixed by the host: input 4 offers only 1760x720@30.

## Câmera menu in Minimalist — 2026-12-08

Uncommitted in the main checkout on `feature/new-screen-enhancements-v10`.

Files: `bridge/{IBridgeContext,ThemeBridgeImpl,CompatTranslationLayer}.kt` (+ its test),
`projectors/{ClusterCameraHost,InstrumentProjector2}.kt`,
`streams/{GlFanout,ImpulseStreams,ImpulseHubService}.kt`,
`cluster-widgets/source/v1.0/minimalist/` (`components/camera/`, `mainMenu.js`, `main.js`,
`state.js`, `night.style.css`, `theme.xml`), `Themes/v1.0/minimalist/{app.html,theme.xml}`,
`cluster-widgets/{package.json,dev/check-minimalist-camera.mjs}`, THEME_GUIDE and architecture docs.

Risks, all to confirm on the car:
- Surface order on D3 (camera above the AA/CarPlay map, under the WebView).
- Stopping and re-requesting the phone map when "Sobrepor mapa" changes (1.2 s debounce).
- CPU with the camera on the cluster and a map or app running.
- "Principal" is whatever view the car's AVM has selected (rear by default).
- A regular app sent to the cluster would have the camera drawn over it.

Next steps: install the debug APK and Minimalist 1.0.17 (renumbered 1.0.10 at commit) on the car (a stale
`/data/local/tmp/app.html` overrides the theme in debug builds); publish the theme OTA only
after that check.

### Follow-up, same day

Centro = full XML app area; Ambas added (`ClusterCameraHost` accepts `full`). Note that Minimalist
overrides the XML area for apps at runtime (`updateAppDimensions`, e.g. x=400 y=0 1120×720 with the
default mask); the camera follows the XML, as asked. To check on the car: 360° centred is enlarged
2.7× and shows only the middle 30% of its height; graph labels over a pinned camera may be faint.

### Centred camera area, final

The centred camera follows the map, not the XML rect (this supersedes the note above): theme bar
insets, and x=1498 on card 0. Not mirrored: the manual `aaClusterMapCustomBounds` preference, which
no screen in the app writes. With a bar set to "Só com/sem Projeção" the camera follows the bars as
drawn, since the camera does not count as a projection.

## 2026-12-08 — Refuel INFO closes 500 ms later

Owner request: `AFTER_UNLOCK_MS` 4000 → 4500 and the no-reading fallback 5000 → 5500. BACK still
closes at once. `RefuelReadyAlertTest` 10/10; not installed or seen on the car.

### Installed on the car — 2026-12-08 08:16

Debug APK from v10 `4c2976f6` + the uncommitted camera changes; Minimalist 1.0.17 copied into
`files/themes/minimalist` (previous `app.html` / `theme.xml` kept as `*.bak-pre-camera`; the car had
1.0.15). AOT-compiled. Impulse process restarted once so the theme reloaded.

Seen on the car: Câmera item present, 360° on the right live in under a second, Principal centred
at 1920×720 with the side options, no crash or camera error logged, steering keys working. One CPU
sample with the camera on: Impulse 89% of one core (no baseline). The owner was testing live; map
interplay, warnings, the car's card and Ambas are not yet confirmed.

### Version at commit

The owner asked for the preview branch version + 0.0.1: `bobaoapae/preview` ships Minimalist 1.0.9,
so this is 1.0.10 (it replaces the local 1.0.16/1.0.17 numbering). The car's copy still says 1.0.17
and will not be offered 1.0.10 as an update; copy the files over when installing.

### Second round, same day (after commit `f9db2c8d`)

Uncommitted: `ClusterCameraHost.kt`, `GlFanout.kt`, `InstrumentProjector2.kt`,
`AaClusterVideoHost.kt` (`NATIVE_CARD_LEFT` now internal), the Minimalist camera files and
`night.style.css`, the check script, built theme and docs.

To confirm on the car (none of it run there):
- warning over a centred camera: crop at x=1498, fade into the native masks, no seam;
- the camera surface is now translucent (needed for that fade): check the picture looks as before;
- right camera over a running AA/CarPlay map (layer order is from code reading only);
- readability of the speed and menu with the new side bars; "Ambas" keeps a shorter left fade so
  the top view stays visible.

### Posição Centro → Direita did nothing on the car — 2026-12-09 (fixed, theme only)

Cause: `handleSteeringWheelKey` runs twice per wheel key (`window.onKeyEvent` plus
`bridge.subscribeKeys`); its 50 ms debounce drops the copy only if the first run ends in time. The new
side-shade canvases made that run take longer on the car, so the copy toggled the position straight
back (car log: side rect, then the centred rect 76–250 ms later, on every ENTER). Fix in
`minimalist/src/core/main.js`: the debounce window also starts when handling ends (`finally`);
`cameraScreen.js` keeps drawn shade masks in a Map. Reproduced in the simulator with a 150 ms
`toDataURL` and each key sent twice; after the fix each ENTER toggles once. Built theme md5
`0b67083edc9c32351243326cdcc6abf0` copied to the car (previous kept `app.html.bak-camera-r5`), Impulse
restarted once. Not yet confirmed by the owner pressing the keys. Risk: none outside Minimalist key
handling (debounce is only longer by the handling time).

### Camera tweaks from the owner — 2026-12-09 (theme only, on the car, not committed)

- No "Iniciando câmera…" text: the picture appears when the host reports `live` ("Câmera indisponível" stays).
- "Câmera oculta pelo mapa" fades after 4 s (once per appearance).
- New option "Direções" (after "Sobrepor mapa", enabled only for Centro + Sobrepor mapa = Sim): `ocultar`
  (default) hides the host's TBT card while the camera covers the map (`html.camera-tbt-off` hides
  `#impulse-tbt-host` and the theme's own `.dashboard-tbt-strip`), `compacto` shows a one-line TBT at the top
  (`camera/compactTbt.js`, theme-drawn, subscribes to `app.navigation.directions` only when first wanted),
  `padrao` leaves the card alone. No bridge, contract or Kotlin change.
- Map no longer stops when merely selecting "Câmera" with Sobrepor mapa = Sim: `blocksMap` is true only
  while the camera is pinned (Sempre visível = Sim). The slow return of the map came from that stop
  (AA/CarPlay slot restart). Unpinning still restarts the map; blocking nothing at all would be a one-line change.
- Theme md5 `be12467905e61407097451eeb3be0507` on the car (backup `app.html.bak-camera-r6`). Simulator-tested
  (host card stand-in, notice timer, option cycling, `dev/check-minimalist-camera.mjs`). Not yet seen on the car.

### Second round installed on the car — 2026-12-08 09:11

Debug APK (v10 `f9db2c8d` + the uncommitted second round) via `adb push` + `pm install -r -t`;
Minimalist 1.0.10 copied into `files/themes/minimalist` (previous files kept as `*.bak-camera-r1`).

Seen on the car: camera live in direct mode, centred "Principal" with the side bars (one screenshot);
the owner switched card 0 <-> 1 with the wheel and the camera went 1498 px + fade <-> 1920 px each
time (logs only, no picture of the faded edge); LEFT/RIGHT keys still delivered after the install.

Not checked: warning crop, right camera over a map, popup position, "Ambas". The car went out of
reach about 09:13 (PC back on the home Wi-Fi).
- `cmd package compile -m speed -f` answered Success but dumpsys still said `quicken`: recheck and
  recompile on the next connection (boot-time AA mount is sensitive to slow starts).
- With "Sobrepor mapa = Sim" the AA cluster stream was still `streaming=true` (no map shown on D3 and
  no theme `setAaClusterMapEnabled` call seen in logcat). Who asked for it: A confirmar.

## 2026-12-08 — Overscan reverted while the car is off

- Files: `services/BottomBarService.kt`, `broadcastReceivers/BottomBarBootReceiver.kt`. Not committed.
- Car check: power off, confirm `wm overscan` is 0 and `bottom_bar_overscan_power screenOn=false` is in cluster-diagnostics; power on, no inset before the bar, bar overscan back after.
- Risks: engine_state 10 (ACC) and 14 count as screen off, so apps run under the bar there. If the head unit loses power without an off event, or Shizuku is down then, the saved overscan stays.
- Installed on the car 2026-12-08 21:33 (debug, includes the uncommitted camera changes), AOT compiled. Bar service running, D0 overscan (0,0,0,10) with the screen on. Power cycle not yet checked.

### Camera sizing, 2026-12-08 evening (uncommitted; app on the car, theme not)

Replaces the "match width, crop top and bottom" rule for the centred camera (owner). The theme asks
for the picture's own rectangle: centred 360° 700x720, Principal 1056x720, Ambas 1756x720; right
1360..1920 x 95..660. `ClusterCameraHost` treats a centred rectangle as full screen.
To confirm on the car: the warning / card-0 fade in this new form (`GlFanout.setEdgeFade`).
Shared checkout note: `BottomBarService.kt` / `BottomBarBootReceiver.kt` had another session's edits;
leave them out of camera commits and camera APKs.

At 21:33 another session installed a build of this checkout, which already holds these app changes
(installed APK md5 = the checkout's 21:32 APK). The Minimalist theme on the car is still the 09:11
one: with that pair the centred camera has a hard edge on card 0 and is hidden during warnings,
until the new theme is copied. Unit tests not rerun after this round.

~21:42: new theme copied to the car (md5 e617bd26..., 1.0.10; backups `*.bak-camera-r2`), Impulse
restarted; camera live, owner testing with the wheel.

### Soft edges for the side camera, 2026-12-08 night (uncommitted, not on the car)

Owner: on Direita, no black filling around the camera; the picture itself dissolves on the curve of
the theme's side mask. `ClusterCameraHost` + `GlFanout.setFade` (was `setEdgeFade`): a non-centred
rectangle gets a left fade (45 % of its width) and 48 px top/bottom, to transparent; the native
masks under it are drawn back. Theme: ramp, black above/below and the CSS fades are gone for
Direita; Centro unchanged. Needs app **and** theme together (new theme on the old app = hard edges).
To confirm on the car: the look over wallpaper and over a running map.
Note for car screenshots: `screencap -d 4` has no wallpaper (transparent comes out black) and its
PNG is opaque, so it cannot be overlaid on `-d 1`.

21:55 app (md5 7f950b69...) and theme installed. Owner on the car: the right-hand black fade was
missing (the theme had switched `.mask-panel.right` off). 22:00 theme-only fix (md5 9ec3a431...,
backup `app.html.bak-camera-r4`): the right panel stays, thinned by a canvas-made CSS mask exactly
where the app lets the picture through (`SIDE_FADE_*` in cameraLogic.js must match
`ClusterCameraHost`; the check script asserts it). "OK para config" now hides after 5 s.
After the restart the camera was live. Owner confirmed on the car: the right side looks right.
Still to see: the warning / card-0 fade over the full-screen camera, and the side camera over a
running map. Rounds two to four are committed together on v10 (the "uncommitted" notes above are
how they stood at the time).

## Camera detection + night enhancement probe — 2026-12-08 (probe only)

Report: `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md`; code `scripts/experimental/camera-detection-probe/`
(force-added; the folder is gitignored). No app code changed, nothing installed.

- Real-time detection works with **YOLOv8n 320 on the TFLite GPU delegate**: 16–17 ms per frame,
  ~18–20 % of one core at 10 Hz. Cars found reliably; a partly hidden person ~10 m away scored 0.30–0.39.
- Not usable: NNAPI (no vendor driver), YOLO11n on the GPU (wrong output, TFLite 2.16.1), anything at 416 on the GPU
  (hangs in `hab_msg_dequeue` after 3–16 frames), Mirage for live boxes (1.1–1.9 s per frame; fine as a scene describer).
- Night: a tone-curve LUT (0.2 ms build, per-pixel step in the shader) is as good as Zero-DCE++ (22 ms CNN at 87x60) on these frames.
- Night frames are cluster screenshots (`screencap -d 4`), not raw qcarcam frames: Impulse's camera stream was open all evening.
- Risks: Ultralytics weights are AGPL-3.0 (A confirmar); the 416 hang may affect other GPU clients (A confirmar);
  GPU contention with the WebView cluster not measured.
- Next: people/animals behind the car (day and night) with the camera free; GL readback → detector → shader overlay
  prototype in GlFanout per the report's recommendation.
- Car state: `/data/local/tmp/detp/` (~140 MB of probe binaries, models and frames); `/data/local/tmp/det/` deleted.
- Commands: `tfl_detect` / `benchmark_model` / `mirage_probe` / `zdce_bench` on stored frames; `qcarcam_probe -n 3 -d`
  only at 07:51 with the camera idle. No Gradle build, no unit tests (no app code touched).

### Update 2026-12-09 17:50 — boot BACK replay: no press reached the head unit (06ad73cd)

Owner: after power-on, BACK took a long time to clear WARN again. Car (home LAN 192.168.1.69) runs the
12-08 21:55 camera build; its pulled base.apk contains `warning_boot_presses_replayed`,
`wallpaper-cache`, `cluster-mask-build`. Boot 17:28 (cluster-events-20261209): Impulse 13.9 s,
`aa_early_mount result=1`, `carplay_early_mount CP_EARLY`, input listener 18.6 s, boot prestart trace
(18.7–20 s) has NO `keyevent_notify`, warnings read 29.1 s (belt + TPMS), page finished 32.3 s; first
`cluster_input_key BACK` at 17:35:14 (closed belt), 17:35:16 (closed TPMS, WARN off). So the owner's
early presses (likely < ~18 s) never reached the head unit; the cluster gets the wheel keys directly.
No HU signal of the car closing a card is known (alarm list unchanged) — a confirmar.

Change: the replay now logs once per boot even with no presses (`presses`, `uptimeMs`,
`claimedEarlier`). Validation: hmask worktree (origin 7bd40d3d + this file): assembleDebug +
ClusterWarningPolicyTest 23 pass. Not installed.

## 2026-12-09 — Camera vision options (enhancer + detector)

- **Done, pushed to v10:** the two options and their implementation; design in `docs/architecture/camera-vision.md`; numbers and images in `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md` (addendum).
- **Files:**
  - `streams/GlFanout.kt` (effects programs, `visionTick`, labels);
  - new `streams/CameraVisionSettings.kt`, `CameraToneCurves.kt`, `CameraDetections.kt`, `CameraDetector.kt`;
  - `SharedPreferencesKeys` (2 keys), `BasicSettingsScreen` (2 toggles);
  - `app/build.gradle.kts` (TFLite deps, arm64-only TFLite libs, `noCompress tflite`);
  - `assets/camera_detect/` and `assets/licenses/camera-detect/NOTICE`;
  - `CameraVisionMathTest`;
  - harness `scripts/experimental/camera-detection-probe/harness/`.
- **Not done:** install and a look with the live camera, day and night (Impulse not installed by this session, per the CarPlay session's rule).
- **Risks:**
  - GPU contention with the WebView cluster and the projections (the app-freeze history in libgsl/hab);
  - GPU memory held while the detector option is on;
  - a run over 2 s parks the detector until the next process start (durable event `camera_detect kind=stalled`);
  - night tuning was only checked on cluster screenshots.
- **Next:**
  - install, turn both options on, and watch reverse at night;
  - check `cluster-diagnostics` `camera_detect` (ready/stats);
  - tune the `CameraToneCurves` constants if the look is too strong.
- **Car state:** `/data/local/tmp/fxh/` (harness dex) and `/data/local/tmp/detp/` (probe files, GPU cache). The 189 MB harness APK copy was deleted.

## A/C popup: wider, thin temperatures — 2026-12-10

- **Where:** the popup over other apps is Impulse Home's native `ClimateOverlay.java` (`netseek/impulse-home`, branch `feat/release-1.0.3`), not the in-page popup and not this repo.
- **Change:** card 760 -> 840 (40 px margin each side). Temperatures load `/system/fonts/Roboto-Thin.ttf`: the car's `fonts.xml` maps `sans-serif-thin` to a Regular face.
- **Tested:** `./gradlew :app:assembleDebug :app:testDebugUnitTest` passes. An earlier edit to the in-page popup was reverted.
- **On the car:** installed 2026-12-10 09:19 (installed APK md5 equals the local build).
- **Not done:** not committed, popup not yet seen on screen.
- **2026-12-10 09:24, round 2:** black border removed, active = green and idle = white, temperature wheel rolls (200 ms) and follows a vertical drag. Build and unit tests pass (APK md5 17857e6a...). Installed on the car 09:25. No test for the drawing code; not yet seen on screen.
- **09:31, "popup did not appear":** after the 09:25 reinstall Impulse Home was left before its page loaded, so it never took the A/C lease (car notify at 09:29:56 with no lease). Reopened; Impulse logged `Climate lease granted` at 09:30:34. Gap: after an update, the popup stays unavailable until Impulse Home has been on screen long enough to load.
- **09:35, SYNC dropped on a temperature step:** the overlay also wrote `car.hvac.pass_temperature`, which the car treats as separate and turns SYNC off (log 09:33:16). Fixed: one zone written, passenger mirrors the driver while SYNC is on. Build and unit tests pass (APK md5 4f25a9cc...); not installed.
- **09:35, left-bar fan icon opens nothing (diagnosis only):** SystemUI `BeanCarNavigationBarView.onClick` starts `com.beantechs.hvac/.MainActivity`, which is disabled -> `ActivityNotFoundException`. Nothing listens for that tap. Impulse option "keep the A/C app off" (`user_hide_screen`) is also on, so the overlay OEM gear cannot open it either. Proposed, not built: Impulse Home accessibility service catches the click and opens its popup.

## 2026-12-10 — Camera vision v2 (detector tuning + options moved to Minimalist)

Installed on the car 09:37 (parked): debug APK from a clean worktree (HEAD + this change only, CarPlay assets copied in, same
file list as the usual build) and Minimalist 1.0.11 copied into `files/themes/minimalist` (old files `*.bak-camera-r7`). Theme
reloaded and logged `setClusterCameraVision enhance=true detect=false` (its defaults: the keys are new), so **detection is off
until the owner turns on Câmera > Avançado > Detecção de objetos**. Direct camera path confirmed this morning
(`camera_stream mode=direct state=live`, 08:36/08:46/09:06).

Changes:
- Missed car: the detector's 320 input aliased (one bilinear tap for a 3.3× shrink). Owner's frame: SUV 0.32 → 0.44 with
  four taps (`GlFanout.camDet`). Threshold 0.30 for every class (was 0.40 for vehicles).
- Outline: mask 160 × 160 from the interpolated logit (`CameraDetections.paintMask`, `EDGE_LOGIT`, `BOX_PAD`, `MASK_KEEP`),
  box easing (`BOX_EASE`), shader line where the mask crosses 0.5 (`FX_BODY`).
- Options: bridge 1.0.5 `setClusterCameraVision` → `CameraVisionSettings.set`; removed from `BasicSettingsScreen`. Minimalist
  menu restructured (`cameraLogic.js` pages, `cameraScreen.js` popup + `handleBack`, `main.js` BACK hook, CSS
  `.camera-advanced`). The "OK para config" hint was never hidden at start (visible when centred on the car): fixed.

Validation: unit tests 9/9, camera rules check ok, dev preview key flow, harness on the car (`suv.raw` made from the owner's
08:49 cluster screenshot; old overlays are baked into it, the new SUV outline is the thin one). Harness CPU with detect only:
45 % of one core for the harness process (same as before).

Risks / next:
- Threshold 0.30 for vehicles may add false "carro" hits; the 2-of-3 tracker should keep one-offs off. Watch on the car.
- `MASK_KEEP` 0.4 lags the outline ~0.1 s behind a moving object.
- Live check needed: turn detection on, reverse near parked cars, screenshot `screencap -d 4`.
- Publishing Minimalist 1.0.11 to the catalog is not done (bobaoapae/preview).

Commands: `./gradlew :app:testDebugUnitTest --tests "*CameraVisionMathTest*"`, `node cluster-widgets/dev/check-minimalist-camera.mjs`,
`npm run build` (Minimalist), worktree `assembleDebug -x installCarPlayAgentDependencies -x generateCarPlayBridgeAssetsDebug`,
harness `FxMain … suv.raw … detect`, push + `pm install -r -t`.
- **10:05:** another session installed impulse-home `2fbc8df` plus the uncommitted `ClimateOverlay.java` (includes the SYNC fix). Replaces the "not installed" note above. Not verified on screen; A/C lease not yet retaken at 10:05:43.

### Update 10:06 — effects on the cluster only, loading chip (installed)

Recordings (impulse-home's recorder is a hub subscriber) had the enhancement and detection burnt in; now only the cluster's own
picture gets them (`Output.effects` = not owned). Post-processing for recordings is a possible future feature in impulse-home's
player, not started. While the model loads, the cluster picture shows a pulsing "Detecção iniciando" chip. Harness: `FX_SUB=1`
adds a subscriber output (`<out>.sub.rgba`), checked plain. Installed 10:06 while parked (owner was in the Avançado popup);
detection still off on the car (theme default) until the owner turns it on.
- **10:13, planned (awaiting mock approval):** overlay gains a top row (airflow modes, recirc, A/C MAX), card 924x252. Owner wants the bottom-bar fan and the left-bar fan to open that popup when it is enabled: one Impulse -> Impulse Home "show A/C panel" message; the left-bar click caught by Impulse `AccessibilityService` (not yet confirmed the click event arrives). Open: whether `HIDE_HVAC_SCREEN` stays.

### Update 13:43 — loading chip moved

Owner: the chip at the top right was mostly hidden. It is now centred at the bottom of the rear picture, 96 px (of 720) up so it
clears Minimalist's bottom bar, or above a side picture's soft edge. Harness-checked on the car, installed 13:43 while parked.
Owner dropped recording post-processing (no follow-up).
- **Implemented 2026-12-11 (built, NOT installed, not seen on the car):** Impulse Home `ClimateOverlay` per mock v2 (airflow row, RECIRC after SYNC, 924x234). New bridge message `MSG_SHOW_PANEL=4`, sent only to a client whose take request set `showPanel=true` (older Impulse Home keeps the old quick menu; older Impulse never sends it). Modern bottom-bar fan calls `ViewerClimateBridgeService.requestPanel()`; the classic bar is unchanged. Left-bar fan: only a diagnostic `systemui click` log in `AccessibilityService` (replace with the handler after reading it). `HIDE_HVAC_SCREEN` untouched, decision open.
- Validation: both assembleDebug OK; impulse-home unit tests OK, page tests 50/55 (4 known, `test-docs` home-location finding not from this change). Impulse unit tests 1182, 12 failed in CompatTranslationLayer / CarPlayBootstrapRoot / CarPlaySafetyPublicationGate / SteeringWheelNativeConfig classes, which do not reference the files changed here.

## CarPlay guidance without a maneuver distance — 2026-12-11 (399153ec)

Owner question: can CarPlay with Google Maps / Waze give arrows and the D3 map? A report from another
car (not measured on ours: this car has no CarPlay route since 12-07, only `carplay_session stopped`
and silent-stream restarts) said Apple Maps sends state + road + maneuver + distance; Google Maps sent
road + maneuver with no distance; Waze sent only state 0 (no route).

Code before: `CarPlayHudPolicy.textDirections` needed a guiding state AND road AND distance AND a known
unit, else inactive → no arrows and no cluster map (`CarPlayMapDemandPolicy` needs `navigating`).

Change: guiding state (ROUTE_SET / PROCEED_TO_ROUTE) + road = active. No distance or an unknown unit →
`distance=""`, `distanceM=null` (never guessed); the mapped turn/exit still go out; unmapped maneuver
stays text-only. Road still required; other states unchanged. HUD already handles an arrow with no
distance (AA does it too); theme contract unchanged (same fields, empty distance).

Validation: CarPlayHudPolicyTest 25 (new: roadAndManeuverWithoutDistance…, missingRoadFailsClosed;
updated proceedToRoute), CarPlayGuidanceTest 18, CarPlayGuidanceReaderTest 5, CarPlayMapDemandPolicyTest 6,
HudOverlayModelTest 28 pass; assembleDebug OK (build worktree C:/pr152lf/pwr). Not on the car.
Open: needs an iPhone route with Google Maps — check `carplay_guidance_trace kind=sample`
(hasDistance=false hasRoad=true active=true) and whether `carplay_cluster_video` follows (the phone
only sends cluster video if the app supports the CarPlay cluster display: A confirmar). Waze: nothing
to do on our side if it really sends no route; an always-on map while CarPlay is linked would only
help if Waze sends cluster video (A confirmar).

## 2026-12-11 — Overscan fix missing from the car build

- Inset before the bar at boot: the APK on the car (installed 2026-12-10 13:43) has neither `startOverscanPowerMonitoring` nor `bottom_bar_overscan_power`, and still writes overscan in the boot receiver. The fix is uncommitted, so a build made outside the main checkout drops it.
- Next: commit `BottomBarService.kt` + `BottomBarBootReceiver.kt`, install, test a power cycle.

## 2026-12-11 — Minimalist camera "Mostrar"
Files: minimalist `camera/{cameraLogic,cameraScreen,cameraTriggers(new),compactTbt}.js`, `core/{main,state}.js`, `styles/night.style.css`,
shared `car/carConstants.js`, `runtime/clusterRuntime.js`, `bridge/ThemeBridgeImpl.kt`, `dev/check-minimalist-camera.mjs`,
THEME_GUIDE, themes-contract-v1, built `Themes/v1.0/minimalist/app.html`. Theme version left at 1.0.11.
Commands: check script, `npm run build`, preview `minimalist-theme-dev`.
Risks / not verified:
- Turn-light and hazard values only seen at rest ("0") on the car; the 60/40 deg and 3 s thresholds are guesses to tune while driving.
- The camera may take a moment to start when called (it stays warm only 5 s after release): measure for the blind spot.
- Centro with "Sobrepor mapa = Não" and a map running: a called camera stays hidden by the map (existing rule).
Installed 2026-12-11 10:38 (parked): worktree build of d957a848 + the `ThemeBridgeImpl.kt` lines, theme copied (backup
`app.html.bak-camera-r8`). On the car the four keys are listed and readable (0/0/0/-11) and the saved "Sempre visível = Sim" shows
as "Sempre". Not yet tried: any triggered mode on the car (owner's setting left at Sempre).

### Update 2026-12-11 — detection parked, night de-bloom
## 2026-12-11 — Overscan power-cycle test at 10:52: inconclusive

- Owner: detection unreliable at speed, so parked: `CameraVisionSettings.DETECTION_ENABLED = false` (theme value ignored; Minimalist's row still shows but does nothing; another session was editing Minimalist camera files, so the row was left).
- Night enhancer de-bloom: `CameraVeil.kt` (dark-channel veil at 160x64), curves built after it, tile equalisation off, target 0.30, light unsharp. Day unchanged (scaled by darkness).
- Tuned on owner recordings 2026-12-09 19:43-20:08 (USB stick, /mnt/media_rw/1878-31DF/Android/data/com.havalh6.viewer/files/recordings, root via telnet to read). Before/after: DOCS/handoff/camera-night-debloom-before-after.jpg.
- Validation: CameraVisionMathTest 10/10; harness on the car with the new APK on 3 night frames (old vs new shader); installed 2026-12-11 10:59 parked (P), no crash, theme sent enhance=true detect=false. Not yet seen live at night.
- Risk: noise grows inside big lamp glows (gain cap 2.9x). Next: try SCI (tiny low-light model) offline on the same frames.
- Fix on the car (installed 10:38). Boot at 10:52 reports `reboot,adb`; no `bottom_bar_overscan_power` or `cluster_map_main_screen` event before it (last log line 10:47:22), so the reset never had a screen-off to act on. Overscan after boot: (0,0,0,30).
- Gap: a restart without a screen-off keeps the saved overscan. Possible fallback (not built): write 0 as soon as Shizuku is ready, before the bar is drawn.

## Max AC na partida a frio — 2026-12-11

Arquivo: `app/src/main/java/br/com/redesurftank/havalshisuku/managers/ServiceManager.java`
(`scheduleMaxAcStartupCheck`, `traceMaxAc`, `enableMaxAcOn(String trigger)`). O Max AC não
rodava nunca na partida a frio porque só ouvia a transição de `driving_ready`, que acontece
antes do app subir. Agora há uma leitura ao vivo 20 s após o init, como a cortina já fazia.

Comandos: `gradlew :app:assembleDebug -x installCarPlayAgentDependencies` (ok); push +
`pm install -r -t` + `cmd package compile -m speed -f` no carro (192.168.1.69). O APK incluiu
alterações locais não commitadas de outras sessões (bottom bar, câmera Minimalist etc.).

Verificado no carro: o check roda e decide (`max_ac_skip below_threshold`, 25 °C < 35 °C).
Não verificado: a ativação de fato (precisa cabine ≥ limite) e o tempo de 20 s contra o HVAC
aceitar comandos tão cedo. Risco: se o app reiniciar com o carro ligado e a cabine quente, o
Max AC liga de novo (intencional). Próximo passo: num dia quente, conferir `max_ac_activate`
em `cluster-diagnostics`; o dono pode baixar o limite (padrão 35 °C, não configurado).

### Update 2026-12-11 17:31 — SCI on the camera

- Owner chose SCI after the offline compare (DOCS/handoff/camera-night-sci-compare.jpg). New `streams/CameraSci.kt` (weights + GLSL, MIT notice inside), `GlFanout.updateSci()` (conv1 pass per frame, flipV=true) and fxBody (conv2/conv3, luma gain mixed by `CameraVeil.night`). Veil now scaled by `night()` (0.32→0.24 mean) instead of darkness().
- Validation: CameraVisionMathTest 11/11; harness on car matches prototype after fixing an upside-down f1 texture; frame rate/CPU unchanged in harness; installed 17:31 parked, live day picture OK. Not seen live at night yet.
- Risk: extra GPU work per frame (one camera-sized pass + 25 fetches/pixel), unmeasured as GPU time.
- **2026-12-11 ~11:09, installed:** Impulse = main checkout 8524f505 + uncommitted (Max AC, this work), AOT compiled; Impulse Home = trip-player 6ccf7ac + b23a395 + these A/C changes (built in a temporary worktree). Climate lease granted 11:09:41. Popup and both fan buttons NOT verified: test taps stopped because the car was being driven (D). Left-bar click log not captured yet. impulse-home `node_modules` was emptied by a worktree cleanup and restored from `source/haval-h6-3d` except `three@0.170.0`.

## 2026-12-11 — Camera card-edge fade, OEM gauge showing through
Files: `projectors/ClusterCameraHost.kt` (`masksChanged`, `refreshInsets`, `logInsets`), `projectors/InstrumentProjector2.kt` (`updateNativeMaskViews` now wraps `applyNativeMaskViews` and calls `ClusterCameraHost.masksChanged()`).
Cause (inferred from the order of events in cluster-diagnostics): with a warning already up at theme load, the camera is placed ~0.4 s after `PAGE_STARTED`, before the native masks are visible, so the insets copy under the card-edge fade came out empty and the car's gauge showed through. The camera now copies the insets again when the masks change (150 ms debounce).
On the car: the first build (17:29) was reported as "still shows"; the 18:03 build (same fix + ac9708ba + `logInsets`) was reported fine. cluster-diagnostics 18:06: `cluster_camera kind=insets masks=true shown=true size=144x720 bottomOpaquePct=100` with a warning up. Why the 17:29 report differed is not known (A confirmar).
Risk: one inset copy + GL upload per mask update while the camera is up; `logInsets` samples ~3000 pixels per copy (log line only). AA and CarPlay maps copy their insets the same way and never re-copy on mask changes: same weakness possible, left alone (kept isolated).
- **2026-12-11 18:16 (built, not installed):** with Impulse Home's improved A/C popup holding the lease (`ViewerClimateBridgeService.hasPanel()`), the bar no longer shows its own fan/temperature slider or swipe HUD (volume keeps its own); a tap on a classic fan/temperature control opens the panel. The v2 quick menu and swipe HUD backgrounds are solid (the edge fade was removed at the owner's request). Accessibility config gains `flagIncludeNotImportantViews` so the left-bar fan tap can be logged (`systemui click` in `AccessibilityService`); the left-bar fan still opens nothing (SystemUI `startHVACApp` throws ActivityNotFound each tap, seen in logcat).

## 2026-12-12 — Camera denoise + sharpening (day and night), mild day contrast

- Files: `streams/GlFanout.kt`, `streams/CameraVeil.kt`, `CameraVisionMathTest.kt`, `docs/architecture/camera-vision.md`, `DOCS/handoff/camera-clean-sharpen-*.jpg`.
- Commands: worktree build `:app:testDebugUnitTest --tests '*CameraVisionMathTest*' :app:assembleDebug -x installCarPlayAgentDependencies -x generateCarPlayBridgeAssetsDebug` (12/12, OK); installed on the car in P.
- Risks: GPU now ≈ 22–25 ms per night frame (of 33): watch for dropped camera frames on the cluster; the "Melhoria noturna" switch now also drives the daytime filter.
- Next: check live at night and on a dull day; owner should clean the rear lens (smudge low right).

## 2026-12-12 — Camera sharpening "forte" default

- File: `streams/GlFanout.kt` (constants + 8-tap local contrast in `CLEAN_FN`); docs `camera-vision.md`.
- Risk: crunchier grain/halo on very high-contrast edges (guide lines). Revert = constants back to 2.0 / 0.06 / 0.05 and drop LOCAL_CONTRAST.
- Next: owner to judge live at night.

## 2026-12-12 — Minimalist camera: shorter side fades on "Principal" (1.0.13)
- Owner: the side fades hide part of the principal view. Only that view changes: CSS fade left 22% → 10%, right 22% → 16% (menus on the right need it); 360 and "Ambas" unchanged; the right stays 0 with the car's card/warning.
- Files: minimalist `night.style.css`, `cameraScreen.js` (class `principal`), `theme.xml`, built `Themes/v1.0/minimalist`.
- Checks: `check-minimalist-camera.mjs` ok, computed fades checked in the simulator, `npm run build`. NOT installed, not seen on the car, not committed.
- Also checked: AA and CarPlay maps copy the card-edge insets only when the map window/card changes, never when the masks change (same weakness as the camera had; not observed). Not changed.

## 2026-12-12 — Camera guide lines auto hide/show

- Files: `streams/CameraGuideLines.kt`, `streams/GuideLinesTool.java`, `streams/ImpulseStreams.kt`, `app/proguard-rules.pro`, test, `camera-vision.md`.
- Risk: lines reappear ~1 s after the car's camera screen opens (root telnet + app_process). If Impulse dies while hidden, the lines stay hidden until the next camera-screen open (that write shows them).
- Revert/off: pref `camera_hide_guide_lines` = false.

## 2026-12-12 — CarPlay map for Waze (installed 19:35, works) + D0 black recovered

- **Measured on the car:** Waze with an active route sent only guidance state 0 (19:21); Google/Apple Maps guidance and the D3 map worked (18:46-18:57).
- **Change:** see `docs/architecture/carplay-early-mount-cluster.md`, "Map for apps without route guidance". Files: `navigation/CarPlayNavigationAppState.kt` (new), `CarPlayNavigationMonitor.kt`, `CarPlayMapDemandPolicy.kt`, `CarPlayClusterController.kt`, two tests.
- **Car, 19:38, in P:** a new Waze route opened the D3 map in 0.8 s, with Waze's own map (screenshot + `carplay_phone_navigating`).
- **Next:** end a Maps route and check that the map closes (Waze: closed at 19:43:50).
- **Risk:** if CarPlay keeps the navigation state on after a Maps route ends, the map would stay open longer than before.
- **D0 black (cause unknown):** the OEM decoder was stuck; recovery steps in the same document. If it returns, capture logcat before restarting anything.

## 2026-12-12 — Waze turn data over CarPlay: open, continue 12-13

- **Goal (owner):** Waze turns as data for the HUD and the turn card. No picture reading for now.
- **Change:** guidance is requested at route start, like the OEM app: `navigation/CarPlayGuidanceRequest.kt` (new, 4 tests), `CarPlayNavigationMonitor.kt`. Background, test table and next steps: `docs/architecture/carplay-early-mount-cluster.md`, "Waze turn data".
- **On the car since 20:15:** this change plus the camera-view work. Waze still sent nothing, with the cluster display on and off.
- **RISK, check first:** Google/Apple Maps guidance was NOT tested with this change. Start a Maps route and look for `carplay_guidance_trace kind=sample state=1`. If it is missing, revert this commit.
- **Car state:** cluster display back on (`advertise=1`, CarPlay restarted 20:22), test files removed. Not checked after that: iPhone reconnected, map on D3.
- Checks: CarPlay, NavigationOwnership and AA cluster unit tests, `:app:assembleDebug` (`-x installCarPlayAgentDependencies`).

## 2026-12-12 — Night shadow floor

- File: `streams/GlFanout.kt` (one line in the SCI branch); docs + `DOCS/handoff/camera-night-shadow-floor.jpg`.
- Note: Impulse restarted twice at 19:49 before this install (not this session); another session's build may have been replaced.

## 2026-12-12 — Side-by-side in the cluster camera: centre strip removed
- Owner asked: a side-by-side choice in the theme camera, restored after the car's 360° screen closes; strip with buttons removed.
- Measured (car in P, 20:16): the soft switch does nothing with the 360° screen closed, so a theme option is NOT added. Open test: does the picture keep side-by-side if the screen closes without `soft 0`?
- Done: while `CameraViewSelector` holds side-by-side, `GlFanout` draws only the two flanks (452 of 1056 columns each), joined in the middle; cleared at once on screen close and on R. Files: `streams/GlFanout.kt`, `managers/CameraViewSelector.kt`.
- Limit: if another view is tapped on the car's own screen while side-by-side is held, the cluster picture still has its centre removed until the screen closes (not tested).
- Checks: assembleDebug, `CameraViewTest`, `CameraVisionMathTest` pass. NOT installed, the crop not seen on the car, not committed.
- 2026-12-13 ~13:20: theme 1.0.13 (shorter fades) copied to the car (previous: `app.html.bak-camera-r9`). The app part (strip removal) is NOT installed yet: waiting for the camera-view session's install; build from a clean worktree, the main checkout holds other sessions' unfinished A/C and bottom-bar edits.
- 2026-12-13 18:33 (car in P): app installed = a407e388 + my `CameraViewSelector`/`GlFanout` hunks (clean worktree). App restarted, theme loaded, no crash. Strip removal not yet seen on the car.
- Hold test 2026-12-13 13:16 (owner, wheel button): side-by-side does NOT stay after the screen closes (single view 2 s and 15 s later; the app's `soft 0` ran at close, a close without it was not tried). So no theme option.
- Seen during the test: parking guide lines appeared on the cluster camera and `camera_guide_lines ok=false` was logged (value=1 not confirmed). Not investigated.

## Max AC: limite, saída manual e rótulos — 2026-12-13

Arquivos: `managers/MaxAcPolicy.kt` (regras + teste), `ServiceManager.java`, `InstrumentProjector2.kt`,
`BottomBarUI.kt`, `BottomBarV2Components.kt`, `mainAcControl.js` (Minimalist), `themes-contract-v1.md`.
Instalado no carro em 2026-12-13 ~18:40 (APK + Minimalist); não commitado. O build do Minimalist
inclui as mudanças de câmera não commitadas da outra sessão (1.0.13).

Não verificado no carro: ativação com 34 °C, saída ao mexer no ventilador/temperatura e os rótulos
com o Max AC ligado (cabine abaixo do limite). Conferir `max_ac_end reason=user_change` em
`cluster-diagnostics`. Risco: mudança vinda do próprio carro até 4 s após uma escrita automática é
ignorada. Conhecido: se o Impulse reiniciar com o Max AC ligado e a cabine já abaixo do limite, o A/C
fica em 7/16 °C sem Max AC ativo (visto em 12/12 13:42).

## 2026-12-14 — Camera "Lateral" tried and removed; side cameras findings

- Built a "Lateral" choice cut from the 360° top view (Minimalist 1.0.14, bridge 1.0.6); the owner wanted the
  car's real side camera instead, so it was removed before committing. Theme is 1.0.15; bridge stays 1.0.5.
- The real side camera (`SEL` 3/4) shows only while the car's 360° screen is open and does not survive closing
  (`docs/avm-camera-commands.md`). Open question for later, with the owner: open the screen on a blind spot
  (covers the centre display; behaviour at road speed untested).
- Committed with this: the shorter fades and the side-by-side strip removal. The strip removal also applies to
  hub subscribers' copies of the picture while side-by-side is on (not gated on `effects`).
- Validation: camera checks, `npm run build`, `:app:assembleDebug`, `CameraViewTest`, `CameraVisionMathTest`,
  `CompatTranslationLayerTest` (stale 1.0.5 expectation fixed). Strip removal not yet seen on the car.

## 2026-12-18 — Investigation only (no code changed): boot insets before wallpaper + YT Music overscan

- Source: car cluster-diagnostics `cluster-events-20261218.log` (boots 08:07 and 08:47) + live `dumpsys window` at 09:15.
- Boot 08:07: `d1_bg_ready` logged at 24.28 s, 11 ms BEFORE `projector_created displayId=1`; D3 first create failed (WebView provider, `projector_create_failed`), retry at 29.4 s; theme `page_finished` 32.55 s → masks shown. The mask gate (`ClusterBackgroundSync.shouldHoldNativeMasks`) trusts "drawable assigned to D1 ImageView", not "D1 frame on the panel"; nothing logs D1's first drawn frame, so the gap the owner saw cannot be timed from the log. Boot 08:47 held masks correctly (`native_masks_hold` until `d1_bg_ready` 56.0 s after screen-on).
- YT Music overscan (CORRECTED after owner challenge): `BottomBarGeometry.effectiveOverscanDp` multiplies the stored overscan x3 when the app is in `BottomBarState.restoredApps`. Override 20 dp + large bar = 30 px normally, 70 px when "restored". Apps enter the set when moved back from D1/D3 (`launchAnyApp`), `bringAllToMainDisplay` or eviction; a normal bar launch via Intent never clears it, only a configured `launchApp`, a move to a secondary display, or the stack dying. 09:12 today: 30 px applied → bar covered YT Music. (An earlier note blaming LAYOUT_HIDE_NAVIGATION was wrong: the app follows the insets.)
- FIX (owner chose x3): `BottomBarGeometry.usesRestoredOverscan` makes YT Music (revanced + Google package) always use the restored x3 in BottomBarService's three overscan sites. Verified on the car 09:35: plain launch logs `20dp(70px)`, display 0 `mDisplayInfoOverscan=[0,0][0,70]`, player ends above the bar (docs/handoff/ytmusic-overscan-70px.png). Not changed: the settings labels still show the plain value for YT Music; DisplayAppLauncher stack-bounds path never applied x3.
- Next step (not done): add a D1 first-frame signal to the mask gate.
- Commands: adb pull of the diag log, `dumpsys window windows/displays`, `dumpsys activity activities`, `logcat -d`; `gradlew :app:testDebugUnitTest --tests ...BottomBarGeometryTest :app:assembleDebug -x installCarPlayAgentDependencies` (pass); push + `pm install -r -t` + `cmd package compile -m speed` on the car. APK built from the shared checkout, so it also carries other sessions' uncommitted work.

## 2026-12-20 — YT Music overscan retest (investigation, no code changed)

- Car 16:06: YT Music override now 0 → overscan 10 px; player controls under the bar. Direct `wm overscan` tests: YT Music pads its content by the window's `overscan` inset PLUS its `content` inset (`Cur insets: overscan=[..][0,70] content=[..][0,70]` → content ends 140 px above the bottom). The overscan inset also lags: after Impulse rewrote overscan to 10 the window still reported overscan 70 + content 10. So the gap is 1x or 2x the overscan depending on history; this, not only the x3 restored rule, is the "20 vs 60" the owner sees. Fixed stack bounds did not remove the stale overscan inset. Impulse rewrites `wm overscan` on every D0 window change, so manual tests get overwritten within seconds.
- Left on the car: YT Music stack resized to explicit [0,0,1920,720] (was empty); Impulse set overscan back to 10.
- 16:09–16:13 follow-up (display 0 read by id; an earlier `tail -1` read display 4096 after the display order changed): YT Music pads its content by 2 x its window's `overscan` inset (bounds 650 → ends 510; bounds 697 → 557; bounds 720 + overscan 35 → 580, inset stuck at 70). That per-window overscan inset rises with `wm overscan` but never falls while the window lives (other windows keep their own older values; display frames are current: mStable bottom 685 at overscan 35). So YT Music's gap = 2 x the largest overscan applied while it was in front, including the previous app's value during the switch. Fixed stack bounds do NOT help (inset stays). The planned "stack bounds + overscan 0" fix was dropped. Left the car at overscan 10, YT Music stack explicit [0,0,1920,720].

## 2026-12-20 22:48 — YT Music overscan depends on the moment it opens (PROVEN on the car)

Test (script kept local): from Settings, set `wm overscan` to X, open YT Music (cold = after force-stop, warm = task kept), then Impulse rewrites YT Music's own value (override 0 → 10 px) about 1 s later. Sampled `Cur insets` of the YT Music window and took a screenshot.

- In every case the window's overscan inset followed the display down to 10 within about 1 s, so the window inset is not what goes wrong.
- Cold open at 70: the content runs under the bar (it laid out once, after the 10 px write).
- Warm open at 70: the content stops at about y=575 even though the inset is 10 (2 × 70 = 140 gap). YT Music keeps the padding from the first inset it sees on resume and does not follow a later decrease.
- Screens: `DOCS/handoff/ytmusic-open-cold.png`, `DOCS/handoff/ytmusic-open-warm-after-70.png`.

Cause of "different each time": Impulse writes the new app's overscan only after its poll sees the app in front, so a resumed YT Music latches the PREVIOUS app's overscan (Settings 30 px, AA 30, firefox 45 ...). The ×3 "restored" multiplier (a635bb40) only changed which wrong value it latched.

Proposed fix (not done, car went offline): write the target app's overscan BEFORE launching it from the bar (and before bringing it back from the cluster); then consider reverting a635bb40 and using one plain value for YT Music.

Boot insets (item 1), from 3 days of cluster-diagnostics: on every boot where the screen turns on after the theme is live (12-18 08:47, 12-19 07:56 and 13:44, 12-20 10:53), the masks are shown about 0.1–0.3 s after screen-on, and the car's card goes 0→1 about 2.3 s later (`native_cluster_card_changed from=0_to=1`), which is probably the end of the car's welcome animation. So the masks go up during the car's animation. Proposed fix: also hold the masks after a screen-on until the car's card leaves 0, with a ~4 s fallback. Not built; the card-0 = animation link is inferred.

Other sessions this evening: windows/curtain findings in this file and `comfort-automation-findings.md` (session "Windows not closing at car off + sunroof curtain"); the Waze session stopped at the usage limit before reporting anything.

## 2026-12-21 — Both fixes built (overscan before launch + insets hold after screen-on)

- **Overscan:** `DisplayAppLauncher.launchAnyApp` now calls `BottomBarService.prepareOverscanForLaunch(pkg, restored, "LAUNCH_MAIN")` before moving/starting the app, so the app's own overscan is set before it resumes (logcat `[OVERSCAN_PREPARE]`). The monitoring loop writes the same value ~1 s later (no change). a635bb40 (YT Music always ×3) reverted; the old screenshot is kept. Only bar/dock launches through `launchAnyApp` get this; app switches by the car's own home/back/recents still get the loop's late write.
- **YT Music setting after this:** it pads 2 × the inset, so with the large bar pick 30 in the slider (40 px → content ends at ~640, bar top 650). Owner to confirm on the car.
- **Insets:** new `projectors/ScreenOnMaskHold.kt`. On `carMainScreenOn` with the car on card 0, `InstrumentProjector2` keeps the native masks down until the car's card leaves 0, max 4 s. Durable events: `native_masks_hold reason=car_screen_on_animation`, `native_masks_release reason=car_card_changed`. Card 0 = car animation is inferred from timing.
- Built in a throwaway worktree with only these changes (another session was editing CarPlay files). Not installed: the car was offline. On-car test: cold morning start — insets should appear with the wallpaper after the animation; YT Music opened from the bar after Settings/Firefox should keep the same gap every time.

## 2026-12-21 22:35 — CORRECTION: YT Music does NOT latch the previous overscan; overscan itself is unreliable

Measured on the car, large bar (70 px, top edge y=650), build installed 21:32 (has 96e5faf1: `[OVERSCAN_PREPARE]` seen on a bar launch).
- The 12-20 "proof" was wrong: the two screenshots differed because one had the mini-player loaded. Opening at 70 then 10 gives the same picture as opening at 10, and live changes 10→25→40→55→70→40→10 follow both ways.
- The same `wm overscan` moves content by 1x, 2x or 3x its value, depending on app, screen and history. YT Music home: 3x in the live sweep (25 → ends ~645), 1x at 24 a few minutes later (tabs hidden). YT Music player at 70: 2x tonight, 1x on 12-18. Maps, Spotify at 30: 3x. Prime Video: 1x. So no per-app preset can be right.
- Window fit works: overscan 0 + `am stack resize <id> 0 0 1920 650`. 7/7 apps exact (YT Music home and player, YouTube, Spotify, Maps, Prime, Firefox, ChatGPT), each tested right after overscan 70. `DOCS/handoff/overscan-window-fit-7apps.png`, `overscan-vs-window-ytmusic.png`.
- The same method failed on 12-20 (inset stuck at 70, content ended at 510). Not reproduced tonight; any build must check `Cur insets: overscan=` after the resize.
- Open: the on-screen keyboard is its own window and lost its bottom row under the bar with overscan 0. It fits with overscan 70.
- Proposal, not built: Impulse fits each D0 app's window to the bar (as `fitAndroidAutoAboveBottomBarAsync` does for AA), with overscan only while the keyboard is up.

## 2026-12-21 23:37 — Window fit built, on the car, commit 8b01c2a1 (v10)

- Every full-width app on D0 ends at the bar's top edge by `am stack resize` (`DisplayAppLauncher.fitDisplay0AppsToBar`, rules in `BottomBarGeometry`). CarPlay and AA are left as they were.
- Android puts a window back to 720 whenever another screen of the app opens or the app returns to the front, while `am stack list` keeps showing 650. So the fit runs again (649 then 650, an unchanged size is ignored) when the screen in front changes, plus once 1.5 s later. Freeform mode was tried and rejected (title bar, small windows).
- Overscan is 0, except bar height while the keyboard is open (`InputMethodManager.getInputMethodWindowVisibleHeight`, polled every 400 ms, no shell) and the old value for CarPlay/AA. A window CREATED with overscan on keeps that inset for good, so it is cleared before Impulse opens an app.
- Popup: overscan slider replaced by "Ajuste da altura do app (px)" (saved as `heightAdjust` in `bottomBarOverrides`); old overscan values are ignored for normal apps.
- Car (v11 ce90dd71 + this change, parked): 10 apps cold-started and settled at 650 (YT Music, YouTube, Spotify, Maps, Prime, Firefox, Deezer, TV Brasil, Waze incl. its dialog, ChatGPT), Android Settings sub-screens and back, Impulse's own screen, keyboard open/closed, return from D3, Normal size 660, auto-hide 720 and back, adjustment +1/+3/+52 exact, kept after leaving, Reset. Measured with `dumpsys window` frames plus screenshots.
- Tests: full v10 suite 1320, 11 failed (10 need /bin/sh, 1 CRLF pin of ServiceManager, untouched here); assembleDebug OK on v10 and v11.
- Not tested: AA and CarPlay on D0 with this build, boot/cold start (also still open for the 96e5faf1 insets hold).
- Known: a new screen can show at full height for up to ~1 s before it is fitted; going between two screens of the same class is not noticed; Spotify redraws once when its height changes. Older quirk, unchanged: switching auto-hide off does not cancel a 30 s timer already running.

## 2026-12-22 07:55 — Factory screens: own window sizes, commit 05c1fd42 (v10), NOT installed yet

- Owner reported: OEM settings needed a manual height, icons missing in the OEM app list. Both from 8b01c2a1.
- Settings, vehiclecenter, energyassistant: fixed-size sheet. Window 1920x650 -> sheet [192,90][1984,679]. Window 1856x620 -> [192,90][1920,650], stable after leaving and returning (manual `am stack resize`, all three). They only recompute their size when the window height crosses about 660 px, so a small resize leaves a stale size until reopened. Overscan does not move them; negative stack bounds are refused.
- App list (com.beantechs.applist): names are cut below 690 px (650: 8 px tall). btphone, personalcenter, mediacenter, fotaui, drivinganalysisservice fit as they are.
- The owner's saved entry for com.beantechs.settings has heightAdjust 0, so there was no number to copy. The adjustment is now added on top of the built-in size.
- Upgrade: old `bottomBarOverrides` entries still parse, their overscan is ignored except for AA/CarPlay; old versions ignore `heightAdjust` (code reading, no upgrade run).
- Cold start 07:24: wallpaper ready at 26.8 s, D3 (insets) created at 33.2 s: right order. The 96e5faf1 hold itself did not run on this boot (screen was on before the theme).
- Tests: 242 BottomBar/DisplayAppLauncher tests pass, assembleDebug OK (shared checkout, with other sessions' edits). The built app is not tested on the car.

## 2026-12-22 08:26 — 05c1fd42 installed and checked on the car

- APK from the "Two map streams" session: its branch 000f0c55 + 8b01c2a1 + 05c1fd42 + f6ae154e. First `compile -m speed` right after the install failed (dex2oat killed, signal 9); the retry worked.
- Bar now 60 px (setting `normal`, already so before the install). Impulse's own fit: Settings [192,90][1920,659], Vehicle and Energy [192,95][1920,655], app list 690 with icon names, home 660. Settings same after returning.
- Small gap: app-list names on two lines ("Configurações do veículo", "Assistente de ...") lose the second line at 690; about 704 would show it but hide the page dots.
- Not checked in this build: 70 px bar, bar hidden. Open: map card test and the 96e5faf1 insets hold, both need a car restart.

## 2026-12-22 08:35 — Factory screens keep their full size, commit ab3bd55d (v10), install PENDING

- Owner: grey strip under OEM settings, and the app list can use the space of the page dots. The 05c1fd42 numbers were window frames; Android also crops the sheet at the stack bounds, so the visible part ended at x=1856, y=630. Check screenshots, not only frames.
- With Impulse paused (kill -STOP for ~3 s, car in P) an untouched Energy sheet is [128,60][1920,720], full width, no strip; overscan 60 did not change it. Cost: the last row of a full menu is partly behind the bar.
- ab3bd55d: settings, vehiclecenter, energyassistant and applist are never resized while their adjustment is 0. A stack already resized keeps its old size until the app is closed or the car restarts.
- 350 related tests pass on the car base (000f0c55 + 8b01c2a1 + 05c1fd42 + f6ae154e + this). APK is on the car as /data/local/tmp/impulse-c.apk, not installed: the owner had a route and the AA map live. App list at full height with a visible bar was not seen on the car with this build.

## 2026-12-22 08:52 — Installed: app list default 705 (27cbb5a0, v10) + map c19e87b3 + themes

- Owner's -15 for the factory app list is the default: window end y=705 for both bar sizes (names end at 650). Their saved -15 was set to 0 on the car; copy of the old settings in the app's files/haval_prefs.bak-1222.
- Car build (08:49:53, speed-compiled): 000f0c55 + 8b01c2a1 + 05c1fd42 + f6ae154e + ab3bd55d + app part of c19e87b3 + 27cbb5a0. Themes copied: VectorGT 1.0.132 (C:/w/g20), RR 0.10.1 (C:/w/rr). 351 related tests pass.
- Seen on the car at 60 px: settings, vehicle, energy [128,60][1920,720] without the strip; app list 705. Not seen on the car: the 70 px bar.
