import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Semaphore;

// Consumer thread: takes jobs from the queue, prints them outside the critical section,
// and stops when it receives a stop job.
public class Printer implements Runnable {
    private final int printerId;
    private final BoundedPrintQueue queue;
    private final int minDelay;
    private final int maxDelay;
    private final boolean verbose;
    private final Random rand;

    // Shared stats to verify concurrent printing and completion order (uses only a Semaphore)
    private final PrintTracker tracker;

    private final List<String> removed = new ArrayList<>();
    private final List<String> completed = new ArrayList<>();
    private int stopsReceived = 0;
    private Throwable error = null;

    // Small helper class to track active printers concurrently without synchronized/atomics
    public static class PrintTracker {
        private final Semaphore lock = new Semaphore(1, true);
        private int activePrinters = 0;
        private int maxConcurrent = 0;
        private final List<String> completionOrder = new ArrayList<>();

        public int startPrinting() throws InterruptedException {
            lock.acquire();
            try {
                activePrinters++;
                if (activePrinters > maxConcurrent) {
                    maxConcurrent = activePrinters;
                }
                return activePrinters;
            } finally {
                lock.release();
            }
        }

        public void finishPrinting(String jobId) throws InterruptedException {
            lock.acquire();
            try {
                activePrinters--;
                completionOrder.add(jobId);
            } finally {
                lock.release();
            }
        }

        public int getMaxConcurrent() {
            return maxConcurrent;
        }

        public List<String> getCompletionOrder() {
            return completionOrder;
        }
    }

    public Printer(int printerId, BoundedPrintQueue queue, int minDelay, int maxDelay,
                   boolean verbose, long seed, PrintTracker tracker) {
        this.printerId = printerId;
        this.queue = queue;
        this.minDelay = minDelay;
        this.maxDelay = maxDelay;
        this.verbose = verbose;
        this.rand = new Random(seed);
        this.tracker = tracker;
    }

    @Override
    public void run() {
        try {
            while (true) {
                PrintJob job = queue.take();
                if (job.isStopJob()) {
                    stopsReceived++;
                    if (verbose) {
                        System.out.println("[Printer-" + printerId + "] got " + job.getId() + ", exiting");
                    }
                    break;
                }

                removed.add(job.getId());

                // Printing happens outside the queue critical section
                int active = tracker.startPrinting();
                if (verbose) {
                    System.out.println("[Printer-" + printerId + "] started printing " + job.getId()
                            + " (active printers: " + active + ")");
                }

                int delay = pickDelay();
                if (delay > 0) {
                    Thread.sleep(delay);
                }

                tracker.finishPrinting(job.getId());
                completed.add(job.getId());
                if (verbose) {
                    System.out.println("[Printer-" + printerId + "] finished " + job.getId());
                }
            }
        } catch (Throwable t) {
            error = t;
            if (t instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private int pickDelay() {
        if (maxDelay <= 0) return 0;
        if (minDelay == maxDelay) return minDelay;
        return minDelay + rand.nextInt(maxDelay - minDelay + 1);
    }

    public List<String> getRemoved() {
        return removed;
    }

    public List<String> getCompleted() {
        return completed;
    }

    public int getStopsReceived() {
        return stopsReceived;
    }

    public Throwable getError() {
        return error;
    }
}
