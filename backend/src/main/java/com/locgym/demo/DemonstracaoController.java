package com.locgym.demo;

import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Público e só no perfil {@code demo}: os logins de demonstração para a página inicial (a senha pública fica no
 * README e na própria página, não aqui). Fora do perfil, a rota não existe (404).
 */
@RestController
@Profile("demo")
class DemonstracaoController {

    record LoginDemo(String email, String papel, String descricao) {}

    record Demonstracao(List<LoginDemo> logins) {}

    private static final Demonstracao LOGINS = new Demonstracao(List.of(
            new LoginDemo("admin@tatame.example", "ADMIN", "Painel da Tatame Norte: dashboard, recepção, relatórios"),
            new LoginDemo("aluno@tatame.example", "ALUNO", "Aluna em dia: plano, horários, frequência e QR Code"),
            new LoginDemo("atrasado@tatame.example", "ALUNO", "Aluno com pagamento atrasado: aviso e PIX"),
            new LoginDemo("multi@demo.example", "ALUNO e ADMIN", "Dois vínculos: aluno numa academia, admin em outra")));

    @GetMapping("/api/v1/publico/demonstracao")
    Demonstracao logins() {
        return LOGINS;
    }
}
