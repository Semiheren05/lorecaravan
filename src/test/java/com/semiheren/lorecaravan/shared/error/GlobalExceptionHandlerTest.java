package com.semiheren.lorecaravan.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.ModelAndView;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static MockHttpServletRequest request(String accept) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/x");
        if (accept != null) {
            request.addHeader("Accept", accept);
        }
        return request;
    }

    @Test
    void forbidden_tarayicidaHtmlSayfasiVe403Doner() {
        Object result = handler.handleForbidden(new ForbiddenException("nope"), request("text/html,*/*"), new MockHttpServletResponse());

        assertThat(result).isInstanceOf(ModelAndView.class);
        ModelAndView mav = (ModelAndView) result;
        assertThat(mav.getViewName()).isEqualTo("error/403");
        assertThat(mav.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void forbidden_digerIstemcidejson403Doner() {
        Object result = handler.handleForbidden(new ForbiddenException("nope"), request("application/json"), new MockHttpServletResponse());

        ResponseEntity<?> entity = (ResponseEntity<?>) result;
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ErrorResponse body = (ErrorResponse) entity.getBody();
        assertThat(body.status()).isEqualTo(403);
        assertThat(body.message()).isEqualTo("nope");
        assertThat(body.timestamp()).isNotNull();
    }

    @Test
    void badRequest_tarayicidaHtmlSayfasiVe400Doner() {
        ModelAndView mav = (ModelAndView) handler.handleBadRequest(new BadRequestException("bad"),
                request("text/html"), new MockHttpServletResponse());

        assertThat(mav.getViewName()).isEqualTo("error/400");
        assertThat(mav.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void badRequest_acceptYoksaJson400Doner() {
        ResponseEntity<?> entity = (ResponseEntity<?>) handler.handleBadRequest(new BadRequestException("bad"),
                request(null), new MockHttpServletResponse());

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(((ErrorResponse) entity.getBody()).message()).isEqualTo("bad");
    }

    @Test
    void notFound_hamIstemcidejson404Doner() {
        ResponseEntity<?> entity = (ResponseEntity<?>) handler.handleNotFound(new NotFoundException("yok"),
                request("*/*"), new MockHttpServletResponse());

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void notFound_tarayicidaHtml404Doner() {
        ModelAndView mav = (ModelAndView) handler.handleNotFound(new NotFoundException("yok"),
                request("text/html"), new MockHttpServletResponse());

        assertThat(mav.getViewName()).isEqualTo("error/404");
        assertThat(mav.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void htmxIstegi_hataParcasiVeRetargetBasliklariylaAyniDurumKodunuDoner() {
        MockHttpServletRequest request = request("*/*");
        request.addHeader("HX-Request", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ModelAndView mav = (ModelAndView) handler.handleForbidden(new ForbiddenException("nope"), request, response);

        assertThat(mav.getViewName()).isEqualTo("fragments/htmx-error :: error");
        assertThat(mav.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(mav.getModel()).containsEntry("messageKey", "htmx.error.403");
        assertThat(response.getHeader("HX-Retarget")).isEqualTo("#flash");
        assertThat(response.getHeader("HX-Reswap")).isEqualTo("innerHTML");
    }

    @Test
    void htmxGecmisGeriYuklemesi_normalHataDavranisiniKorur() {
        MockHttpServletRequest request = request("text/html");
        request.addHeader("HX-Request", "true");
        request.addHeader("HX-History-Restore-Request", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ModelAndView mav = (ModelAndView) handler.handleNotFound(new NotFoundException("yok"), request, response);

        assertThat(mav.getViewName()).isEqualTo("error/404");
        assertThat(response.getHeader("HX-Retarget")).isNull();
    }
}
