package com.semiheren.lorecaravan.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class HtmxRequestsTest {

    @Test
    void htmxIstegi_parcaIster() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("HX-Request", "true");

        assertThat(HtmxRequests.wantsFragment(request)).isTrue();
    }

    @Test
    void headerBuyukKucukHarfeDuyarsiz() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("HX-Request", "TRUE");

        assertThat(HtmxRequests.wantsFragment(request)).isTrue();
    }

    @Test
    void duzIstek_tamSayfaIster() {
        assertThat(HtmxRequests.wantsFragment(new MockHttpServletRequest())).isFalse();
    }

    @Test
    void hxRequestFalse_tamSayfaIster() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("HX-Request", "false");

        assertThat(HtmxRequests.wantsFragment(request)).isFalse();
    }

    @Test
    void gecmisGeriYuklemesi_tamSayfaIster() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("HX-Request", "true");
        request.addHeader("HX-History-Restore-Request", "true");

        assertThat(HtmxRequests.wantsFragment(request)).isFalse();
    }

    @Test
    void markVary_ikiHeaderiEkler() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        HtmxRequests.markVaryOnHtmx(response);

        assertThat(response.getHeaders(HttpHeaders.VARY)).containsExactly("HX-Request",
                "HX-History-Restore-Request");
    }
}
