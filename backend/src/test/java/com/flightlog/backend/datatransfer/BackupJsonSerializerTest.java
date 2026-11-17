package com.flightlog.backend.datatransfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class BackupJsonSerializerTest {
    @Test
    void acceptsExactlySixtyFourMebibytesAndRejectsTheNextByteWithoutAppendingIt() throws IOException {
        BackupJsonSerializer.LimitedOutputStream output =
                new BackupJsonSerializer.LimitedOutputStream(BackupJsonSerializer.MAX_BACKUP_BYTES);
        byte[] chunk = new byte[8 * 1024];
        long chunks = BackupJsonSerializer.MAX_BACKUP_BYTES / chunk.length;
        for (long index = 0; index < chunks; index++) {
            output.write(chunk);
        }
        assertEquals(BackupJsonSerializer.MAX_BACKUP_BYTES, output.size());
        assertTrue(output.isLimitExceeded() == false);

        assertThrows(IOException.class, () -> output.write(1));
        assertEquals(BackupJsonSerializer.MAX_BACKUP_BYTES, output.size());
        assertTrue(output.isLimitExceeded());
    }
}
