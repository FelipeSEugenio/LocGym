package com.locgym.pagamento.dominio;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Cobrança PIX emitida pelo gateway para uma cobrança em aberto; vale por {@link #VALIDADE}. */
public class PagamentoOnline {

    public static final Duration VALIDADE = Duration.ofMinutes(30);

    public enum Status { CRIADO, PAGO, EXPIRADO }

    private final UUID id;
    private final UUID cobrancaId;
    private final UUID alunoId;
    private final String provedor;
    private final String idExterno;
    private final String copiaECola;
    private final BigDecimal valor;
    private Status status;
    private final Instant expiraEm;
    private final Instant criadoEm;
    private Instant pagoEm;

    public PagamentoOnline(UUID id, UUID cobrancaId, UUID alunoId, String provedor, String idExterno,
                           String copiaECola, BigDecimal valor, Status status, Instant expiraEm, Instant criadoEm,
                           Instant pagoEm) {
        this.id = id;
        this.cobrancaId = cobrancaId;
        this.alunoId = alunoId;
        this.provedor = provedor;
        this.idExterno = idExterno;
        this.copiaECola = copiaECola;
        this.valor = valor;
        this.status = status;
        this.expiraEm = expiraEm;
        this.criadoEm = criadoEm;
        this.pagoEm = pagoEm;
    }

    public static PagamentoOnline novo(UUID cobrancaId, UUID alunoId, String provedor, String idExterno,
                                       String copiaECola, BigDecimal valor, Instant agora) {
        return new PagamentoOnline(UUID.randomUUID(), cobrancaId, alunoId, provedor, idExterno, copiaECola, valor,
                Status.CRIADO, agora.plus(VALIDADE), agora, null);
    }

    /** Ainda pode ser pago (CRIADO e dentro da validade). */
    public boolean vigente(Instant agora) {
        return status == Status.CRIADO && agora.isBefore(expiraEm);
    }

    /** O pagamento aconteceu dentro da validade, mesmo que o PIX já tenha sido marcado EXPIRADO depois. */
    public boolean pagoDentroDaValidade(Instant pagoEm) {
        return pagoEm.isBefore(expiraEm);
    }

    /** @return {@code false} se já estava pago (confirmação repetida) */
    public boolean confirmar(Instant quando) {
        if (status == Status.PAGO) {
            return false;
        }
        status = Status.PAGO;
        pagoEm = quando;
        return true;
    }

    public void expirar() {
        if (status == Status.CRIADO) {
            status = Status.EXPIRADO;
        }
    }

    public UUID id() { return id; }
    public UUID cobrancaId() { return cobrancaId; }
    public UUID alunoId() { return alunoId; }
    public String provedor() { return provedor; }
    public String idExterno() { return idExterno; }
    public String copiaECola() { return copiaECola; }
    public BigDecimal valor() { return valor; }
    public Status status() { return status; }
    public Instant expiraEm() { return expiraEm; }
    public Instant criadoEm() { return criadoEm; }
    public Instant pagoEm() { return pagoEm; }
}
