package com.fiap.tech_challenge_backend.atendimento.domain.saga;

/** Etapa em que a saga da OS está aguardando o próximo evento. */
public enum EtapaSaga {
    DIAGNOSTICO,
    ORCAMENTO,
    PAGAMENTO,
    REPARO,
    ENCERRADA
}
