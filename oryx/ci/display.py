"""Run only in a disposable Android emulator. The fixture is a blank Android activity."""
from smoke import adb,shell,shot,click,coords,out,check_activity
import os, pathlib, subprocess as sp, re, time

pkg="dev.oryx.map.v21"
sample="dev.oryx.sample"
d=pathlib.Path("testing").resolve()
def fixture():
    home=pathlib.Path(os.environ['ANDROID_HOME'])
    bin=home/"build-tools"/"35.0.0"
    manifest=d/"AndroidManifest.xml"
    manifest.write_text('''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.oryx.sample">
    <uses-sdk android:minSdkVersion="34" android:targetSdkVersion="35"/>
    <application android:label="Arena CI" android:hasCode="false" android:resizeableActivity="true" android:appCategory="game">
      <activity android:name="android.app.Activity" android:exported="true">
        <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
      </activity>
    </application></manifest>''')
    sp.check_call([bin/"aapt2","link","--manifest",manifest,"-I",home/"platforms/android-35/android.jar","-o",d/"test.apk"])
    sp.check_call(["keytool","-genkeypair","-keystore",d/"test.jks","-alias","test","-keyalg","RSA","-storepass","android","-keypass","android","-dname","CN=Disposable CI"])
    sp.check_call([bin/"apksigner","sign","--ks",d/"test.jks","--ks-pass","pass:android",d/"test.apk"])
    print(adb("install","--no-incremental",d/"test.apk"))
def start(app,screen):
    component=app+("/dev.oryx.map.MainActivity" if app==pkg else "/android.app.Activity")
    options=["--display",str(screen)] if screen else []
    result=sp.run(["adb","shell","am","start","-W",*options,"-n",component],stdout=sp.PIPE,stderr=sp.STDOUT,timeout=45)
    print(result.stdout.decode(),flush=True)
    result.check_returncode()
def panels():
    data=shell("dumpsys","window","windows")
    return [int(s) for s in re.findall(r'Window #\d+ Window\{[^\n]*oryX - Painel[^\n]*\n[^\n]*?mDisplayId=(\d+)',data)]
def verify(screen):
    for _ in range(18):
        if panels()==[screen]:break
        time.sleep(.6)
    time.sleep(.8)
    shot('monitor-'+str(screen))
    print("Painéis:",panels(), "esperado:",screen)
    assert panels()==[screen]
def main():
    time.sleep(5)
    fixture()
    shell("settings","put","secure","immersive_mode_confirmations","confirmed")
    print(adb("install","-g",d/"shizuku.apk"))
    print(adb("install",d/"oryx-0.2.7-beta.apk"))
    shell("monkey","-p","moe.shizuku.privileged.api","1")
    time.sleep(3)
    shell("pm","grant",pkg,"moe.shizuku.manager.permission.API_V23")
    print(shell("sh","/sdcard/Android/data/moe.shizuku.privileged.api/start.sh"))
    time.sleep(3)
    shell("settings","put","secure","enabled_accessibility_services",pkg+"/dev.oryx.map.MapperService")
    shell("settings","put","secure","accessibility_enabled","1")
    start(pkg,0)
    time.sleep(3)
    shot("home")
    click("Samsung DeX")
    click("Meus jogos")
    click("+ Adicionar jogo")
    click("Arena CI\n"+sample)
    shot("selected")
    click("Abrir jogo")
    click("Usar janela aberta")
    time.sleep(3)
    shot("waiting")
    shell("settings","put","global","overlay_display_devices","1280x720/160")
    time.sleep(4)
    displays=shell("cmd","display","get-displays")
    print(displays[:1800])
    display=int(next(i for i in re.findall(r'Display id (\d+)',displays) if int(i)>0))
    # Deliberately exceed the old 20-second timeout on an unselected screen.
    time.sleep(15)
    assert not panels()
    start(sample,display)
    time.sleep(2)
    shell("input","-d",display,"tap",640,420)
    verify(display)
    print("OK: monitor externo, início no celular, espera acima de 20s")
    shell("am","force-stop",sample)
    time.sleep(3)
    assert not panels()
    start(sample,0)
    verify(0)
    print("OK: painel transferido para o celular")
try:
    main()
finally:
    shot("end")
    print(shell("logcat","-d","-s","oryX:D","AndroidRuntime:E")[-1800:])
    (out/"apps.log").write_text(shell("logcat","-d","-t","600","-s","oryX:D","ActivityTaskManager:I","AndroidRuntime:E","WindowManager:I","Shizuku:D"))
    windows=shell("dumpsys","window","windows")
    (out/"windows.txt").write_text(windows)
    (out/"accessibility.txt").write_text(shell("dumpsys","accessibility"))
    print([l.strip() for l in windows.splitlines() if "Painel" in l or "mDisplayId=" in l][:18])
    shell("settings","delete","global","overlay_display_devices")
