package com.dl2.session;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Exclusive lock for a session directory. The lock is held for the lifetime
 * of the JVM that owns the session.
 */
public final class SessionLock implements AutoCloseable {
    private final FileChannel channel;
    private final FileLock lock;

    private SessionLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    public static SessionLock acquire(Path sessionRoot) throws IOException {
        Files.createDirectories(sessionRoot);
        Path lockFile = sessionRoot.resolve("session.lock");
        FileChannel channel = FileChannel.open(lockFile,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                throw new IOException("Session is already locked: " + sessionRoot);
            }
            return new SessionLock(channel, lock);
        } catch (OverlappingFileLockException e) {
            channel.close();
            throw new IOException("Session is already locked by this JVM: " + sessionRoot, e);
        } catch (IOException | RuntimeException e) {
            channel.close();
            throw e;
        }
    }

    @Override
    public void close() throws IOException {
        try {
            if (lock.isValid()) {
                lock.release();
            }
        } finally {
            channel.close();
        }
    }
}
