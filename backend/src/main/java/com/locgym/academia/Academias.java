package com.locgym.academia;

import java.util.List;
import java.util.UUID;

/** API pública do módulo de academias para rotinas de outros módulos ({@code academia} é tabela global). */
public interface Academias {

    /** Ids das academias com status ATIVA. */
    List<UUID> ativas();

    /** @throws com.locgym.compartilhado.erros.NaoEncontradoException se a academia não existe */
    ParametrosCobranca parametrosCobranca(UUID academiaId);

    /** Minutos de tolerância de pontualidade do check-in. @throws com.locgym.compartilhado.erros.NaoEncontradoException se a academia não existe */
    int toleranciaPontualidade(UUID academiaId);

    /** Quem recebe os pagamentos (para o PIX): nome, CNPJ (chave) e cidade. */
    record Recebedor(String nome, String cnpj, String cidade) {}

    java.util.Optional<Recebedor> recebedor(UUID academiaId);

    /** Se a academia ligou o envio de avisos por WhatsApp (falso se ela não existe). */
    boolean notificacoesWhatsapp(UUID academiaId);
}
