"""Serial wheel monitor and vJoy feeder. Windows x64, Python 3, pyserial 3.5."""
from pathlib import Path
import struct
import time
import ctypes
import os
import json

FRAME = struct.Struct('<2sBBi4HBBH')
CONFIG = Path(os.environ.get('LOCALAPPDATA', str(Path.home()))) / 'VolanteUNO' / 'calibration.json'
DEFAULT = dict(rest=[0, 0], down=[1023, 1023], joy=[512, 512], reverse=False, ppr=600,
               rotation=360, compensation=10, steering_type=1)
NEUTRAL = (0.0, 0.0, 0.0, 0.0, 0.0, 0)


def tr(en, pt):
    return pt if PORTUGUESE else en


PORTUGUESE = os.environ.get('VOLANTE_LANG', 'en').lower().startswith('pt')
LEVELS = (5, 10, 20)


def crc16(block):
    crc = 65535
    for b in block:
        crc ^= b
        for _ in range(8):
            crc = (crc >> 1) ^ (0xa001 if crc & 1 else 0)
    return crc


def decode(buf):
    while len(buf) >= FRAME.size:
        if buf[:2] != b'W9':
            n = buf.find(b'W9', 1)
            del buf[:n if n >= 0 else len(buf)-1]
            continue
        _, seq, buttons, ticks, gas, brake, x, y, errors, reserved, check = FRAME.unpack_from(buf)
        if reserved or buttons > 15 or max(gas, brake, x, y) > 1023 or check != crc16(buf[:18]):
            del buf[0]
            continue
        del buf[:FRAME.size]
        yield (ticks, gas, brake, x, y, buttons, errors)


def scale(value, lo, hi, dead=0.06):
    if lo == hi:
        return 0
    return max(0.0, min(1.0, ((value-lo)/(hi-lo)-dead)/(1-2*dead)))


RANGES = (270, 360, 540)


def angle(ticks, centre, cfg):
    delta = (ticks - centre + 2**31) % 2**32 - 2**31
    return delta * (-90 if cfg["reverse"] else 90) / cfg["ppr"]


def stop_ticks(cfg):
    return round(cfg["rotation"] * cfg["ppr"] / 180)


def limit_center(ticks, center, cfg):
    delta = (ticks - center + 2**31) % 2**32 - 2**31
    limit = stop_ticks(cfg)
    return ticks - max(-limit, min(limit, delta))


def steering(degrees, cfg):
    x = min(1.0, abs(degrees) * cfg["ppr"] / (90 * stop_ticks(cfg)))
    shaped = x + 0.25 * cfg["steering_type"] * (x**3 - x)
    offset = cfg["compensation"] / 100
    output = offset * min(1.0, abs(degrees) / 3.0) + (1 - offset) * shaped
    return -output if degrees < 0 else output


def convert(sample, centre, cfg):
    ticks, gas, brake, x, y, buttons, errors = sample
    steer = steering(angle(ticks, centre, cfg), cfg)
    def stick(v, mid):
        return scale(v, mid, 1023, 0.075) if v >= mid else -scale(v, mid, 0, 0.075)
    return (steer, scale(gas, cfg['rest'][0], cfg['down'][0]),
            scale(brake, cfg['rest'][1], cfg['down'][1]),
            -stick(y, cfg['joy'][1]), stick(x, cfg['joy'][0]), buttons)


class Pad:
    def __init__(self):
        dll = Path(os.environ['ProgramFiles'])/'vJoy'/'x64'/'vJoyInterface.dll'
        self.lib = ctypes.CDLL(str(dll))
        if not self.lib.vJoyEnabled() or self.lib.GetVJDStatus(1) != 1:
            raise OSError(tr("vJoy 1 is busy or unavailable.","O dispositivo vJoy 1 está ocupado ou indisponível."))
        if not all(self.lib.GetVJDAxisExist(1,a) for a in range(0x30,0x35)) or self.lib.GetVJDButtonNumber(1) < 4:
            raise OSError(tr("Enable X, Y, Z, Rx, Ry and four buttons on vJoy 1.","O vJoy 1 precisa de X, Y, Z, Rx, Ry e quatro botões."))
        if not self.lib.AcquireVJD(1):
            raise OSError(tr("Could not acquire vJoy 1.","Não foi possível adquirir o vJoy 1."))
        self.last = None
        self.refresh = 0.0
        try:
            self.send(NEUTRAL)
        except Exception:
            self.lib.RelinquishVJD(1)
            raise

    def send(self, values):
        if time.monotonic() >= self.refresh:
            self.last = None
            self.refresh = time.monotonic() + 0.1
        for i, v in enumerate(values[:5]):
            if self.last is None or v != self.last[i]:
                level = v if i in (1,2) else (v+1)*0.5
                if not self.lib.SetAxis(round(level*32767), 1, 0x30+i):
                    raise OSError(tr("Axis update failed.","Falha ao atualizar o eixo."))
        for i in range(4):
            if self.last is None or ((values[5] ^ self.last[5]) & (1<<i)):
                if not self.lib.SetBtn(int(bool(values[5] & (1<<i))), 1, i+1):
                    raise OSError(tr("Button update failed.","Falha ao atualizar os botões."))
        self.last = values

    def close(self):
        try:
            self.last = None
            self.send(NEUTRAL)
        finally:
            self.lib.RelinquishVJD(1)


def run():
    import tkinter as tk
    from tkinter import ttk, messagebox
    import serial.tools.list_ports
    root = tk.Tk()
    root.title('Volante UNO  •  vJoy')
    root.resizable(False, False)
    frame = ttk.Frame(root, padding=20)
    frame.pack(fill='both', expand=True)
    cfg = DEFAULT.copy()
    if CONFIG.is_file():
        saved=json.loads(CONFIG.read_text(encoding='utf-8'))
        if 'steering_type' not in saved:
            saved['compensation']={10:5,20:10,30:20}.get(saved.get('compensation'),10)
        cfg.update(saved)
    if cfg['rotation'] not in RANGES:
        cfg['rotation']=360
    cfg.pop('curve', None)
    cfg.pop('trim', None)
    if cfg['steering_type'] not in (0,1,2):
        cfg['steering_type']=1
    if cfg['compensation'] not in LEVELS:
        cfg['compensation']=DEFAULT['compensation']
    if not isinstance(cfg.get('ppr'),int) or cfg['ppr'] <= 0:
        cfg['ppr']=600
    port = None
    pad = None
    sample = None
    centre = 0
    sweep = None
    received = 0
    buf = bytearray()

    label = ttk.Label(frame, text='Volante UNO', font=('Segoe UI',18,'bold'))
    label.grid(row=0, column=0, columnspan=3, sticky='w')
    status = ttk.Label(frame, text=tr("Connect your programmed UNO with the wheel at neutral.","Liga o UNO já programado. Centra o volante antes de ligar."))
    status.grid(row=1, column=0, columnspan=3, pady=(4,14), sticky='w')
    devices = list(serial.tools.list_ports.comports())
    sel = ttk.Combobox(frame, values=[p.device for p in devices], width=10)
    if len(devices)==1 and (devices[0].vid,devices[0].pid)==(0x403,0x6001):
        sel.current(0)
    sel.configure(postcommand=lambda: sel.configure(values=[p.device for p in serial.tools.list_ports.comports()]))
    sel.grid(row=2, column=0, sticky='w')
    meters = []
    for row, name in enumerate((tr("Steering · X","Direção · X"), tr("Throttle · Y","Acelerador · Y"), tr("Brake · Z","Travão · Z"), 'Joystick · Rx', 'Joystick · Ry'),3):
        ttk.Label(frame,text=name).grid(row=row, column=0, pady=5, sticky='w')
        bar = ttk.Progressbar(frame,maximum=100,length=250)
        bar.grid(row=row,column=1,padx=12)
        value = ttk.Label(frame, width=10, anchor='e')
        value.grid(row=row,column=2,sticky='e')
        meters.append((bar,value))
    keys = ttk.Label(frame, text=tr("Buttons    ○    ○    ○    ○","Botões    ○    ○    ○    ○"))
    keys.grid(row=8,column=0,columnspan=3,pady=8,sticky='w')
    help_text = tr("1. Release pedals and stick, then set rest.\n2. Press each pedal fully, release both, then save.\n3. Release pedals, start vJoy and keep this window open.",
                   "1. Larga os pedais e o joystick. Marca o repouso.\n2. Pressiona cada pedal a fundo, larga e guarda.\n3. Larga os pedais, ativa o vJoy e mantém esta janela aberta.")
    ttk.Label(frame,text=help_text,justify='left').grid(row=9,column=0,columnspan=3,pady=8,sticky='w')

    def save():
        CONFIG.parent.mkdir(parents=True,exist_ok=True)
        tmp = CONFIG.with_suffix('.tmp')
        tmp.write_text(json.dumps(cfg, indent=2),encoding='utf-8')
        tmp.replace(CONFIG)

    def update_profile(_):
        cfg.update(rotation=RANGES[profiles[0].current()], compensation=LEVELS[profiles[1].current()],
                   steering_type=profiles[2].current())
        save()
        if pad:
            pad.send(convert(sample,centre,cfg))

    profiles=[]
    for column, (name, choices, initial) in enumerate((
        (tr("Rotation","Rotação"), ["270° Arcade",tr("360° Default","360° Padrão"),"540° Pro/Drift"], RANGES.index(cfg['rotation'])),
        (tr("Reduce dead zone","Reduzir zona morta"), [tr("Low","Baixa")+" 5%","Normal 10%",tr("High","Alta")+" 20%"],LEVELS.index(cfg['compensation'])),
        (tr("Steering type","Tipo de direção"), ["Linear",tr("Progressive Soft","Progressiva suave"),tr("Progressive Sport","Progressiva desportiva")],cfg['steering_type']))):
        ttk.Label(frame,text=name).grid(row=12,column=column,pady=(8,2))
        box=ttk.Combobox(frame,values=choices,state='readonly',width=23 if column==2 else 15)
        box.current(initial)
        box.grid(row=13,column=column)
        box.bind("<<ComboboxSelected>>",update_profile)
        profiles.append(box)

    def toggle():
        nonlocal pad
        if pad is not None:
            current, pad = pad, None
            try:
                current.close()
            except OSError:
                pass
            enable.configure(text=tr("Start vJoy","Ativar vJoy"))
        elif sample is not None:
            if sweep is not None or not cfg.get('calibrated'):
                status.configure(text=tr("Set released and full pedal positions first.","Marca primeiro o repouso e o máximo dos pedais."))
                return
            try:
                pad = Pad()
                enable.configure(text=tr("Stop vJoy","Desativar vJoy"))
            except OSError as exc:
                messagebox.showerror('vJoy',str(exc))

    def stop(message=tr("Disconnected","Desligado")):
        nonlocal port,sample,sweep
        sweep=None
        if pad:
            toggle()
        if port:
            port.close()
        port = sample = None
        buf.clear()
        connect.configure(text=tr("Connect","Ligar"))
        sel.configure(state='normal')
        status.configure(text=message)
        for bar,value in meters:
            bar['value']=0
            value.configure(text='—')
        keys.configure(text=tr("Buttons    ○    ○    ○    ○","Botões    ○    ○    ○    ○"))
        for widget in (rest, full, zero, enable):
            widget.configure(state='disabled')

    def start():
        nonlocal port, received
        if port:
            stop()
            return
        if not any(p.device==sel.get()
                   for p in serial.tools.list_ports.comports()):
            status.configure(text=tr("Select the wheel port and try again.","Seleciona a porta do volante e tenta novamente."))
            return
        try:
            port = serial.Serial(sel.get(),115200,timeout=0)
            port.reset_input_buffer()
            received = time.monotonic()
            connect.configure(text=tr("Disconnect","Desligar"))
            sel.configure(state='disabled')
            status.configure(text=tr("Waiting for the wheel firmware…","À espera de dados do firmware UNO…"))
        except OSError as exc:
            stop(str(exc)[:65])

    def mark(kind):
        nonlocal centre,sweep
        if sample is None:
            return
        if kind=='zero':
            centre=sample[0]
            return
        if pad:
            toggle()
        if kind=='rest':
            sweep=[*sample[1:5],*sample[1:3]]
            status.configure(text=tr("Press each pedal fully and release it.","Pressiona e larga cada pedal."))
            return
        if sweep is None or any(abs(sweep[i]-sweep[i+4])<20 for i in range(2)):
            status.configure(text=tr("Set rest and move both pedals.","Marca o repouso e usa ambos os pedais."))
            return
        cfg.update(rest=sweep[:2],joy=sweep[2:4],down=sweep[4:],calibrated=True)
        sweep=None
        save()
        status.configure(text=tr("Saved. Start vJoy.","Calibração guardada. Ativa o vJoy."))

    def tick():
        nonlocal sample,received,centre
        try:
            if port:
                n = port.in_waiting
                if n:
                    buf.extend(port.read(n))
                    latest = None
                    received_frame=False
                    for latest in decode(buf):
                        centre=limit_center(latest[0],latest[0] if sample is None and not received_frame else centre,cfg)
                        received_frame=True
                        if sweep is not None:
                            for i in range(2):
                                if abs(latest[i+1]-sweep[i])>abs(sweep[i+4]-sweep[i]):
                                    sweep[i+4]=latest[i+1]
                    if latest is not None:
                        if sample is None:
                            status.configure(text=tr("UNO connected. Check calibration before playing.","UNO ligado. Confirma a calibração antes de jogar."))
                            for widget in (rest,full,zero,enable):
                                widget.configure(state='normal')
                        sample = latest
                        received=time.monotonic()
                        state=convert(sample,centre,cfg)
                        if pad:
                            pad.send(state)
                            status.configure(text=tr("Gamepad active  •  vJoy 1  •  ","Comando ativo  •  vJoy 1  •  ")+sel.get())
                        for i,(bar, value) in enumerate(meters):
                            frac = state[i] if i in (1,2) else (state[i]+1)/2
                            bar['value']=frac*100
                            value.configure(text=f'{angle(sample[0],centre,cfg):+.0f}°' if i==0 else f'{state[i]*100:.0f}%' if i in (1,2) and cfg.get('calibrated') and sweep is None else f'{sample[i]:4d}')
                        keys.configure(text=tr("Buttons    ","Botões    ")+'    '.join('●' if state[-1]&(1<<i) else '○' for i in range(4))
                                        +tr("      Encoder errors   ","      Erros do encoder   ")+str(sample[6]))
                if time.monotonic()-received > (0.25 if sample else 4):
                    stop(tr("No W9 signal. Gamepad stopped.","Sem sinal do firmware do volante. Comando desativado."))
        except (OSError,ValueError) as exc:
            stop(tr("Connection failed. ","Falha de ligação. ")+str(exc)[:52])
        finally:
            root.after(8,tick)

    connect=ttk.Button(frame,text=tr("Connect","Ligar"),command=start)
    connect.grid(row=2,column=1)
    enable=ttk.Button(frame,text=tr("Start vJoy","Ativar vJoy"),command=toggle)
    enable.grid(row=2,column=2)
    zero=ttk.Button(frame,text=tr("Center","Centrar"),command=lambda:mark('zero'))
    zero.grid(row=10,column=0,sticky='w')
    rest=ttk.Button(frame,text=tr("Set rest","Marcar repouso"),command=lambda:mark('rest'))
    rest.grid(row=10,column=1)
    full=ttk.Button(frame,text=tr("Save pedals","Guardar pedais"),command=lambda:mark('down'))
    full.grid(row=10,column=2)
    def quit_app():
        stop()
        root.destroy()
    root.protocol('WM_DELETE_WINDOW',quit_app)
    stop(tr("Center the wheel before connecting. W9 firmware required.","Centra o volante antes de ligar. Apenas para o UNO com firmware W9."))
    tick()
    root.mainloop()


if __name__ == '__main__':
    run()
