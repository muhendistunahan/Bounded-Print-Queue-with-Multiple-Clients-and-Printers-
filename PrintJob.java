import java.util.Objects;

// Represents a print job in the queue (either an ordinary job or a stop job)
public class PrintJob {
    private final String id;
    private final int clientId;
    private final int seqNum;
    private final boolean stopJob;

    // Constructor for a normal client job
    public PrintJob(int clientId, int seqNum) {
        if (clientId <= 0 || seqNum <= 0) {
            throw new IllegalArgumentException("Client id and sequence number must be positive.");
        }
        this.clientId = clientId;
        this.seqNum = seqNum;
        this.id = "C" + clientId + "-" + seqNum;
        this.stopJob = false;
    }

    // Private constructor used for stop jobs
    private PrintJob(String id, boolean stopJob) {
        this.id = id;
        this.clientId = -1;
        this.seqNum = -1;
        this.stopJob = stopJob;
    }

    // Creates a sentinel stop job to tell a printer thread to exit
    public static PrintJob createStopJob(int stopId) {
        return new PrintJob("STOP-" + stopId, true);
    }

    public String getId() {
        return id;
    }

    public int getClientId() {
        return clientId;
    }

    public int getSeqNum() {
        return seqNum;
    }

    public boolean isStopJob() {
        return stopJob;
    }

    @Override
    public String toString() {
        return id;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PrintJob)) return false;
        PrintJob other = (PrintJob) o;
        return stopJob == other.stopJob && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, stopJob);
    }
}
