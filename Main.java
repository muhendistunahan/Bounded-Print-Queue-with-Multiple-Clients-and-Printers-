import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Driver program for the Bounded Print Queue simulation.
// Usage: java Main [P C K J [prodMin prodMax printMin printMax [fair [verbose]]]]
public class Main {
    // Default configuration constants
    public static final int DEFAULT_P = 4;          // clients (> 0)
    public static final int DEFAULT_C = 3;          // printers (> 0)
    public static final int DEFAULT_K = 5;          // queue capacity (> 0)
    public static final int DEFAULT_J = 10;         // jobs per client (>= 0)
    public static final int DEFAULT_PROD_MIN = 5;   // ms
    public static final int DEFAULT_PROD_MAX = 20;  // ms
    public static final int DEFAULT_PRINT_MIN = 15; // ms
    public static final int DEFAULT_PRINT_MAX = 40; // ms
    public static final boolean DEFAULT_FAIR = true;
    public static final boolean DEFAULT_VERBOSE = true;

    public static class RunSummary {
        public boolean passed;
        public long durationMs;
        public int expectedJobs;
        public int completedJobs;
        public int maxQueueSize;
        public int fullCount;
        public int emptyCount;
        public int maxConcurrentPrinters;
        public boolean fifoOk;
        public boolean completionOrderDiffers;
        public String errorMsg;
    }

    public static void main(String[] args) throws Exception {
        int P = DEFAULT_P;
        int C = DEFAULT_C;
        int K = DEFAULT_K;
        int J = DEFAULT_J;
        int prodMin = DEFAULT_PROD_MIN;
        int prodMax = DEFAULT_PROD_MAX;
        int printMin = DEFAULT_PRINT_MIN;
        int printMax = DEFAULT_PRINT_MAX;
        boolean fair = DEFAULT_FAIR;
        boolean verbose = DEFAULT_VERBOSE;

        if (args.length > 0 && (args[0].equals("-h") || args[0].equals("--help"))) {
            System.out.println("Usage: java Main [P C K J [prodMin prodMax printMin printMax [fair [verbose]]]]");
            System.out.println("Example: java Main 4 3 5 10 5 20 15 40 true true");
            return;
        }

        if (args.length >= 4) {
            P = Integer.parseInt(args[0]);
            C = Integer.parseInt(args[1]);
            K = Integer.parseInt(args[2]);
            J = Integer.parseInt(args[3]);
        }
        if (args.length >= 8) {
            prodMin = Integer.parseInt(args[4]);
            prodMax = Integer.parseInt(args[5]);
            printMin = Integer.parseInt(args[6]);
            printMax = Integer.parseInt(args[7]);
        }
        if (args.length >= 9) {
            fair = Boolean.parseBoolean(args[8]);
        }
        if (args.length >= 10) {
            verbose = Boolean.parseBoolean(args[9]);
        }

        System.out.println("Running simulation: P=" + P + ", C=" + C + ", K=" + K + ", J=" + J
                + ", produceDelay=" + prodMin + "-" + prodMax + "ms"
                + ", printDelay=" + printMin + "-" + printMax + "ms, fair=" + fair);

        RunSummary res = runSimulation(P, C, K, J, prodMin, prodMax, printMin, printMax, fair, verbose, 2366640L);

        System.out.println("\n--- Summary ---");
        System.out.println("Result: " + (res.passed ? "PASS" : "FAIL (" + res.errorMsg + ")"));
        System.out.println("Elapsed time: " + res.durationMs + " ms");
        System.out.println("Ordinary jobs completed: " + res.completedJobs + " / " + res.expectedJobs);
        System.out.println("Max queue size observed: " + res.maxQueueSize + " / " + K
                + " (full hits=" + res.fullCount + ", empty hits=" + res.emptyCount + ")");
        System.out.println("FIFO removal order verified: " + res.fifoOk);
        System.out.println("Max concurrent printers: " + res.maxConcurrentPrinters + " / " + C);
        System.out.println("Completion order differed from FIFO: " + res.completionOrderDiffers);

        if (!res.passed) {
            System.exit(1);
        }
    }

    public static RunSummary runSimulation(int P, int C, int K, int J,
                                           int prodMin, int prodMax,
                                           int printMin, int printMax,
                                           boolean fair, boolean verbose, long baseSeed) throws InterruptedException {
        if (P <= 0 || C <= 0 || K <= 0 || J < 0) {
            throw new IllegalArgumentException("P, C, K must be > 0 and J must be >= 0.");
        }
        if (prodMin < 0 || prodMax < prodMin || printMin < 0 || printMax < printMin) {
            throw new IllegalArgumentException("Invalid delay range.");
        }

        BoundedPrintQueue queue = new BoundedPrintQueue(K, fair, true);
        Printer.PrintTracker tracker = new Printer.PrintTracker();

        Client[] clients = new Client[P];
        Thread[] clientThreads = new Thread[P];
        Printer[] printers = new Printer[C];
        Thread[] printerThreads = new Thread[C];

        for (int i = 0; i < C; i++) {
            printers[i] = new Printer(i + 1, queue, printMin, printMax, verbose, baseSeed + 500 + i, tracker);
            printerThreads[i] = new Thread(printers[i], "Printer-" + (i + 1));
        }
        for (int i = 0; i < P; i++) {
            clients[i] = new Client(i + 1, J, queue, prodMin, prodMax, verbose, baseSeed + i);
            clientThreads[i] = new Thread(clients[i], "Client-" + (i + 1));
        }

        long start = System.currentTimeMillis();

        for (Thread t : printerThreads) {
            t.start();
        }
        for (Thread t : clientThreads) {
            t.start();
        }

        // Wait until all clients finish creating their jobs
        for (Thread t : clientThreads) {
            t.join();
        }

        // Insert one stop job for each printer
        for (int i = 1; i <= C; i++) {
            PrintJob stop = PrintJob.createStopJob(i);
            if (verbose) {
                System.out.println("[Main] putting " + stop.getId());
            }
            queue.put(stop);
        }

        // Wait for all printers to finish remaining jobs and stop
        for (Thread t : printerThreads) {
            t.join();
        }

        long elapsed = System.currentTimeMillis() - start;

        return verify(P, C, K, J, elapsed, queue, clients, printers, tracker);
    }

    private static RunSummary verify(int P, int C, int K, int J, long elapsed,
                                     BoundedPrintQueue queue, Client[] clients,
                                     Printer[] printers, Printer.PrintTracker tracker) {
        RunSummary res = new RunSummary();
        res.durationMs = elapsed;
        res.expectedJobs = P * J;
        res.maxQueueSize = queue.getMaxSizeReached();
        res.fullCount = queue.getFullCount();
        res.emptyCount = queue.getEmptyCount();
        res.maxConcurrentPrinters = tracker.getMaxConcurrent();

        List<String> errors = new ArrayList<>();

        for (int i = 0; i < clients.length; i++) {
            if (clients[i].getError() != null) {
                errors.add("Client-" + (i + 1) + " threw " + clients[i].getError());
            }
        }
        for (int i = 0; i < printers.length; i++) {
            if (printers[i].getError() != null) {
                errors.add("Printer-" + (i + 1) + " threw " + printers[i].getError());
            }
            if (printers[i].getStopsReceived() != 1) {
                errors.add("Printer-" + (i + 1) + " got " + printers[i].getStopsReceived() + " stop jobs");
            }
        }

        if (queue.hasBoundsError() || res.maxQueueSize > K) {
            errors.add("Queue size went out of [0, " + K + "]");
        }

        // Build expected ordinary job IDs
        Set<String> expected = new HashSet<>();
        for (int p = 1; p <= P; p++) {
            for (int j = 1; j <= J; j++) {
                expected.add("C" + p + "-" + j);
            }
        }

        List<String> allSubmitted = new ArrayList<>();
        for (Client c : clients) {
            allSubmitted.addAll(c.getSubmitted());
        }
        List<String> allRemoved = new ArrayList<>();
        List<String> allCompleted = new ArrayList<>();
        for (Printer pr : printers) {
            allRemoved.addAll(pr.getRemoved());
            allCompleted.addAll(pr.getCompleted());
        }

        res.completedJobs = allCompleted.size();

        checkExactOnce("submitted", allSubmitted, expected, errors);
        checkExactOnce("removed", allRemoved, expected, errors);
        checkExactOnce("completed", allCompleted, expected, errors);

        // Verify FIFO: takeOrder must match putOrder index by index
        List<String> putOrder = queue.getPutOrder();
        List<String> takeOrder = queue.getTakeOrder();
        res.fifoOk = putOrder.equals(takeOrder) && putOrder.size() == (P * J + C);
        if (!res.fifoOk) {
            errors.add("FIFO mismatch between putOrder and takeOrder");
        }

        // Check if completion order differed from FIFO removal order (ordinary jobs only)
        List<String> ordinaryTakes = new ArrayList<>();
        for (String id : takeOrder) {
            if (!id.startsWith("STOP-")) {
                ordinaryTakes.add(id);
            }
        }
        res.completionOrderDiffers = !ordinaryTakes.equals(tracker.getCompletionOrder());

        res.passed = errors.isEmpty();
        res.errorMsg = String.join("; ", errors);
        return res;
    }

    private static void checkExactOnce(String label, List<String> list, Set<String> expected, List<String> errors) {
        Map<String, Integer> counts = new HashMap<>();
        for (String id : list) {
            counts.put(id, counts.getOrDefault(id, 0) + 1);
        }
        if (list.size() != expected.size() || counts.size() != expected.size()) {
            errors.add(label + " count mismatch (got " + list.size() + ", expected " + expected.size() + ")");
            return;
        }
        for (String id : expected) {
            if (counts.getOrDefault(id, 0) != 1) {
                errors.add(label + " missing or duplicate job: " + id);
                return;
            }
        }
    }
}
