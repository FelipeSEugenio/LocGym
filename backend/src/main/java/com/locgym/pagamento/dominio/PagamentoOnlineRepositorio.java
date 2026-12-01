package com.locgym.pagamento.dominio;

import java.util.Optional;
import java.util.UUID;

public interface PagamentoOnlineRepositorio {

    void inserir(PagamentoOnline pagamento);

    void salvar(PagamentoOnline pagamento);

    /** O mais recente ainda CRIADO da cobrança (vigente ou não). */
    Optional<PagamentoOnline> criadoDaCobranca(UUID cobrancaId);

    /** Na academia do contexto, travando a linha até o fim da transação (webhooks simultâneos se enfileiram). */
    Optional<PagamentoOnline> porIdExternoParaAtualizar(String idExterno);

    /** Na academia do contexto, sem travar. */
    Optional<PagamentoOnline> porIdExterno(String idExterno);

    /** Na academia do contexto, sem travar. */
    Optional<UUID> cobrancaDoIdExterno(String idExterno);

    /** Sem contexto de tenant: só a academia dona do id externo (função security definer). */
    Optional<UUID> academiaDoIdExterno(String idExterno);
}
