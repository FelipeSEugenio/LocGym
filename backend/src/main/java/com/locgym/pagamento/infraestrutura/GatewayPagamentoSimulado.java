package com.locgym.pagamento.infraestrutura;

import com.locgym.academia.Academias.Recebedor;
import com.locgym.pagamento.aplicacao.GatewayPagamento;
import com.locgym.pagamento.dominio.BrCode;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Provedor simulado: gera um BR Code válido (chave = CNPJ da academia), mas nenhum banco recebe o dinheiro. A
 * confirmação chega pelo mesmo webhook assinado que um provedor real usaria (no dev/demo, pelo simulador).
 */
@Component
class GatewayPagamentoSimulado implements GatewayPagamento {

    static final String PROVEDOR = "simulado";

    @Override
    public PixCriado criarPix(String txid, BigDecimal valor, Recebedor recebedor) {
        return new PixCriado(PROVEDOR, BrCode.gerar(recebedor.cnpj(), recebedor.nome(), recebedor.cidade(), valor, txid));
    }
}
