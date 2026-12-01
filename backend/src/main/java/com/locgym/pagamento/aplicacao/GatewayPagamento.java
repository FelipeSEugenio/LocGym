package com.locgym.pagamento.aplicacao;

import com.locgym.academia.Academias.Recebedor;
import java.math.BigDecimal;

/** Porta para o provedor de pagamentos (hoje um simulado; um real implementaria a mesma interface e o webhook). */
public interface GatewayPagamento {

    record PixCriado(String provedor, String copiaECola) {}

    /** @param txid id externo da cobrança no provedor (até 25 caracteres alfanuméricos) */
    PixCriado criarPix(String txid, BigDecimal valor, Recebedor recebedor);
}
