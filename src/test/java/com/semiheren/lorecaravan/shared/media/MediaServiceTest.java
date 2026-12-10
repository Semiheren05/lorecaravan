package com.semiheren.lorecaravan.shared.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MediaServiceTest {

    @Mock
    MediaStorage storage;
    @Mock
    MediaRepository repository;

    MediaService service;

    @BeforeEach
    void setUp() {
        service = new MediaService(storage, repository);
        when(repository.save(any(Media.class))).thenAnswer(invocation -> {
            Media media = invocation.getArgument(0);
            ReflectionTestUtils.setField(media, "id", 42L);
            return media;
        });
    }

    static byte[] image(String format, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    @Test
    void gecerliPng_rastgeleAnahtarlaSaklanirVeKullaniciAdiKullanilmaz() throws IOException {
        byte[] png = image("png", 3, 2);
        MockMultipartFile file = new MockMultipartFile("file", "../../evil name.png", "text/html", png);

        StoredMedia stored = service.upload(file, 7L);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storage).store(key.capture(), any(byte[].class));
        assertThat(MediaKeys.isValid(key.getValue())).isTrue();
        assertThat(key.getValue()).endsWith(".png").doesNotContain("evil");
        assertThat(stored.key()).isEqualTo(key.getValue());
        assertThat(stored.url()).isEqualTo("/media/" + key.getValue());
        // the content type comes from the bytes, not from the client header
        assertThat(stored.contentType()).isEqualTo("image/png");
        assertThat(stored.width()).isEqualTo(3);
        assertThat(stored.height()).isEqualTo(2);
        assertThat(stored.sizeBytes()).isEqualTo(png.length);
        assertThat(stored.id()).isEqualTo(42L);
    }

    @Test
    void gecerliJpeg_jpgUzantisiylaSaklanir() throws IOException {
        StoredMedia stored = service.upload(new MockMultipartFile("file", "a.jpeg", "image/jpeg", image("jpg", 4, 4)), null);

        assertThat(stored.key()).endsWith(".jpg");
        assertThat(stored.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void ikiYuklemeFarkliAnahtarUretir() throws IOException {
        byte[] png = image("png", 1, 1);
        StoredMedia first = service.upload(new MockMultipartFile("file", "a.png", "image/png", png), null);
        StoredMedia second = service.upload(new MockMultipartFile("file", "a.png", "image/png", png), null);

        assertThat(first.key()).isNotEqualTo(second.key());
    }

    @Test
    void bosDosya_reddedilir() {
        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.png", "image/png", new byte[0]), 1L))
                .isInstanceOfSatisfying(InvalidMediaException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("media.error.empty"));
        assertThatThrownBy(() -> service.upload(null, 1L)).isInstanceOf(InvalidMediaException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void ikiMbUstuDosya_reddedilir() {
        byte[] big = new byte[(int) MediaService.MAX_BYTES + 1];

        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.png", "image/png", big), 1L))
                .isInstanceOfSatisfying(InvalidMediaException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("media.error.toolarge"));
        verifyNoInteractions(storage);
    }

    @Test
    void pngUzantiliMetinDosyasi_tipHatasiVerirVeSaklanmaz() {
        MockMultipartFile file = new MockMultipartFile("file", "fake.png", "image/png",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.upload(file, 1L)).isInstanceOfSatisfying(InvalidMediaException.class,
                e -> assertThat(e.getMessageKey()).isEqualTo("media.error.type"));
        verify(storage, never()).store(anyString(), any(byte[].class));
        verify(repository, never()).save(any(Media.class));
    }

    @Test
    void gif_reddedilir() {
        byte[] gif = {'G', 'I', 'F', '8', '9', 'a', 1, 0, 1, 0, 0, 0};

        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.gif", "image/gif", gif), 1L))
                .isInstanceOfSatisfying(InvalidMediaException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("media.error.type"));
    }

    @Test
    void imzasiPngAmaGovdeBozuk_okunamazHatasiVerir() {
        byte[] truncated = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.png", "image/png", truncated), 1L))
                .isInstanceOfSatisfying(InvalidMediaException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("media.error.unreadable"));
        verify(storage, never()).store(anyString(), any(byte[].class));
    }

    @Test
    void sekizBinPikselUstuGenislik_reddedilir() throws IOException {
        byte[] wide = image("png", 8001, 1);

        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.png", "image/png", wide), 1L))
                .isInstanceOfSatisfying(InvalidMediaException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("media.error.dimensions"));
    }

    @Test
    void veritabaniKaydiBasarisizOlursa_dosyaGeriSilinir() throws IOException {
        when(repository.save(any(Media.class))).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.png", "image/png", image("png", 1, 1)), 1L))
                .isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<String> stored = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> deleted = ArgumentCaptor.forClass(String.class);
        verify(storage).store(stored.capture(), any(byte[].class));
        verify(storage).delete(deleted.capture());
        assertThat(deleted.getValue()).isEqualTo(stored.getValue());
    }

    @Test
    void find_gecersizAnahtardaVeritabaninaGitmez() {
        assertThat(service.find("../etc/passwd")).isEmpty();
        assertThat(service.find(null)).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void keysByIds_bosGirdideSorguYapmaz() {
        assertThat(service.keysByIds(List.of())).isEmpty();
        assertThat(service.keysByIds(null)).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void delete_nullIdIslemYapmaz() {
        service.delete(null);
        verifyNoInteractions(repository, storage);
    }

    @Test
    void delete_olmayanKayitDosyayaDokunmaz() {
        when(repository.findById(5L)).thenReturn(Optional.empty());

        service.delete(5L);

        verify(storage, never()).delete(anyString());
    }

    @Test
    void keysByIds_bulunanlariHaritalar() {
        Media media = new Media("k.png", "image/png", 1, null, null, null);
        ReflectionTestUtils.setField(media, "id", 3L);
        when(repository.findAllByIdIn(any())).thenReturn(List.of(media));

        assertThat(service.keysByIds(List.of(3L, 4L))).isEqualTo(Map.of(3L, "k.png"));
    }
}
