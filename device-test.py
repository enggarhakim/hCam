"""Records on an emulator, interrupts it in several ways and checks every video with ffmpeg."""
import json, os, re, subprocess, time

APP, DIR = 'id.nggr.hcam', '/sdcard/Movies/hCam'
os.makedirs('hasil', exist_ok=True)
log = open('hasil/log.txt', 'w')


def say(text):
    print(text, flush=True)
    log.write(text + '\n')
    log.flush()


def adb(*args, wait=60):
    r = subprocess.run(['adb', *args], capture_output=True, text=True, timeout=wait)
    return (r.stdout + r.stderr).strip()


def sh(command, wait=60):
    return adb('shell', command, wait=wait)


def screen():
    for _ in range(15):
        reply = sh('uiautomator dump /data/local/tmp/ui.xml')
        xml = sh('cat /data/local/tmp/ui.xml; rm -f /data/local/tmp/ui.xml')
        if '<node' in xml:
            return xml
        time.sleep(1)
    say(f'Layar tidak terbaca: {reply[-500:]}')
    return ''


def tap(text):
    a, b, c, d = next(box for label, box in layout if label.startswith(text))
    sh(f'input tap {(a + c) // 2} {(b + d) // 2}')


def app():
    sh('input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard')
    sh(f'am start -W -n {APP}/id.enggar.hcam.Main')
    time.sleep(2)


def files():
    return set(sh(f'ls {DIR} 2>/dev/null').split())


def start():
    before = files()
    app()
    tap('Mulai merekam')
    for _ in range(30):
        time.sleep(1)
        new = files() - before
        if new and '● Merekam' in sh('dumpsys notification --noredact | grep -a zxcvasdf'):
            return new.pop(), time.time()
    adb('exec-out', 'true')
    say(sh('logcat -d -t 300')[-6000:])
    raise SystemExit('Rekaman tidak mulai')


def check(name, local, least, whole):
    adb('pull', f'{DIR}/{name}', f'hasil/{local}', wait=300)
    path = f'hasil/{local}'
    info = json.loads(subprocess.run(
        ['ffprobe', '-v', 'error', '-show_streams', '-show_packets', '-of', 'json', path],
        capture_output=True, text=True).stdout)
    errors = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-fps_mode', 'passthrough',
                             '-enc_time_base', '-1', '-f', 'null', '-'],
                            capture_output=True, text=True).stderr.strip()
    ends, frames, gap, rising = [], 0, 0, True
    for s in info.get('streams', []):
        t = [float(p['pts_time']) for p in info['packets'] if p['stream_index'] == s['index']]
        ends.append(t[-1])
        rising &= all(b > a for a, b in zip(t, t[1:]))
        if s['codec_type'] == 'video':
            frames, gap = len(t), max(b - a for a, b in zip(t, t[1:]))
    complete = open(path, 'rb').read(40)[36:40] == b'mdat'
    ok = len(ends) == 2 and min(ends) >= least and rising and (not whole or complete and not errors)
    say(f'{"LULUS" if ok else "GAGAL"} {local}: video/suara sampai {ends} dtk, minimal {least:.0f}, '
        f'{frames} frame, jeda terpanjang {gap:.2f} dtk, indeks lengkap: {complete} {errors[:300]}')
    os.remove(path)
    return ok


def ready():
    adb('wait-for-device', wait=300)
    while sh('getprop sys.boot_completed') != '1':
        time.sleep(2)
    adb('root')
    time.sleep(3)
    adb('wait-for-device')
    for _ in range(60):
        if 'Movies' in sh('ls /sdcard/'):
            break
        time.sleep(2)
    time.sleep(10)


good = True
ready()
say('Android ' + sh('getprop ro.build.version.release'))
say(adb('install', '-r', 'hcam.apk', wait=200))
for p in ('CAMERA', 'RECORD_AUDIO', 'POST_NOTIFICATIONS'):
    sh(f'pm grant {APP} android.permission.{p}')
app()
subprocess.run('adb exec-out screencap -p > hasil/dialog.png', shell=True)
sh(f'dumpsys deviceidle whitelist +{APP}')
app()
subprocess.run('adb exec-out screencap -p > hasil/layar.png', shell=True)
# The running clock can keep uiautomator from reading the screen, so read the fixed layout once.
layout = [(t, tuple(map(int, box))) for t, *box in re.findall(
    r' text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())]
say(f'Layar {sh("wm size")}: {layout}')
if not layout:
    # Same screen size and layout on every test device, measured on Android 14.
    layout = [('Mulai merekam', (0, 188, 320, 242)), ('Rekam suara', (0, 324, 320, 351))]
    say('Memakai posisi tombol dari Android 14')
tap('Rekam suara')

say('1. Pindah aplikasi, layar mati dan hemat daya, lebih dari 6 menit')
name, t0 = start()
subprocess.run('adb exec-out screencap -p > hasil/merekam.png', shell=True)
sh('input keyevent KEYCODE_HOME; am start -a android.settings.SETTINGS')
time.sleep(20)
sh('input keyevent KEYCODE_SLEEP; dumpsys battery unplug; settings put global low_power 1')
say(sh('dumpsys deviceidle force-idle'))
while time.time() - t0 < 375:
    time.sleep(5)
sh('dumpsys deviceidle unforce; settings put global low_power 0; dumpsys battery reset')
app()
length = time.time() - t0
tap('Mulai merekam')  # The same button stops.
time.sleep(5)
good &= check(name, '1-panjang.mp4', length - 3, True)

say('2. Aplikasi kamera lain dibuka saat merekam')
name, t0 = start()
time.sleep(10)
sh('am start -a android.media.action.STILL_IMAGE_CAMERA')
time.sleep(15)
say('   ' + ' '.join(re.findall(r'(?:Menunggu kamera|● Merekam)', sh('dumpsys notification --noredact | grep -a zxcvasdf'))[:1]))
sh('input keyevent KEYCODE_HOME')
time.sleep(20)
app()
length = time.time() - t0
tap('Mulai merekam')  # The same button stops.
time.sleep(4)
good &= check(name, '2-kamera-lain.mp4', length - 4, True)

say('3. Proses dimatikan paksa')
name, t0 = start()
sh('input keyevent KEYCODE_HOME')
time.sleep(40)
length = time.time() - t0
sh(f'kill -9 $(pidof {APP})')
time.sleep(2)
good &= check(name, '3-langsung.mp4', length - 4, False)
app()
time.sleep(4)
good &= check(name, '3-dipulihkan.mp4', length - 4, True)

say('4. Paksa berhenti dari pengaturan')
name, t0 = start()
time.sleep(20)
length = time.time() - t0
sh(f'am force-stop {APP}')
time.sleep(2)
good &= check(name, '4-langsung.mp4', length - 4, False)
app()
time.sleep(4)
good &= check(name, '4-dipulihkan.mp4', length - 4, True)

say('5. Daya terputus mendadak')
name, t0 = start()
sh('input keyevent KEYCODE_HOME')
time.sleep(40)
length = time.time() - t0
try:
    sh('echo 1 > /proc/sys/kernel/sysrq; echo b > /proc/sysrq-trigger', wait=15)
except subprocess.TimeoutExpired:
    pass
time.sleep(20)
ready()
good &= check(name, '5-langsung.mp4', length - 6, False)
app()
time.sleep(4)
good &= check(name, '5-dipulihkan.mp4', length - 6, True)
subprocess.run('adb exec-out screencap -p > hasil/pulih.png', shell=True)
say('SEMUA LULUS' if good else 'ADA YANG GAGAL')
raise SystemExit(0 if good else 1)
