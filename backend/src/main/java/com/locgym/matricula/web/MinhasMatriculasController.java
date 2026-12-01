package com.locgym.matricula.web;

import com.locgym.matricula.aplicacao.ServicoMinhasMatriculas;
import com.locgym.matricula.aplicacao.ServicoMinhasMatriculas.MinhasMatriculas;
import com.locgym.matricula.dominio.MatriculaDoAluno;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Portal do aluno (perfil ALUNO): matrícula vigente e histórico. */
@RestController
class MinhasMatriculasController {

    record Vigente(UUID id, String status, LocalDate dataInicio, LocalDate vigenteAte, String planoNome,
                   BigDecimal valor, String periodicidade, LocalDate suspensaDesde) {
        static Vigente de(MatriculaDoAluno m) {
            return m == null ? null : new Vigente(m.id(), m.status().name(), m.dataInicio(), m.vigenteAte(),
                    m.planoNome(), m.valor(), m.periodicidade(), m.suspensaDesde());
        }
    }

    record Anterior(UUID id, String status, LocalDate dataInicio, LocalDate vigenteAte, String planoNome,
                    String motivo) {
        static Anterior de(MatriculaDoAluno m) {
            return new Anterior(m.id(), m.status().name(), m.dataInicio(), m.vigenteAte(), m.planoNome(), m.motivo());
        }
    }

    record Resposta(Vigente vigente, List<Anterior> anteriores) {
        static Resposta de(MinhasMatriculas m) {
            return new Resposta(Vigente.de(m.vigente()), m.anteriores().stream().map(Anterior::de).toList());
        }
    }

    private final ServicoMinhasMatriculas servico;

    MinhasMatriculasController(ServicoMinhasMatriculas servico) {
        this.servico = servico;
    }

    @GetMapping("/api/v1/eu/matriculas")
    Resposta minhas() {
        return Resposta.de(servico.doUsuarioAtual());
    }
}
