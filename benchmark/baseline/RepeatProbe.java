import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import kotlin.jvm.functions.*;
import pl.accessos.*;

// Probe of unmodified 0.2.0 classes. Synthetic clock and audio adapters. No microphone.
class RepeatProbe {
    public static void main(String[] args) {
        List<String> queued = new ArrayList<>();
        var mic = new Microphone() {
            public void cancel() {}
            public void listen(Function0<Unit> ready, Function1<? super Heard, Unit> result) {
                throw new AssertionError("Unexpected microphone");
            }
        };
        var silent = new Voice() {
            public void stop() {}
            public void say(String text, float speed, Function0<Unit> started, Function1<? super Boolean, Unit> done) {
                queued.add(text);  // Intentionally do not invoke started or done.
            }
        };
        var conversation = new Conversation(List.of("Test."), () -> LocalTime.NOON);
        var session = new Session(mic, silent, screen -> Unit.INSTANCE, signal -> Unit.INSTANCE,
                                  conversation, OfflineDemo.INSTANCE);
        session.command("godzina");
        session.stop(false);
        session.command("powtórz");
        if (queued.size() != 2) throw new AssertionError("Unexpected result count");
        System.out.println("started=0, queued=" + queued.size());
        System.out.println("replay_of_never_started=" + queued.get(0).equals(queued.get(1)));
        session.stop(true);
        session.command("powtórz");
        System.out.println("same_after_clear=" + queued.get(0).equals(queued.get(2)));
    }
}
