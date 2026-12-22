"""android-23에 없는 canPerformGestures(0x0101050d)를 빌드된 XML에 넣는다.
build.sh가 자리만 잡아 둔 canRequestTouchExplorationMode(0x010103d7)의 번호를 바꾼다."""
import sys, zipfile, shutil
name = 'res/xml/overlay_service.xml'
src, tmp = sys.argv[1], sys.argv[1] + '.tmp'
with zipfile.ZipFile(src) as a, zipfile.ZipFile(tmp, 'w') as b:
    for i in a.infolist():
        d = a.read(i)
        if i.filename == name:
            old, new = (0x010103d7).to_bytes(4, 'little'), (0x0101050d).to_bytes(4, 'little')
            assert d.count(old) == 1
            d = d.replace(old, new)
        b.writestr(i, d)
shutil.move(tmp, src)
