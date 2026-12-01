package com.locgym.pagamento.infraestrutura;

import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.pagamento.dominio.PagamentoOnline;
import com.locgym.pagamento.dominio.PagamentoOnlineRepositorio;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Pagamentos online por JDBC, sob o RLS da academia do contexto (exceto a busca da academia pelo id externo). */
@Repository
class PagamentoOnlineJdbc implements PagamentoOnlineRepositorio {

    private final JdbcTemplate jdbc;

    PagamentoOnlineJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void inserir(PagamentoOnline p) {
        jdbc.update("""
                insert into pagamento_online (id, academia_id, cobranca_id, aluno_id, provedor, id_externo, copia_e_cola,
                                              valor, status, expira_em, criado_em, pago_em)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, p.id(), TenantContext.exigir().academiaId(), p.cobrancaId(), p.alunoId(), p.provedor(),
                p.idExterno(), p.copiaECola(), p.valor(), p.status().name(), ts(p.expiraEm()), ts(p.criadoEm()),
                ts(p.pagoEm()));
    }

    @Override
    public void salvar(PagamentoOnline p) {
        jdbc.update("update pagamento_online set status = ?, pago_em = ? where id = ?", p.status().name(),
                ts(p.pagoEm()), p.id());
    }

    @Override
    public Optional<PagamentoOnline> criadoDaCobranca(UUID cobrancaId) {
        return jdbc.query("""
                select * from pagamento_online where cobranca_id = ? and status = 'CRIADO'
                 order by criado_em desc limit 1
                """, PagamentoOnlineJdbc::linha, cobrancaId).stream().findFirst();
    }

    @Override
    public Optional<PagamentoOnline> porIdExternoParaAtualizar(String idExterno) {
        return jdbc.query("select * from pagamento_online where id_externo = ? for update", PagamentoOnlineJdbc::linha,
                idExterno).stream().findFirst();
    }

    @Override
    public Optional<PagamentoOnline> porIdExterno(String idExterno) {
        return jdbc.query("select * from pagamento_online where id_externo = ?", PagamentoOnlineJdbc::linha, idExterno)
                .stream().findFirst();
    }

    @Override
    public Optional<UUID> cobrancaDoIdExterno(String idExterno) {
        return jdbc.queryForList("select cobranca_id from pagamento_online where id_externo = ?", UUID.class, idExterno)
                .stream().findFirst();
    }

    @Override
    public Optional<UUID> academiaDoIdExterno(String idExterno) {
        return Optional.ofNullable(jdbc.queryForObject("select academia_do_pagamento_online(?)", UUID.class, idExterno));
    }

    private static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    private static PagamentoOnline linha(ResultSet rs, int i) throws SQLException {
        Timestamp pago = rs.getTimestamp("pago_em");
        return new PagamentoOnline(rs.getObject("id", UUID.class), rs.getObject("cobranca_id", UUID.class),
                rs.getObject("aluno_id", UUID.class), rs.getString("provedor"), rs.getString("id_externo"),
                rs.getString("copia_e_cola"), rs.getBigDecimal("valor"),
                PagamentoOnline.Status.valueOf(rs.getString("status")), rs.getTimestamp("expira_em").toInstant(),
                rs.getTimestamp("criado_em").toInstant(), pago == null ? null : pago.toInstant());
    }
}
