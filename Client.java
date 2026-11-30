import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Producer thread: creates J ordinary print jobs and puts them in the queue.
public class Client implements Runnable {
    private final int clientId;
    private final int numJobs;
    private final BoundedPrintQueue queue;
    private final int minDelay;
    private final int maxDelay;
    private final boolean verbose;
    private final Random rand;

    private final List<String> submitted = new ArrayList<>();
    private Throwable error = null;

    public Client(int clientId, int numJobs, BoundedPrintQueue queue,
                  int minDelay, int maxDelay, boolean verbose, long seed) {
        this.clientId = clientId;
        this.numJobs = numJobs;
        this.queue = queue;
        this.minDelay = minDelay;
        this.maxDelay = maxDelay;
        this.verbose = verbose;
        this.rand = new Random(seed);
    }

    @Override
    public void run() {
        try {
            for (int i = 1; i <= numJobs; i++) {
                // Production delay happens outside the queue critical section
                int delay = pickDelay();
                if (delay > 0) {
                    Thread.sleep(delay);
                }

                PrintJob job = new PrintJob(clientId, i);
                if (verbose) {
                    System.out.println("[Client-" + clientId + "] requesting put " + job.getId());
                }
                queue.put(job);
                submitted.add(job.getId());
                if (verbose) {
                    System.out.println("[Client-" + clientId + "] put " + job.getId());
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

    public List<String> getSubmitted() {
        return submitted;
    }

    public Throwable getError() {
        return error;
    }
}
