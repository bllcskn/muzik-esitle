package tr.muzikesitle.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Eşitleme tercihleri. Hangi cihazda değiştirilirse değiştirilsin, bağlanınca ikisine de geçer. */
public final class Options {
    public static final int KEEP = 0, HIGH = 1, SMALL = 2;

    /** Tercihlerin saklandığı yer. */
    public interface Store {
        Options get();
        void set(Options o);
    }

    public final int priority, revision;
    public final boolean preview, extras;

    public Options(int priority, boolean preview, boolean extras, int revision) {
        this.priority = priority >= KEEP && priority <= SMALL ? priority : KEEP;
        this.preview = preview;
        this.extras = extras;
        this.revision = revision;
    }

    /** Son değiştirilen geçerlidir. Eşitlikte telefon esas alınır; saatler farklı olabileceği için sayaç kullanılır. */
    static Options newer(Options phone, Options car) {
        return car.revision > phone.revision ? car : phone;
    }

    void write(DataOutputStream out) throws IOException {
        out.writeInt(priority);
        out.writeBoolean(preview);
        out.writeBoolean(extras);
        out.writeInt(revision);
    }

    static Options read(DataInputStream in) throws IOException {
        return new Options(in.readInt(), in.readBoolean(), in.readBoolean(), in.readInt());
    }

    boolean same(Options o) {
        return priority == o.priority && preview == o.preview && extras == o.extras && revision == o.revision;
    }
}
