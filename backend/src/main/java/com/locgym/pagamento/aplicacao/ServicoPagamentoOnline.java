package com.locgym.pagamento.aplicacao;

import com.locgym.academia.Academias;
import com.locgym.aluno.Alunos;
import com.locgym.compartilhado.auditoria.AcaoAuditada;
import com.locgym.compartilhado.auditoria.Auditoria;
import com.locgym.compartilhado.erros.NaoAutorizadoException;
import com.locgym.compartilhado.erros.NaoEncontradoException;
import com.locgym.compartilhado.erros.RegraVioladaException;
import com.locgym.compartilhado.tempo.Calendario;
import com.locgym.compartilhado.tenancy.ContextoTenant;
import com.locgym.compartilhado.tenancy.TenantContext;
import com.locgym.pagamento.dominio.Cobranca;
import com.locgym.pagamento.dominio.CobrancaRepositorio;
import com.locgym.pagamento.dominio.FormaPagamento;
import com.locgym.pagamento.dominio.PagamentoOnline;
import com.locgym.pagamento.dominio.PagamentoOnlineRepositorio;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * PIX online: o aluno gera o PIX da cobrança em aberto mais antiga da matrícula; o provedor confirma por webhook
 * assinado, que registra o pagamento pelo fluxo normal (forma PIX), uma única vez.
 */
@Service
public class ServicoPagamentoOnline {

    public record PixEmitido(String idExterno, String copiaECola, BigDecimal valor, Instant expiraEm) {}

    public enum ResultadoWebhook { CONFIRMADO, JA_PROCESSADO, COBRANCA_JA_QUITADA, EXPIRADO, IGNORADO }

    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int TAMANHO_TXID = 25;
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    private final CobrancaRepositorio cobrancas;
    private final PagamentoOnlineRepositorio pagamentos;
    private final ServicoCobrancas servicoCobrancas;
    private final GatewayPagamento gateway;
    private final AssinaturaWebhook assinatura;
    private final Alunos alunos;
    private final Academias academias;
    private final Auditoria auditoria;
    private final Calendario calendario;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final Clock clock;
    private final SecureRandom aleatorio = new SecureRandom();

    public ServicoPagamentoOnline(CobrancaRepositorio cobrancas, PagamentoOnlineRepositorio pagamentos,
                                  ServicoCobrancas servicoCobrancas, GatewayPagamento gateway,
                                  AssinaturaWebhook assinatura, Alunos alunos, Academias academias,
                                  Auditoria auditoria, Calendario calendario, TransactionTemplate tx, JsonMapper json,
                                  Clock clock) {
        this.cobrancas = cobrancas;
        this.pagamentos = pagamentos;
        this.servicoCobrancas = servicoCobrancas;
        this.gateway = gateway;
        this.assinatura = assinatura;
        this.alunos = alunos;
        this.academias = academias;
        this.auditoria = auditoria;
        this.calendario = calendario;
        this.tx = tx;
        this.json = json;
        this.clock = clock;
    }

    /** Portal do aluno. Reaproveita o PIX ainda vigente da cobrança; um vencido vira EXPIRADO e nasce outro. */
    @Transactional
    public PixEmitido gerarPix(UUID cobrancaId) {
        UUID alunoId = alunoDoUsuario();
        Cobranca c = cobrancas.porIdParaAtualizar(cobrancaId)
                .filter(x -> x.alunoId().equals(alunoId))
                .orElseThrow(() -> new NaoEncontradoException("Cobrança não encontrada"));
        if (!c.status().emAberto()) {
            throw new RegraVioladaException("COBRANCA_NAO_ABERTA", "Esta cobrança já foi paga ou cancelada");
        }
        boolean maisAntiga = cobrancas.maisAntigaEmAberto(c.matriculaId()).map(m -> m.id().equals(c.id())).orElse(false);
        if (!maisAntiga) {
            throw new RegraVioladaException("COBRANCA_FORA_DE_ORDEM", "Pague primeiro a cobrança mais antiga");
        }
        Instant agora = clock.instant();
        Optional<PagamentoOnline> existente = pagamentos.criadoDaCobranca(c.id());
        if (existente.isPresent() && existente.get().vigente(agora)) {
            return emitido(existente.get());
        }
        existente.ifPresent(p -> {
            p.expirar();
            pagamentos.salvar(p);
        });
        UUID academiaId = TenantContext.exigir().academiaId();
        var recebedor = academias.recebedor(academiaId)
                .orElseThrow(() -> new NaoEncontradoException("Academia não encontrada"));
        String txid = txid();
        var pix = gateway.criarPix(txid, c.valor(), recebedor);
        var novo = PagamentoOnline.novo(c.id(), alunoId, pix.provedor(), txid, pix.copiaECola(), c.valor(), agora);
        pagamentos.inserir(novo);
        return emitido(novo);
    }

    /**
     * Webhook do provedor (sem usuário nem academia). Assinatura inválida → 401; id desconhecido → 404. Regras de
     * negócio nunca viram erro para o provedor: o resultado diz o que aconteceu.
     */
    public ResultadoWebhook processarWebhook(String corpo, String assinaturaRecebida) {
        if (!assinatura.valida(corpo, assinaturaRecebida)) {
            throw new NaoAutorizadoException("Assinatura do webhook inválida");
        }
        JsonNode dados;
        try {
            dados = json.readTree(corpo);
        } catch (JacksonException e) {
            throw new com.locgym.compartilhado.erros.RequisicaoInvalidaException("WEBHOOK_INVALIDO", "Corpo inválido");
        }
        String idExterno = dados.path("idExterno").asString("");
        if (!"PAGO".equals(dados.path("status").asString(""))) {
            return ResultadoWebhook.IGNORADO;
        }
        Instant pagoEm;
        try {
            pagoEm = dados.hasNonNull("pagoEm") ? Instant.parse(dados.get("pagoEm").asString()) : clock.instant();
        } catch (java.time.format.DateTimeParseException e) {
            throw new com.locgym.compartilhado.erros.RequisicaoInvalidaException("WEBHOOK_INVALIDO",
                    "pagoEm deve ser um instante ISO-8601");
        }
        UUID academiaId = pagamentos.academiaDoIdExterno(idExterno)
                .orElseThrow(() -> new NaoEncontradoException("Pagamento não encontrado"));

        Optional<ContextoTenant> anterior = TenantContext.atual();
        TenantContext.definir(ContextoTenant.sistema(academiaId));
        try {
            return tx.execute(s -> confirmar(idExterno, pagoEm));
        } finally {
            TenantContext.limpar();
            anterior.ifPresent(TenantContext::definir);
        }
    }

    /** Portal do aluno: situação do próprio PIX (o diálogo consulta até ficar PAGO). Outro aluno → 404. */
    @Transactional(readOnly = true)
    public PagamentoOnline.Status statusDoPix(String idExterno) {
        UUID alunoId = alunoDoUsuario();
        Instant agora = clock.instant();
        return pagamentos.porIdExterno(idExterno)
                .filter(p -> p.alunoId().equals(alunoId))
                .map(p -> p.status() == PagamentoOnline.Status.CRIADO && !p.vigente(agora)
                        ? PagamentoOnline.Status.EXPIRADO : p.status())
                .orElseThrow(() -> new NaoEncontradoException("Pagamento não encontrado"));
    }

    /** Só nos perfis dev/demo: o aluno simula a confirmação do provedor do próprio PIX. */
    public ResultadoWebhook simular(String idExterno) {
        UUID alunoId = alunoDoUsuario();
        Boolean doAluno = tx.execute(s -> pagamentos.porIdExternoParaAtualizar(idExterno)
                .map(p -> p.alunoId().equals(alunoId)).orElse(false));
        if (!Boolean.TRUE.equals(doAluno)) {
            throw new NaoEncontradoException("Pagamento não encontrado");
        }
        String corpo = json.writeValueAsString(Map.of("idExterno", idExterno, "status", "PAGO",
                "pagoEm", clock.instant().toString()));
        return processarWebhook(corpo, assinatura.assinar(corpo));
    }

    private ResultadoWebhook confirmar(String idExterno, Instant pagoEm) {
        UUID cobrancaId = pagamentos.cobrancaDoIdExterno(idExterno)
                .orElseThrow(() -> new NaoEncontradoException("Pagamento não encontrado"));
        // mesma ordem de travas que gerarPix (cobrança, depois PIX): sem deadlock entre os dois caminhos
        Cobranca c = cobrancas.porIdParaAtualizar(cobrancaId).orElseThrow();
        PagamentoOnline p = pagamentos.porIdExternoParaAtualizar(idExterno).orElseThrow();
        if (p.status() == PagamentoOnline.Status.PAGO) {
            return ResultadoWebhook.JA_PROCESSADO;
        }
        if (!p.pagoDentroDaValidade(pagoEm)) {
            p.expirar();
            pagamentos.salvar(p);
            // dinheiro recebido fora da validade: fica registrado para a conciliação, sem quitar
            auditoria.registrar(AcaoAuditada.PAGAMENTO_ONLINE_CONFIRMADO, "pagamento_online", p.id(), null,
                    Map.of("idExterno", idExterno, "provedor", p.provedor(), "resultado", ResultadoWebhook.EXPIRADO.name(),
                            "pagoEm", pagoEm.toString(), "valor", p.valor().toPlainString()));
            return ResultadoWebhook.EXPIRADO;
        }
        p.confirmar(pagoEm);
        pagamentos.salvar(p);
        boolean quitavel = c.status().emAberto() && cobrancas.maisAntigaEmAberto(c.matriculaId())
                .map(m -> m.id().equals(c.id())).orElse(false);
        ResultadoWebhook resultado = ResultadoWebhook.COBRANCA_JA_QUITADA;
        if (quitavel) {
            LocalDate data = LocalDate.ofInstant(pagoEm, SAO_PAULO);
            LocalDate hoje = calendario.hoje();
            servicoCobrancas.registrarPagamento(c.id(), data.isAfter(hoje) ? hoje : data, FormaPagamento.PIX,
                    "PIX online " + idExterno);
            resultado = ResultadoWebhook.CONFIRMADO;
        }
        auditoria.registrar(AcaoAuditada.PAGAMENTO_ONLINE_CONFIRMADO, "pagamento_online", p.id(), null,
                Map.of("idExterno", idExterno, "provedor", p.provedor(), "resultado", resultado.name()));
        return resultado;
    }

    private PixEmitido emitido(PagamentoOnline p) {
        return new PixEmitido(p.idExterno(), p.copiaECola(), p.valor(), p.expiraEm());
    }

    private UUID alunoDoUsuario() {
        return alunos.idDoUsuario(TenantContext.exigir().usuarioId())
                .orElseThrow(() -> new NaoEncontradoException("Aluno não encontrado"));
    }

    private String txid() {
        StringBuilder s = new StringBuilder(TAMANHO_TXID);
        for (int i = 0; i < TAMANHO_TXID; i++) {
            s.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
        }
        return s.toString();
    }
}
