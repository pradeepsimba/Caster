package PS.caster;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Fetches the files the owner chose to send from the phone and saves them in Downloads/Caster. */
final class PhoneFiles {

    private PhoneFiles() {
    }

    static Path folder() {
        return Path.of(System.getProperty("user.home"), "Downloads", "Caster");
    }

    /** One look at the phone's list: downloads everything on it into {@code folder}. */
    static void receive(CasterApi api, Path folder, java.util.function.Consumer<Path> saved)
            throws IOException, InterruptedException {
        CasterApi.Result list = api.get("/api/pc-remote/outbox", 5000);
        JsonObject o = list.ok() ? list.json() : new JsonObject();
        if (!o.has("files") || !o.get("files").isJsonArray()) {
            return; // an older phone app, or not reachable
        }
        for (JsonElement e : o.getAsJsonArray("files")) {
            JsonObject file = e.getAsJsonObject();
            String id = CasterApi.enc(file.get("id").getAsString());
            long size = file.get("size").getAsLong();
            Files.createDirectories(folder);
            Path part = Files.createTempFile(folder, "receiving", ".part");
            try {
                int status = api.download("/api/pc-remote/outbox/file?id=" + id, part);
                if (status != 200 || size >= 0 && Files.size(part) != size) {
                    continue; // stays on the phone's list and is tried again
                }
                Path target = free(folder, safeName(file.get("name").getAsString()));
                Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
                api.post("/api/pc-remote/outbox/done?id=" + id, "text/plain", new byte[0], 5000);
                saved.accept(target);
            } finally {
                Files.deleteIfExists(part);
            }
        }
    }

    /** The name comes from the network: keep only a plain file name that every OS accepts. */
    static String safeName(String name) {
        String s = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
                .replaceAll("[\\p{Cntrl}:*?\"<>|]", "_")
                .replaceAll("^[. ]+|[. ]+$", "");
        if (s.length() > 150) {
            s = s.substring(s.length() - 150);
        }
        if (s.matches("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?")) {
            s = "_" + s;
        }
        return s.isEmpty() ? "file" : s;
    }

    /** {@code folder/name}, or "name (1)" and so on if that is taken: nothing is ever overwritten. */
    static Path free(Path folder, String name) {
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        Path p = folder.resolve(name);
        for (int i = 1; Files.exists(p); i++) {
            p = folder.resolve(stem + " (" + i + ")" + ext);
        }
        return p;
    }
}
