"""Records with one lens on an emulator, disturbs the camera and reports where the picture stops.

python3 camera-test.py depan|belakang [menit]
"""
import json, os, re, subprocess, sys, time

APP, DIR = 'id.nggr.hcam', '/sdcard/Movies/hCam'
LENS = sys.argv[1].capitalize()
MINUTES = float(sys.argv[2]) if len(sys.argv) > 2 else 9
os.makedirs('hasil', exist_ok=True)
log = open('hasil/log.txt', 'w')


def say(text):
    print(text, flush=True)
    log.write(text + '\n')
    log.flush()


def adb(*args, wait=90):
    try:
        r = subprocess.run(['adb', *args], capture_output=True, text=True, errors='replace', timeout=wait)
        return (r.stdout + r.stderr).strip()
    except subprocess.TimeoutExpired:
        return 'TIMEOUT'


def sh(command, wait=90):
    return adb('shell', command, wait=wait)


def boxes():
    for _ in range(15):
        sh('uiautomator dump /data/local/tmp/ui.xml')
        xml = sh('cat /data/local/tmp/ui.xml; rm -f /data/local/tmp/ui.xml')
        found = re.findall(r' text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
        if any(t == 'Mulai merekam' for t, *_ in found):
            return {t: tuple(map(int, b)) for t, *b in found}
        time.sleep(1)
    raise SystemExit('Layar tidak terbaca')


def tap(box):
    a, b, c, d = box
    sh(f'input tap {(a + c) // 2} {(b + d) // 2}')


def app():
    sh('input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard')
    sh(f'am start -W -n {APP}/id.enggar.hcam.Main')
    time.sleep(2)


def state():
    m = re.findall(r'(● Merekam[^)\n]*|Menunggu kamera[^)\n]*)', sh('dumpsys notification --noredact'))
    return m[0] if m else 'tidak ada notifikasi rekaman'


def files():
    return set(sh(f'ls {DIR} 2>/dev/null').split())


def start():
    before = files()
    app()
    tap(button)
    for _ in range(30):
        time.sleep(1)
        new = files() - before
        now = state()
        if new and 'Merekam' in now:
            say('   ' + now)
            if LENS not in now:
                raise SystemExit('Lensa salah')
            return new.pop(), time.time()
    say(sh('logcat -d -t 300')[-6000:])
    raise SystemExit('Rekaman tidak mulai')


def stop():
    app()
    tap(button)
    time.sleep(6)


def check(name, length, faults=()):
    """faults: (label, seconds into the recording when the disturbance was over)"""
    path = 'hasil/' + name
    adb('pull', f'{DIR}/{name}', path, wait=300)
    out = subprocess.run(['ffprobe', '-v', 'error', '-show_streams', '-show_packets', '-of', 'json', path],
                         capture_output=True, text=True).stdout
    info, ok = json.loads(out or '{}'), True
    video = [float(p['pts_time']) for p in info.get('packets', []) if p['codec_type'] == 'video']
    os.remove(path)
    if not video:
        say('GAGAL tidak ada gambar')
        return False
    holes = [(round(a, 1), round(b - a, 1)) for a, b in zip(video, video[1:]) if b - a > 1]
    ok = video[-1] > length - 12
    say(f'{"LULUS" if ok else "GAGAL"} gambar sampai {video[-1]:.0f} dari {length:.0f} dtk, {len(video)} frame, '
        f'jeda lebih dari 1 dtk (mulai, lama): {holes}')
    for label, over in faults:
        after = [t for t in video if over + 5 < t < over + 25]
        good = len(after) > 20
        ok &= good
        say(f'{"LULUS" if good else "GAGAL"} {label}: {len(after)} frame pada 5-25 dtk sesudahnya')
    return ok


def pid(pattern):
    found = re.findall(rf'^\S+\s+(\d+).*{pattern}', sh('ps -A'), re.M)
    say(f'   proses {pattern}: {found}')
    return ' '.join(found)


adb('wait-for-device', wait=300)
while sh('getprop sys.boot_completed') != '1':
    time.sleep(2)
adb('root')
time.sleep(3)
adb('wait-for-device')
while 'Movies' not in sh('ls /sdcard/'):
    time.sleep(2)
time.sleep(10)
say(f'Android {sh("getprop ro.build.version.release")}, kamera {LENS}')
say(adb('install', '-r', 'hcam.apk', wait=200))
for p in ('CAMERA', 'RECORD_AUDIO', 'POST_NOTIFICATIONS'):
    sh(f'pm grant {APP} android.permission.{p}')
sh('pm grant com.android.camera2 android.permission.CAMERA')
sh(f'dumpsys deviceidle whitelist +{APP}')
app()
layout = boxes()
button = layout['Mulai merekam']
tap(layout.get('Tanpa suara') or layout['Rekam suara'])  # The second label is from 1.0.1.
if LENS == 'Depan':
    tap(layout['Kamera belakang'])
good = True

say(f'1. Rekam {MINUTES:g} menit, layar dikunci dan dibuka berkala')
name, t0 = start()
while time.time() - t0 < MINUTES * 60:
    sh('input keyevent KEYCODE_SLEEP')
    time.sleep(40)
    sh('input keyevent KEYCODE_WAKEUP')
    time.sleep(5)
length = time.time() - t0
stop()
good &= check(name, length)

say('2. Kamera diganggu')
name, t0 = start()
faults = []


def fault(label, begin, hold, finish):
    time.sleep(12)
    begin()
    time.sleep(hold)
    say(f'   {time.time() - t0:.0f} dtk, saat {label}: {state()}')
    finish()
    over = time.time() - t0
    time.sleep(26)
    say(f'   {time.time() - t0:.0f} dtk, sesudahnya: {state()}')
    faults.append((label, over))


def nothing():
    pass


fault('aplikasi kamera lain dibuka',
      lambda: sh('am start -a android.media.action.STILL_IMAGE_CAMERA --ei android.intent.extras.CAMERA_FACING '
                 + ('1' if LENS == 'Depan' else '0')),
      10, lambda: sh('am force-stop com.android.camera2; input keyevent KEYCODE_HOME'))
fault('sistem menutup akses kamera sebentar',
      lambda: sh(f'cmd media.camera set-uid-state {APP} idle'), 6,
      lambda: sh(f'cmd media.camera reset-uid-state {APP}'))
fault('layanan kamera mati', lambda: sh('kill -9 ' + pid('cameraserver')), 1, nothing)
fault('driver kamera mati', lambda: sh('kill -9 ' + pid('camera.provider')), 1, nothing)
fault('driver kamera membeku 12 detik', lambda: sh('kill -STOP ' + pid('camera.provider')), 12,
      lambda: sh('kill -CONT ' + pid('camera.provider')))
length = time.time() - t0
stop()
good &= check(name, length, faults)
app()
say(sh(f'cat /data/data/{APP}/shared_prefs/session.xml'))
subprocess.run('adb exec-out screencap -p > hasil/layar.png', shell=True)
open('hasil/logcat.txt', 'w').write(sh('logcat -d -b crash,main,system | grep -aiE "camera|hcam|FATAL" | tail -3000'))
say('SEMUA LULUS' if good else 'ADA YANG GAGAL')
raise SystemExit(0 if good else 1)
