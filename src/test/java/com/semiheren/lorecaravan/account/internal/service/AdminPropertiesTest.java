package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AdminPropertiesTest {

    @Test
    void liste_kirpilirKucukHarfeCevrilirVeTekrarlarAtilir() {
        assertThat(new AdminProperties(" A@x.com , b@y.com,,a@X.COM ").emailList())
                .containsExactly("a@x.com", "b@y.com");
    }

    @Test
    void nullVeBos_bosListeVerir() {
        assertThat(new AdminProperties(null).emailList()).isEmpty();
        assertThat(new AdminProperties("  ").emailList()).isEmpty();
    }
}
