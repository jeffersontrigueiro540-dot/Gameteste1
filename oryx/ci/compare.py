"""Same disposable AVD, equal HID workload, two orders. No installed game."""
from pathlib import Path
import time
import smoke as t

def run(pkg,tag):
    t.out=Path("testing/results")/tag
    t.out.mkdir(exist_ok=True,parents=True)
    t.shell("am","start","-W","-n",pkg+"/dev.oryx.map.MainActivity")
    time.sleep(1.5)
    t.shell("settings","put","secure","enabled_accessibility_services",pkg+"/dev.oryx.map.MapperService")
    t.shell("settings","put","secure","accessibility_enabled","1")
    time.sleep(3)
    try:
        t.click("Testar")
        t.click("Teste completo")
        time.sleep(4)
        t.shot("05-full")
        t.check_activity("BoardActivity")
        t.controls(False)
        time.sleep(1)
        t.shell("input","keyevent","KEYCODE_BACK")
        time.sleep(2)
        t.check_activity("MainActivity")
        t.click("Latência")
        t.shot("12-stats")
        t.shell("uiautomator","dump","/sdcard/perf.xml")
        root=t.ET.fromstring(t.shell("cat","/sdcard/perf.xml"))
        print("PERF",tag,[n.get("text") for n in root.iter() if "P95" in n.get("text","")][:4],flush=True)
    finally:
        t.shot("end")
        t.shell("settings","delete","secure","enabled_accessibility_services")
        t.shell("am","force-stop",pkg)
        time.sleep(1.5)

old="dev.oryx.map"
new="dev.oryx.map.v21"
t.shell("settings","put","secure","immersive_mode_confirmations","confirmed")
time.sleep(7)
print(t.adb("install","-g","testing/shizuku.apk"))
print(t.adb("install","previous/oryx-0.1.0-beta.apk"))
print(t.adb("install","testing/oryx-0.2.5-beta.apk"))
t.shell("monkey","-p","moe.shizuku.privileged.api","1")
time.sleep(3)
for pkg in (old,new):
    t.shell("pm","grant",pkg,"moe.shizuku.manager.permission.API_V23")
print(t.shell("sh","/sdcard/Android/data/moe.shizuku.privileged.api/start.sh"))
time.sleep(3)
failures=[]
for tag,pkg in [("1-old",old),("2-new",new),("3-new",new),("4-old",old)]:
    try:
        run(pkg,tag)
    except Exception as error:
        print("Rodada incompleta",tag,repr(error),flush=True)
        failures.append(tag)
assert not failures, failures
