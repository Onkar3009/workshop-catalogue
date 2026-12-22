package catalogue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MainTest {
    @Test
    void helpShowsTheLaunchCommandAndSucceeds() {
        var output = new ByteArrayOutputStream();
        var errors = new ByteArrayOutputStream();
        int code = Main.run(new String[]{"--help"}, new PrintStream(output), new PrintStream(errors));

        assertEquals(0, code);
        assertTrue(output.toString().contains("java -jar workshop-catalogue.jar [--help]"));
        assertEquals(0, errors.size());
    }
}
