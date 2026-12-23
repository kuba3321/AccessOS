import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import pl.accessos.*;

// Replay the same text and the frozen Vosk hypotheses. This does not run ASR.
class Pairs {
    private static String decide(String words) {
        var proposals = new ArrayList<Decision>();
        LocalPlanner.INSTANCE.interpret(words, d -> {
            proposals.add(d);
            return Unit.INSTANCE;
        });
        if (proposals.size() != 1) throw new IllegalStateException("Decision count");
        return proposals.get(0).toString();
    }

    public static void main(String[] args) throws Exception {
        var rows = Files.readAllLines(Path.of("benchmark/baseline/wyniki.tsv"));
        if (rows.size() != 41) throw new IllegalStateException("Expected 40 samples");
        System.out.println("kind\texpected\ton_text\ton_asr");
        for (String kind : List.of("known", "variant")) {
            int n=0, text=0, asr=0;
            for (String row : rows.subList(1, rows.size())) {
                String[] parts = row.split("\t", -1);
                if (!kind.equals(parts[0])) continue;
                String actual = decide(parts[2]), recognized = decide(parts[3]);
                System.out.printf("%s\t%s\t%s\t%s%n", kind, parts[1], actual, recognized);
                n++;
                if (parts[1].equals(actual)) text++;
                if (parts[1].equals(recognized)) asr++;
            }
            if (n != 20) throw new IllegalStateException("Expected 20 " + kind);
            System.out.printf("%s: text %d/%d, asr %d/%d%n", kind, text, n, asr, n);
        }
    }
}
