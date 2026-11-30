package com.locgym.pagamento.web;

import com.locgym.pagamento.aplicacao.ServicoPagamentoOnline;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Só nos perfis dev e demo: o aluno simula a confirmação do provedor para ver o ciclo completo do PIX. */
@RestController
@Profile({"dev", "demo"})
class SimuladorPixController {

    private final ServicoPagamentoOnline servico;

    SimuladorPixController(ServicoPagamentoOnline servico) {
        this.servico = servico;
    }

    @PostMapping("/api/v1/eu/pix/{idExterno}/simular-pagamento")
    Map<String, String> simular(@PathVariable String idExterno) {
        return Map.of("resultado", servico.simular(idExterno).name());
    }
}
