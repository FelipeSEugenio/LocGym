package com.locgym.matricula.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Matrícula vista pelo próprio aluno (modelo de leitura, com o nome do plano; valor e periodicidade da matrícula). */
public record MatriculaDoAluno(UUID id, StatusMatricula status, LocalDate dataInicio, LocalDate vigenteAte,
                               String planoNome, BigDecimal valor, String periodicidade, LocalDate suspensaDesde,
                               String motivo) {}
