package com.locgym.pagamento.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/**
 * "PIX copia e cola" no padrão BR Code (EMV MPM do Banco Central): campos TLV com id, tamanho e valor, terminando
 * no CRC16-CCITT (polinômio 0x1021, inicial 0xFFFF) calculado sobre todo o texto, inclusive "6304".
 */
public final class BrCode {

    private BrCode() {}

    /** @param txid identificador da cobrança (até 25 caracteres alfanuméricos) */
    public static String gerar(String chave, String nomeRecebedor, String cidade, BigDecimal valor, String txid) {
        String conta = campo("00", "br.gov.bcb.pix") + campo("01", chave);
        String semCrc = campo("00", "01")
                + campo("01", "12")
                + campo("26", conta)
                + campo("52", "0000")
                + campo("53", "986")
                + campo("54", valor.setScale(2, RoundingMode.HALF_UP).toPlainString())
                + campo("58", "BR")
                + campo("59", ascii(nomeRecebedor, 25))
                + campo("60", ascii(cidade, 15))
                + campo("62", campo("05", txid))
                + "6304";
        return semCrc + crc16(semCrc);
    }

    /** CRC16-CCITT-FALSE em 4 dígitos hexadecimais maiúsculos. */
    public static String crc16(String texto) {
        int crc = 0xFFFF;
        for (byte b : texto.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return String.format("%04X", crc);
    }

    private static String campo(String id, String valor) {
        return id + String.format("%02d", valor.length()) + valor;
    }

    /** Sem acentos, só letras, dígitos, espaço e hífen, truncado. */
    private static String ascii(String texto, int maximo) {
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9 \\-]", "").strip();
        return semAcento.length() <= maximo ? semAcento : semAcento.substring(0, maximo).strip();
    }
}
