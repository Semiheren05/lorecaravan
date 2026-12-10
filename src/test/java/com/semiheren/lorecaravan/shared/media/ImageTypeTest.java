package com.semiheren.lorecaravan.shared.media;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class ImageTypeTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};

    private static byte[] webp() {
        return new byte[] {'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
    }

    private static byte[] text(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void pngImzasi_taninir() {
        assertThat(ImageType.detect(PNG)).contains(ImageType.PNG);
        assertThat(ImageType.PNG.contentType()).isEqualTo("image/png");
        assertThat(ImageType.PNG.extension()).isEqualTo("png");
    }

    @Test
    void jpegImzasi_taninir() {
        assertThat(ImageType.detect(JPEG)).contains(ImageType.JPEG);
        assertThat(ImageType.JPEG.contentType()).isEqualTo("image/jpeg");
        assertThat(ImageType.JPEG.extension()).isEqualTo("jpg");
    }

    @Test
    void webpImzasi_taninir() {
        assertThat(ImageType.detect(webp())).contains(ImageType.WEBP);
        assertThat(ImageType.WEBP.contentType()).isEqualTo("image/webp");
        assertThat(ImageType.WEBP.extension()).isEqualTo("webp");
    }

    @Test
    void gif_reddedilir() {
        assertThat(ImageType.detect(text("GIF89a\u0001\u0000\u0001\u0000"))).isEmpty();
        assertThat(ImageType.detect(text("GIF87a\u0001\u0000\u0001\u0000"))).isEmpty();
    }

    @Test
    void svg_reddedilir() {
        assertThat(ImageType.detect(text("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>")))
                .isEmpty();
        assertThat(ImageType.detect(text("<?xml version=\"1.0\"?><svg></svg>"))).isEmpty();
    }

    @Test
    void html_reddedilir() {
        assertThat(ImageType.detect(text("<!DOCTYPE html><html><body>hi</body></html>"))).isEmpty();
    }

    @Test
    void pngUzantiliDuzMetin_reddedilir() {
        // detection looks at content only, so a text body can never pass as PNG whatever the file name says
        assertThat(ImageType.detect(text("this is definitely not a png file"))).isEmpty();
    }

    @Test
    void bosVeKisaDosyalar_reddedilir() {
        assertThat(ImageType.detect(new byte[0])).isEmpty();
        assertThat(ImageType.detect(new byte[] {(byte) 0xFF})).isEmpty();
        assertThat(ImageType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8})).isEmpty();
        assertThat(ImageType.detect(new byte[] {(byte) 0x89, 'P', 'N', 'G'})).isEmpty();
        assertThat(ImageType.detect(new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B'})).isEmpty();
    }

    @Test
    void riffAmaWebpOlmayanDosya_reddedilir() {
        byte[] wave = {'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'A', 'V', 'E', 'f', 'm', 't', ' '};
        assertThat(ImageType.detect(wave)).isEmpty();
    }

    @Test
    void pngImzasininBozukHali_reddedilir() {
        byte[] broken = PNG.clone();
        broken[4] = 0x0A; // CRLF mangled to LF
        Optional<ImageType> detected = ImageType.detect(broken);
        assertThat(detected).isEmpty();
    }
}
