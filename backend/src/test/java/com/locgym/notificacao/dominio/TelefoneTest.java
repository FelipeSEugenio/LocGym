package com.locgym.notificacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TelefoneTest {

    @Test
    void celularComMascara() {
        assertThat(Telefone.e164("(11) 98765-4321")).contains("+5511987654321");
    }

    @Test
    void fixoComDezDigitos() {
        assertThat(Telefone.e164("1132654000")).contains("+551132654000");
    }

    @Test
    void jaComCodigoDoPais() {
        assertThat(Telefone.e164("+55 21 99888-7777")).contains("+5521998887777");
        assertThat(Telefone.e164("5521998887777")).contains("+5521998887777");
    }

    @Test
    void invalidos() {
        assertThat(Telefone.e164(null)).isEmpty();
        assertThat(Telefone.e164("")).isEmpty();
        assertThat(Telefone.e164("98765-4321")).isEmpty();
        assertThat(Telefone.e164("0198765432")).isEmpty();
        assertThat(Telefone.e164("119876543210")).isEmpty();
    }

    @Test
    void mascaraParaExibicao() {
        assertThat(Telefone.mascarar("+5511987654321")).isEqualTo("+55 11 •••••-4321");
        assertThat(Telefone.mascarar(null)).isNull();
    }
}
