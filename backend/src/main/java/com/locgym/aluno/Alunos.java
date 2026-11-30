package com.locgym.aluno;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** API pública do módulo de alunos para outros módulos. Opera na academia do contexto atual. */
public interface Alunos {

    record SituacaoAluno(UUID id, String nome, boolean ativo) {}

    /** Nome e telefone como cadastrados (para avisos). */
    record Contato(String nome, String telefone) {}

    /** Contato do aluno na academia do contexto. */
    Optional<Contato> contato(UUID alunoId);

    Optional<SituacaoAluno> situacao(UUID alunoId);

    /** Nomes dos alunos informados que existem na academia do contexto. */
    Map<UUID, String> nomes(Collection<UUID> alunoIds);

    /** Aluno do usuário na academia do contexto atual. */
    Optional<UUID> idDoUsuario(UUID usuarioId);
}
