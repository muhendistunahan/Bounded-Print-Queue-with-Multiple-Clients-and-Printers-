// Test runner for BoundedPrintQueue covering edge cases, validation,
// interruption handling, concurrency, and stress runs (fair vs non-fair).
public class QueueTest {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("Running BoundedPrintQueue tests...\n");

        testInvalidCapacityAndNull();
        testInterruptSafety();

        // Edge case: 0 jobs per client
        runCase("J=0 (no ordinary jobs)", 4, 3, 2, 0, 0, 0, 0, 0, true, 1, false);

        // Minimal case: 1 client, 1 printer, capacity 1
        runCase("Single slot P=1 C=1 K=1", 1, 1, 1, 20, 1, 3, 1, 3, true, 1, false);

        // Single-slot contention with multiple clients & printers
        runCase("Single slot P=4 C=4 K=1", 4, 4, 1, 25, 1, 4, 3, 8, true, 1, true);

        // Balanced normal run
        runCase("Balanced P=4 C=3 K=5", 4, 3, 5, 15, 3, 10, 15, 35, true, 1, true);

        // Producer-heavy (queue fills up frequently)
        runCase("Producer-heavy P=8 C=2 K=3", 8, 2, 3, 20, 0, 2, 8, 16, true, 1, true);

        // Consumer-heavy (queue empties frequently)
        runCase("Consumer-heavy P=2 C=8 K=4", 2, 8, 4, 20, 8, 16, 0, 2, true, 1, false);

        // High-contention 0ms stress test: fair vs non-fair (10 runs x 2000 jobs = 20,000 jobs each)
        runCase("Stress 0ms Fair (10x)", 8, 8, 4, 250, 0, 0, 0, 0, true, 10, false);
        runCase("Stress 0ms Non-Fair (10x)", 8, 8, 4, 250, 0, 0, 0, 0, false, 10, false);

        System.out.println("\nFinished: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testInvalidCapacityAndNull() throws InterruptedException {
        try {
            boolean threwCap = false;
            try {
                new BoundedPrintQueue(0);
            } catch (IllegalArgumentException e) {
                threwCap = true;
            }
            if (!threwCap) throw new RuntimeException("capacity=0 did not throw");

            BoundedPrintQueue q = new BoundedPrintQueue(2);
            boolean threwNull = false;
            try {
                q.put(null);
            } catch (IllegalArgumentException e) {
                threwNull = true;
            }
            if (!threwNull) throw new RuntimeException("put(null) did not throw");

            // Make sure no permit was lost after rejecting null
            PrintJob a = new PrintJob(1, 1);
            PrintJob b = new PrintJob(1, 2);
            q.put(a);
            q.put(b);
            if (!q.take().equals(a) || !q.take().equals(b)) {
                throw new RuntimeException("FIFO failed after null check");
            }
            System.out.println("[PASS] Invalid capacity & null rejection");
            passed++;
        } catch (Throwable t) {
            System.out.println("[FAIL] Invalid capacity & null rejection: " + t.getMessage());
            failed++;
        }
    }

    private static void testInterruptSafety() throws InterruptedException {
        try {
            BoundedPrintQueue q = new BoundedPrintQueue(1);

            // Interrupt a printer waiting on empty queue
            final boolean[] interruptedTake = {false};
            Thread t1 = new Thread(() -> {
                try {
                    q.take();
                } catch (InterruptedException e) {
                    interruptedTake[0] = true;
                }
            });
            t1.start();
            Thread.sleep(30);
            t1.interrupt();
            t1.join(1000);
            if (!interruptedTake[0]) throw new RuntimeException("take() was not interrupted cleanly");

            // Fill queue, then interrupt a client waiting on full queue
            PrintJob j1 = new PrintJob(1, 1);
            q.put(j1);
            final boolean[] interruptedPut = {false};
            Thread t2 = new Thread(() -> {
                try {
                    q.put(new PrintJob(1, 2));
                } catch (InterruptedException e) {
                    interruptedPut[0] = true;
                }
            });
            t2.start();
            Thread.sleep(30);
            t2.interrupt();
            t2.join(1000);
            if (!interruptedPut[0]) throw new RuntimeException("put() was not interrupted cleanly");

            // Verify queue still works normally
            if (!q.take().equals(j1)) throw new RuntimeException("unexpected job after interrupt");
            PrintJob j2 = new PrintJob(2, 1);
            q.put(j2);
            if (!q.take().equals(j2)) throw new RuntimeException("queue broken after interrupt");

            System.out.println("[PASS] Interruption safety (empty & full queue)");
            passed++;
        } catch (Throwable t) {
            System.out.println("[FAIL] Interruption safety: " + t.getMessage());
            failed++;
        }
    }

    private static void runCase(String name, int P, int C, int K, int J,
                                int prodMin, int prodMax, int printMin, int printMax,
                                boolean fair, int reps, boolean requireConcurrent) throws InterruptedException {
        long totalTime = 0;
        int totalJobs = 0;
        int maxQ = 0;
        int totalFull = 0;
        int totalEmpty = 0;
        int maxConc = 0;
        boolean anyDiffOrder = false;

        for (int r = 0; r < reps; r++) {
            Main.RunSummary s = Main.runSimulation(
                    P, C, K, J, prodMin, prodMax, printMin, printMax, fair, false, 1000L + r * 17L);
            if (!s.passed) {
                System.out.println("[FAIL] " + name + " (run " + (r + 1) + "): " + s.errorMsg);
                failed++;
                return;
            }
            totalTime += s.durationMs;
            totalJobs += s.completedJobs;
            if (s.maxQueueSize > maxQ) maxQ = s.maxQueueSize;
            totalFull += s.fullCount;
            totalEmpty += s.emptyCount;
            if (s.maxConcurrentPrinters > maxConc) maxConc = s.maxConcurrentPrinters;
            if (s.completionOrderDiffers) anyDiffOrder = true;
        }

        if (requireConcurrent && maxConc < 2) {
            System.out.println("[FAIL] " + name + ": expected concurrent printing, got maxConc=" + maxConc);
            failed++;
            return;
        }

        double avgMs = (double) totalTime / reps;
        System.out.println("[PASS] " + name
                + " | jobs=" + totalJobs
                + " | avg=" + String.format("%.1f", avgMs) + "ms"
                + " | maxQ=" + maxQ + "/" + K
                + " | full=" + totalFull + ", empty=" + totalEmpty
                + " | maxConc=" + maxConc + "/" + C
                + " | diffFinishOrder=" + anyDiffOrder);
        passed++;
    }
}
