import pl.accessos.MilaLanguage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

class Diagnostic044 {
    public static void main(String[] args) throws Exception {
        var language = MilaLanguage.INSTANCE;
        var fields = List.of("supply","saver","wifi","network","internet","airplane","ring","media",
            "bluetooth","outputs","microphone","connection","battery","charging","date","time","model","android","storage");
        int miss=0, wrong=0, ok=0, denied=0, index=0;
        var cases = new HashSet<String>();
        for (String line : Files.readAllLines(Path.of(args[0]))) {
            String[] parts=line.split("\t",-1);
            if (parts.length!=2 || !cases.add(parts[1]) || !(fields.contains(parts[0]) || parts[0].equals("-"))) throw new AssertionError();
            String query=parts[1], expected=parts[0], found=language.offline(query);
            var allowed=fields.stream().filter(f->language.permits(query,f)).toList();
            var target=expected.equals("-") ? List.of() : List.of(expected);
            index++;
            if (!target.containsAll(allowed) || found!=null && !expected.equals(found)) wrong++;
            else if (!target.equals(allowed) || !Objects.equals(expected,found==null?"-":found)) miss++;
            else { if(expected.equals("-")) denied++; else ok++; continue; }
            System.out.printf("%02d expected=%s offline=%s allowed=%s%n",index,expected,found,allowed);
        }
        System.out.printf("total=%d correctRead=%d correctRefusal=%d missed=%d wrong=%d%n",index,ok,denied,miss,wrong);
        if (index!=30 || wrong+miss!=0) throw new AssertionError("Review results");
    }
}
