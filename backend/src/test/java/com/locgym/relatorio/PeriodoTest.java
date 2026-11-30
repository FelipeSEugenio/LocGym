package com.locgym.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.locgym.compartilhado.erros.RequisicaoInvalidaException;
import com.locgym.relatorio.aplicacao.Periodo;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PeriodoTest {

    static final LocalDate PADRAO_DE = LocalDate.of(2026, 10, 25);
    static final LocalDate PADRAO_ATE = LocalDate.of(2026, 11, 23);

    @Test
    void padraoQuandoAmbosNulos() {
        assertThat(Periodo.de(null, null, PADRAO_DE, PADRAO_ATE)).isEqualTo(new Periodo(PADRAO_DE, PADRAO_ATE));
    }

    @Test
    void soDeInformadoUsaAtePadrao() {
        var p = Periodo.de(LocalDate.of(2026, 11, 1), null, PADRAO_DE, PADRAO_ATE);
        assertThat(p).isEqualTo(new Periodo(LocalDate.of(2026, 11, 1), PADRAO_ATE));
    }

    @Test
    void deDepoisDeAteEhInvalido() {
        assertThatThrownBy(() -> Periodo.de(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 1), PADRAO_DE, PADRAO_ATE))
                .isInstanceOf(RequisicaoInvalidaException.class)
                .extracting("codigo").isEqualTo("PERIODO_INVALIDO");
    }

    @Test
    void ate366DiasEhValidoE367Invalido() {
        LocalDate de = LocalDate.of(2025, 1, 1);
        assertThat(Periodo.de(de, de.plusDays(365), PADRAO_DE, PADRAO_ATE).dias()).hasSize(366);
        assertThatThrownBy(() -> Periodo.de(de, de.plusDays(366), PADRAO_DE, PADRAO_ATE))
                .isInstanceOf(RequisicaoInvalidaException.class)
                .extracting("codigo").isEqualTo("PERIODO_INVALIDO");
    }

    @Test
    void diasInclusivos() {
        var p = new Periodo(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 23));
        assertThat(p.dias()).containsExactly(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 22),
                LocalDate.of(2026, 11, 23));
    }
}
