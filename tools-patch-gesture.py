"""android-23에 없는 canPerformGestures(0x0101050d)를 빌드된 XML에 넣는다.
build.sh가 자리만 잡아 둔 canRequestTouchExplorationMode(0x010103d7)의 번호를 바꾼다.
canTakeScreenshot(0x0101060f)도 canRequestFilterKeyEvents(0x010103d9) 자리를 같은 방법으로 쓴다."""
import sys, zipfile, shutil
name = 'res/xml/overlay_service.xml'
src, tmp = sys.argv[1], sys.argv[1] + '.tmp'
with zipfile.ZipFile(src) as a, zipfile.ZipFile(tmp, 'w') as b:
    for i in a.infolist():
        d = a.read(i)
        if i.filename == name:
            for old, new in ((0x010103d7, 0x0101050d), (0x010103d9, 0x0101060f)):
                old, new = old.to_bytes(4, 'little'), new.to_bytes(4, 'little')
                assert d.count(old) == 1
                d = d.replace(old, new)
        b.writestr(i, d)
shutil.move(tmp, src)
