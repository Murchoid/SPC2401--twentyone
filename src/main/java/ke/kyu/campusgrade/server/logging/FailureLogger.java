package ke.kyu.campusgrade.server.logging;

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
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Thread-safe, timestamped failure logger for client, server, and callback operations.
 *
 * Every line carries: timestamp | level | component | op | requestId | message [| error].
 * Never pass passwords or other sensitive data in {@code message}.
 */
public class FailureLogger {
    private static final int RECENT_MAX = 500;

    private final Logger logger;
    private final Clock clock;
    private final Path logFile;
    private final boolean echoToStderr;
    private final Object lock = new Object();
    private final Deque<String> recent = new ArrayDeque<>();

    public FailureLogger() {
        this(Logger.getLogger("ke.kyu.campusgrade.failure"), Clock.systemDefaultZone(), null, false);
    }

    public FailureLogger(Logger logger) {
        this(Objects.requireNonNull(logger, "logger must not be null"), Clock.systemDefaultZone(), null, false);
    }

    public FailureLogger(Path logFile) {
        this(Logger.getLogger("ke.kyu.campusgrade.failure"), Clock.systemDefaultZone(), logFile, true);
    }

    public FailureLogger(Clock clock, Path logFile, boolean echoToStderr) {
        this(null, clock, logFile, echoToStderr);
    }

    private FailureLogger(Logger logger, Clock clock, Path logFile, boolean echoToStderr) {
        this.logger = logger;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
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

    public void logFailure(String component, String operation, String requestId, Throwable cause) {
        String detail = cause == null ? "unknown error" : cause.getClass().getSimpleName() + ": " + cause.getMessage();
        failure(component, operation, requestId, detail, cause);
    }

    public void logInfo(String component, String operation, String message) {
        info(component, operation, null, message);
    }

    public void failure(String component, String operation, String requestId, String message, Throwable error) {
        String line = write("FAILURE", component, operation, requestId, message, error);
        if (logger != null) {
            logger.log(Level.WARNING, line, error);
        }
    }

    public void info(String component, String operation, String requestId, String message) {
        String line = write("INFO", component, operation, requestId, message, null);
        if (logger != null) {
            logger.log(Level.INFO, line);
        }
    }

    /** Most recent entries (newest last); handy for tests and evidence capture. */
    public List<String> recentEntries() {
        synchronized (lock) {
            return List.copyOf(recent);
        }
    }

    private String write(String level, String component, String operation, String requestId,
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
        return line;
    }

    private static String clean(String s) {
        return (s == null || s.isBlank()) ? "-" : s.replace('\r', ' ').replace('\n', ' ');
    }
}
