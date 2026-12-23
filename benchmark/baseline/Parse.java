import java.io.*;
import java.nio.charset.StandardCharsets;
import pl.accessos.OfflineDemo;

// Exercise the actual compiled 0.2.0 interpreter, without modifying the Android project.
class Parse {
    public static void main(String[] args) throws IOException {
        var reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            System.out.println(OfflineDemo.INSTANCE.parse(line).name());
        }
    }
}
