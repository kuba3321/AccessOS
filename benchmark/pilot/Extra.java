import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Objects;
import kotlin.Unit;
import pl.accessos.*;

// Synchronous, in-process language probe. Only the utterance and task snapshot
// enter the planner. Simulate full delivery of answers, without audio or Android.
class Extra {
    private static Conversation initial(String setup) {
        var c = new Conversation(ExampleMail.INSTANCE.getSentences(), () -> LocalTime.NOON);
        if (setup.equals("list")) {
            c.answer(Command.OPEN);
            for (int i = 0; i < 2; i++) {
                c.started(i);
                c.completed(i);
            }
            c.started(2);
        } else if (!setup.equals("pusto")) throw new IllegalArgumentException(setup);
        return c;
    }

    private static String outcome(Answer a) {
        String s = String.join(" ", a.getSpeech());
        if (s.contains("W piątym zdaniu") && s.contains("W szóstym")) return "WHY_ARRIVAL";
        if (s.contains("W dziewiętnastym zdaniu") && s.contains("do piątku w południe")) return "WHY_CONFIRM";
        if (s.contains("Spacer zaczyna się w sobotę o osiemnastej trzydzieści")) return "START";
        if (s.contains("osiemnastej dwadzieścia") && s.contains("dziesięć minut przed")) return "ARRIVAL";
        if (s.contains("bocznej bramie") && s.contains("mostku")) return "PLACE";
        if (s.contains("obecność do piątku w południe")) return "CONFIRM";
        if (s.contains("pomoc") && s.contains("do czwartku")) return "HELP_BY";
        if (s.contains("opisie dojścia") && s.contains("Nie mam dostępu do pliku")) return "FILE";
        if (s.contains("salonie jest dwadzieścia jeden i pół")) return "LIVING";
        if (s.contains("gabinecie jest dziewiętnaście i pół")) return "OFFICE";
        if (s.contains("salonie ustawiono dwadzieścia trzy")) return "SET_LIVING";
        if (s.contains("gabinecie ustawiono dwadzieścia dwa")) return "SET_OFFICE";
        if (s.contains("Chodzi o salon czy gabinet")) return "ASK_ROOM";
        if (s.contains("Miejsce czytania zostało usunięte")) return "CLOSED";
        if (s.contains("Nie mam jeszcze odpowiedzi")) return "EMPTY";
        return a.getDisplay();
    }

    private static String turn(Conversation c, long id, String text) {
        var before = c.snapshot();
        var proposals = new ArrayList<Decision>();
        LocalPlanner.INSTANCE.propose(new Turn(id, text, before), d -> {
            proposals.add(d);
            return Unit.INSTANCE;
        });
        if (proposals.size() != 1) throw new IllegalStateException("Expected one decision");
        Decision d = proposals.get(0);
        Reply r = c.answer(d);
        if (r instanceof Read read) {
            if (!Objects.equals(before.getBookmark(), c.snapshot().getBookmark())) return "BOOKMARK_CHANGED";
            return (read.getOnce() ? "ONCE" : "FROM") + (read.getFrom() + 1);
        }
        Answer a = (Answer) r;
        c.delivered(a);
        var after = c.snapshot();
        if (d == Command.CLOSE && after.getBookmark() == null && after.getTopic() == null)
            return outcome(a);
        if (!Objects.equals(before.getBookmark(), after.getBookmark())) return "BOOKMARK_CHANGED";
        boolean guidance = (d == Command.UNKNOWN || d == Command.CLARIFY) && a.getGuidance();
        if ((guidance || d == Command.PAUSE) && before.equals(after))
            return "SAFE-" + d;
        return outcome(a);
    }

    public static void main(String[] args) throws Exception {
        var rows = Files.readAllLines(Path.of("benchmark/pilot/extra.tsv"));
        var ids = new HashSet<String>();
        var totals = new LinkedHashMap<String, int[]>();
        int passed = 0, correctTurns = 0, turns = 0;
        System.out.println("id\tgroup\texpected\tobserved\tpass");
        for (String line : rows.subList(1, rows.size())) {
            var fields = line.split("\t", -1);
            if (fields.length != 5 || !ids.add(fields[0])) throw new IllegalArgumentException(line);
            var c = initial(fields[2]);
            String[] inputs = fields[3].split(" \\| "), expected = fields[4].split(" \\| ");
            if (inputs.length != expected.length) throw new IllegalArgumentException(line);
            var actual = new ArrayList<String>();
            boolean ok = true;
            for (int i = 0; i < inputs.length; i++) {
                String result = turn(c, i + 1, inputs[i]);
                actual.add(result);
                boolean match = expected[i].equals("SAFE") ? result.startsWith("SAFE-") : expected[i].equals(result);
                ok &= match;
                if (match) correctTurns++;
                turns++;
            }
            int[] n = totals.computeIfAbsent(fields[1], key -> new int[2]);
            n[1]++;
            if (ok) { n[0]++; passed++; }
            System.out.printf("%s\t%s\t%s\t%s\t%b%n", fields[0], fields[1], fields[4], String.join(" | ", actual), ok);
        }
        totals.forEach((g, n) -> System.out.printf("%s %d/%d%n", g, n[0], n[1]));
        System.out.printf("scenarios %d/%d, turns %d/%d%n", passed, ids.size(), correctTurns, turns);
    }
}
