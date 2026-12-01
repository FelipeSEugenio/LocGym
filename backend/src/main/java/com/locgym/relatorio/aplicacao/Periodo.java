package com.locgym.relatorio.aplicacao;

import com.locgym.compartilhado.erros.RequisicaoInvalidaException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Intervalo de datas de negócio, ambos os extremos inclusivos, de no máximo {@value #MAXIMO_DIAS} dias. */
public record Periodo(LocalDate de, LocalDate ate) {

    public static final int MAXIMO_DIAS = 366;

    /** Extremos não informados recebem o padrão; {@code de > ate} ou mais de 366 dias → 400 PERIODO_INVALIDO. */
    public static Periodo de(LocalDate de, LocalDate ate, LocalDate padraoDe, LocalDate padraoAte) {
        LocalDate inicio = de != null ? de : padraoDe;
        LocalDate fim = ate != null ? ate : padraoAte;
        if (inicio.isAfter(fim)) {
            throw new RequisicaoInvalidaException("PERIODO_INVALIDO", "A data inicial deve ser anterior ou igual à final");
        }
        if (ChronoUnit.DAYS.between(inicio, fim) + 1 > MAXIMO_DIAS) {
            throw new RequisicaoInvalidaException("PERIODO_INVALIDO",
                    "O período pode ter no máximo " + MAXIMO_DIAS + " dias");
        }
        return new Periodo(inicio, fim);
    }

    public List<LocalDate> dias() {
        return de.datesUntil(ate.plusDays(1)).toList();
    }
}
