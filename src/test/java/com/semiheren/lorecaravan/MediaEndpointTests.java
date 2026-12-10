package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import com.semiheren.lorecaravan.shared.media.MediaService;
import com.semiheren.lorecaravan.shared.media.StoredMedia;

/** GET /media/{key}: public, immutable, only well-formed keys. */
class MediaEndpointTests extends CatalogIntegrationTestBase {

    @Autowired
    MediaService mediaService;

    private StoredMedia storePng() {
        return mediaService.upload(new MockMultipartFile("file", "x.png", "image/png", pngBytes()), null);
    }

    @Test
    void varOlanMedya_anonimIcinServisEdilirVeDogruBasliklarlaGelir() throws Exception {
        StoredMedia stored = storePng();

        MvcResult result = mockMvc.perform(get("/media/" + stored.key()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Cache-Control", "public, max-age=31536000, immutable"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn();

        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(pngBytes());
    }

    @Test
    void jpegMedya_jpegIcerikTipiyleGelir() throws Exception {
        StoredMedia stored = mediaService.upload(new MockMultipartFile("file", "x.jpg", "image/jpeg", jpegBytes()), null);

        mockMvc.perform(get("/media/" + stored.key())).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"));
    }

    @Test
    void olmayanAmaGecerliBicimliAnahtar_404() throws Exception {
        mockMvc.perform(get("/media/" + UUID.randomUUID() + ".png")).andExpect(status().isNotFound());
    }

    @Test
    void silinenMedya_404() throws Exception {
        StoredMedia stored = storePng();
        mediaService.delete(stored.id());

        mockMvc.perform(get("/media/" + stored.key())).andExpect(status().isNotFound());
        assertThat(count("select count(*) from media where id = ?", stored.id())).isZero();
    }

    @Test
    void veritabaniKaydiOlupDosyasiOlmayanMedya_404() throws Exception {
        String key = UUID.randomUUID() + ".png";
        jdbc.update("insert into media (storage_key, content_type, size_bytes) values (?, 'image/png', 1)", key);

        mockMvc.perform(get("/media/" + key)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc.png", "AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA.png", "123e4567-e89b-12d3-a456-426614174000.gif",
            "123e4567-e89b-12d3-a456-426614174000", "123e4567-e89b-12d3-a456-426614174000.png.html",
            "123E4567-E89B-12D3-A456-426614174000.png", "..", "...", "%2e%2e"})
    void gecersizBicimliAnahtarlar_404(String key) throws Exception {
        MvcResult result = mockMvc.perform(get("/media/" + key)).andReturn();

        assertThat(result.getResponse().getStatus()).isIn(400, 404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"..%2Fetc%2Fpasswd", "..%2F..%2Fetc%2Fpasswd", "%2e%2e%2fetc%2fpasswd", "..%5Cwindows%5Cwin.ini",
            "123e4567-e89b-12d3-a456-426614174000.png%00.html", "%00"})
    void pathTraversalDenemeleri_hicbirZamanIcerikDondurmez(String key) throws Exception {
        MvcResult result = mockMvc.perform(get("/media/" + key)).andReturn();

        assertThat(result.getResponse().getStatus()).isIn(400, 404);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("root:");
    }

    @Test
    void duzPathTraversal_icerikDondurmez() throws Exception {
        MvcResult result = mockMvc.perform(get("/media/../etc/passwd")).andReturn();

        assertThat(result.getResponse().getStatus()).isNotEqualTo(200);
    }

    @Test
    void mediaYolu_yalnizcaGetIleErisilir() throws Exception {
        StoredMedia stored = storePng();

        MvcResult result = mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/media/" + stored.key())).andReturn();

        assertThat(result.getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(count("select count(*) from media where id = ?", stored.id())).isEqualTo(1);
    }
}
