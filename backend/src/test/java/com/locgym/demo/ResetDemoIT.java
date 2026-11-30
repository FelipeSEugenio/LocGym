package com.locgym.demo;

import static com.locgym.apoio.Cenarios.comoAdmin;
import static com.locgym.apoio.Cenarios.cpfValido;
import static com.locgym.apoio.Cenarios.dadosAluno;
import static com.locgym.apoio.Cenarios.emailUnico;
import static com.locgym.apoio.Cenarios.novoAdministrador;
import static org.assertj.core.api.Assertions.assertThat;

import com.locgym.TestcontainersConfig;
import com.locgym.TestcontainersConfig.BancoSuperusuario;
import com.locgym.apoio.Cenarios.Admin;
import com.locgym.apoio.ClienteHttp;
import com.locgym.compartilhado.tenancy.DadosDeTeste;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

/** O reset diário da demo apaga e recarrega só as academias de demonstração. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"locgym.outbox.relay-habilitado=false", "locgym.rotina-diaria.habilitada=false"})
@Import(TestcontainersConfig.class)
@ActiveProfiles("demo")
class ResetDemoIT {

    @LocalServerPort int porta;
    @Autowired JsonMapper json;
    @Autowired BancoSuperusuario su;
    @Autowired ResetDemo reset;

    ClienteHttp http;

    @BeforeEach
    void preparar() {
        http = new ClienteHttp(porta, json);
    }

    long contar(String sql, Object... args) {
        return su.jdbc().queryForObject(sql, Long.class, args);
    }

    ClienteHttp adminDemo() {
        var r = http.post("/api/v1/auth/login", Map.of("email", "admin@tatame.example", "senha", CargaDemo.SENHA));
        return http.comToken(r.texto("accessToken")).comContexto(CargaDemo.TATAME_NORTE, "ADMIN");
    }

    @Test
    void recarregaAsAcademiasDeDemoEApagaOQueOVisitanteCriou() {
        long alunos = contar("select count(*) from aluno where academia_id = ?", CargaDemo.TATAME_NORTE);
        String email = emailUnico("visitante");
        var criado = adminDemo().post("/api/v1/alunos", dadosAluno("Visitante da Demo", email, cpfValido()));
        assertThat(criado.status()).as(criado.corpo().toString()).isEqualTo(201);
        su.jdbc().update("update aluno set status = 'INATIVO' where academia_id = ? and nome = 'Ana Beatriz Souza'",
                CargaDemo.TATAME_NORTE);

        reset.resetar();

        assertThat(contar("select count(*) from aluno where academia_id = ?", CargaDemo.TATAME_NORTE)).isEqualTo(alunos);
        assertThat(contar("select count(*) from usuario where email = ?", email)).isZero();
        assertThat(su.jdbc().queryForObject("select status from aluno where academia_id = ? and nome = 'Ana Beatriz Souza'",
                String.class, CargaDemo.TATAME_NORTE)).isEqualTo("ATIVO");
        assertThat(contar("select count(*) from checkin where academia_id = ?", CargaDemo.TATAME_NORTE)).isPositive();
        assertThat(adminDemo().get("/api/v1/relatorios/indicadores").status()).isEqualTo(200);
    }

    @Test
    void visitanteNaoTomaOLoginDaDemo() {
        var admin = adminDemo();
        var nova = admin.post("/api/v1/academias", com.locgym.apoio.Cenarios.dadosAcademia("Academia do Visitante"));
        assertThat(nova.status()).as(nova.corpo().toString()).isEqualTo(201);
        var troca = admin.post("/api/v1/auth/trocar-senha", Map.of("senhaAtual", CargaDemo.SENHA,
                "novaSenha", "senha-do-visitante-1"));
        assertThat(troca.status()).as(troca.corpo().toString()).isEqualTo(200);

        reset.resetar();

        var login = http.post("/api/v1/auth/login", Map.of("email", "admin@tatame.example", "senha", CargaDemo.SENHA));
        assertThat(login.status()).as(login.corpo().toString()).isEqualTo(200);
        assertThat(contar("select count(*) from refresh_token r join usuario u on u.id = r.usuario_id "
                + "where u.email = 'admin@tatame.example' and r.revogado_em is null and r.usado_em is null")).isLessThanOrEqualTo(1);
    }

    @Test
    void naoTocaAcademiaComum() {
        Admin comum = novoAdministrador(http);
        UUID plano = DadosDeTeste.plano(su.jdbc(), comum.academiaId(), "Plano comum");
        String email = emailUnico("comum");
        comoAdmin(http, comum).post("/api/v1/alunos", dadosAluno("Aluno Comum", email, cpfValido()));
        long antes = contar("select count(*) from aluno where academia_id = ?", comum.academiaId());

        reset.resetar();

        assertThat(contar("select count(*) from aluno where academia_id = ?", comum.academiaId())).isEqualTo(antes);
        assertThat(contar("select count(*) from plano where id = ?", plano)).isEqualTo(1);
        assertThat(contar("select count(*) from usuario where email in (?, ?)", email, comum.email())).isEqualTo(2);
        assertThat(contar("select count(*) from academia where id = ?", comum.academiaId())).isEqualTo(1);
    }

    @Test
    void doisResetsSeguidosFuncionam() {
        reset.resetar();
        reset.resetar();
        assertThat(contar("select count(*) from academia where id in (?, ?)", CargaDemo.TATAME_NORTE,
                CargaDemo.EQUIPE_LITORAL)).isEqualTo(2);
    }
}
