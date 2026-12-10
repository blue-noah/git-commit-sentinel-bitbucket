package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class FirstBytesTest {

    private final FirstBytes sut = new FirstBytes(4);

    @Test
    void bytesAreKeptUntilThereAreEnough() throws IOException {
        // when
        sut.write(new byte[] {1, 2}, 0, 2);
        sut.write(3);

        // then
        then(sut.bytes()).containsExactly(1, 2, 3);
        then(sut.isFull()).isFalse();
    }

    @Test
    void exactlyEnoughBytesFillItWithoutStoppingTheStream() throws IOException {
        // when
        sut.write(new byte[] {9, 1, 2, 3, 4, 9}, 1, 4);

        // then
        then(sut.bytes()).containsExactly(1, 2, 3, 4);
        then(sut.isFull()).isTrue();
    }

    @Test
    void moreBytesThanNeededStopTheStreamAfterKeepingTheFirstOnes() throws IOException {
        // given
        sut.write(new byte[] {1, 2, 3}, 0, 3);

        // when / then
        thenThrownBy(() -> sut.write(new byte[] {4, 5}, 0, 2))
                .isInstanceOf(IOException.class)
                .hasMessage("the first 4 bytes are enough");
        then(sut.bytes()).containsExactly(1, 2, 3, 4);
        then(sut.isFull()).isTrue();
    }

    @Test
    void aByteBeyondTheLimitStopsTheStream() throws IOException {
        // given
        sut.write(new byte[] {1, 2, 3, 4}, 0, 4);

        // when / then
        thenThrownBy(() -> sut.write(5)).isInstanceOf(IOException.class);
        then(sut.bytes()).containsExactly(1, 2, 3, 4);
    }
}
