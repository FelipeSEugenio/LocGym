package com.locgym.pagamento.web;

import com.locgym.pagamento.aplicacao.ServicoPagamentoOnline;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Portal do aluno (perfil ALUNO): PIX da cobrança em aberto mais antiga. */
@RestController
class PixController {

    /** {@code simulavel}: perfis dev/demo, onde o portal oferece "simular pagamento". */
    record PixResposta(String idExterno, String copiaECola, BigDecimal valor, Instant expiraEm, boolean simulavel) {}

    private final ServicoPagamentoOnline servico;
    private final boolean simulavel;

    PixController(ServicoPagamentoOnline servico, Environment ambiente) {
        this.servico = servico;
        this.simulavel = ambiente.acceptsProfiles(Profiles.of("dev | demo"));
    }

    @org.springframework.web.bind.annotation.GetMapping("/api/v1/eu/pix/{idExterno}")
    java.util.Map<String, String> status(@PathVariable String idExterno) {
        return java.util.Map.of("status", servico.statusDoPix(idExterno).name());
    }

    @PostMapping("/api/v1/eu/cobrancas/{id}/pix")
    @ResponseStatus(HttpStatus.CREATED)
    PixResposta gerar(@PathVariable UUID id) {
        var p = servico.gerarPix(id);
        return new PixResposta(p.idExterno(), p.copiaECola(), p.valor(), p.expiraEm(), simulavel);
    }

}
