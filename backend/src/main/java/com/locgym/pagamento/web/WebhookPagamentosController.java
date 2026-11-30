package com.locgym.pagamento.web;

import com.locgym.pagamento.aplicacao.ServicoPagamentoOnline;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Confirmação do provedor de pagamentos (público, sem JWT): vale pela assinatura HMAC do corpo, lido como texto
 * cru para a assinatura bater byte a byte.
 */
@RestController
class WebhookPagamentosController {

    private final ServicoPagamentoOnline servico;

    WebhookPagamentosController(ServicoPagamentoOnline servico) {
        this.servico = servico;
    }

    @PostMapping("/api/v1/webhooks/pagamentos/simulado")
    Map<String, String> receber(@RequestBody String corpo,
                                @RequestHeader(name = "X-Assinatura", required = false) String assinatura) {
        return Map.of("resultado", servico.processarWebhook(corpo, assinatura).name());
    }
}
