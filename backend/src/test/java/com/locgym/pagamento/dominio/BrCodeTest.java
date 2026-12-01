package com.locgym.pagamento.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BrCodeTest {

    /** Lê um TLV EMV (id de 2 dígitos, tamanho de 2 dígitos, valor). */
    static Map<String, String> tlv(String s) {
        Map<String, String> campos = new LinkedHashMap<>();
        int i = 0;
        while (i < s.length()) {
            String id = s.substring(i, i + 2);
            int tam = Integer.parseInt(s.substring(i + 2, i + 4));
            campos.put(id, s.substring(i + 4, i + 4 + tam));
            i += 4 + tam;
        }
        return campos;
    }

    @Test
    void crc16CcittFalseValorDeReferencia() {
        assertThat(BrCode.crc16("123456789")).isEqualTo("29B1");
    }

    @Test
    void geraOsCamposDoPadraoEMVDoPix() {
        String codigo = BrCode.gerar("11444777000161", "Tatame Norte Jiu-Jitsu", "São Paulo", new BigDecimal("180"),
                "ABC123def456GHI789jkl0123");

        Map<String, String> c = tlv(codigo);
        assertThat(c.keySet()).containsExactly("00", "01", "26", "52", "53", "54", "58", "59", "60", "62", "63");
        assertThat(c.get("00")).isEqualTo("01");
        assertThat(c.get("01")).isEqualTo("12");
        assertThat(tlv(c.get("26"))).containsEntry("00", "br.gov.bcb.pix").containsEntry("01", "11444777000161");
        assertThat(c.get("52")).isEqualTo("0000");
        assertThat(c.get("53")).isEqualTo("986");
        assertThat(c.get("54")).isEqualTo("180.00");
        assertThat(c.get("58")).isEqualTo("BR");
        assertThat(c.get("59")).isEqualTo("Tatame Norte Jiu-Jitsu");
        assertThat(c.get("60")).isEqualTo("Sao Paulo");
        assertThat(tlv(c.get("62"))).containsEntry("05", "ABC123def456GHI789jkl0123");
        assertThat(c.get("63")).isEqualTo(BrCode.crc16(codigo.substring(0, codigo.length() - 4)));
    }

    @Test
    void nomeECidadeSemAcentoETruncados() {
        String codigo = BrCode.gerar("11444777000161", "Associação Atlética de Jiu-Jitsu Brasileiro", "São José dos Campos",
                new BigDecimal("1800.5"), "TX1");
        Map<String, String> c = tlv(codigo);
        assertThat(c.get("59")).isEqualTo("Associacao Atletica de Ji").hasSize(25);
        assertThat(c.get("60")).isEqualTo("Sao Jose dos Ca").hasSize(15);
        assertThat(c.get("54")).isEqualTo("1800.50");
    }
}
