package com.semiheren.lorecaravan.shared.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

class LocalDiskMediaStorageTest {

    @TempDir
    Path tempDir;

    Path root;
    Path outsideFile;
    LocalDiskMediaStorage storage;

    @BeforeEach
    void setUp() throws IOException {
        root = tempDir.resolve("media-root");
        outsideFile = tempDir.resolve("secret.png");
        Files.writeString(outsideFile, "top secret");
        storage = new LocalDiskMediaStorage(new MediaProperties(root.toString()));
    }

    private static String newKey() {
        return UUID.randomUUID() + ".png";
    }

    @Test
    void saklananIcerik_ayniAnahtarlaOkunur() throws IOException {
        String key = newKey();
        byte[] content = {1, 2, 3, 4};

        storage.store(key, content);

        Resource resource = storage.load(key).orElseThrow();
        assertThat(resource.getContentAsByteArray()).isEqualTo(content);
    }

    @Test
    void dosyaYalnizcaAnahtarAdiylaKokDizineYazilir() throws IOException {
        String key = newKey();
        storage.store(key, new byte[] {9});

        try (Stream<Path> files = Files.list(root)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly(key);
        }
    }

    @Test
    void kokDizinYoksa_otomatikOlusturulur() {
        assertThat(root).doesNotExist();
        storage.store(newKey(), new byte[] {1});
        assertThat(root).isDirectory();
    }

    @Test
    void ayniAnahtarIkinciKezYazilamaz_uzerineYazilmaz() throws IOException {
        String key = newKey();
        storage.store(key, new byte[] {1});

        assertThatThrownBy(() -> storage.store(key, new byte[] {2})).isInstanceOf(UncheckedIOException.class);
        assertThat(storage.load(key).orElseThrow().getContentAsByteArray()).containsExactly(1);
    }

    @Test
    void olmayanAnahtar_bosDoner() {
        assertThat(storage.load(newKey())).isEmpty();
    }

    @Test
    void silinenDosya_artikOkunmaz() {
        String key = newKey();
        storage.store(key, new byte[] {1});

        storage.delete(key);

        assertThat(storage.load(key)).isEmpty();
    }

    @Test
    void olmayanDosyayiSilmek_hataVermez() {
        storage.delete(newKey());
    }

    @Test
    void pathTraversalIleOkuma_reddedilir() {
        assertThat(storage.load("../secret.png")).isEmpty();
        assertThat(storage.load("../" + root.getFileName() + "/../secret.png")).isEmpty();
        assertThat(storage.load(outsideFile.toString())).isEmpty();
        assertThat(storage.load("..\\secret.png")).isEmpty();
    }

    @Test
    void pathTraversalIleSilme_dosyayaDokunmaz() {
        storage.delete("../secret.png");
        storage.delete(outsideFile.toString());

        assertThat(outsideFile).exists();
    }

    @Test
    void pathTraversalIleYazma_firlatirVeDisariyaYazmaz() {
        assertThatThrownBy(() -> storage.store("../evil.png", new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.store("../../" + newKey(), new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(tempDir.resolve("evil.png")).doesNotExist();
    }

    @Test
    void gecersizAnahtarFormatiyla_yazmaFirlatir() {
        assertThatThrownBy(() -> storage.store("kullanici-dosyasi.png", new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.store(null, new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void kokDizindekiAlanDizin_dosyaOlarakOkunmaz() throws IOException {
        // a directory whose name looks like a key must not be served as a file
        String key = newKey();
        Files.createDirectories(root.resolve(key));

        assertThat(storage.load(key)).isEmpty();
    }
}
