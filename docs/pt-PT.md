# Volante UNO

Transforma um UNO com um encoder de 600 impulsos por volta, dois pedais, quatro botões e um joystick num comando para Android TV ou Windows.

[Descarregar a versão mais recente](https://github.com/Jhacarreiro/volante-uno/releases/latest) · [Ligações e firmware](hardware.md) · [Guia detalhado em inglês](usage.md)

## O que precisas

- ATmega328P a 16 MHz. Liga o encoder a D2 e D3, os pedais a A0 e A1 e o joystick a A2 e A3. Os quatro botões ligam D13, D11, D12 e D4 ao comum D5. Deixa D0 e D1 livres.
- Na TV, a aplicação suporta a interface USB FT232R com identificador `0403:6001`. É preciso Android TV 8 ou posterior com USB host e suporte para UHID através do ADB. Foi testada numa NVIDIA Shield com Android 11.
- No Windows usa Python 3.10+ de 64 bits, Tk e [vJoy 2.2.2.0](https://github.com/BrunnerInnovation/vJoy/releases/tag/v2.2.2.0).

Confirma as ligações com a placa desligada. Grava `wheel.hex` seguindo [os passos de cópia e verificação](hardware.md#flash-the-uno). Se já tens o firmware W9, não precisas de o gravar novamente.

## Android TV

1. Extrai o ZIP da versão publicada. No PC instala Python e [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools). Ativa a depuração de rede da TV numa rede de confiança e autoriza apenas o teu PC.
2. Na pasta extraída, substitui `ENDERECO:PORTA` pelo endereço da TV. Para instalar, corre `py -3 start.py ENDERECO:PORTA --install`. Depois de um reinício da TV, usa o mesmo comando sem `--install`. Em Linux ou macOS usa `python3` em vez de `py -3`.
3. Liga o volante por USB e escolhe **Ligar comando**. Autoriza o acesso. O botão de idioma mostra a língua atual. Seleciona-o para escolher Português ou English.
4. Larga os pedais e o joystick e escolhe **Calibrar pedais**. Pressiona e larga cada pedal a fundo, um de cada vez. Escolhe **Guardar pedais** e usa **Centrar** na posição que quiseres como zero.
5. O comando ativa-se após a calibração. Para parar, usa **Desligar comando**. O botão do joystick alterna entre analógico direito e cruz direcional. Usa Início para abrir o jogo com o Volante UNO em segundo plano. A + B abre o menu e X + Y corresponde a Ver.

O serviço corre com a identidade da shell Android. Usa apenas versões de confiança. Para o parar, corre `py -3 start.py ENDERECO:PORTA --stop`. Desativa a depuração de rede quando terminares.

## Windows

Na pasta extraída, corre `py -3 -m pip install -r requirements.txt` e `py -3 Volante.pyw`. Seleciona a porta do UNO. Liga, marca o repouso, pressiona e larga cada pedal, guarda e ativa o vJoy. Mantém a janela aberta. No jogo, associa X à direção, Y ao acelerador e Z ao travão. Jogos exclusivos para XInput podem não reconhecer o vJoy.

## Ajustes

- **Rotação** define o curso total em 270° Arcade, 360° Padrão ou 540° Pro/Drift. Com 360°, meia volta para cada lado chega ao máximo.
- **Reduzir zona morta** começa em Normal (10%). Experimenta Baixa (5%) se o carro reagir de repente ou Alta (20%) se demorar a virar.
- **Tipo de direção** permite escolher Linear, Progressiva suave ou Progressiva desportiva. A desportiva tem mais precisão no centro e reage mais perto dos limites. A instalação inicial usa inglês, 360°, Progressiva suave e redução Normal (10%).

A roda não tem batentes físicos. O movimento além do limite é ignorado. A direção começa a regressar imediatamente quando invertemos o sentido. Se ultrapassares o limite, o zero pode mudar em relação à marca física. Alinha a marca e usa Centrar. A calibração fica guardada em cada dispositivo.

## Autocentrar na Android TV

Desligado mantém a direção manual. Sempre começa a centrar após 1 segundo sem movimento significativo, mesmo numa curva longa. Ao desfazer só atua depois de rodares em direção ao centro. Virar novamente para fora desativa essa tentativa. Cerca de 2° de movimento acumulado interrompem o regresso. Demora até 0,8 segundos e abranda perto do zero. Para realinhar a marca física, coloca-a a direito e escolhe Centrar.

A app guarda em memória cerca de 30 minutos de [leituras de direção e pedais](usage.md#auto-center-and-steering-diagnostics-android-tv). Anota a hora do incidente antes de fechar a app. Só uma sessão ADB autorizada pode ler os dados.
