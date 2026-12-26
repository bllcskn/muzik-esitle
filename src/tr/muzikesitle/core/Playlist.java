package tr.muzikesitle.core;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Telefondaki çalma listesini araçtaki dosya yerlerine göre yeniden yazar. */
final class Playlist {
    private Playlist() {}

    static String decode(byte[] b) {
        String s;
        try {
            s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            s = new String(b, Charset.forName("windows-1254"));
        }
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }

    /**
     * @param where  telefondaki yol (anahtar) -> araçtaki yol; "/" ile başlıyorsa klasörün dışındadır
     * @param byName dosya adı (anahtar) -> telefondaki yol (anahtar); ad tek değilse ""
     * @return hiçbir şarkı araçta yoksa null
     */
    static String rewrite(String text, String listPath, String phoneRoot, Map<String, String> where, Map<String, String> byName) {
        String dir = listPath.substring(0, listPath.lastIndexOf('/') + 1);
        StringBuilder out = new StringBuilder();
        boolean any = false;
        for (String line : text.split("\\r\\n|\\n|\\r")) {
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("#")) {
                String car = find(t.replace('\\', '/'), dir, phoneRoot, where, byName);
                if (car != null) {
                    any = true;
                    line = car.startsWith("/") ? car : relative(dir, car);
                }
            }
            out.append(line).append('\n');
        }
        return any ? out.toString() : null;
    }

    private static String find(String s, String dir, String phoneRoot, Map<String, String> where, Map<String, String> byName) {
        if (s.startsWith("file://")) {
            s = s.substring(7);
            try {
                s = java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8");
            } catch (Exception ignored) { }
        }
        String path = s;
        String alias = phoneRoot.replace("/storage/emulated/0", "/sdcard");
        if (s.startsWith(phoneRoot + "/")) path = s.substring(phoneRoot.length() + 1);
        else if (s.startsWith(alias + "/")) path = s.substring(alias.length() + 1);
        else if (!s.startsWith("/")) path = normalize(dir + s);
        String car = where.get(MusicFiles.key(path));
        if (car != null) return car;
        String only = byName.get(MusicFiles.key(s.substring(s.lastIndexOf('/') + 1)));
        return only == null || only.isEmpty() ? null : where.get(only);
    }

    private static String normalize(String p) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (String x : p.split("/")) {
            if (x.equals("..")) {
                if (!out.isEmpty()) out.remove(out.size() - 1);
            } else if (!x.isEmpty() && !x.equals(".")) out.add(x);
        }
        return String.join("/", out);
    }

    static String relative(String fromDir, String to) {
        String up = "", d = fromDir;
        while (!to.startsWith(d)) {
            up += "../";
            d = d.substring(0, d.lastIndexOf('/', d.length() - 2) + 1);
        }
        return up + to.substring(d.length());
    }
}
