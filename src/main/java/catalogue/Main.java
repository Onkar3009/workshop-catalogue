package catalogue;

import java.io.PrintStream;

public final class Main {
    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    // Keep the process exit in main so tests can inspect the result safely.
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || (args.length == 1 && args[0].equals("--help"))) {
            out.println("Workshop Catalogue");
            out.println("Usage: java -jar workshop-catalogue.jar [--help]");
            return 0;
        }
        err.println("Unknown arguments. Run with --help.");
        return 2;
    }
}
