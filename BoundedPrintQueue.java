import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;

// Fixed-capacity FIFO print queue synchronized only with Java Semaphores.
public class BoundedPrintQueue {
    private final PrintJob[] buffer;
    private final int capacity;
    private int head = 0;
    private int tail = 0;
    private int size = 0;

    // Semaphores:
    // empty = number of free slots (starts at capacity)
    // full  = number of items in the queue (starts at 0)
    // mutex = binary semaphore protecting buffer, head, tail, size (starts at 1)
    private final Semaphore empty;
    private final Semaphore full;
    private final Semaphore mutex;

    // Optional tracking fields updated inside mutex for verifying tests
    private final boolean recordLogs;
    private final List<String> putOrder;
    private final List<String> takeOrder;
    private int maxSizeReached = 0;
    private int fullCount = 0;
    private int emptyCount = 0;
    private boolean boundsError = false;

    public BoundedPrintQueue(int capacity) {
        this(capacity, true, false);
    }

    public BoundedPrintQueue(int capacity, boolean fair) {
        this(capacity, fair, false);
    }

    public BoundedPrintQueue(int capacity, boolean fair, boolean recordLogs) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive: " + capacity);
        }
        this.capacity = capacity;
        this.buffer = new PrintJob[capacity];
        this.empty = new Semaphore(capacity, fair);
        this.full = new Semaphore(0, fair);
        this.mutex = new Semaphore(1, fair);

        this.recordLogs = recordLogs;
        this.putOrder = recordLogs ? new ArrayList<>() : null;
        this.takeOrder = recordLogs ? new ArrayList<>() : null;
    }

    public void put(PrintJob job) throws InterruptedException {
        if (job == null) {
            throw new IllegalArgumentException("Null job is not allowed.");
        }

        // Wait for an empty slot before locking mutex to prevent deadlock
        empty.acquire();
        try {
            mutex.acquire();
        } catch (InterruptedException e) {
            // Do not lose the empty permit if interrupted while waiting for mutex
            empty.release();
            throw e;
        }

        try {
            buffer[tail] = job;
            tail = (tail + 1) % capacity;
            size++;

            if (size > maxSizeReached) {
                maxSizeReached = size;
            }
            if (size < 0 || size > capacity) {
                boundsError = true;
            }
            if (size == capacity) {
                fullCount++;
            }
            if (recordLogs) {
                putOrder.add(job.getId());
            }
        } finally {
            mutex.release();
        }

        // Signal that a job is now available
        full.release();
    }

    public PrintJob take() throws InterruptedException {
        // Wait for an available job before locking mutex to prevent deadlock
        full.acquire();
        try {
            mutex.acquire();
        } catch (InterruptedException e) {
            // Restore full permit if interrupted while waiting for mutex
            full.release();
            throw e;
        }

        PrintJob job;
        try {
            job = buffer[head];
            buffer[head] = null;
            head = (head + 1) % capacity;
            size--;

            if (size < 0 || size > capacity) {
                boundsError = true;
            }
            if (size == 0) {
                emptyCount++;
            }
            if (recordLogs) {
                takeOrder.add(job.getId());
            }
        } finally {
            mutex.release();
        }

        // Signal that a slot is now free
        empty.release();
        return job;
    }

    public int getCapacity() {
        return capacity;
    }

    // Helper getters called after all threads finish (join) for verification
    public List<String> getPutOrder() {
        return putOrder;
    }

    public List<String> getTakeOrder() {
        return takeOrder;
    }

    public int getMaxSizeReached() {
        return maxSizeReached;
    }

    public int getFullCount() {
        return fullCount;
    }

    public int getEmptyCount() {
        return emptyCount;
    }

    public boolean hasBoundsError() {
        return boundsError;
    }
}
