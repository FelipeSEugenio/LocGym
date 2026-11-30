package com.locgym.agenda.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.locgym.agenda.aplicacao.ServicoHorarios;
import com.locgym.agenda.dominio.Horario;
import com.locgym.agenda.dominio.StatusHorario;
import java.time.LocalTime;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Portal do aluno (perfil ALUNO): grade semanal ativa da academia, por dia e início. */
@RestController
class MeusHorariosController {

    record HorarioPortal(int diaSemana, @JsonFormat(pattern = "HH:mm") LocalTime inicio,
                         @JsonFormat(pattern = "HH:mm") LocalTime fim, String tipo, String professorNome) {}

    private final ServicoHorarios servico;

    MeusHorariosController(ServicoHorarios servico) {
        this.servico = servico;
    }

    @GetMapping("/api/v1/eu/horarios")
    List<HorarioPortal> grade() {
        List<Horario> ativos = servico.listar(null, StatusHorario.ATIVO);
        var nomes = servico.nomesDosProfessores(ativos.stream().map(Horario::professorId).distinct().toList());
        return ativos.stream()
                .map(h -> new HorarioPortal(h.diaSemana(), h.inicio(), h.fim(), h.tipo(), nomes.get(h.professorId())))
                .toList();
    }
}
