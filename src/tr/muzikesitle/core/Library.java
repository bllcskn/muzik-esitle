package tr.muzikesitle.core;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Şarkı listesini künyeleriyle birlikte verir. Android'de künyeler medya kitaplığından gelir. */
public interface Library {
    List<MusicFiles.Entry> scan(File root) throws IOException;

    /** Aynı depolamada ama seçili klasörün dışında duran şarkılar. */
    List<MusicFiles.Entry> elsewhere(File root);

    /** Künyesiz, yalnızca dosyalara bakan hali. */
    Library PLAIN = new Library() {
        @Override public List<MusicFiles.Entry> scan(File root) throws IOException { return MusicFiles.scan(root); }
        @Override public List<MusicFiles.Entry> elsewhere(File root) { return new ArrayList<>(); }
    };
}
