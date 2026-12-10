package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.Arrays;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FileHeadTest {

    private FileHead head(String hex) {
        return FileHead.of(HexFormat.of().parseHex(hex));
    }

    @ParameterizedTest(name = "{0} -> binary: {2}")
    @CsvSource({
        "empty, '', false",
        "text, 68656c6c6f0a, false",
        "NUL first, 0068656c6c6f, true",
        "NUL last, 68656c6c6f00, true",
        "high bytes but no NUL, c3a9e282ac, false"
    })
    void aFileIsBinaryWhenItsFirstBytesContainANul(String name, String hex, boolean binary) {
        // when
        var isBinary = head(hex).isBinary();

        // then
        then(isBinary).isEqualTo(binary);
    }

    @Test
    void onlyTheFirst8000BytesAreLookedAt() {
        // given
        var bytes = new byte[FileHead.MAX_BYTES + 1];
        Arrays.fill(bytes, (byte) 'a');
        bytes[FileHead.MAX_BYTES] = 0;
        var nulAtTheLimit = bytes.clone();
        nulAtTheLimit[FileHead.MAX_BYTES - 1] = 0;

        // when
        var nulPastTheLimit = FileHead.of(bytes).isBinary();
        var nulWithinTheLimit = FileHead.of(nulAtTheLimit).isBinary();

        // then
        then(nulPastTheLimit).isFalse();
        then(nulWithinTheLimit).isTrue();
    }

    @ParameterizedTest(name = "{0} -> image: {2}")
    @CsvSource({
        "PNG, 89504e470d0a1a0a0000, true",
        "PNG signature only, 89504e47, true",
        "PNG truncated, 89504e, false",
        "PNG with a wrong byte, 89504e480d0a1a0a, false",
        "JPEG, ffd8ffe000104a464946, true",
        "JPEG signature only, ffd8ff, true",
        "JPEG with a wrong byte, ffd8fe, false",
        "GIF87a, 474946383761, true",
        "GIF signature only, 47494638, true",
        "GIF with a wrong byte, 47494639, false",
        "WebP, 524946462400000057454250, true",
        "WebP with another RIFF type, 524946462400000057415645, false",
        "WebP without RIFF, 524946452400000057454250, false",
        "WebP truncated, 5249464624000000574542, false",
        "ICO, 0000010001001010, true",
        "ICO signature only, 00000100, true",
        "CUR is not ICO, 0000020001001010, false",
        "BMP, 424d3a000000, true",
        "BMP signature only, 424d, true",
        "B alone, 42, false",
        "BM lowercase, 626d3a00, false",
        "ZIP, 504b0304140000000800, false",
        "empty, '', false"
    })
    void anImageIsRecognisedByTheSignatureItStartsWith(String name, String hex, boolean image) {
        // when
        var isImage = head(hex).isImage();

        // then
        then(isImage).isEqualTo(image);
    }

    @Test
    void theBytesGivenAreCopied() {
        // given
        var bytes = HexFormat.of().parseHex("89504e47");
        var sut = FileHead.of(bytes);

        // when
        bytes[0] = 0;

        // then
        then(sut.isImage()).isTrue();
    }
}
