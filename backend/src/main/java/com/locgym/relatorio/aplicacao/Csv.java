package com.locgym.relatorio.aplicacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * CSV que o Excel em português abre direto: UTF-8 com BOM, separador ";", vírgula decimal, datas dd/MM/yyyy e
 * linhas terminadas em CRLF. Texto que começa com =, +, - ou @ ganha um apóstrofo (injeção de fórmula).
 */
public final class Csv {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private Csv() {}

    public static String gerar(List<String> cabecalho, List<? extends List<?>> linhas) {
        StringBuilder s = new StringBuilder("﻿");
        linha(s, cabecalho);
        linhas.forEach(l -> linha(s, l));
        return s.toString();
    }

    private static void linha(StringBuilder s, List<?> valores) {
        for (int i = 0; i < valores.size(); i++) {
            if (i > 0) s.append(';');
            s.append(celula(valores.get(i)));
        }
        s.append("\r\n");
    }

    static String celula(Object valor) {
        return switch (valor) {
            case null -> "";
            case BigDecimal b -> b.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
            case Double d -> BigDecimal.valueOf(d).stripTrailingZeros().toPlainString().replace('.', ',');
            case LocalDate d -> d.format(DATA);
            case LocalTime t -> t.format(HORA);
            case Number n -> n.toString();
            default -> texto(valor.toString());
        };
    }

    private static String texto(String t) {
        String seguro = !t.isEmpty() && "=+-@\t\r".indexOf(t.charAt(0)) >= 0 ? "'" + t : t;
        if (seguro.contains(";") || seguro.contains("\"") || seguro.contains("\n") || seguro.contains("\r")) {
            return "\"" + seguro.replace("\"", "\"\"") + "\"";
        }
        return seguro;
    }
}
