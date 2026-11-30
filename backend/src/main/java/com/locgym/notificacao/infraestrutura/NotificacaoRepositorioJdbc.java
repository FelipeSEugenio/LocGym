package com.locgym.notificacao.infraestrutura;

import com.locgym.compartilhado.paginacao.Pagina;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.notificacao.dominio.Canal;
import com.locgym.notificacao.dominio.Notificacao;
import com.locgym.notificacao.dominio.NotificacaoRepositorio;
import com.locgym.notificacao.dominio.StatusNotificacao;
import com.locgym.notificacao.dominio.TipoNotificacao;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Avisos por JDBC; o RLS restringe tudo à academia do contexto da transação. */
@Repository
class NotificacaoRepositorioJdbc implements NotificacaoRepositorio {

    private final NamedParameterJdbcTemplate jdbc;

    NotificacaoRepositorioJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource parametros(Notificacao n) {
        return new MapSqlParameterSource()
                .addValue("id", n.id()).addValue("aluno", n.alunoId()).addValue("evento", n.eventoId())
                .addValue("tipo", n.tipo().name()).addValue("canal", n.canal().name()).addValue("destino", n.destino())
                .addValue("mensagem", n.mensagem()).addValue("status", n.status().name())
                .addValue("tentativas", n.tentativas()).addValue("proxima", ts(n.proximaTentativa()))
                .addValue("erro", n.ultimoErro()).addValue("lida", ts(n.lidaEm()))
                .addValue("criada", ts(n.criadaEm())).addValue("enviada", ts(n.enviadaEm()));
    }

    private static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        Timestamp t = rs.getTimestamp(coluna);
        return t == null ? null : t.toInstant();
    }

    @Override
    public boolean inserirSeAusente(Notificacao n) {
        return jdbc.update("""
                insert into notificacao (id, academia_id, aluno_id, evento_id, tipo, canal, destino, mensagem, status,
                                         tentativas, proxima_tentativa, ultimo_erro, lida_em, criada_em, enviada_em)
                values (:id, :academia, :aluno, :evento, :tipo, :canal, :destino, :mensagem, :status, :tentativas,
                        :proxima, :erro, :lida, :criada, :enviada)
                on conflict (evento_id, canal) do nothing
                """, parametros(n).addValue("academia", TenantContext.exigir().academiaId())) == 1;
    }

    @Override
    public Optional<Notificacao> porId(UUID id) {
        return jdbc.query("select * from notificacao where id = :id", new MapSqlParameterSource("id", id),
                NotificacaoRepositorioJdbc::linha).stream().findFirst();
    }

    @Override
    public void salvar(Notificacao n) {
        jdbc.update("""
                update notificacao set status = :status, tentativas = :tentativas, proxima_tentativa = :proxima,
                                       ultimo_erro = :erro, lida_em = :lida, enviada_em = :enviada
                 where id = :id
                """, parametros(n));
    }

    @Override
    public List<Notificacao> pendentesParaEnvio(Instant agora, int limite) {
        return jdbc.query("""
                select * from notificacao where status = 'PENDENTE' and proxima_tentativa <= :agora
                 order by proxima_tentativa, id limit :limite for update skip locked
                """, new MapSqlParameterSource("agora", ts(agora)).addValue("limite", limite),
                NotificacaoRepositorioJdbc::linha);
    }

    @Override
    public Pagina<Notificacao> listar(Filtro f, int pagina, int tamanho) {
        var params = new MapSqlParameterSource()
                .addValue("status", f.status() == null ? null : f.status().name())
                .addValue("tipo", f.tipo() == null ? null : f.tipo().name())
                .addValue("aluno", f.alunoId()).addValue("canal", f.canal() == null ? null : f.canal().name())
                .addValue("limite", tamanho).addValue("deslocamento", (long) pagina * tamanho);
        String filtro = """
                 where (cast(:status as varchar) is null or status = :status)
                   and (cast(:tipo as varchar) is null or tipo = :tipo)
                   and (cast(:aluno as uuid) is null or aluno_id = :aluno)
                   and (cast(:canal as varchar) is null or canal = :canal)
                """;
        Long total = jdbc.queryForObject("select count(*) from notificacao" + filtro, params, Long.class);
        List<Notificacao> itens = jdbc.query("select * from notificacao" + filtro
                + " order by criada_em desc, id limit :limite offset :deslocamento", params,
                NotificacaoRepositorioJdbc::linha);
        return new Pagina<>(itens, pagina, tamanho, total == null ? 0 : total);
    }

    @Override
    public long naoLidas(UUID alunoId) {
        Long n = jdbc.queryForObject("""
                select count(*) from notificacao where aluno_id = :aluno and canal = 'IN_APP' and lida_em is null
                """, new MapSqlParameterSource("aluno", alunoId), Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public int marcarLidas(UUID alunoId, Instant agora) {
        return jdbc.update("""
                update notificacao set lida_em = :agora
                 where aluno_id = :aluno and canal = 'IN_APP' and lida_em is null
                """, new MapSqlParameterSource("aluno", alunoId).addValue("agora", ts(agora)));
    }

    private static Notificacao linha(ResultSet rs, int i) throws SQLException {
        return new Notificacao(rs.getObject("id", UUID.class), rs.getObject("aluno_id", UUID.class),
                rs.getObject("evento_id", UUID.class), TipoNotificacao.valueOf(rs.getString("tipo")),
                Canal.valueOf(rs.getString("canal")), rs.getString("destino"), rs.getString("mensagem"),
                StatusNotificacao.valueOf(rs.getString("status")), rs.getInt("tentativas"),
                instante(rs, "proxima_tentativa"), rs.getString("ultimo_erro"), instante(rs, "lida_em"),
                instante(rs, "criada_em"), instante(rs, "enviada_em"));
    }
}
