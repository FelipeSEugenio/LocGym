package com.locgym.notificacao.dominio;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/** Textos dos avisos, montados com os dados do evento (só ids, valores e datas) e o primeiro nome do aluno. */
public final class Mensagens {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter DIA_MES_ANO = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Mensagens() {}

    /** @throws IllegalArgumentException se faltar um campo do evento ou ele estiver em formato inesperado */
    public static String texto(TipoNotificacao tipo, String nome, Map<String, String> dados) {
        try {
            return montar(tipo, nome, dados);
        } catch (NullPointerException | java.time.DateTimeException e) {
            throw new IllegalArgumentException("Evento sem os dados esperados para " + tipo + ": " + dados.keySet(), e);
        }
    }

    private static String montar(TipoNotificacao tipo, String nome, Map<String, String> dados) {
        return switch (tipo) {
            case COBRANCA_GERADA -> "Olá, %s! Sua mensalidade de %s vence em %s."
                    .formatted(nome, moeda(dados.get("valor")), diaMes(dados.get("vencimento")));
            case COBRANCA_ATRASADA -> ("Olá, %s! Sua mensalidade de %s venceu em %s. "
                    + "Regularize na recepção para continuar treinando.")
                    .formatted(nome, moeda(dados.get("valor")), diaMes(dados.get("vencimento")));
            case PAGAMENTO_CONFIRMADO -> "Olá, %s! Recebemos seu pagamento de %s. Obrigado!"
                    .formatted(nome, moeda(dados.get("valor")));
            case MATRICULA_VENCIDA -> ("Olá, %s. Sua matrícula venceu em %s por falta de pagamento. "
                    + "Fale com a recepção para reativar.").formatted(nome, diaMes(dados.get("vigenteAte")));
            case MATRICULA_RENOVADA -> "Olá, %s! Sua matrícula foi renovada até %s."
                    .formatted(nome, LocalDate.parse(dados.get("vigenteAte")).format(DIA_MES_ANO));
            case CHECKIN_CONFIRMADO -> "Presença registrada em %s às %s. Bom treino, %s!"
                    .formatted(diaMes(dados.get("data")), hora(dados.get("hora")), nome);
        };
    }

    static String moeda(String valor) {
        // o formato do JDK usa espaço não separável depois de "R$"
        return NumberFormat.getCurrencyInstance(PT_BR).format(new BigDecimal(valor)).replace(' ', ' ');
    }

    private static String diaMes(String iso) {
        return LocalDate.parse(iso).format(DIA_MES);
    }

    private static String hora(String hora) {
        return hora.length() >= 5 ? hora.substring(0, 5) : hora;
    }
}
