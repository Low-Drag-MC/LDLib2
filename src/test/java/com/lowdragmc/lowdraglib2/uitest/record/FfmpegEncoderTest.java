package com.lowdragmc.lowdraglib2.uitest.record;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FfmpegEncoderTest {

    private static final long SOON = 60_000_000L;

    /** A pipe that refuses whole writes, as Windows does when it is out of memory for them. */
    private static final class RefusingPipe extends OutputStream {
        private final ByteArrayOutputStream taken = new ByteArrayOutputStream();
        private final int refuseEvery;
        private int writes;

        private RefusingPipe(int refuseEvery) {
            this.refuseEvery = refuseEvery;
        }

        @Override
        public void write(int b) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            if (++writes % refuseEvery == 0) {
                throw new IOException("Insufficient system resources exist to complete the requested service");
            }
            taken.write(bytes, offset, length);
        }
    }

    private static byte[] frame() {
        var frame = new byte[1_500_001];
        new Random(7).nextBytes(frame);
        return frame;
    }

    @Test
    void aRefusedWriteLosesAndRepeatsNothing() throws Exception {
        var frame = frame();
        var pipe = new RefusingPipe(2);
        FfmpegEncoder.writeFrame(pipe, frame, () -> true, 10_000_000_000L);
        assertArrayEquals(frame, pipe.taken.toByteArray());
    }

    @Test
    void aPipeThatNeverTakesAnythingIsGivenUpOn() {
        var error = assertThrows(IOException.class,
                () -> FfmpegEncoder.writeFrame(new RefusingPipe(1), frame(), () -> true, SOON));
        assertEquals("Insufficient system resources exist to complete the requested service", error.getMessage());
    }

    @Test
    void nothingIsTriedAgainOnceFfmpegIsGone() {
        var pipe = new RefusingPipe(1);
        assertThrows(IOException.class, () -> FfmpegEncoder.writeFrame(pipe, frame(), () -> false, SOON));
        assertEquals(1, pipe.writes);
    }

    @Test
    void aTakeRecordsNextToItsVideo() {
        assertEquals(Path.of("out", "menu.recording.mp4"), FfmpegEncoder.fragmentsOf(Path.of("out", "menu.mp4")));
    }
}
