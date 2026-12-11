package org.natmp3.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.RandomAccessFile;
import java.nio.file.Path;

import org.junit.Test;

public class BundledBinaryFormatTest {
    @Test
    public void bundledExecutablesMatchTheirPlatformAndArchitecture() throws Exception {
        for (String[] target : new String[][] {
                {"win", "x86_64"}, {"win", "arm64"},
                {"linux", "x86_64"}, {"linux", "aarch64"},
                {"macos", "x86_64"}, {"macos", "arm64"}
        }) {
            for (String tool : new String[] {"yt-dlp", "ffmpeg", "ffprobe", "deno"}) {
                Path path = Path.of("src", "main", "resources", "bin", target[0], target[1],
                        tool + (target[0].equals("win") ? ".exe" : ""));
                try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
                    int magic = file.readInt();
                    if (target[0].equals("win")) {
                        assertEquals(path.toString(), 0x4d5a, magic >>> 16);
                        file.seek(0x3c);
                        long peOffset = Integer.toUnsignedLong(Integer.reverseBytes(file.readInt()));
                        file.seek(peOffset);
                        assertEquals(path.toString(), 0x50450000, file.readInt());
                        int machine = Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
                        assertEquals(path.toString(), target[1].equals("arm64") ? 0xaa64 : 0x8664, machine);
                    } else if (target[0].equals("linux")) {
                        assertEquals(path.toString(), 0x7f454c46, magic);
                        assertEquals(path.toString(), 2, file.readUnsignedByte());
                        assertEquals(path.toString(), 1, file.readUnsignedByte());
                        file.seek(18);
                        int machine = Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
                        assertEquals(path.toString(), target[1].equals("aarch64") ? 183 : 62, machine);
                    } else {
                        int expectedCpu = target[1].equals("arm64") ? 0x0100000c : 0x01000007;
                        if (magic == 0xcafebabe) {
                            int count = file.readInt();
                            assertTrue(path.toString(), count > 0 && count <= 32);
                            boolean found = false;
                            for (int i = 0; i < count; i++) {
                                file.seek(8L + i * 20L);
                                found |= file.readInt() == expectedCpu;
                            }
                            assertTrue("Missing architecture in " + path, found);
                        } else {
                            assertEquals(path.toString(), 0xcffaedfe, magic);
                            assertEquals(path.toString(), expectedCpu, Integer.reverseBytes(file.readInt()));
                        }
                    }
                }
            }
        }
    }
}
