package kyucampusgrade.fault;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * Thread-safe, timestamped failure log used by both client and server code.
 *
 * Every line carries: timestamp | level | component | operation | requestId | message | error.
 * Never pass passwords or other sensitive data in {@code message}.
 */
public final class FailureLogger {
    private static final int RECENT_MAX = 500;

    private final Clock clock;
    private final Path logFile;          // may be null (no file output)
    private final boolean echoToStderr;
    private final Object lock = new Object();
    private final Deque<String> recent = new ArrayDeque<>();

    public FailureLogger() {
        this(Clock.systemDefaultZone(), null, true);
    }

    public FailureLogger(Path logFile) {
        this(Clock.systemDefaultZone(), logFile, true);
    }

    public FailureLogger(Clock clock, Path logFile, boolean echoToStderr) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.logFile = logFile;
        this.echoToStderr = echoToStderr;
        if (logFile != null) {
            Path parent = logFile.toAbsolutePath().getParent();
            if (parent != null) {
                try {
                    Files.createDirectories(parent);
                } catch (IOException e) {
                    System.err.println("FailureLogger: cannot create log directory: " + e.getMessage());
                }
            }
        }
    }

    public void failure(String component, String operation, String requestId, String message, Throwable error) {
        write("FAILURE", component, operation, requestId, message, error);
    }

    public void info(String component, String operation, String requestId, String message) {
        write("INFO", component, operation, requestId, message, null);
    }

    /** Most recent entries (newest last); handy for tests and screenshots. */
    public List<String> recentEntries() {
        synchronized (lock) {
            return List.copyOf(recent);
        }
    }

    private void write(String level, String component, String operation, String requestId,
                       String message, Throwable error) {
        String timestamp = OffsetDateTime.now(clock).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        StringBuilder sb = new StringBuilder(160)
                .append(timestamp)
                .append(" | ").append(level)
                .append(" | component=").append(clean(component))
                .append(" | op=").append(clean(operation))
                .append(" | requestId=").append(clean(requestId))
                .append(" | ").append(clean(message));
        if (error != null) {
            sb.append(" | error=").append(error.getClass().getName())
              .append(": ").append(clean(error.getMessage()));
        }
        String line = sb.toString();

        synchronized (lock) {
            recent.addLast(line);
            if (recent.size() > RECENT_MAX) {
                recent.removeFirst();
            }
            if (logFile != null) {
                try {
                    Files.writeString(logFile, line + System.lineSeparator(), StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException e) {
                    System.err.println("FailureLogger: cannot write log file: " + e.getMessage());
                }
            }
            if (echoToStderr) {
                System.err.println(line);
            }
        }
    }

    private static String clean(String s) {
        return s == null ? "-" : s.replace('\r', ' ').replace('\n', ' ');
    }
}
