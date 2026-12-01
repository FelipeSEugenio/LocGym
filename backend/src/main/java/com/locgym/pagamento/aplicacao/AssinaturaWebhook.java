package com.locgym.pagamento.aplicacao;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Assinatura do webhook do gateway: {@code sha256=<hex do HMAC-SHA256 do corpo>}, comparada em tempo constante. */
public class AssinaturaWebhook {

    private static final String PREFIXO = "sha256=";

    private final SecretKeySpec chave;

    public AssinaturaWebhook(String segredo) {
        if (segredo == null || segredo.length() < 32) {
            throw new IllegalArgumentException("O segredo do webhook precisa de ao menos 32 caracteres");
        }
        this.chave = new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public String assinar(String corpo) {
        return PREFIXO + HexFormat.of().formatHex(hmac(corpo));
    }

    public boolean valida(String corpo, String assinatura) {
        if (corpo == null || assinatura == null || !assinatura.startsWith(PREFIXO)) {
            return false;
        }
        byte[] recebida;
        try {
            recebida = HexFormat.of().parseHex(assinatura.substring(PREFIXO.length()));
        } catch (IllegalArgumentException e) {
            return false;
        }
        return MessageDigest.isEqual(hmac(corpo), recebida);
    }

    private byte[] hmac(String corpo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(chave);
            return mac.doFinal(corpo.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
