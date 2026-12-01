package com.locgym.pagamento.aplicacao;

import com.locgym.aluno.Alunos;
import com.locgym.compartilhado.erros.NaoEncontradoException;
import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.compartilhado.tempo.Calendario;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.pagamento.dominio.Cobranca;
import com.locgym.pagamento.dominio.CobrancaRepositorio;
import com.locgym.pagamento.dominio.StatusCobranca;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Portal do aluno: cobranças e situação financeira do aluno do usuário logado (todas as matrículas). */
@Service
public class ServicoMinhasCobrancas {

    /** Cobrança PENDENTE vencendo em até este número de dias deixa a situação "PENDENTE". */
    static final int DIAS_AVISO_PENDENTE = 7;

    public enum TipoSituacao { EM_DIA, PENDENTE, ATRASADO }

    /** {@code proxima} = a em aberto de menor vencimento (nula se nada em aberto). */
    public record Situacao(TipoSituacao tipo, LocalDate vencimentoMaisAntigo, Integer diasDeAtraso, Cobranca proxima) {}

    public record MinhasCobrancas(Situacao situacao, Pagina<Cobranca> cobrancas) {}

    private final CobrancaRepositorio cobrancas;
    private final Alunos alunos;
    private final Calendario calendario;

    public ServicoMinhasCobrancas(CobrancaRepositorio cobrancas, Alunos alunos, Calendario calendario) {
        this.cobrancas = cobrancas;
        this.alunos = alunos;
        this.calendario = calendario;
    }

    @Transactional(readOnly = true)
    public MinhasCobrancas doUsuarioAtual(int pagina, int tamanho) {
        var alunoId = alunos.idDoUsuario(TenantContext.exigir().usuarioId())
                .orElseThrow(() -> new NaoEncontradoException("Aluno não encontrado"));
        return new MinhasCobrancas(situacao(cobrancas.emAbertoDoAluno(alunoId), calendario.hoje()),
                cobrancas.doAlunoRecentes(alunoId, pagina, tamanho));
    }

    /** @param emAberto PENDENTE/ATRASADO ordenadas por vencimento crescente */
    static Situacao situacao(List<Cobranca> emAberto, LocalDate hoje) {
        Cobranca proxima = emAberto.isEmpty() ? null : emAberto.getFirst();
        var atrasada = emAberto.stream().filter(c -> c.status() == StatusCobranca.ATRASADO).findFirst();
        if (atrasada.isPresent()) {
            LocalDate venc = atrasada.get().vencimento();
            return new Situacao(TipoSituacao.ATRASADO, venc, (int) ChronoUnit.DAYS.between(venc, hoje), proxima);
        }
        boolean venceLogo = emAberto.stream().anyMatch(c -> c.status() == StatusCobranca.PENDENTE
                && !c.vencimento().isAfter(hoje.plusDays(DIAS_AVISO_PENDENTE)));
        return new Situacao(venceLogo ? TipoSituacao.PENDENTE : TipoSituacao.EM_DIA, null, null, proxima);
    }
}
