package org.natmp3.controller.services.lifecycle;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.natmp3.config.UserDirs;

/**
 * Ensures that only a single instance of the application is running at a time.
 */
public final class SingleInstanceGuard implements AutoCloseable {
    // Keep this file after exit so competing processes always lock the same file.
    private static final String LOCK_NAME = "instance.lock";
    private static final String SIGNAL_NAME = "instance.activation";
    private static final String LOOPBACK = "127.0.0.1";
    private static final Set<Path> ACTIVE_LOCKS = new HashSet<>();
    private final FileChannel channel;
    private final FileLock lock;
    private final Path lockPath;
    private final AtomicBoolean closed = new AtomicBoolean();
    private ServerSocket server;
    private byte[] token;
    private Runnable activationHandler;
    private boolean activationPending;

    /**
     * Constructs a SingleInstanceGuard with the given file channel, lock, and lock
     * path.
     *
     * @param channel  the file channel associated with the lock
     * @param lock     the file lock
     * @param lockPath the path to the lock file
     */
    private SingleInstanceGuard(FileChannel channel, FileLock lock, Path lockPath) {
        this.channel = channel;
        this.lock = lock;
        this.lockPath = lockPath;
    }

    /**
     * Returns the user-specific directory for storing application-related files.
     *
     * @return the path to the user-specific directory
     * @throws IOException if the user home directory is unavailable
     */
    public static Path userDirectory() throws IOException {
        String home = UserDirs.getUserHome();
        if (home == null || home.isBlank()) {
            throw new IOException("User home directory is unavailable");
        }
        return Path.of(home, ".natmp3").toAbsolutePath().normalize();
    }

    /**
     * Attempts to acquire a single instance guard for the specified directory.
     *
     * @param directory the directory to use for the lock file
     * @return an Optional containing the SingleInstanceGuard if acquired, or empty
     *         if another instance is running
     * @throws IOException if an I/O error occurs while creating the lock file or
     *                     directories
     */
    public static synchronized Optional<SingleInstanceGuard> acquire(Path directory) throws IOException {
        Files.createDirectories(directory);
        Path lockPath = directory.toRealPath().resolve(LOCK_NAME);
        if (ACTIVE_LOCKS.contains(lockPath))
            return Optional.empty();
        FileChannel channel = FileChannel.open(lockPath,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        try {
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException e) {
                lock = null;
            }
            if (lock == null) {
                channel.close();
                return Optional.empty();
            }
            ACTIVE_LOCKS.add(lockPath);
            return Optional.of(new SingleInstanceGuard(channel, lock, lockPath));
        } catch (IOException | RuntimeException e) {
            channel.close();
            throw e;
        }
    }

    /**
     * Starts the activation service for this instance, allowing it to receive
     * activation requests from other instances.
     *
     * @param directory the directory to use for the signal file
     * @throws IOException if an I/O error occurs while setting up the activation
     *                     service
     */
    public void startActivation(Path directory) throws IOException {
        ServerSocket listener = new ServerSocket();
        Path temporary = null;
        try {
            listener.bind(new InetSocketAddress(LOOPBACK, 0));
            byte[] secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            if (Files.getFileStore(directory).supportsFileAttributeView("posix")) {
                temporary = Files.createTempFile(directory, ".instance-", ".tmp",
                        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            } else {
                temporary = Files.createTempFile(directory, ".instance-", ".tmp");
            }
            Files.writeString(temporary, listener.getLocalPort() + "\n"
                    + Base64.getEncoder().encodeToString(secret) + "\n", StandardCharsets.US_ASCII);
            try {
                Files.move(temporary, directory.resolve(SIGNAL_NAME),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, directory.resolve(SIGNAL_NAME), StandardCopyOption.REPLACE_EXISTING);
            }
            server = listener;
            token = secret;
            Thread thread = new Thread(this::listenForActivation, "natmp3-instance-activation");
            thread.setDaemon(true);
            thread.start();
        } catch (IOException | RuntimeException e) {
            listener.close();
            throw e;
        } finally {
            if (temporary != null)
                Files.deleteIfExists(temporary);
        }
    }

    /**
     * Sets the activation handler for this instance. The handler will be invoked
     * when an activation request is received.
     *
     * @param handler the Runnable to execute upon activation
     */
    public synchronized void setActivationHandler(Runnable handler) {
        activationHandler = handler;
        if (activationPending) {
            activationPending = false;
            handler.run();
        }
    }

    /**
     * Activates this instance by invoking the activation handler if set, or marking
     * activation as pending.
     */
    private synchronized void activate() {
        if (activationHandler == null) {
            activationPending = true;
        } else {
            activationHandler.run();
        }
    }

    /**
     * Listens for activation requests from other instances and triggers the
     * activation handler if the request is valid.
     */
    private void listenForActivation() {
        while (!closed.get()) {
            try (Socket client = server.accept()) {
                client.setSoTimeout(1000);
                byte[] request = client.getInputStream().readNBytes(32);
                if (MessageDigest.isEqual(token, request))
                    activate();
            } catch (IOException e) {
                if (!closed.get()) {
                    System.err.println("[SingleInstance] Activation listener failed: " + e.getMessage());
                }
            }
        }
    }

    /**
     * Requests activation of the single instance running for the specified
     * directory.
     *
     * @param directory the directory containing the activation metadata
     * @throws IOException if an I/O error occurs or the activation metadata is
     *                     invalid
     */
    public static void requestActivation(Path directory) throws IOException {
        Path metadata = directory.resolve(SIGNAL_NAME);
        if (Files.size(metadata) > 256)
            throw new IOException("Invalid activation metadata");
        String[] parts = Files.readString(metadata, StandardCharsets.US_ASCII).split("\\R");
        try {
            if (parts.length != 2)
                throw new IOException("Invalid activation metadata");
            int port = Integer.parseInt(parts[0]);
            byte[] secret = Base64.getDecoder().decode(parts[1]);
            if (port < 1 || port > 65535 || secret.length != 32) {
                throw new IOException("Invalid activation metadata");
            }
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(LOOPBACK, port), 1000);
                socket.getOutputStream().write(secret);
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid activation metadata", e);
        }
    }

    /**
     * Closes the single instance guard, releasing the lock and stopping the
     * activation service.
     *
     * @throws IOException if an I/O error occurs while closing resources
     */
    @Override
    public void close() throws IOException {
        if (!closed.compareAndSet(false, true))
            return;
        synchronized (SingleInstanceGuard.class) {
            try {
                if (server != null)
                    server.close();
            } finally {
                try {
                    lock.release();
                } finally {
                    try {
                        channel.close();
                    } finally {
                        ACTIVE_LOCKS.remove(lockPath);
                    }
                }
            }
        }
    }
}
