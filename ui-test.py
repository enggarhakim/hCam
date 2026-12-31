"""Checks the switch labels, both video sizes, renaming and the icon choice on an emulator."""
import os, re, subprocess, time

APP, DIR = 'id.nggr.hcam', '/sdcard/Movies/hCam'
os.makedirs('hasil', exist_ok=True)
log, good = open('hasil/log.txt', 'w'), True


def say(text):
    print(text, flush=True)
    log.write(text + '\n')
    log.flush()


def check(label, ok, detail=''):
    global good
    good &= bool(ok)
    say(f'{"LULUS" if ok else "GAGAL"} {label} {detail}')


def sh(command):
    r = subprocess.run(['adb', 'shell', command], capture_output=True, text=True, errors='replace', timeout=120)
    return (r.stdout + r.stderr).strip()


def shot(name):
    subprocess.run(f'adb exec-out screencap -p > hasil/{name}.png', shell=True)


def screen():
    for _ in range(12):
        sh('uiautomator dump /data/local/tmp/ui.xml')
        xml = sh('cat /data/local/tmp/ui.xml; rm -f /data/local/tmp/ui.xml')
        found = re.findall(r' text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
        if found:
            return [(t, tuple(map(int, b))) for t, *b in found]
        time.sleep(1)
    return []


def shows(text):
    return any(t.lower().startswith(text.lower()) for t, _ in screen())


def tap(text):
    seen = screen()
    for t, (a, b, c, d) in reversed(seen):
        if t.lower().startswith(text.lower()):
            sh(f'input tap {(a + c) // 2} {(b + d) // 2}')
            time.sleep(1.5)
            return True
    say(f'   "{text}" tidak ada di {[t for t, _ in seen]}')
    return False


def launch():
    sh('input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard')
    sh(f'monkey -p {APP} -c android.intent.category.LAUNCHER 1')
    time.sleep(3)


def entries():
    out = sh('cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER')
    return re.findall(rf'{APP}/(\S+)', out)


def record(height, title):
    before = set(sh(f'ls {DIR} 2>/dev/null').split())
    tap('Mulai merekam')
    time.sleep(12)
    line = re.findall(r'android\.title=String \(([^)]*Merekam[^)]*)\)', sh('dumpsys notification --noredact'))
    tap('Berhenti')
    time.sleep(5)
    new = (set(sh(f'ls {DIR}').split()) - before or {''}).pop()
    subprocess.run(['adb', 'pull', f'{DIR}/{new}', 'hasil/v.mp4'], capture_output=True)
    size = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v', '-show_entries', 'stream=width,height',
                           '-of', 'csv=p=0', 'hasil/v.mp4'], capture_output=True, text=True).stdout.strip()
    if os.path.exists('hasil/v.mp4'):
        os.remove('hasil/v.mp4')
    check(f'rekaman {height}p', str(height) in size.split(',') and line and f'{height}p' in line[0], f'{size} {line[:1]}')
    check(f'notifikasi memakai nama {title}', line and line[0].startswith(title + ' '))


subprocess.run(['adb', 'wait-for-device'])
while sh('getprop sys.boot_completed') != '1' or 'Movies' not in sh('ls /sdcard/'):
    time.sleep(2)
time.sleep(15)
say('Android ' + sh('getprop ro.build.version.release'))
say(subprocess.run(['adb', 'install', '-r', 'hcam.apk'], capture_output=True, text=True).stdout.strip())
for p in ('CAMERA', 'RECORD_AUDIO', 'POST_NOTIFICATIONS'):
    sh(f'pm grant {APP} android.permission.{p}')
sh(f'dumpsys deviceidle whitelist +{APP}')
launch()
check('satu ikon di peluncur', entries() == ['id.enggar.hcam.Original'], str(entries()))
for off, on in (('Kamera belakang', 'Kamera depan'), ('Kualitas HD 720p', 'Kualitas Full HD 1080p'),
                ('Tanpa suara', 'Dengan suara')):
    first = shows(off)
    tap(off)
    second = shows(on)
    tap(on)
    check(f'sakelar {off} / {on}', first and second and shows(off))
record(720, 'zxcvasdf')
tap('Kualitas HD 720p')
tap('Kamera belakang')
shot('1-sakelar')
record(1080, 'zxcvasdf')
sh(f'am force-stop {APP}')
launch()
check('pilihan tetap tersimpan', shows('Kualitas Full HD 1080p') and shows('Kamera depan'))

tap('Ganti nama')
sh('input text Kamera%sSaya')
shot('2-ganti-nama')
sh('input keyevent KEYCODE_BACK') if not shows('Simpan') else None
tap('Simpan')
time.sleep(3)
shot('3-pintasan')
say(f'   dialog pintasan: {[t for t, _ in screen()]}')
tap('Add auto') or tap('Add to home')
time.sleep(2)
launch()
check('judul memakai nama baru', shows('Kamera Saya'))
pinned = sh(f'dumpsys shortcut | grep -a -A3 "id=main"')
check('pintasan memakai nama baru', 'Kamera Saya' in pinned, pinned[:300])

tap('Ganti ikon')
shot('4-ganti-ikon')
tap('Kartu')
time.sleep(4)
check('ikon kartu aktif', entries() == ['id.enggar.hcam.Card'], str(entries()))
sh('input keyevent KEYCODE_HOME')
time.sleep(3)
shot('5-layar-utama')
launch()
check('aplikasi terbuka dari ikon kartu', shows('Kamera Saya'))
shot('6-aplikasi')
record(1080, 'Kamera Saya')
tap('Ganti ikon')
tap('Original')
time.sleep(4)
check('ikon original kembali', entries() == ['id.enggar.hcam.Original'], str(entries()))
crash = sh('logcat -d -b crash')
check('tidak ada crash', APP not in crash, crash[-1500:] if APP in crash else '')
open('hasil/logcat.txt', 'w').write(sh('logcat -d | grep -aiE "hcam|Shortcut" | tail -400'))
say('SEMUA LULUS' if good else 'ADA YANG GAGAL')
raise SystemExit(0 if good else 1)
