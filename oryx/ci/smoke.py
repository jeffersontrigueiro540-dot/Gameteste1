"""Exercise the delivered APK on a disposable GitHub Actions AVD only."""
import subprocess as sp
import time, re, json, os, pathlib
from xml.etree import ElementTree as ET
if os.environ.get("GITHUB_ACTIONS") != "true":
    raise SystemExit("Exclusivo para o emulador de CI.")
out=pathlib.Path("testing/results")
out.mkdir(exist_ok=True,parents=True)
def adb(*a):
    return sp.check_output(["adb",*map(str,a)],timeout=45)
def shell(*a):
    return adb("shell",*a).decode(errors="replace").strip()
assert shell("getprop","ro.kernel.qemu")=="1" or shell("getprop","ro.boot.qemu")=="1"
def shot(name):
    time.sleep(.7)
    (out/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
def lit():
    # Count the test canvas's active-contact colour separately in each half.
    import struct
    raw=adb("exec-out","screencap")
    w,h,fmt=struct.unpack("<III",raw[:12])
    assert fmt in (1,2) and w>h
    data=raw[-4*w*h:]
    # Display composition may shade the layer when another window has focus.
    # Accept the active colour at full brightness and the 88% shade seen on API 35.
    markers=(bytes.fromhex("6be8b5ff"),bytes.fromhex("5ecc9fff"))
    return tuple(sum(data[4*(y*w+a):4*(y*w+b)].count(marker) for y in range(h) for marker in markers)>1600
                 for a,b in [(0,w//2),(w//2,w)])
def coords(label):
    for retry in range(6):
        shell("uiautomator","dump","/sdcard/w.xml")
        xml=shell("cat","/sdcard/w.xml")
        root=ET.fromstring(xml)
        texts=[n.get("text","") for n in root.iter()]
        if "Viewing full screen" in texts and "Got it" in texts:
            n=next(item for item in root.iter() if item.get("text")=="Got it")
            l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
            shell("input","tap",(l+r)//2,(t+b)//2)
            time.sleep(1)
            continue
        if "Pixel Launcher isn't responding" in texts and "Close app" in texts:
            n=next(item for item in root.iter() if item.get("text")=="Close app")
            l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
            shell("input","tap",(l+r)//2,(t+b)//2)
            time.sleep(1)
            continue
        for n in root.iter():
            if n.get("text","").split()==label.split():
                l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
                return ((l+r)//2,(t+b)//2)
        if label in {"Criar perfil FPS","Latência","Refazer","Vincular e aguardar","Abrir e manter pausado"} and retry in (1,3):
            shell("input","swipe",500,1700,500,800,350)
        time.sleep(1)
    print([n.get("text") for n in root.iter() if n.get("text")])
    raise AssertionError("Não encontrado "+label)
def click(label):
    p=coords(label)
    time.sleep(.5)
    shell("input","tap",*p)
    time.sleep(1.4)
def check_activity(s):
    line=[x for x in shell("dumpsys","activity","activities").splitlines() if "topResumedActivity" in x or "mResumedActivity" in x]
    print(line)
    assert any(s in x for x in line)
def controls(remapped=True):
    # Standard boot keyboard and 3-button mouse, presented to an empty AVD only.
    devices=[
        "05 01 09 06 a1 01 05 07 19 e0 29 e7 15 00 25 01 75 01 95 08 81 02 95 01 75 08 81 01 95 06 75 08 15 00 25 65 05 07 19 00 29 65 81 00 c0",
        "05 01 09 02 a1 01 09 01 a1 00 05 09 19 01 29 03 15 00 25 01 95 03 75 01 81 02 95 01 75 05 81 01 05 01 09 30 09 31 15 81 25 7f 75 08 95 02 81 06 c0 c0"
    ]
    p=sp.Popen(["adb","shell","hid","-"],stdin=sp.PIPE)
    def report(i,cmd,**kw):
        p.stdin.write((json.dumps(dict(id=i,command=cmd,**kw))+"\n").encode())
        p.stdin.flush()
    def key(code):
        report(1,"report",report=[0,0,code,0,0,0,0,0])
    def mouse(code,x=0,y=0):
        report(2,"report",report=[code,x,y])
    try:
        for i,d in enumerate(devices,1):
            report(i,"register",name="Test device "+str(i),vid=4217,pid=1500+i,bus="usb",descriptor=list(bytes.fromhex(d)))
        time.sleep(2)
        key(65)  # F8
        time.sleep(.14)
        key(0)
        time.sleep(1.5)
        shot("06-activated")
        state=shell("dumpsys","input")
        print("POINTER:",[l.strip()[:200] for l in state.splitlines() if "Pointer Capture" in l or "PointerCapture" in l][:10])
        if remapped:
            key(26)
            time.sleep(.3)
            shell("am","start","-W","-a","android.settings.SETTINGS")
            key(0)
            time.sleep(2)
            assert "Pointer Capture: Enabled" not in shell("dumpsys","input")
            shot("06b-other")
            shell("input","keyevent","KEYCODE_BACK")
            time.sleep(3)
            check_activity("BoardActivity")
            shot("06c-return")
            assert lit()==(False,False)
            assert "Pointer Capture: Enabled" not in shell("dumpsys","input")
            key(65)
            time.sleep(.15)
            key(0)
            time.sleep(2)
            assert "Pointer Capture: Enabled" in shell("dumpsys","input")
            print("OK: troca de app, retorno pausado e recaptura com F8")
        key(26)  # W
        time.sleep(.15)
        mouse(0,45,40)
        mouse(1,60,10)
        for _ in range(8):
            mouse(1,3,3)
            time.sleep(.035)
        shot("07-simultaneous")
        both=lit()
        mouse(0)
        shot("08-walk")
        walking=lit()
        key(0)
        shot("09-released")
        released=lit()
        print("Contatos ativos (movimento, mira)",both,walking,released)
        # Repeat mixed, manual input samples in our own test view. No game on this AVD.
        for n in range(60):
            key([26,7,22,4][n%4])
            time.sleep(.018)
            mask=1 if n%3 else 2
            mouse(mask)
            for x,y in ((4,2),(2,4),(252,254),(254,252)):
                time.sleep(.013)
                mouse(mask,x,y)
            mouse(0)
            time.sleep(.012)
            key(0)
            time.sleep(.016)
        shot("10-samples")
        assert both==(True,True) and walking==(True,False) and released==(False,False) and lit()==(False,False)
        key(21 if remapped else 20)  # R in editor test, otherwise Q
        time.sleep(.15)
        mouse(0,225,35)
        shot("10b-accessory")
        assert lit()==(False,True)
        key(0)
        time.sleep(.4)
        assert lit()==(False,False)
        key(65)
        time.sleep(.08)
        key(0)
        shot("11-paused")
        if remapped:
            key(66)  # F9 over the simulated target
            time.sleep(.14)
            key(0)
            shot("11b-f9")
            key(66)
            time.sleep(.14)
            key(0)
            shot("11c-return")
    finally:
        p.stdin.close()
        p.wait(timeout=12)

def main():
    try:
        # Allow the launcher and package manager to settle before rotating.
        shell("settings","put","secure","immersive_mode_confirmations","confirmed")
        time.sleep(6)
        print(adb("install","-g","testing/shizuku.apk"))
        print(adb("install","testing/oryx-0.2.7-beta.apk"))
        shell("am","start","-W","-n","dev.oryx.map.v21/dev.oryx.map.MainActivity")
        time.sleep(1.4)
        check_activity("MainActivity")
        shot("01-home")
        click("Editar posições")
        check_activity("BoardActivity")
        coords("Salvar")
        shot("02-editor")
        shell("input","swipe",355,750,460,710,350)
        click("Salvar")
        shot("02-saved")
        check_activity("MainActivity")
        # The remap smoke test is independent of the full-touch test.
        click("Teclas e mouse")
        click("Q")
        shell("input","keyevent","KEYCODE_R")
        time.sleep(.8)
        coords("R")
        shot("02-binding")
        shell("input","keyevent","KEYCODE_BACK")
        time.sleep(1)
        click("Testar")
        shot("03-options")
        point=coords("Teste completo")
        click("Teste local")
        check_activity("BoardActivity")
        shell("input","keyevent","KEYCODE_W")
        shot("04-local")
        click("Voltar")
        check_activity("MainActivity")
        print("OK: início, editor, botão Salvar e teste local.")
        shell("monkey","-p","moe.shizuku.privileged.api","1")
        time.sleep(3)
        shell("pm","grant","dev.oryx.map.v21","moe.shizuku.manager.permission.API_V23")
        print(shell("sh","/sdcard/Android/data/moe.shizuku.privileged.api/start.sh"))
        time.sleep(3)
        shell("am","force-stop","dev.oryx.map.v21")
        shell("am","start","-W","-n","dev.oryx.map.v21/dev.oryx.map.MainActivity")
        time.sleep(1.4)
        test=coords("Testar")
        shell("settings","put","secure","enabled_accessibility_services","dev.oryx.map.v21/dev.oryx.map.MapperService")
        shell("settings","put","secure","accessibility_enabled","1")
        time.sleep(3)
        print(shell("dumpsys","package","dev.oryx.map.v21").split("runtime permissions:")[-1][:300])
        shot("05-permissions")
        shell("input","tap",*test)
        time.sleep(1)
        shell("input","tap",*point)
        time.sleep(5)
        shot("05-full")
        accessibility=shell("dumpsys","accessibility")[:2400]
        print("Accessibility data",accessibility)
        assert "eventTypes=, notificationTimeout" not in accessibility, "Painel inativo antes das entradas"
        check_activity("BoardActivity")
        controls()
        check_activity("BoardActivity")
        shell("input","keyevent","KEYCODE_BACK")
        time.sleep(2)
        check_activity("MainActivity")
        click("Latência")
        shot("12-stats")
        shell("input","keyevent","KEYCODE_BACK")
        time.sleep(1)
        click("Samsung DeX")
        shot("13-dex-profile")
        click("Teclas e mouse")
        coords("Q")
        shot("14-dex-bindings")
        print("OK: perfil DeX independente, posições, teclado e mouse.")
        shell("input","keyevent","KEYCODE_BACK")
        time.sleep(1)
        click("Editar posições")
        click("+ Botão")
        click("Novo botão")
        shot("15-control")
        click("OK")
        click("Desfazer")
        click("Refazer")
        click("Salvar")
        check_activity("MainActivity")
        shot("16-saved")
        click("Configurações")
        shot("17-settings")
        click("Criar perfil FPS")
        shot("18-fps")
        click("Mouse")
        shot("19-mouse")
        shell("input","keyevent","KEYCODE_BACK")
        time.sleep(1)
        click("Meus jogos")
        shot("20-games")
        coords("Google Chrome · usar aba aberta")
        if "package:" in shell("pm","path","com.android.chrome"):
            click("Google Chrome · usar aba aberta")
            click("Vincular e aguardar")
            time.sleep(2)
            shot("20b-waiting")
            print(shell("am","start","-W","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p","com.android.chrome"))
            time.sleep(6)
            shot("21-chrome")
            print(shell("logcat","-d","-s","oryX:D")[-1300:])
            print(shell("dumpsys","accessibility")[:2100])
            # UIAutomator disconnects accessibility services while dumping. Check live overlay directly.
            windows=shell("dumpsys","window","windows")
            print([row for row in windows.splitlines() if "dev.oryx.map.v21" in row][:10])
            assert "oryX - Painel" in windows
            print("OK: painel pausado no Chrome")
        else:
            print("Chrome ausente no emulador. Atalho verificado.")
    finally:
        shot("end")
        logs=shell("logcat","-d","-t","1600")
        lines=[s for s in logs.splitlines() if any(c in s for c in ["oryx","Shizuku","AndroidRuntime","FATAL EXCEPTION","InputDispatcher","AccessibilityService","Injecting"])]
        (out/"avd.log").write_text("\n".join(lines))
        print("\n".join(lines[-40:]))


if __name__=="__main__":
    main()
