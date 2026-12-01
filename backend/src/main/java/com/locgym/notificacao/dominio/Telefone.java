package com.locgym.notificacao.dominio;

import java.util.Optional;

/** Telefone brasileiro no formato E.164 (+55 DDD número), exigido pelo WhatsApp. */
public final class Telefone {

    private Telefone() {}

    /** Aceita máscaras e o prefixo 55; exige DDD 11–99 e 10 (fixo) ou 11 (celular) dígitos. */
    public static Optional<String> e164(String bruto) {
        if (bruto == null) {
            return Optional.empty();
        }
        String digitos = bruto.replaceAll("\\D", "");
        if (digitos.startsWith("55") && (digitos.length() == 12 || digitos.length() == 13)) {
            digitos = digitos.substring(2);
        }
        if ((digitos.length() != 10 && digitos.length() != 11) || digitos.charAt(0) == '0') {
            return Optional.empty();
        }
        return Optional.of("+55" + digitos);
    }

    /** "+5511987654321" → "+55 11 •••••-4321" (para telas e logs). */
    public static String mascarar(String e164) {
        if (e164 == null || e164.length() < 8) {
            return e164;
        }
        String ddd = e164.substring(3, 5);
        String fim = e164.substring(e164.length() - 4);
        return "+55 " + ddd + " " + "•".repeat(e164.length() - 9) + "-" + fim;
    }
}
