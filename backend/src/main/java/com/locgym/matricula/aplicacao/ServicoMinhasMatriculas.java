package com.locgym.matricula.aplicacao;

import com.locgym.aluno.Alunos;
import com.locgym.compartilhado.erros.NaoEncontradoException;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.matricula.dominio.MatriculaDoAluno;
import com.locgym.matricula.dominio.MatriculaRepositorio;
import com.locgym.matricula.dominio.StatusMatricula;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Portal do aluno: as matrículas do aluno do usuário logado, na academia do contexto. */
@Service
public class ServicoMinhasMatriculas {

    /** {@code vigente} = a não cancelada (no máximo uma); {@code anteriores} = as canceladas. */
    public record MinhasMatriculas(MatriculaDoAluno vigente, List<MatriculaDoAluno> anteriores) {}

    private final MatriculaRepositorio matriculas;
    private final Alunos alunos;

    public ServicoMinhasMatriculas(MatriculaRepositorio matriculas, Alunos alunos) {
        this.matriculas = matriculas;
        this.alunos = alunos;
    }

    @Transactional(readOnly = true)
    public MinhasMatriculas doUsuarioAtual() {
        var alunoId = alunos.idDoUsuario(TenantContext.exigir().usuarioId())
                .orElseThrow(() -> new NaoEncontradoException("Aluno não encontrado"));
        List<MatriculaDoAluno> todas = matriculas.doAluno(alunoId);
        var vigente = todas.stream().filter(m -> m.status() != StatusMatricula.CANCELADA).findFirst().orElse(null);
        return new MinhasMatriculas(vigente,
                todas.stream().filter(m -> m.status() == StatusMatricula.CANCELADA).toList());
    }
}
