"""Exercise real HTML clicks and concurrent manual virtual controls in a local WebView."""
from smoke import adb,shell,shot,click,coords,out
import os,pathlib,subprocess as sp,json,time,zipfile,re
pkg="dev.oryx.map.v21"
sample="dev.oryx.webprobe"
d=pathlib.Path("testing").resolve()

def fixture():
    home=pathlib.Path(os.environ['ANDROID_HOME'])
    folder=home/"build-tools"/"35.0.0"
    jar=home/"platforms/android-35/android.jar"
    manifest=d/"AndroidManifest.xml"
    manifest.write_text('''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.oryx.webprobe">
    <uses-sdk android:minSdkVersion="34" android:targetSdkVersion="35"/>
    <application android:theme="@android:style/Theme.Material.NoActionBar" android:label="Arena Web" android:appCategory="game">
      <activity android:name=".WebProbe" android:screenOrientation="landscape" android:exported="true">
        <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
      </activity>
    </application></manifest>''')
    sp.check_call([folder/"aapt2","link","--manifest",manifest,"-I",jar,"-o",d/"test.apk"])
    sp.check_call(["javac","--release","8","-cp",jar,"-d",d,"oryx/ci/WebProbe.java"])
    sp.check_call([folder/"d8","--min-api","34","--output",d,"--lib",jar,*list(d.rglob("*.class"))])
    with zipfile.ZipFile(d/"test.apk","a") as z:z.write(d/"classes.dex","classes.dex",compress_type=zipfile.ZIP_DEFLATED)
    sp.check_call(["keytool","-genkeypair","-keystore",d/"test.jks","-alias","test","-keyalg","RSA","-storepass","android","-keypass","android","-dname","CN=Disposable CI"])
    sp.check_call([folder/"apksigner","sign","--ks",d/"test.jks","--ks-pass","pass:android",d/"test.apk"])
    print(adb("install","--no-incremental",d/"test.apk"))

def main():
    fixture()
    shell("settings","put","secure","immersive_mode_confirmations","confirmed")
    print(adb("install","-g",d/"shizuku.apk"))
    print(adb("install",d/"oryx-0.2.7-beta.apk"))
    shell("monkey","-p","moe.shizuku.privileged.api","1")
    time.sleep(4)
    shell("pm","grant",pkg,"moe.shizuku.manager.permission.API_V23")
    print(shell("sh","/sdcard/Android/data/moe.shizuku.privileged.api/start.sh"))
    time.sleep(3)
    shell("settings","put","secure","enabled_accessibility_services",pkg+"/dev.oryx.map.MapperService")
    shell("settings","put","secure","accessibility_enabled","1")
    shell("am","start","-W","-n",pkg+"/dev.oryx.map.MainActivity")
    time.sleep(3)
    click("Meus jogos")
    click("+ Adicionar jogo")
    click("Arena Web "+sample)
    click("MOBA ▾")
    shot("01-modes")
    click("Controle Xbox · xCloud")
    shot("02-xbox")
    click("Mouse")
    shot("03-cursor")
    click("Seta")
    click("Branco")
    shot("04-style")
    shell("input","keyevent","KEYCODE_BACK")
    time.sleep(1.5)
    click("Abrir jogo")
    click("Abrir e manter pausado")
    time.sleep(7)
    shot("05-web")
    inputs()
def inputs():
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
        def tapKey(k):
            key(k);time.sleep(.10);key(0);time.sleep(.75)
        tapKey(66)
        shot("06-editor")
        tapKey(66)
        tapKey(65)
        time.sleep(1.5)
        assert "Pointer Capture: Enabled" in shell("dumpsys","input")
        mouse(1);time.sleep(.14);mouse(0)
        time.sleep(.40)
        mouse(2);time.sleep(.14);mouse(0)
        time.sleep(.40)
        mouse(1);time.sleep(.010);mouse(0);time.sleep(.6)
        tapKey(29) # Z
        tapKey(25) # V
        tapKey(44) # Space
        key(26);time.sleep(.3)
        mouse(2);time.sleep(.18)
        mouse(3);time.sleep(.18)
        shot("07-held")
        mouse(3,9,5);time.sleep(.16)
        mouse(2);time.sleep(.2)
        mouse(0);key(0);time.sleep(.6)
        tapKey(67) # F10
        shot("08-free")
        mouse(0,18,2);time.sleep(.25)
        mouse(1);time.sleep(.12);mouse(0)
        shot("09-click")
        tapKey(67)
        mouse(1);time.sleep(.15);mouse(0)
        time.sleep(.6)
        tapKey(65)
        logs=shell("logcat","-d","-s","ClickProbe:I")
        print(logs[-4000:])
        for t,n in (("RT",5),("LT",3),("A",1),("left",1),("right",1),("menu",1)):
            assert logs.count("pointerdown "+t+" touch")==n,(t,"down")
            assert logs.count("pointerup "+t+" touch")==n,(t,"up")
        assert "pointercancel" not in logs
        assert logs.count("click menu")==1
        print("OK: WebView received clicks, RT+LT, movement, look, short tap, Z, V, A and F10")
    finally:
        p.stdin.close()
        p.wait(timeout=15)
try:
    main()
finally:
    shot("end")
    print(shell("logcat","-d","-s","oryX:D","ClickProbe:I","AndroidRuntime:E")[-3600:])
    (out/"dump.log").write_text(shell("logcat","-d","-t","500"))
    (out/"windows.txt").write_text(shell("dumpsys","window","windows"))
