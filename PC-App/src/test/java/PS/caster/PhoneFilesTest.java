package PS.caster;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PhoneFilesTest {

    @Test
    void namesFromTheNetworkCannotLeaveTheFolder() {
        assertEquals("passwd", PhoneFiles.safeName("../../etc/passwd"));
        assertEquals("a.exe", PhoneFiles.safeName("C:\\Windows\\a.exe"));
        assertEquals("bashrc", PhoneFiles.safeName(".bashrc"));
        assertEquals("file", PhoneFiles.safeName(".."));
        assertEquals("_nul.txt", PhoneFiles.safeName("nul.txt"));
        assertEquals("a_b.txt", PhoneFiles.safeName("a?b.txt"));
    }

    @Test
    void filesOnThePhonesListAreSavedAndReportedDone(@TempDir Path dir) throws Exception {
        List<String> done = new CopyOnWriteArrayList<>();
        HttpServer phone = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        phone.createContext("/api/pc-remote/outbox", x -> {
            String path = x.getRequestURI().getPath();
            if (path.endsWith("/done")) {
                done.add(x.getRequestURI().getQuery());
            }
            String body = path.endsWith("/file") ? "hello"
                    : path.endsWith("/done") ? "{}"
                    : "{\"files\":[{\"id\":\"1\",\"name\":\"../note.txt\",\"size\":5},"
                    + "{\"id\":\"2\",\"name\":\"cut.txt\",\"size\":50}]}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        phone.start();
        try {
            List<Path> saved = new ArrayList<>();
            PhoneFiles.receive(new CasterApi("127.0.0.1", phone.getAddress().getPort(), "key"), dir, saved::add);
            assertEquals(List.of(dir.resolve("note.txt")), saved);
            assertEquals("hello", Files.readString(dir.resolve("note.txt")));
            assertEquals(List.of("id=1"), done, "a file that arrived short stays on the phone's list");
            try (var left = Files.list(dir)) {
                assertEquals(1, left.count(), "no half-received files are left behind");
            }
        } finally {
            phone.stop(0);
        }
    }

    @Test
    void anExistingFileIsNeverOverwritten(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("a.txt"), "old");
        assertEquals(dir.resolve("a (1).txt"), PhoneFiles.free(dir, "a.txt"));
    }
}
