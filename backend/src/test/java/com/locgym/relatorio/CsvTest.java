package com.locgym.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.relatorio.aplicacao.Csv;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CsvTest {

    static String gerar(List<String> cabecalho, List<Object>... linhas) {
        return Csv.gerar(cabecalho, Arrays.asList(linhas));
    }

    @Test
    void bomCabecalhoSeparadorEFormatosBrasileiros() {
        String csv = gerar(List.of("Data", "Aluno", "Valor", "Pontualidade"),
                List.of(LocalDate.of(2026, 11, 5), "Ana", new BigDecimal("1800.5"), 66.7));
        assertThat(csv).startsWith("﻿");
        assertThat(csv.substring(1)).isEqualTo("Data;Aluno;Valor;Pontualidade\r\n05/11/2026;Ana;1800,50;66,7\r\n");
    }

    @Test
    void nuloViraVazio() {
        assertThat(gerar(List.of("A", "B"), Arrays.asList(null, 3L)).substring(1)).isEqualTo("A;B\r\n;3\r\n");
    }

    @Test
    void aspasEQuebraDeLinha() {
        String csv = gerar(List.of("Nome"), List.of("Silva; \"Tatame\"\nNorte"));
        assertThat(csv.substring(1)).isEqualTo("Nome\r\n\"Silva; \"\"Tatame\"\"\nNorte\"\r\n");
    }

    @Test
    void protegeInjecaoDeFormula() {
        String csv = gerar(List.of("Nome"), List.of("=HYPERLINK(\"x\")"), List.of("+1"), List.of("-2"), List.of("@soma"));
        assertThat(csv.substring(1).split("\r\n")).containsExactly("Nome", "\"'=HYPERLINK(\"\"x\"\")\"", "'+1", "'-2", "'@soma");
    }

    @Test
    void numeroNegativoNaoEhTexto() {
        assertThat(gerar(List.of("V"), List.of(new BigDecimal("-3.5"))).substring(1)).isEqualTo("V\r\n-3,50\r\n");
    }
}
