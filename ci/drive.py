"""에뮬레이터에서 앱을 실제로 눌러 보고 화면과 오류를 out/에 남긴다."""
import subprocess, time, re, os, glob, traceback
PKG = 'kr.foldring.app'; SVC = PKG + '/' + PKG + '.OverlayService'
os.makedirs('out', exist_ok=True); report = []
def sh(*a, t=60):
    try: return subprocess.run(['adb', 'shell', *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ''
def log(*a): print(*a, flush=True); report.append(' '.join(map(str, a)))
def shot(name):
    d = subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout
    open(f'out/{name}.png', 'wb').write(d)
def alive(): return bool(sh('pidof', PKG).strip())
def bound(): return 'OverlayService' in ''.join(l for l in sh('dumpsys', 'accessibility').split('\n') if 'Bound services' in l or 'label=' in l)
def windows(): return len(re.findall(r'Window #\d+ Window\{\S+ \S+ FoldRing\}', sh('dumpsys', 'window', 'windows')))
def nodes():
    sh('uiautomator', 'dump', '/sdcard/u.xml'); x = sh('cat', '/sdcard/u.xml'); out = []
    for m in re.finditer(r'<node [^>]*>', x):
        n = m.group(0); g = lambda k: re.search(k + r'="([^"]*)"', n).group(1)
        b = list(map(int, re.findall(r'\d+', g('bounds')))); out.append((g('text') or g('content-desc'), b, g('class')))
    return out
def tap(text, scroll=6):
    for _ in range(scroll):
        for t, b, c in nodes():
            if text in t: time.sleep(2); log('누름', t.replace('\n', ' '), b); sh('input', 'tap', str((b[0]+b[2])//2), str((b[1]+b[3])//2)); time.sleep(1.2); return True
        sh('input', 'swipe', '600', '1500', '600', '700', '300'); time.sleep(.6)
    log('못 찾음:', text); return False
def exact(text):
    for t, b, c in nodes():
        if t == text: sh('input', 'tap', str((b[0]+b[2])//2), str((b[1]+b[3])//2)); time.sleep(1.5); return True
    log('못 찾음:', text); return False
def service(on):
    sh('settings', 'put', 'secure', 'enabled_accessibility_services', SVC if on else '""'); sh('settings', 'put', 'secure', 'accessibility_enabled', '1' if on else '0'); time.sleep(3)
def screen(w, h): sh('wm', 'size', f'{w}x{h}'); sh('wm', 'density', '420'); time.sleep(4)
def app(): sh('am', 'start', '-W', '-n', PKG + '/.MainActivity'); time.sleep(2.5)
ONLY = open('ci/only').read().split(',') if os.path.exists('ci/only') else None
FAST = False
def step(name, f):
    if ONLY and name.strip() not in ONLY: return
    if FAST and name in ('접고 펴기 반복', '설정 화면', '무작위', '디자인', '종료 알람', '충전', '빠른 설정'): return
    try: f()
    except Exception: log('단계 실패', name, traceback.format_exc()[-400:])
    log(name, '| 앱', alive(), '| 서비스', bound(), '| 창', windows())

subprocess.run(['adb', 'install', '-r', sorted(glob.glob('release/*.apk'), key=os.path.getmtime)[-1] if not os.path.exists('release/latest.txt') else 'release/FoldRing-' + re.search(r'versionName=(\S+)', open('release/latest.txt').read()).group(1) + '.apk'], check=True)
sh('logcat', '-G', '16M'); sh('logcat', '-c'); sh('settings', 'put', 'system', 'screen_off_timeout', '1800000'); sh('input', 'keyevent', '82')
sh('cmd', 'overlay', 'enable', 'com.android.internal.display.cutout.emulation.hole')
CX = 624
sh('appops', 'set', PKG, 'SYSTEM_ALERT_WINDOW', 'allow'); sh('settings', 'put', 'secure', 'immersive_mode_confirmations', 'confirmed')
def first():
    screen(1248, 1972); app(); shot('01_first'); tap('켜기', 1); shot('02_guide'); sh('input', 'keyevent', '4')
step('처음 실행', first)
def ring():
    service(True); sh('input', 'keyevent', '3'); time.sleep(2); shot('03_home_ring')
step('링 켜기', ring)
def cutout(): log(re.findall(r'boundingRect=\{[^}]*\}', sh('dumpsys', 'display'))[:2])
step('구멍', cutout)
hole = [CX, 60]
def panel():
    x = sh('dumpsys', 'window', 'windows'); fr = re.findall(r'FoldRing\}.*?frame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]', x, re.S); log('창 위치', fr)
    if fr: a = list(map(int, fr[0])); hole[:] = [(a[0]+a[2])//2, (a[1]+a[3])//2]
    sh('input', 'tap', str(hole[0]), str(hole[1])); time.sleep(1.5); shot('04_panel')
step('정보 창', panel)
def charge():
    sh('input', 'tap', '624', '1700'); time.sleep(1); sh('dumpsys', 'battery', 'unplug'); sh('dumpsys', 'battery', 'set', 'level', '53'); time.sleep(3)
    sh('dumpsys', 'battery', 'set', 'ac', '1'); time.sleep(4); shot('05_charge_bar'); time.sleep(6); shot('06_charging_ring')
step('충전', charge)
def volume(): sh('input', 'keyevent', '24'); time.sleep(.7); shot('07_volume_bar'); time.sleep(3); sh('dumpsys', 'battery', 'set', 'level', '14'); time.sleep(1); sh('dumpsys', 'battery', 'set', 'ac', '0'); time.sleep(2); shot('08_low')
step('볼륨과 부족', volume)
def swipe(): sh('input', 'swipe', str(hole[0]), str(hole[1]), str(hole[0]), str(hole[1]+300), '120'); time.sleep(2); shot('09_shade'); sh('cmd', 'statusbar', 'collapse')
step('아래로 밀기', swipe)
def timer(): service(False); app(); tap('타이머, 남은', 5); tap('10분', 2); service(True); app(); time.sleep(2); shot('10_timer_home'); service(True); sh('input', 'keyevent', '3'); time.sleep(2); shot('11_timer_ring')
step('타이머', timer)
def unfold(): screen(2448, 1848); sh('input', 'keyevent', '3'); time.sleep(3); shot('12_unfold_ring'); app(); shot('13_big_timer'); sh('input', 'keyevent', '4'); sh('input', 'tap', '2020', '1610'); time.sleep(2); shot('14_unfold_home')
step('펼치기', unfold)
def fold():
    for _ in range(4): screen(1248, 1972); screen(2448, 1848)
    screen(1248, 1972); service(True); sh('input', 'keyevent', '3'); time.sleep(2); shot('15_refold')
step('접고 펴기 반복', fold)
PREF = {'b': 'boolean', 'i': 'int', 's': 'string'}
def prefs(**kv):
    """앱을 멈추고 설정을 직접 넣은 뒤 서비스를 다시 켠다."""
    service(False); sh('am', 'force-stop', PKG); body = ''
    for k, v in kv.items():
        body += f'<string name="{k}">{v}</string>' if isinstance(v, str) else f'<boolean name="{k}" value="{str(v).lower()}"/>' if isinstance(v, bool) else f'<int name="{k}" value="{v}"/>'
    open('p.xml', 'w').write('<?xml version="1.0" encoding="utf-8"?><map>' + body + '</map>')
    d = f'/data/data/{PKG}/shared_prefs/foldring.xml'; own = sh('stat', '-c', '%U:%G', f'/data/data/{PKG}').strip()
    subprocess.run(['adb', 'push', 'p.xml', d], capture_output=True); sh('chown', own, d); sh('chmod', '660', d); sh('chown', own, d.rsplit('/', 1)[0]); sh('chmod', '771', d.rsplit('/', 1)[0]); sh('restorecon', d)
    service(True); sh('input', 'keyevent', '3'); time.sleep(2)
def root(): log(subprocess.run(['adb', 'root'], capture_output=True, text=True).stdout.strip()); time.sleep(4); subprocess.run(['adb', 'wait-for-device'])
def pages():
    screen(1248, 1972); root(); prefs(design=1); service(False); app()  # 서비스를 꺼 두어야 화면이 밀리지 않는다
    shot('20_ring_tab'); sh('input', 'swipe', '600', '1500', '600', '500', '250'); time.sleep(1); shot('20b_ring_tab')
    for k, it in enumerate(['모양과 색', '링 맞추기', '화면별 설정', '링 옆 정보', '다이나믹 링', '상태별 색', '누르기 동작', '숨기기와 밤', '링에 표시할 내용', '타이머, 남은']):
        app(); sh('input', 'swipe', '600', '500', '600', '1700', '200'); time.sleep(.8)
        if not tap(it, 5): continue
        shot(f'2{k}_page_a'); sh('input', 'swipe', '600', '1700', '600', '300', '250'); time.sleep(1); shot(f'2{k}_page_b'); sh('input', 'swipe', '600', '1700', '600', '300', '250'); time.sleep(1); shot(f'2{k}_page_c'); log(it, alive()); sh('input', 'keyevent', '4'); time.sleep(1)
    tap('위젯', 1); shot('30_widget_tab'); tap('더보기', 1); shot('31_more_tab')
    for k, it in enumerate(['권한 점검', '휴대폰 아이콘', '백업과 업데이트', '도움말', '바뀐 점']):
        if tap(it, 2): shot(f'3{k+2}_more'); log(it, alive()); sh('input', 'keyevent', '4'); time.sleep(1); tap('더보기', 1)
step('설정 화면', pages)
MID = dict(c_x=556, c_y=-7)
step('루트', root)
def rich():
    screen(1248, 1972)
    prefs(design=1, side_clock=1, side_date=1, side_battery=2, side_signal=2, side_temp=2, thick=4, **MID); shot('50_side'); sh('input', 'tap', '624', '61'); time.sleep(1.5); shot('51_panel')
    sh('input', 'keyevent', '3'); sh('input', 'tap', '100', '1500'); time.sleep(1); sh('input', 'keyevent', '3'); time.sleep(1)
    sh('input', 'swipe', '624', '61', '624', '500', '120'); time.sleep(2); shot('52_shade'); sh('cmd', 'statusbar', 'collapse'); time.sleep(1)
    for _ in range(3): sh('input', 'keyevent', '25'); time.sleep(.3)
    shot('53_volume'); time.sleep(3)
step('옆 정보', rich)
def noti():
    prefs(design=0, evNoti=True, notify=True, shape=6, **MID); sh('cmd', 'notification', 'allow_listener', PKG + '/' + PKG + '.RingListener'); time.sleep(3)
    sh('su', '2000', 'cmd', 'notification', 'post', '-t', 'Meeting', 'tag1', 'Room3'); time.sleep(1); shot('54_noti'); time.sleep(5); shot('55_shape')
step('알림', noti)
def capsule(): root(); screen(1248, 1972); prefs(design=3, **MID); sh('am', 'start', '-n', PKG + '/.MainActivity', '-a', PKG + '.TIMER', '--ei', 'minutes', '5'); time.sleep(3); shot('56a_started');  sh('input', 'keyevent', '3'); service(True); time.sleep(2); shot('56_capsule'); sh('input', 'tap', '624', '61'); time.sleep(1); shot('57_capsule_open')
step('캡슐', capsule)
def full():
    sh('am', 'start', '-a', 'android.intent.action.VIEW', '-d', 'https://example.com'); time.sleep(3); screen(2448, 1848); sh('cmd', 'overlay', 'disable', 'com.android.internal.display.cutout.emulation.hole'); time.sleep(3)
    prefs(design=4); time.sleep(6); service(True); time.sleep(2); shot('58_fold8_inner'); app(); shot('59_inner_home'); sh('am', 'start', '-n', PKG + '/.MainActivity', '-a', PKG + '.TIMER', '--ei', 'minutes', '5'); time.sleep(3); shot('60_inner_big'); sh('input', 'keyevent', '3'); time.sleep(3); shot('61_inner_back')
step('폴드8 안쪽', full)
def probe(n): x = sh('dumpsys', 'window', 'windows'); i = x.find('FoldRingProbe}:'); open(f'out/probe_{n}.txt', 'w').write(x[i:i+2500])
def hidefull(): probe('home'); app(); probe('big'); time.sleep(1); shot('67_big_hidden'); log('탐지 창', re.findall(r'FoldRingProbe\}.*?mAttrs=(\{.*?\}).*?frame=(\[\d+,\d+\]\[\d+,\d+\])', sh('dumpsys', 'window', 'windows'), re.S)[:1], sh('appops', 'get', PKG, 'SYSTEM_ALERT_WINDOW').strip()); sh('input', 'keyevent', '3'); time.sleep(2); shot('68_shown_again')
step('전체 화면 숨김', hidefull)
def ticks(): screen(1248, 1972); prefs(design=2); app(); shot('62_ticks'); prefs(design=1); app(); shot('63_double'); prefs(design=0); app(); shot('64_single')
step('디자인', ticks)
def widget(): sh('cmd', 'statusbar', 'add-tile', PKG + '/.TimerTile'); sh('cmd', 'statusbar', 'click-tile', PKG + '/.TimerTile'); time.sleep(3); sh('cmd', 'statusbar', 'expand-settings'); time.sleep(2); shot('65_tile'); sh('cmd', 'statusbar', 'collapse')
step('빠른 설정', widget)
def alarm(): prefs(design=0, **MID); sh('am', 'start', '-n', PKG + '/.MainActivity', '-a', PKG + '.TIMER', '--ei', 'minutes', '1'); time.sleep(2); sh('input', 'keyevent', '3'); sh('input', 'keyevent', '26'); time.sleep(64); log('종료음', len(re.findall('USAGE_ALARM', sh('dumpsys', 'audio')))); sh('input', 'keyevent', '26'); sh('input', 'keyevent', '82'); time.sleep(2); shot('66_ended')
step('종료 알람', alarm)
def cpu(sec=40):
    """앱이 쓴 CPU 시간을 초당 비율(%)로 잰다."""
    def t():
        x = sh('cat', f"/proc/{sh('pidof', PKG).strip()}/stat").split(); return int(x[13]) + int(x[14])
    a = t(); time.sleep(sec); return round((t() - a) / sec, 2)
def power():
    screen(1248, 1972); root(); sh('dumpsys', 'battery', 'unplug'); sh('dumpsys', 'battery', 'set', 'level', '80')
    for name, kv in [('기본', dict(design=1)), ('옆 정보', dict(design=1, side_clock=1, side_battery=2, side_signal=2)), ('인터넷 속도', dict(design=1, side_speed=2)), ('혜성', dict(design=1, motion=3)), ('수업', dict(design=1, classRing=True, schedule='A 00:01-23:59'))]:
        prefs(**kv, **MID); time.sleep(6); log('CPU %', name, cpu())
    sh('dumpsys', 'battery', 'set', 'ac', '1'); prefs(design=1, **MID); time.sleep(6); log('CPU %', '충전 중', cpu()); sh('dumpsys', 'battery', 'reset')
step('전력', power)
def listener(): sh('cmd', 'notification', 'allow_listener', PKG + '/' + PKG + '.RingListener'); time.sleep(3)
def player(): return [l.split('TestPlayer')[-1][-40:] for l in subprocess.run(['adb', 'logcat', '-d', '-s', 'TestPlayer'], capture_output=True, text=True).stdout.split('\n') if 'TestPlayer' in l][-6:]
def music():
    screen(1248, 1972); root(); subprocess.run(['adb', 'install', '-r', 'ci/player.apk'], check=True)
    prefs(design=0, evMusic=True, music=True, album=True, **MID); listener(); time.sleep(2)
    sh('am', 'start', '-n', 'kr.foldring.testplayer/.Main'); time.sleep(1.5); shot('80_music_bar'); sh('input', 'keyevent', '3'); time.sleep(6); shot('81_music_ring')
    sh('input', 'tap', '624', '61'); time.sleep(2); shot('82_music_panel'); sh('input', 'tap', '923', '497'); time.sleep(2); shot('83_next'); sh('input', 'tap', '624', '497'); time.sleep(2); shot('84_paused'); sh('input', 'tap', '624', '497'); time.sleep(1.5); log('음악 조작', player())
    sh('am', 'force-stop', 'kr.foldring.testplayer')
step('음악', music)
def go(*names):
    app()
    for n in names: tap(n)
def adjust():
    screen(1248, 1972); root(); prefs(design=1, **MID); sh('dumpsys', 'battery', 'unplug'); time.sleep(1); app(); time.sleep(3); sh('input', 'tap', '1052', '1165'); time.sleep(2); shot('85a_fit'); sh('input', 'tap', '624', '842'); time.sleep(1.5); shot('85_adjust'); sh('input', 'swipe', '600', '900', '900', '1050', '800'); time.sleep(1); shot('86_dragged')
    sh('input', 'tap', '800', '1710'); time.sleep(1.5); shot('87_saved'); log('끌기 결과', re.findall(r'name="c_[xyr]" value="-?\d+"', sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml')))
step('끌어 맞추기', adjust)
def look():
    screen(1248, 1972); root()
    for n, kv in enumerate([dict(design=0), dict(design=1, shape=5), dict(design=2), dict(design=4, shape=6, outline=True)]): prefs(**kv); service(False); go('모양과 색'); shot(f'88_look{n}'); sh('input', 'keyevent', '4'); sh('input', 'keyevent', '4')
step('앱 안 미리보기', look)
def widgets():
    screen(1248, 1972); root(); prefs(design=1); service(False); go('위젯'); tap('시계와 링 추가', 2); time.sleep(2); shot('89_pin'); log([t for t, b, c in nodes() if t][:8]); tap('Add to', 1); time.sleep(3); shot('89a_config'); tap('완료', 4); time.sleep(1); sh('input', 'keyevent', '3'); time.sleep(1); shot('89b_home')
    for n in range(8): prefs(design=1, widgetLook=0, widgetLookReady=True, widgetStyle=n, widgetBg=70); time.sleep(3); sh('input', 'keyevent', '3'); time.sleep(1); sh('input', 'swipe', '1100', '600', '150', '600', '200'); time.sleep(1.5); shot(f'90_clock{n}')
    service(False); go('위젯'); tap('월간·주간 달력 추가', 3); time.sleep(2); shot('90_pin'); tap('Add to', 1); time.sleep(3); tap('완료', 4); time.sleep(1); prefs(design=1, widgetLook=0, widgetLookReady=True, widgetDark=True); time.sleep(3); sh('input', 'keyevent', '3'); time.sleep(1); sh('input', 'swipe', '1100', '600', '150', '600', '200'); time.sleep(1.5); shot('91_calendar'); sh('input', 'swipe', '1100', '600', '150', '600', '200'); time.sleep(1.5); shot('91_calendar2')
step('위젯', widgets)
def backup():
    screen(1248, 1972); root(); f = f'/data/data/{PKG}/shared_prefs/foldring.xml'
    prefs(design=2, thick=5, shape=4, myText='abc', side_text=1); service(False); go('더보기', '백업과 업데이트'); tap('설정을 파일로', 2); time.sleep(3); shot('92_save'); tap('SAVE', 1) or tap('Save', 1); time.sleep(2); shot('93_saved')
    prefs(design=1); service(False); go('더보기', '백업과 업데이트'); tap('파일에서', 2); time.sleep(3); shot('94_open'); sh('input', 'tap', '335', '936'); time.sleep(3); shot('95_loaded'); log('복원', re.findall(r'name="(?:design|thick|shape|myText|side_text)"[^/]*', sh('cat', f)))
step('백업', backup)
def parity():
    """1.7.0에서 더한 것들"""
    screen(1248, 1972); root(); LY = '/data/local/tmp/'
    prefs(design=0, shape=22, side_clock=3, side_weekday=4, side_state=2, side_battery=1, sideIcons=2, thick=4, matchBg=True, **MID); time.sleep(3); shot('A0_dots_side')
    for n, cmd in enumerate(['cmd notification set_dnd priority', 'settings put global low_power 1; cmd power set-mode 1', 'cmd notification set_dnd off']):
        subprocess.Popen(['adb', 'shell', 'sleep 1; ' + cmd]); time.sleep(.6)
        sh(f'for i in 1 2 3 4 5; do screencap /data/local/tmp/d{n}$i; done')
        for i in range(1, 6): open(f'out/A1_{n}{i}.gz', 'wb').write(__import__('gzip').compress(subprocess.run(['adb', 'exec-out', f'head -c {16 + 1248 * 4 * 300} /data/local/tmp/d{n}{i}'], capture_output=True).stdout))
        time.sleep(1)
    sh('cmd', 'power', 'set-mode', '0')
    prefs(design=0, gapNumber=True, glow=False, thick=3, act_hold=17, evNoti=True, barColor=1, barShape=2, **MID); listener()
    for n in (1, 2, 3): sh('su', '2000', 'cmd', 'notification', 'post', '-t', f'Title{n}', f'tag{n}', f'Body{n}-text'); time.sleep(.6)
    shot('A2_white_bar'); time.sleep(6); sh('input', 'swipe', '624', '61', '624', '61', '900'); time.sleep(1.5); shot('A3_notes'); sh('input', 'swipe', '900', '300', '300', '300', '200'); time.sleep(1.5); shot('A4_notes2')
    for n, kv in enumerate([dict(place_c=3, inside=1), dict(place_c=2, inside=2, side_battery=2), dict(place_c=1, inside=0, shape=11)]): prefs(design=0, **kv); time.sleep(1); shot(f'A5_place{n}')
    prefs(design=0, timerBar=True, **MID); sh('am', 'start', '-n', PKG + '/.MainActivity', '-a', PKG + '.TIMER', '--ei', 'minutes', '5'); time.sleep(1); sh('input', 'keyevent', '3'); time.sleep(4); shot('A6_timer_bar')
    prefs(**{'design': 0, 'splitScreen': True, 'splitHome': True, 'shape': 2, 'shape@h': 16, 'colorBattery@h': -38400, 'shape@m': 21}, **MID); time.sleep(1); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(2); sh('input', 'keyevent', '3'); time.sleep(1); shot('A7_home_1'); time.sleep(1); shot('A7_home_2'); time.sleep(3); shot('A7_home_scope'); log(sh('dumpsys window windows | grep -A25 "FoldRing}" | grep -E "mFrame=|Requested|frame="').strip()[:600]); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(3); shot('A8_app_scope')
    prefs(design=0, hideHome=True, **MID); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(3); shot('A8b_hide_home_in_app'); sh('input', 'keyevent', '3'); time.sleep(2); shot('A8c_1'); time.sleep(3); shot('A8c_hide_home_at_home')
    sh('dumpsys', 'battery', 'set', 'temp', '460'); prefs(design=0, **MID); time.sleep(2); shot('A9_hot'); sh('dumpsys', 'battery', 'reset')
    sh('am', 'start', '-a', 'android.settings.SETTINGS'); prefs(design=0, matchBg=True, **MID); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(5)
    log('밝기 재기', [l[-40:] for l in subprocess.run(['adb', 'logcat', '-d', '-s', 'FoldRing'], capture_output=True, text=True).stdout.split('\n') if 'background' in l or 'peek' in l][-4:])
step('새 기능', parity)
def config():
    service(False); app(); tap('위젯', 1)
    if tap('설정', 3): time.sleep(1); shot('B0_config'); sh('input', 'swipe', '600', '1500', '600', '600', '250'); time.sleep(1); shot('B1_config'); tap('완료', 5); time.sleep(1); log('앱', alive())
    app(); tap('위젯', 1); tap('찾기', 3); sh('input', 'keyevent', '3'); time.sleep(1); shot('B2_find')
    app(); tap('더보기', 1); tap('권한 점검', 2); tap('접근성', 1); time.sleep(2); shot('B3_acc')
step('위젯 설정', config)
def seed():
    """배터리 기록 이틀치를 넣는다."""
    now = int(time.time() // 60); rows = []; v = 100
    for m in range(now - 2880, now, 12):
        plug = (m // 12) % 100 > 82; v = min(100, v + 5) if plug else max(8, v - 1); rows.append(f'{m},{v},{int(plug)}')
    open('b.csv', 'w').write('\n'.join(rows) + '\n'); f = f'/data/data/{PKG}/files/battery.csv'; own = sh('stat', '-c', '%U:%G', f'/data/data/{PKG}').strip()
    subprocess.run(['adb', 'push', 'b.csv', f], capture_output=True); sh('chown', own, f); sh('chmod', '660', f); sh('restorecon', f)
def two():
    screen(1248, 1972); root(); app(); sh('input', 'keyevent', '3')
    for n in range(5): prefs(design=n, shape=[0, 39, 0, 42, 40][n], thick=5, scene=n * 2 % 10, side_clock=1, side_battery=2, **MID); app(); shot(f'D0_home{n}')
    seed(); prefs(design=0, scene=1, shape=39, thick=5, **MID); service(False); app(); shot('D1_home_off'); sh('input', 'swipe', '600', '1500', '600', '600', '250'); time.sleep(1); shot('D1_home_low')
    app(); sh('input', 'swipe', '600', '600', '600', '1700', '200'); time.sleep(1); tap('꾸밈, 모양', 2); shot('D2_kits'); sh('input', 'swipe', '600', '1600', '600', '500', '300'); time.sleep(1); shot('D2_kits2'); sh('input', 'swipe', '600', '500', '600', '1800', '200'); time.sleep(1); sh('input', 'swipe', '600', '500', '600', '1800', '200'); time.sleep(1)
    tap('벚꽃 교정 꾸밈', 3); time.sleep(1); shot('D3_apply'); exact('옆 정보까지'); shot('D3_applied')
    x = sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml'); log('꾸밈 적용', re.findall(r'name="(?:shape|scene|thick|side_weekday|side_battery|colorBattery)" value="-?\d+"', x))
    tap('지금 모습을', 2); time.sleep(1); shot('D4_save'); exact('저장'); time.sleep(1.5); shot('D4_saved')
    tap('적용 전으로', 2); x = sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml'); log('되돌리기', re.findall(r'name="(?:shape|scene|thick|side_weekday|side_battery|colorBattery)" value="-?\d+"', x), 'kits' in x)
    sh('input', 'keyevent', '4'); time.sleep(1); tap('배터리, 오늘', 2); shot('D5_battery'); sh('input', 'swipe', '600', '1500', '600', '500', '250'); time.sleep(1); shot('D5_battery2'); tap('권한 허용', 3); time.sleep(1.5); shot('D5_ask'); exact('Allow'); shot('D5_after')
    subprocess.run(['adb', 'push', 'ci/photo.jpg', '/sdcard/Download/photo.jpg'], capture_output=True); sh('am', 'broadcast', '-a', 'android.intent.action.MEDIA_SCANNER_SCAN_FILE', '-d', 'file:///sdcard/Download/photo.jpg')
    sh('input', 'keyevent', '4'); time.sleep(1); tap('모양과 색', 2); tap('내 사진으로', 8); shot('D6_photo'); tap('사진 고르기', 1); time.sleep(3); shot('D6_pick'); tap('photo.jpg', 1); time.sleep(3); shot('D6_crop')
    sh('input', 'swipe', '620', '1000', '760', '1040', '400'); time.sleep(1); shot('D6_moved'); tap('이 사진으로', 3); time.sleep(1.5); shot('D6_done'); log('사진', sh('ls', '-l', f'/data/data/{PKG}/files').strip())
    sh('input', 'keyevent', '4'); time.sleep(1); shot('D6_home'); service(True); sh('input', 'keyevent', '3'); time.sleep(2); shot('D7_photo_ring')
    for n, k in enumerate([36, 37, 38, 39, 40, 41, 42, 43]): prefs(design=0, shape=k, thick=5, scene=n, **MID); shot(f'D8_ring{k}')
    sh('dumpsys', 'battery', 'unplug'); sh('dumpsys', 'battery', 'set', 'level', '9'); time.sleep(2); shot('D8_warn'); sh('dumpsys', 'battery', 'reset')
    screen(2448, 1848); prefs(design=1, scene=2, shape=38, thick=5); app(); shot('D9_wide'); sh('input', 'tap', '1500', '510'); time.sleep(2); shot('D9_wide_kits'); screen(1972, 1248); app(); sh('input', 'keyevent', '4'); app(); shot('D9_cover_land'); screen(1248, 1972)
step('새 화면', two)
def edges():
    screen(1248, 1972); root(); sh('cmd', 'uimode', 'night', 'yes'); sh('cmd', 'notification', 'set_dnd', 'priority')
    for n, kv in enumerate([dict(sideColor=1, matchBg=True), dict(sideColor=1), dict(sideColor=1, ic_bt=True, ic_place=True, ic_dark=True, ic_lock=True)]):
        prefs(design=0, side_state=1, side_battery=1, sideOrder='battery,state,date,clock', side_date=2, side_clock=2, sideIcons=2, sideSize=17, **MID, **kv); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(3); shot(f'F{n}_app'); sh('input', 'keyevent', '3'); time.sleep(4); shot(f'F{n}_home')
    sh('cmd', 'uimode', 'night', 'no'); sh('cmd', 'notification', 'set_dnd', 'off'); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(4); shot('F3_light_app')
    sh('settings', 'put', 'global', 'policy_control', 'immersive.status=*'); sh('cmd', 'overlay', 'disable', 'none'); sh('input', 'keyevent', '3'); time.sleep(4); shot('F4_home_no_bar'); sh('settings', 'delete', 'global', 'policy_control')
    log('밝기', [l[-40:] for l in subprocess.run(['adb', 'logcat', '-d', '-s', 'FoldRing'], capture_output=True, text=True).stdout.split('\n') if 'background' in l][-6:])
step('글자와 겹침', edges)
def white():
    """사용자 화면과 같은 상황: 다크 모드인데 앱 화면은 흰색"""
    screen(1248, 1972); root(); sh('cmd', 'uimode', 'night', 'yes'); base = dict(sideColor=1, side_state=1, side_battery=1, side_weekday=1, sideOrder='battery,state,weekday,date,clock', side_date=2, side_clock=2, sideSize=17, colorBattery=-11238, **MID)
    prefs(design=0, sideIcons=2, **base); time.sleep(6); service(True); app(); time.sleep(2); shot('G0_own_white'); sh('input', 'tap', '624', '1815'); time.sleep(2); shot('G1_own_tab')
    prefs(design=0, sideIcons=0, **base); sh('cmd', 'notification', 'set_dnd', 'priority'); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(3); shot('G2_dark_app'); sh('input', 'keyevent', '3'); time.sleep(3); shot('G3_home')
    base['sideColor'] = 0; prefs(design=0, sideIcons=0, **base); sh('cmd', 'uimode', 'night', 'no'); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(4); shot('G4_white_on_white'); sh('cmd', 'notification', 'set_dnd', 'off')
step('흰 배경', white)
def vanish():
    """잠깐의 전체 화면, 계속되는 전체 화면, 화면 끄고 켜기에서 링이 어떻게 되는지"""
    screen(2448, 1848); root(); prefs(design=4); time.sleep(6); service(True); sh('am', 'start', '-n', PKG + '/.MainActivity', '-a', PKG + '.TIMER', '--ei', 'minutes', '5'); time.sleep(3); shot('H0_big'); sh('input', 'keyevent', '3'); time.sleep(2); shot('H1_home')
    sh('am', 'start', '-n', PKG + '/.MainActivity'); time.sleep(.3); sh('input', 'keyevent', '3'); time.sleep(3); shot('H2_quick')
    screen(1248, 1972)
    for _ in range(4): sh('input', 'keyevent', '26'); time.sleep(1.2); sh('input', 'keyevent', '26'); sh('wm', 'dismiss-keyguard'); time.sleep(1.2)
    time.sleep(2); shot('H3_wake'); print(sh('cat', f'/data/data/{PKG}/files/ring.log')); log('링 기록', sh('cat', f'/data/data/{PKG}/files/ring.log').strip().split('\n')[-14:])
    prefs(design=0, **MID); time.sleep(6); service(True); service(False); app(); tap('더보기', 1); tap('권한 점검', 2); sh('input', 'swipe', '600', '1700', '600', '300', '250'); time.sleep(1); shot('H4_log'); service(True)
step('사라짐', vanish)
USER = dict(design=0, sideColor=1, side_state=1, side_battery=1, side_weekday=1, sideOrder='battery,state,weekday,date,clock', side_date=2, side_clock=2, sideIcons=2, sideSize=17)
def compare():
    """2.0.2와 새 버전의 CPU를 사용자와 같은 구성에서 비교한다."""
    new = glob.glob('release/*.apk')[0]; screen(1248, 1972); root()
    for name, apk in (('이전', 'ci/old.apk'), ('새 버전', new)):
        service(False); sh('pm', 'uninstall', PKG); log(name, subprocess.run(['adb', 'install', apk], capture_output=True, text=True).stdout.strip()[-8:]); app(); sh('input', 'keyevent', '3')
        sh('dumpsys', 'battery', 'unplug'); sh('dumpsys', 'battery', 'set', 'level', '80')
        for kv in (dict(), dict(autoKitOn=True, autoKits='[{"n":"늘","d":127,"f":0,"t":0,"k":0,"on":true,"kn":"미술실","ks":7,"kv":{"shape":42,"thick":5,"colorBattery":-34304},"side":false},{"n":"밤","d":127,"f":1380,"t":60,"k":0,"on":true,"kn":"우주","ks":5,"kv":{"shape":40},"side":false}]'.replace('"', '&quot;'))):
            prefs(**dict(USER, **kv), **MID); time.sleep(6); service(True); time.sleep(4); log('CPU %', name, list(kv)[:1], cpu(60))
        sh('input', 'keyevent', '26'); time.sleep(5); log('CPU % 화면 꺼짐', name, cpu(40)); sh('input', 'keyevent', '26'); sh('wm', 'dismiss-keyguard'); time.sleep(2)
    sh('dumpsys', 'battery', 'reset')
step('전력 비교', compare)
def tail(n=6): return [l[13:] for l in sh('cat', f'/data/data/{PKG}/files/ring.log').strip().split('\n')[-n:]]
def lock():
    screen(1248, 1972); root(); sh('locksettings', 'set-disabled', 'false'); prefs(**dict(USER, hideLock=True), **MID); time.sleep(6); service(True); sh('am', 'start', '-a', 'android.settings.SETTINGS'); time.sleep(3)
    sh('input', 'keyevent', '26'); time.sleep(3); sh('input', 'keyevent', '26'); time.sleep(3); shot('I0_locked'); sh('wm', 'dismiss-keyguard'); time.sleep(3); shot('I1_unlocked'); log('잠금 기록', tail())
step('잠금', lock)
def soak():
    """앱 전환, 접고 펴기, 화면 끄기, 알림을 섞어 오래 돌린다."""
    root(); prefs(**dict(USER, matchBg=True, evNoti=True, act_tap=1), **MID); time.sleep(6); service(True); listener(); pid = sh('pidof', PKG).strip()
    def use(): x = sh('dumpsys', 'meminfo', PKG); return [l.split()[2] for l in x.split('\n') if 'TOTAL PSS' in l], len(sh('ls', f'/proc/{sh("pidof", PKG).strip()}/fd').split()), sum(1 for l in sh('dumpsys', 'window', 'windows').split('\n') if 'Window #' in l and 'FoldRing' in l)
    def held():
        """쓰레기를 치운 뒤 실제로 붙들고 있는 것"""
        p = sh('pidof', PKG).strip(); sh('kill', '-10', p); time.sleep(2); sh('kill', '-10', p); time.sleep(2); x = sh('dumpsys', 'meminfo', PKG)
        return [' '.join(l.split()) for l in x.split('\n') if any(k in l for k in ('Views:', 'Activities:', 'AppContexts:', 'Native Heap:', 'Java Heap:', 'Graphics:', 'TOTAL PSS'))]
    log('시작', use(), held())
    for n in range(180):
        sh('am', 'start', '-a', ['android.settings.SETTINGS', 'android.settings.WIFI_SETTINGS', 'android.settings.DISPLAY_SETTINGS'][n % 3]) if n % 2 else sh('input', 'keyevent', '3')
        if n % 10 == 3: screen(2448, 1848)
        if n % 10 == 7: screen(1248, 1972)
        if n % 12 == 5: sh('input', 'keyevent', '26'); time.sleep(.6); sh('input', 'keyevent', '26'); sh('wm', 'dismiss-keyguard')
        if n % 9 == 4: sh('su', '2000', 'cmd', 'notification', 'post', '-t', f'T{n}', f'tag{n % 5}', f'B{n}')
        if n % 15 == 8: sh('am', 'start', '-n', PKG + '/.MainActivity')
        time.sleep(.4)
        if n % 90 == 89: log(n + 1, use(), held())
    screen(1248, 1972); sh('input', 'keyevent', '3'); time.sleep(6); shot('I2_soak'); log('끝', use(), '같은 프로세스', pid == sh('pidof', PKG).strip()); log('기록', tail(12))
def back():
    """앱을 나갔다가 돌아와도 같은 화면이 다시 나오는지"""
    screen(1248, 1972); root(); prefs(**dict(USER, matchBg=True), **MID); time.sleep(6); service(True); app(); time.sleep(1); shot('J0_before'); sh('input', 'tap', '1052', '1165'); time.sleep(2); shot('J1_page'); sh('input', 'keyevent', '3'); time.sleep(4)
    log('나간 뒤', [' '.join(l.split()) for l in sh('dumpsys', 'meminfo', PKG).split('\n') if 'Views:' in l]); screen(2448, 1848); sh('am', 'start', '-n', PKG + '/.MainActivity'); time.sleep(3); shot('J2_back_wide'); screen(1248, 1972); time.sleep(1); shot('J3_back')
step('나갔다 오기', back)
step('오래 쓰기', soak)
def settime(text):
    """에뮬레이터 시계를 바꾼다. 시간이 바뀌었다는 신호도 함께 나간다."""
    import datetime
    zone = datetime.timezone(datetime.timedelta(hours=9)); ms = int(datetime.datetime.strptime(text, '%Y-%m-%d %H:%M:%S').replace(tzinfo=zone).timestamp() * 1000)
    sh('cmd', 'alarm', 'set-time', str(ms)); time.sleep(2)
def autolog(): return [l.split('auto kit ')[-1] for l in subprocess.run(['adb', 'logcat', '-d', '-s', 'FoldRing'], capture_output=True, text=True).stdout.split('\n') if 'auto kit' in l][-8:]
def look(): x = sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml'); return re.findall(r'name="(?:shape|thick|scene|colorBattery|side_clock|autoKitOn|autoPause)" value="[^"]+"', x)
def autokit():
    screen(1248, 1972); root(); sh('settings', 'put', 'global', 'auto_time', '0'); sh('cmd', 'alarm', 'set-timezone', 'Asia/Seoul'); sh('settings', 'put', 'system', 'time_12_24', '24'); settime('2026-12-23 10:00:00')
    prefs(design=0, shape=2, thick=4, colorBattery=-11238, side_clock=1, sideColor=1, **MID); time.sleep(5); service(False); app(); tap('꾸밈, 모양', 2); shot('K0_kits'); tap('시간대별 자동', 2); shot('K1_empty'); tap('추천 시간으로', 2); shot('K2_started'); log('시작 뒤 설정', look())
    service(True); sh('input', 'keyevent', '3'); time.sleep(3); shot('K3_lesson_home'); app(); sh('input', 'keyevent', '4'); time.sleep(1); shot('K3_app')
    sh('input', 'keyevent', '3'); settime('2026-12-23 16:29:45'); time.sleep(1); shot('K4_before'); time.sleep(20); shot('K4_after'); log('16:30 자동으로 바뀜', autolog())
    sh('am', 'start', '-n', PKG + '/.MainActivity'); time.sleep(2); settime('2026-12-23 17:59:45'); time.sleep(20); shot('K5_evening_app'); log('18:00 앱이 켜진 채', autolog())
    sh('input', 'keyevent', '3'); settime('2026-12-26 11:00:00'); time.sleep(2); shot('K6_weekend'); log('토요일', autolog(), look())
    sh('input', 'keyevent', '26'); time.sleep(2); settime('2026-12-28 09:00:00'); time.sleep(1); sh('input', 'keyevent', '26'); sh('wm', 'dismiss-keyguard'); time.sleep(3); shot('K7_monday_wake'); log('화면 끈 사이 월요일', autolog())
step('자동 꾸밈', autokit)
def autoedit():
    service(False); app(); sh('input', 'keyevent', '4'); app(); shot('L0_home'); tap('꾸밈, 모양', 2); tap('시간대별 자동', 2); shot('L1_list'); tap('수업, 평일', 3); shot('L2_edit'); sh('input', 'swipe', '600', '1500', '600', '500', '300'); time.sleep(1); shot('L2_edit2')
    tap('벚꽃 교정 꾸밈', 4); shot('L3_picked'); log('고른 뒤', autolog()[-2:]); sh('input', 'swipe', '600', '500', '600', '1800', '200'); time.sleep(1); sh('input', 'swipe', '600', '500', '600', '1800', '200'); time.sleep(1)
    if tap('시작, ', 2): shot('L4_picker'); sh('input', 'keyevent', '4'); time.sleep(1)
    tap('언제, ', 2); time.sleep(1); tap('수업 중 (시간표)', 1); time.sleep(1.5); shot('L5_schedule'); exact('저장'); time.sleep(1); shot('L5_lesson'); log('시간표', 'schedule' in sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml'), 'classRing' in sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml'))
    sh('input', 'keyevent', '4'); time.sleep(1); shot('L6_back_list'); tap('이번에는 쉬기', 2); shot('L7_paused'); log('쉬기', autolog()[-2:], look()); tap('지금 다시 켜기', 1); shot('L8_resumed'); log('다시', autolog()[-2:])
    sh('input', 'keyevent', '4'); time.sleep(1); sh('input', 'keyevent', '4'); time.sleep(1); tap('링 모양 구슬', 1); time.sleep(1); shot('L9_manual'); log('직접 고침', autolog()[-2:], look())
    tap('자동 꾸밈 쉬는', 1); tap('시간대별 자동 꾸밈', 1); time.sleep(1); shot('L10_off'); log('끔', autolog()[-2:], look()); sh('input', 'keyevent', '4'); time.sleep(1); tap('시간대별 자동', 2)
    tap('시간대별 자동 꾸밈', 1); tap('시간 추가', 4); shot('L11_added'); tap('이 시간 지우기', 14); exact('지우기'); shot('L12_deleted')
    screen(2448, 1848); app(); shot('L13_wide'); screen(1248, 1972); sh('settings', 'put', 'global', 'auto_time', '1')
step('자동 꾸밈 고치기', autoedit)
SCH = '1교시 08:50-09:40\n2교시 09:50-10:40\n3교시 10:50-11:40\n4교시 11:50-12:40\n점심 12:40-13:40\n5교시 13:40-14:30\n6교시 14:40-15:30\n7교시 15:40-16:30'
GRID = '1-1\t1-2\t\t2-1\t2-2\t\t1-3\n2-4\t\t1-1\t1-2\t\t2-3\t\n1-2\t2-3\t\t1-4\t진로 상담\t\t2-1\n\t1-1\t1-2\t\t2-1\t2-2\t동아리\n2-3\t1-3\t2-4\t\t1-1\t\t'
WP = dict(schedule=SCH, lessonGrid=GRID, widgetLookReady=True, **MID)
def clockset(): sh('settings', 'put', 'global', 'auto_time', '0'); sh('cmd', 'alarm', 'set-timezone', 'Asia/Seoul'); sh('settings', 'put', 'system', 'time_12_24', '24'); settime('2026-12-23 10:08:00')
def home(page=0):
    sh('input', 'keyevent', '3'); time.sleep(1.2); sh('input', 'keyevent', '3'); time.sleep(1.2)
    for _ in range(page): sh('input', 'swipe', '1100', '1000', '150', '1000', '200'); time.sleep(1.2)
def pin(name):
    app(); tap('위젯', 1); time.sleep(1)
    if not tap(name + ' 추가', 6): return
    time.sleep(2); tap('Add to', 1); time.sleep(3)
def newwidgets():
    """새 디자인: 앱 안 미리 보기와 홈 화면에 놓은 모습"""
    screen(1248, 1972); root(); clockset(); sh('dumpsys', 'battery', 'unplug'); sh('dumpsys', 'battery', 'set', 'level', '84')
    for n in ():  # 미리 보기는 바뀌었을 때만
        prefs(widgetLook=n, **WP); service(False); app(); tap('위젯', 1); time.sleep(1); shot(f'N{n}_tab_a'); sh('input', 'swipe', '600', '1500', '600', '400', '300'); time.sleep(1.2); shot(f'N{n}_tab_b'); sh('input', 'swipe', '600', '1500', '600', '400', '300'); time.sleep(1.2); shot(f'N{n}_tab_c')
    prefs(widgetLook=1, **WP); service(False)
    for w in ['시계와 링', '지금 수업', '배터리 링', '하루 수업표', '월간·주간 달력', '주간 달력', '한 주 수업표', '배터리 링과 정보']: pin(w)
    log('놓인 위젯', sorted(set(re.findall(r'Widgets\$(\w+)', sh('dumpsys', 'appwidget').split('Hosts:')[0]))))
    for n in (1, 4, 5):
        prefs(widgetLook=n, **WP); time.sleep(2)
        for q in range(1, 5): home(q); shot(f'P{n}_home{q}')
step('새 위젯', newwidgets)
def ticking():
    """수업이 바뀔 때 위젯이 따라 바뀌는지. 링이 켜져 있을 때와 꺼져 있을 때"""
    prefs(widgetLook=1, **WP); settime('2026-12-23 10:38:50'); home(1); time.sleep(3); shot('Q0_1038'); time.sleep(62); shot('Q1_1039'); time.sleep(62); shot('Q2_1040_rest')
    service(False); settime('2026-12-23 10:48:50'); home(1); time.sleep(3); shot('Q3_off_1048'); time.sleep(75); shot('Q4_off_1049'); time.sleep(60); shot('Q5_off_1050'); log('알람', [l.strip()[:120] for l in sh('dumpsys', 'alarm').split('\n') if 'WIDGET_TICK' in l][:3])
    settime('2026-12-23 23:59:30'); time.sleep(70); home(2); shot('Q6_midnight'); home(1); shot('Q6_midnight1'); settime('2026-12-26 11:00:00'); time.sleep(2); service(True); home(1); time.sleep(2); shot('Q7_saturday'); settime('2026-12-23 10:08:00')
    settime('2026-12-23 10:12:05'); home(1); time.sleep(8); log('CPU % 위젯 8개, 수업 중, 홈 화면', cpu(120)); log('위젯 갱신 뒤 메모리', re.findall(r'TOTAL PSS:\s+\d+', sh('dumpsys', 'meminfo', PKG))); sh('input', 'keyevent', '26'); time.sleep(5); log('CPU % 화면 끔', cpu(60)); sh('input', 'keyevent', '26'); sh('wm', 'dismiss-keyguard'); time.sleep(3); shot('Q9_wake')
    settime('2026-12-23 23:59:30'); home(1); time.sleep(45); shot('Q8_on_midnight1'); home(2); shot('Q8_on_midnight2'); settime('2026-12-23 10:08:00')
step('수업 바뀜', ticking)
def wconfig():
    """위젯마다 따로 고르기"""
    prefs(widgetLook=1, **WP); service(False); app(); tap('위젯', 1); f = f'/data/data/{PKG}/shared_prefs/foldring.xml'
    for _ in range(6): sh('input', 'swipe', '600', '1600', '600', '300', '250'); time.sleep(.5)
    shot('R0_list'); exact('설정'); time.sleep(1.5); shot('R1_config'); tap('계기판', 3); time.sleep(1); shot('R2_picked'); log('파일', sh('ls', '-la', f'/data/data/{PKG}/shared_prefs').strip()[-300:], [l.strip() for l in sh('cat', f).split('\n') if 'widget' in l][:12]); log('고른 디자인', re.findall(r'name="w\d+_widgetLook" value="\d"', sh('cat', f)))
    tap('장면', 3); tap('그림', 5); time.sleep(1); shot('R3_scenes'); exact('네온 도시'); time.sleep(1); shot('R4_neon'); tap('완료', 6); time.sleep(1); home(1); shot('R5_home1'); home(2); shot('R5_home2')
    app(); tap('위젯', 1); log('위젯 탭 메모리', re.findall(r'TOTAL PSS:\s+\d+', sh('dumpsys', 'meminfo', PKG))); sh('input', 'keyevent', '3'); time.sleep(20); log('나간 뒤', re.findall(r'TOTAL PSS:\s+\d+', sh('dumpsys', 'meminfo', PKG))); app(); tap('위젯', 1); tap('놓인 위젯을 모두', 9); time.sleep(1); shot('R6_all'); exact('바꾸기'); time.sleep(2); log('모두 바꿈', re.findall(r'name="w\d+_widgetLook" value="\d"', sh('cat', f)))
step('위젯 고르기', wconfig)
def lastlook():
    root(); screen(1248, 1972); clockset(); prefs(widgetLook=1, **WP); service(False); pin('월간·주간 달력'); home(1); shot('T0_month'); log('주 보기', tap('주 보기', 1)); time.sleep(2); shot('T1_week'); log('월 보기', tap('월 보기', 1)); time.sleep(2); shot('T2_month_again')
    pin('하루 수업표'); screen(2448, 1848); home(1); shot('T3_wide'); screen(1248, 1972); app(); shot('T4_ring'); tap('더보기', 1); shot('T5_more'); tap('수업 시간표', 1); time.sleep(1); shot('T6_lessons'); sh('input', 'keyevent', '4'); time.sleep(1); shot('T7_back')
    service(True); home(1); time.sleep(2); shot('T8_ring_on')
step('마지막 확인', lastlook)
def wmemory():
    """위젯 탭과 위젯 설정을 되풀이해 열어도 메모리가 쌓이지 않는지, 달력의 주 보기 단추"""
    def held():
        q = sh('pidof', PKG).strip(); sh('kill', '-10', q); time.sleep(2); sh('kill', '-10', q); time.sleep(2); x = sh('dumpsys', 'meminfo', PKG)
        return [' '.join(l.split()) for l in x.split('\n') if any(k in l for k in ('Views:', 'Activities:', 'Native Heap:', 'Java Heap:', 'TOTAL PSS'))]
    root(); clockset(); prefs(widgetLook=1, **WP); service(False); pin('월간·주간 달력'); home(1); time.sleep(1); shot('T0_month'); sh('input', 'tap', '793', '176'); time.sleep(2); shot('T1_week'); sh('input', 'tap', '793', '176'); time.sleep(2)
    app(); tap('위젯', 1); log('처음', held())
    for n in range(40): sh('input', 'tap', '237', '1815'); time.sleep(.4); sh('input', 'tap', '624', '1815'); time.sleep(.7)
    log('위젯 탭 40번', held()); shot('T2_tab')
    ids = re.findall(r'id=(\d+)', ''.join(re.findall(r'\[\d+\] id=\d+.*?Widgets', sh('dumpsys', 'appwidget').split('Widgets:')[1], re.S))) or ['2']
    for n in range(20): sh('am', 'start', '-n', PKG + '/.WidgetConfig', '--ei', 'appWidgetId', ids[0]); time.sleep(1.2); sh('input', 'keyevent', '4'); time.sleep(.5)
    log('위젯 설정 20번', ids[:3], held()); sh('input', 'keyevent', '3'); time.sleep(4); log('나간 뒤', held())
step('위젯 메모리', wmemory)
def lessonpage():
    f = f'/data/data/{PKG}/shared_prefs/foldring.xml'; prefs(**MID); service(False); app(); tap('수업 시간표', 4); time.sleep(1); shot('S0_empty'); tap('교시 시간 입력', 2); time.sleep(1); exact('저장'); time.sleep(1); shot('S1_grid')
    exact('화'); time.sleep(1.5); shot('S2_day'); sh('input', 'text', '2-4'); sh('input', 'keyevent', '66'); time.sleep(.5); sh('input', 'keyevent', '66'); time.sleep(.5); sh('input', 'text', '1-1'); time.sleep(.5); shot('S3_typed'); exact('저장'); time.sleep(1); shot('S4_saved'); log('저장된 수업', repr(re.findall(r'name="lessonGrid">([^<]*)<', sh('cat', f))))
    home(1); shot('S5_home'); sh('input', 'tap', '300', '500'); time.sleep(2.5); shot('S6_tapped'); screen(2448, 1848); app(); shot('S7_wide'); home(1); shot('S8_wide_home'); home(2); shot('S8_wide_home2'); app(); sh('input', 'keyevent', '4'); tap('위젯', 1); time.sleep(1); shot('S9_wide_tab'); screen(1248, 1972)
step('수업 시간표', lessonpage)
def upgrade():
    """옛 버전에서 설정을 만든 뒤 새 버전을 덮어 설치한다."""
    if not os.path.exists('ci/old.apk'): log('옛 파일 없음'); return
    new = glob.glob('release/*.apk')[0]; service(False); sh('pm', 'uninstall', PKG)
    log(subprocess.run(['adb', 'install', 'ci/old.apk'], capture_output=True, text=True).stdout.strip()[-10:]); app(); sh('input', 'keyevent', '3')
    prefs(design=3, shape=22, thick=4, side_clock=1, myText='시험', splitHome=True, **{'shape@h': 16}, **MID); service(False); app(); tap('위젯', 1); tap('시계와 링 추가', 2); time.sleep(2); tap('Add to', 1); time.sleep(3); home(1); shot('E00_old_widget'); home(2); shot('E00_old_widget2')
    log(subprocess.run(['adb', 'install', '-r', new], capture_output=True, text=True).stdout.strip()[-10:]); app(); shot('E0_upgraded')
    x = sh('cat', f'/data/data/{PKG}/shared_prefs/foldring.xml'); log('이어진 설정', re.findall(r'name="(?:design|shape|shape@h|thick|side_clock|splitHome)" value="[^"]+"', x), '시험' in x, sh('dumpsys', 'package', PKG).count('versionName=2.2.0'), '위젯', re.findall(r'name="w\d+_widgetLook" value="\d"', x)); home(1); shot('E2_new_widget'); home(2); shot('E2_new_widget2'); service(True); sh('input', 'keyevent', '3'); time.sleep(2); shot('E1_upgraded_ring')
step('덮어 설치', upgrade)
def shizuku():
    """진짜 Shizuku를 설치해 허용부터 아이콘 숨기기까지 해 본다."""
    subprocess.run(['adb', 'unroot'], capture_output=True); time.sleep(5); subprocess.run(['adb', 'wait-for-device'])
    has = lambda: 'granted=true' in ''.join(l for l in sh('dumpsys', 'package', PKG).split('\n') if 'WRITE_SECURE_SETTINGS' in l)
    icons = lambda: (app(), sh('input', 'keyevent', '4'), app(), tap('더보기', 1), tap('휴대폰 아이콘', 3))
    sh('pm', 'revoke', PKG, 'android.permission.WRITE_SECURE_SETTINGS'); log('처음 권한', has())
    icons(); shot('C0_none')
    if not glob.glob('ci/shizuku*.apk'): log('Shizuku 파일 없음'); return
    log('설치', subprocess.run(['adb', 'install', '-r', glob.glob('ci/shizuku*.apk')[0]], capture_output=True, text=True).stdout.strip()[-20:])
    icons(); shot('C1_installed')
    base = sh('pm', 'path', 'moe.shizuku.privileged.api').strip().replace('package:', '').rsplit('/', 1)[0]
    log('시작', sh(f'{base}/lib/x86_64/libshizuku.so')[-200:]); time.sleep(4)
    icons(); shot('C2_running'); tap('3. 폴드 링 허용', 2); time.sleep(3); shot('C3_ask')
    log([t for t, b, c in nodes()][:12])
    tap('Deny', 1)
    time.sleep(2); shot('C4_denied'); log('거절 뒤 권한', has())
    icons(); tap('3. 폴드 링 허용', 2); time.sleep(3); shot('C5_ask2')
    if not tap('Allow all the time', 1): tap('Allow', 1)
    time.sleep(3); shot('C6_allowed'); log('허용 뒤 권한', has())
    tap('Wi-Fi 숨기기', 2); time.sleep(1); shot('C7_hidden'); log('숨긴 아이콘', sh('settings', 'get', 'secure', 'icon_blacklist').strip())
    sh('am', 'force-stop', 'moe.shizuku.privileged.api'); sh('pm', 'uninstall', 'moe.shizuku.privileged.api'); icons(); shot('C8_after_uninstall'); log('Shizuku 지운 뒤', has())
    for _ in range(2): sh('input', 'swipe', '600', '1500', '600', '500', '300'); time.sleep(1)
    b = [b for t, b, c in nodes() if t == '모두 다시 보이기']; shot('C9_bottom')
    if b: sh('input', 'tap', str((b[0][0] + b[0][2]) // 2), str((b[0][1] + b[0][3]) // 2)); time.sleep(1)
    log('되돌린 뒤', sh('settings', 'get', 'secure', 'icon_blacklist').strip())
step('Shizuku', shizuku)
def night(): sh('input', 'keyevent', '26'); time.sleep(2); sh('input', 'keyevent', '26'); time.sleep(2); sh('input', 'keyevent', '82'); time.sleep(1); shot('40_wake')
step('화면 끄고 켜기', night)
def monkey():
    out = sh('monkey', '-p', PKG, '--throttle', '60', '--pct-syskeys', '0', '-s', '7', '--ignore-security-exceptions', '1500', t=300); log('무작위 조작', out.strip()[-160:]); service(True)
step('무작위', monkey)
lc = subprocess.run(['adb', 'logcat', '-d', '-v', 'time'], capture_output=True, text=True, errors='replace').stdout
open('out/fold.log', 'w').write('\n'.join(l for l in lc.split('\n') if 'FoldRing' in l)[-90000:])
i = [m.start() for m in re.finditer('FATAL EXCEPTION', lc)]
open('out/crash.log', 'w').write('\n=====\n'.join(lc[k-100:k+3500] for k in i[:8]))
log('치명적 오류', len(i)); log('메모리', re.findall(r'TOTAL PSS:\s+\d+', sh('dumpsys', 'meminfo', PKG)))
open('out/report.txt', 'w').write('\n'.join(report))
