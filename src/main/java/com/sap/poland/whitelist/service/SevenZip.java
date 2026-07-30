package com.sap.poland.whitelist.service;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

import java.io.IOException;

public class SevenZip {
    static byte[] extract(byte[] zippedData, String entryName) throws Exception {
        try (SeekableInMemoryByteChannel inMemoryByteChannel = new SeekableInMemoryByteChannel(zippedData);
             SevenZFile sevenZFile = new SevenZFile(inMemoryByteChannel)) {
            SevenZArchiveEntry entry = sevenZFile.getNextEntry();
            while (entry != null) {
                if (entry.getName().equalsIgnoreCase(entryName)) {
                    return readFully(sevenZFile, (int) entry.getSize());
                }
                entry = sevenZFile.getNextEntry();
            }
            return null;
        }
    }

    /**
     * Reads the current entry completely. A single read() is not guaranteed to return
     * the whole entry, so it has to be called until the buffer is filled.
     */
    private static byte[] readFully(SevenZFile sevenZFile, int size) throws IOException {
        byte[] content = new byte[size];
        int offset = 0;
        while (offset < size) {
            int count = sevenZFile.read(content, offset, size - offset);
            if (count < 0) {
                throw new IOException("Unexpected end of the 7zip entry after " + offset + " of " + size + " bytes.");
            }
            offset += count;
        }
        return content;
    }
}
