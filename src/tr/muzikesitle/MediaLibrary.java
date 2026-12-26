package tr.muzikesitle;

import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.provider.MediaStore;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import tr.muzikesitle.core.Library;
import tr.muzikesitle.core.MusicFiles;

/** Künyeleri Android'in medya kitaplığından alır; orada olmayan dosyayı kendisi okur. */
class MediaLibrary implements Library {
    private static final long READ_BUDGET_MS = 45_000;
    private final Context context;

    MediaLibrary(Context c) {
        context = c.getApplicationContext();
    }

    private Map<String, MusicFiles.Entry> index() {
        Map<String, MusicFiles.Entry> out = new HashMap<>();
        String[] cols = {MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION};
        try (Cursor c = context.getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, null, null, null)) {
            while (c != null && c.moveToNext())
                if (c.getString(0) != null)
                    out.put(c.getString(0), new MusicFiles.Entry(c.getString(0), 0, 0, c.getString(1), c.getString(2), c.getLong(3)));
        } catch (RuntimeException ignored) {
            // Kitaplık yanıt vermezse dosyalar tek tek okunur.
        }
        return out;
    }

    @Override
    public List<MusicFiles.Entry> scan(File root) throws IOException {
        Map<String, MusicFiles.Entry> index = index();
        List<MusicFiles.Entry> out = new ArrayList<>();
        long end = System.currentTimeMillis() + READ_BUDGET_MS;
        for (MusicFiles.Entry e : MusicFiles.scan(root)) {
            File f = new File(root, e.path);
            MusicFiles.Entry tags = index.get(f.getAbsolutePath());
            if ((tags == null || tags.duration <= 0) && System.currentTimeMillis() < end) tags = read(f);
            out.add(tags == null ? e : new MusicFiles.Entry(e.path, e.size, e.modified, tags.title, tags.artist, tags.duration));
        }
        return out;
    }

    @Override
    public List<MusicFiles.Entry> elsewhere(File root) {
        List<MusicFiles.Entry> out = new ArrayList<>();
        String inside = root.getAbsolutePath() + "/", volume = volume(inside);
        for (MusicFiles.Entry e : index().values()) {
            File f = new File(e.path);
            // Zil sesi ve sesli mesaj gibi kısa sesler şarkı sayılmaz; kitaplıktaki eski kayıtlara güvenilmez.
            if (e.path.startsWith(volume) && !e.path.startsWith(inside) && e.duration > 45_000
                    && MusicFiles.isAudio(f.getName()) && f.isFile())
                out.add(new MusicFiles.Entry(e.path, f.length(), 0, e.title, e.artist, e.duration));
        }
        return out;
    }

    /** "/storage/emulated/0/" ya da "/storage/XXXX-XXXX/" */
    private static String volume(String path) {
        int slashes = path.startsWith("/storage/emulated/") ? 4 : 3, i = -1;
        while (slashes-- > 0 && (i = path.indexOf('/', i + 1)) >= 0) { }
        return i < 0 ? path : path.substring(0, i + 1);
    }

    private static MusicFiles.Entry read(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return new MusicFiles.Entry(f.getPath(), 0, 0, r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST), ms == null ? 0 : Long.parseLong(ms));
        } catch (RuntimeException e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }
}
