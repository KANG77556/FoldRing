import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import kr.foldring.app.UpdateFeed;
/** 배포 폴더를 실제 웹 서버로 띄워 확인, 내려받기, 변조 거부까지 검사한다. */
public class FeedTest {
    static String txt; static byte[] apk;
    static void ok(boolean b, String s) { if (!b) throw new AssertionError(s); }
    static void fails(String s, java.util.concurrent.Callable<?> c) throws Exception {
        try { c.call(); } catch (IOException e) { return; } throw new AssertionError(s);
    }
    public static void main(String[] a) throws Exception {
        txt = new String(Files.readAllBytes(Paths.get(a[0], "latest.txt")), "UTF-8");
        String good = txt, name = txt.replaceAll("(?s).*versionName=([^\\n]+).*", "$1");
        apk = Files.readAllBytes(Paths.get(a[0], "FoldRing-" + name + ".apk"));
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", x -> {
            String p = x.getRequestURI().getPath();
            byte[] b = p.equals("/latest.txt") ? txt.getBytes("UTF-8") : p.equals("/FoldRing-" + name + ".apk") ? apk : null;
            x.sendResponseHeaders(b == null ? 404 : 200, b == null ? -1 : b.length);
            if (b != null) x.getResponseBody().write(b);
            x.close();
        });
        s.start();
        try {
            String base = "http://127.0.0.1:" + s.getAddress().getPort() + "/";
            File f = File.createTempFile("ring", ".apk");
            UpdateFeed u = UpdateFeed.fetch(base);
            ok(u.name.equals(name) && u.code > 0 && !u.notes.contains("?"), "정보 읽기");
            u.download(base, f);
            ok(java.util.Arrays.equals(apk, Files.readAllBytes(f.toPath())), "내려받기");
            apk[100] ^= 1;
            fails("변조 거부", () -> { u.download(base, f); return 0; });
            txt = good.replace("versionName=" + name, "versionName=../x"); fails("이름 검사", () -> UpdateFeed.fetch(base));
            txt = good.replaceAll("versionCode=\\d+", "versionCode=x"); fails("번호 검사", () -> UpdateFeed.fetch(base));
            fails("없는 주소", () -> UpdateFeed.fetch(base + "none/"));
            f.delete();
        } finally { s.stop(0); }
        System.out.println("업데이트 통과 6");
    }
}
