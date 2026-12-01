package com.locgym.compartilhado.config;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Perfil {@code prod}: a aplicação não sobe sem os segredos (em desenvolvimento, chaves vazias viram temporárias)
 * nem com a senha padrão do papel do banco. A mensagem lista as variáveis que faltam.
 */
@Component
@Profile("prod")
public class SegredosDeProducao {

    static final String SENHA_PADRAO_DO_BANCO = "locgym_app";

    private final Environment ambiente;

    public SegredosDeProducao(Environment ambiente) {
        this.ambiente = ambiente;
    }

    @PostConstruct
    public void verificar() {
        List<String> faltando = problemas(ambiente);
        if (!faltando.isEmpty()) {
            throw new IllegalStateException("Perfil prod sem configuração obrigatória: " + String.join(", ", faltando));
        }
    }

    static List<String> problemas(Environment ambiente) {
        List<String> p = new ArrayList<>();
        exigir(ambiente, "locgym.jwt.chave-privada", "JWT_CHAVE_PRIVADA", p);
        exigir(ambiente, "locgym.checkin.chave-qr", "CHECKIN_CHAVE_QR", p);
        exigir(ambiente, "locgym.pagamento.segredo-webhook", "GATEWAY_SEGREDO_WEBHOOK", p);
        if (SENHA_PADRAO_DO_BANCO.equals(ambiente.getProperty("spring.datasource.password"))) {
            p.add("DB_APP_PASSWORD (valor padrão)");
        }
        return p;
    }

    private static void exigir(Environment ambiente, String propriedade, String variavel, List<String> p) {
        String valor = ambiente.getProperty(propriedade);
        if (valor == null || valor.isBlank()) {
            p.add(variavel);
        }
    }
}
