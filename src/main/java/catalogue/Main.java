package catalogue;

import java.io.PrintStream;
import java.nio.file.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("serve")) {
            SpringApplication.run(Main.class);
        } else if (args.length > 0 && args[0].equals("ledger")) {
            Ledger.execute(args);
        } else {
            System.exit(run(args, System.out, System.err));
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            String command = args.length == 0 ? "--help" : args[0];
            if (command.equals("--help") && args.length <= 1) {
                out.println("Workshop Catalogue");
                out.println("Usage: java -jar workshop-catalogue.jar [--help]");
                out.println("import FILE | list | report | export FILE | ledger ... | serve");
                return 0;
            }
            Path state = Path.of("workshops.json");
            Catalogue data = new Catalogue();
            if (Files.exists(state)) data.load(Files.readString(state));
            switch (String.join(" ", command, Integer.toString(args.length))) {
                case "import 2" -> {
                    var report = data.merge(Files.readString(Path.of(args[1])));
                    data.save(state);
                    out.println(report);
                }
                case "export 2" -> data.save(Path.of(args[1]));
                case "list 1" -> out.println(data.json());
                case "report 1" -> out.println(data.totals());
                default -> throw new IllegalArgumentException("Unknown arguments. Run with --help.");
            }
            return 0;
        } catch (Exception e) {
            err.println(e.getMessage());
            return 2;
        }
    }
}
